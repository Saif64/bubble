package io.github.saif64.bubble.backup

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.min

/** The file isn't a Bubble backup, comes from a newer app version, or is cut short. */
class BackupFormatException(
    message: String,
) : IOException(message)

/** The password is wrong or the file was changed; AES-GCM can't tell the two apart. */
class BackupPasswordException : IOException("Wrong password or damaged backup")

/**
 * Encrypted container (spec §11). Layout:
 * `"BUBBLEBK"`, version (1 byte), PBKDF2 iterations (4 bytes), salt (16), nonce prefix (7), then segments.
 *
 * The key is PBKDF2-HMAC-SHA256 of the password. The plaintext is cut into 64 KiB segments, each sealed
 * with AES-256-GCM under nonce = prefix ‖ segment index ‖ last-segment flag, with the header as associated
 * data. This is the STREAM construction (also used by Tink's streaming AEAD): segments can't be reordered,
 * dropped or cut off unnoticed, and neither side holds the whole file in memory.
 */
internal object BackupCrypto {
    val magic = "BUBBLEBK".toByteArray()
    const val VERSION = 1
    const val ITERATIONS = 600_000
    const val MAX_ITERATIONS = 10_000_000
    const val SALT_SIZE = 16
    const val PREFIX_SIZE = 7
    const val HEADER_SIZE = 8 + 1 + 4 + SALT_SIZE + PREFIX_SIZE
    const val SEGMENT_SIZE = 64 * 1024
    const val TAG_SIZE = 16

    fun key(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
    ): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    fun cipher(
        mode: Int,
        key: SecretKeySpec,
        header: ByteArray,
        index: Int,
        last: Boolean,
    ): Cipher {
        if (index < 0) throw IOException("Backup too large")
        val nonce =
            ByteBuffer
                .allocate(12)
                .put(header, HEADER_SIZE - PREFIX_SIZE, PREFIX_SIZE)
                .putInt(index)
                .put(if (last) 1 else 0)
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG_SIZE * 8, nonce.array()))
            updateAAD(header)
        }
    }
}

/** Encrypts everything written to it into [out]. [close] seals the last segment and must be called. */
internal class EncryptingOutputStream(
    private val out: OutputStream,
    password: CharArray,
    random: SecureRandom = SecureRandom(),
) : OutputStream() {
    private val header: ByteArray
    private val key: SecretKeySpec
    private val buffer = ByteArray(BackupCrypto.SEGMENT_SIZE)
    private var filled = 0
    private var index = 0
    private var closed = false

    init {
        val saltAndPrefix = ByteArray(BackupCrypto.SALT_SIZE + BackupCrypto.PREFIX_SIZE).also(random::nextBytes)
        header =
            ByteBuffer
                .allocate(BackupCrypto.HEADER_SIZE)
                .put(BackupCrypto.magic)
                .put(BackupCrypto.VERSION.toByte())
                .putInt(BackupCrypto.ITERATIONS)
                .put(saltAndPrefix)
                .array()
        key = BackupCrypto.key(password, saltAndPrefix.copyOf(BackupCrypto.SALT_SIZE), BackupCrypto.ITERATIONS)
        out.write(header)
    }

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(
        b: ByteArray,
        off: Int,
        len: Int,
    ) {
        var offset = off
        var left = len
        while (left > 0) {
            // A full segment is sealed only once more data arrives, so the final one is always flagged last.
            if (filled == buffer.size) seal(last = false)
            val count = min(left, buffer.size - filled)
            System.arraycopy(b, offset, buffer, filled, count)
            filled += count
            offset += count
            left -= count
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        seal(last = true)
        out.close()
    }

    /** Closes [out] without sealing the last segment, so the partial file can never read as complete. */
    fun abort() {
        if (closed) return
        closed = true
        out.close()
    }

    private fun seal(last: Boolean) {
        out.write(BackupCrypto.cipher(Cipher.ENCRYPT_MODE, key, header, index++, last).doFinal(buffer, 0, filled))
        filled = 0
    }
}

/** Decrypts a stream written by [EncryptingOutputStream], checking every segment before releasing it. */
internal class DecryptingInputStream(
    private val input: InputStream,
    password: CharArray,
) : InputStream() {
    private val header = input.readNBytes(BackupCrypto.HEADER_SIZE)
    private val key: SecretKeySpec
    private var next: ByteArray
    private var plain = ByteArray(0)
    private var pos = 0
    private var index = 0
    private var done = false

    init {
        if (header.size < BackupCrypto.HEADER_SIZE || !header.copyOf(BackupCrypto.magic.size).contentEquals(BackupCrypto.magic)) {
            throw BackupFormatException("Not a Bubble backup")
        }
        if (header[8].toInt() != BackupCrypto.VERSION) throw BackupFormatException("Backup comes from a newer version of Bubble")
        val iterations = ByteBuffer.wrap(header, 9, 4).int
        if (iterations !in BackupCrypto.ITERATIONS..BackupCrypto.MAX_ITERATIONS) throw BackupFormatException("Unsupported key settings")
        key = BackupCrypto.key(password, header.copyOfRange(13, 13 + BackupCrypto.SALT_SIZE), iterations)
        next = input.readNBytes(BackupCrypto.SEGMENT_SIZE + BackupCrypto.TAG_SIZE)
    }

    override fun read(): Int = if (fill()) plain[pos++].toInt() and 0xFF else -1

    override fun read(
        b: ByteArray,
        off: Int,
        len: Int,
    ): Int {
        if (len == 0) return 0
        if (!fill()) return -1
        val count = min(len, plain.size - pos)
        System.arraycopy(plain, pos, b, off, count)
        pos += count
        return count
    }

    override fun close() = input.close()

    /** Decrypts segments until there is plaintext to return; false at the end. */
    private fun fill(): Boolean {
        while (pos == plain.size) {
            if (done) return false
            val current = next
            if (current.size < BackupCrypto.TAG_SIZE) throw BackupFormatException("Backup is cut short")
            // A short segment, or a full one with nothing after it, is the last.
            next = if (current.size == BackupCrypto.SEGMENT_SIZE + BackupCrypto.TAG_SIZE) input.readNBytes(current.size) else ByteArray(0)
            done = next.isEmpty()
            plain =
                try {
                    BackupCrypto.cipher(Cipher.DECRYPT_MODE, key, header, index++, last = done).doFinal(current)
                } catch (_: AEADBadTagException) {
                    throw BackupPasswordException()
                }
            pos = 0
        }
        return true
    }
}
