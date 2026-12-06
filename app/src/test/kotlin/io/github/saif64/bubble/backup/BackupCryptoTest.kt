package io.github.saif64.bubble.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.Random

class BackupCryptoTest {
    private val password = "correct horse".toCharArray()
    private val segment = BackupCrypto.SEGMENT_SIZE + BackupCrypto.TAG_SIZE
    private val header = BackupCrypto.HEADER_SIZE

    private fun data(size: Int) = ByteArray(size).also(Random(size.toLong())::nextBytes)

    private fun encrypt(
        plain: ByteArray,
        pw: CharArray = password,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        EncryptingOutputStream(out, pw).use { it.write(plain) }
        return out.toByteArray()
    }

    private fun decrypt(
        file: ByteArray,
        pw: CharArray = password,
    ): ByteArray = DecryptingInputStream(ByteArrayInputStream(file), pw).use { it.readBytes() }

    /** Three full segments and a bit, so tampering tests have segments to move around. */
    private val plain = data(3 * BackupCrypto.SEGMENT_SIZE + 5)
    private val file = encrypt(plain)

    @Test fun roundTrip_atSegmentBoundaries() {
        for (size in listOf(0, 1, BackupCrypto.SEGMENT_SIZE, BackupCrypto.SEGMENT_SIZE + 1)) {
            assertArrayEquals("size $size", data(size), decrypt(encrypt(data(size))))
        }
        assertArrayEquals(plain, decrypt(file))
    }

    @Test fun header_recordsVersionIterationsAndRandomSaltAndNonce() {
        assertArrayEquals("BUBBLEBK".toByteArray(), file.copyOf(8))
        assertEquals(1, file[8].toInt())
        assertEquals(600_000, ByteBuffer.wrap(file, 9, 4).int)
        assertEquals(header + 4 * segment - (BackupCrypto.SEGMENT_SIZE - 5), file.size)
        val again = encrypt(plain)
        assertFalse(file.copyOfRange(13, header).contentEquals(again.copyOfRange(13, header)))
        assertFalse(file.copyOfRange(header, header + 32).contentEquals(again.copyOfRange(header, header + 32)))
    }

    @Test fun wrongPassword() {
        assertThrows(BackupPasswordException::class.java) { decrypt(file, "wrong".toCharArray()) }
    }

    @Test fun changedCiphertext() {
        val changed = file.copyOf().also { it[header + segment + 10] = (it[header + segment + 10] + 1).toByte() }
        assertThrows(BackupPasswordException::class.java) { decrypt(changed) }
    }

    @Test fun changedSalt() {
        val changed = file.copyOf().also { it[14] = (it[14] + 1).toByte() }
        assertThrows(BackupPasswordException::class.java) { decrypt(changed) }
    }

    @Test fun droppedLastSegment() {
        assertThrows(BackupPasswordException::class.java) { decrypt(file.copyOf(header + 3 * segment)) }
    }

    @Test fun cutMidSegment() {
        assertThrows(BackupPasswordException::class.java) { decrypt(file.copyOf(header + segment + 100)) }
    }

    @Test fun swappedSegments() {
        val swapped = file.copyOf()
        System.arraycopy(file, header + segment, swapped, header, segment)
        System.arraycopy(file, header, swapped, header + segment, segment)
        assertThrows(BackupPasswordException::class.java) { decrypt(swapped) }
    }

    @Test fun headerOnly_isCutShort() {
        assertThrows(BackupFormatException::class.java) { decrypt(file.copyOf(header)) }
    }

    @Test fun notABackup() {
        assertThrows(BackupFormatException::class.java) { decrypt("PK\u0003\u0004 not encrypted".toByteArray()) }
    }

    @Test fun newerVersion() {
        assertThrows(BackupFormatException::class.java) { decrypt(file.copyOf().also { it[8] = 2 }) }
    }

    @Test fun iterationsOutsideTheAllowedRange_areRejectedBeforeDerivingAKey() {
        for (iterations in listOf(1_000, 600_000 - 1, Int.MAX_VALUE)) {
            val changed = file.copyOf().also { ByteBuffer.wrap(it, 9, 4).putInt(iterations) }
            assertThrows("$iterations", BackupFormatException::class.java) { decrypt(changed) }
        }
    }

    @Test fun abort_leavesAFileThatNeverReadsAsComplete() {
        val out = ByteArrayOutputStream()
        EncryptingOutputStream(out, password).apply {
            write(data(BackupCrypto.SEGMENT_SIZE + 10))
            abort()
        }
        assertThrows(BackupPasswordException::class.java) { decrypt(out.toByteArray()) }
    }
}
