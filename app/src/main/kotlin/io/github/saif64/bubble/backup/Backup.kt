package io.github.saif64.bubble.backup

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** An SMS as the Telephony provider holds it (`content://sms`). [date] and [dateSent] are milliseconds. */
data class BackupSms(
    val address: String,
    val body: String,
    val date: Long,
    val dateSent: Long,
    val type: Int,
    val read: Boolean,
    val subId: Int,
)

/** An MMS as the provider holds it (`content://mms`). [date] is in seconds, as the provider stores it. */
data class BackupMms(
    val from: String?,
    val to: List<String>,
    val subject: String?,
    val date: Long,
    val box: Int,
    val read: Boolean,
    val subId: Int,
    val parts: List<BackupPart>,
)

/** One MMS part. [charset] is the IANA MIBenum (106 = UTF-8), or 0 when not given. */
class BackupPart(
    val contentType: String,
    val name: String?,
    val charset: Int,
    val data: ByteArray,
)

data class BackupInfo(
    val version: Int,
    val createdAt: Long,
    val smsCount: Int,
    val mmsCount: Int,
)

/**
 * Bubble's backup file (spec §7 screen 19, §11): an encrypted ([BackupCrypto]) zip holding
 * `manifest.json`, `sms.jsonl` and `mms.jsonl`, one JSON object per line. Both directions stream, so
 * a phone with years of messages and photos never holds the whole backup in memory. Never logs content.
 */
object Backup {
    const val VERSION = 1
    private const val FORMAT = "bubble-backup"

    /**
     * Writes a backup of [sms] and [mms] to [out] and closes it. Pass only the parts to keep (for example
     * no photos when "Include photos" is off). Keep [password] until this returns, then clear it.
     *
     * If [sms], [mms] or [out] throws, the exception is rethrown and the partial file is left unsealed, so
     * it can never be restored as if complete; delete it.
     */
    fun write(
        out: OutputStream,
        password: CharArray,
        createdAt: Long,
        sms: Sequence<BackupSms>,
        mms: Sequence<BackupMms>,
    ): BackupInfo {
        var smsCount = 0
        var mmsCount = 0
        val encrypted = EncryptingOutputStream(out, password)
        val zip = ZipOutputStream(encrypted)
        try {
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(
                JSONObject()
                    .put("format", FORMAT)
                    .put("version", VERSION)
                    .put("createdAt", createdAt)
                    .toString()
                    .toByteArray(),
            )
            zip.putNextEntry(ZipEntry("sms.jsonl"))
            for (s in sms) {
                zip.writeLine(toJson(s))
                smsCount++
            }
            zip.putNextEntry(ZipEntry("mms.jsonl"))
            for (m in mms) {
                zip.writeLine(toJson(m))
                mmsCount++
            }
            zip.close()
        } catch (e: Throwable) {
            // Never seal a half-written backup: without its last segment the file can't be restored as complete.
            encrypted.abort()
            throw e
        }
        return BackupInfo(VERSION, createdAt, smsCount, mmsCount)
    }

    /**
     * Reads a backup from [input], handing each message to [onSms] or [onMms] in file order, and closes it.
     * A damaged file can fail after earlier messages were handed over; skip those with [dedupeKey] on retry.
     *
     * @throws BackupPasswordException when the password is wrong or the file was changed.
     * @throws BackupFormatException when the file isn't a Bubble backup or is from a newer version.
     */
    fun read(
        input: InputStream,
        password: CharArray,
        onSms: (BackupSms) -> Unit,
        onMms: (BackupMms) -> Unit,
    ): BackupInfo {
        var manifest: JSONObject? = null
        var smsCount = 0
        var mmsCount = 0
        ZipInputStream(DecryptingInputStream(input, password)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                // A reader per entry, never closed: closing it would close the zip.
                val reader = zip.bufferedReader()
                try {
                    if (entry.name == "manifest.json") {
                        manifest = JSONObject(reader.readText()).also(::checkManifest)
                        continue
                    }
                    if (manifest == null) throw BackupFormatException("Backup has no manifest")
                    // Entries a newer version adds are skipped.
                    when (entry.name) {
                        "sms.jsonl" -> {
                            reader.lineSequence().forEach {
                                onSms(sms(JSONObject(it)))
                                smsCount++
                            }
                        }

                        "mms.jsonl" -> {
                            reader.lineSequence().forEach {
                                onMms(mms(JSONObject(it)))
                                mmsCount++
                            }
                        }
                    }
                } catch (_: JSONException) {
                    throw BackupFormatException("Backup is damaged")
                }
            }
        }
        val m = manifest ?: throw BackupFormatException("Backup has no manifest")
        return BackupInfo(m.getInt("version"), m.getLong("createdAt"), smsCount, mmsCount)
    }

    private fun checkManifest(m: JSONObject) {
        if (m.optString("format") != FORMAT) throw BackupFormatException("Not a Bubble backup")
        if (m.optInt("version") !in 1..VERSION) throw BackupFormatException("Backup comes from a newer version of Bubble")
    }

    private fun ZipOutputStream.writeLine(json: JSONObject) = write((json.toString() + "\n").toByteArray())

    private fun toJson(s: BackupSms) =
        JSONObject()
            .put("address", s.address)
            .put("body", s.body)
            .put("date", s.date)
            .put("dateSent", s.dateSent)
            .put("type", s.type)
            .put("read", s.read)
            .put("subId", s.subId)

    private fun sms(o: JSONObject) =
        BackupSms(
            address = o.getString("address"),
            body = o.getString("body"),
            date = o.getLong("date"),
            dateSent = o.getLong("dateSent"),
            type = o.getInt("type"),
            read = o.getBoolean("read"),
            subId = o.getInt("subId"),
        )

    private fun toJson(m: BackupMms) =
        JSONObject()
            .put("from", m.from)
            .put("to", JSONArray(m.to))
            .put("subject", m.subject)
            .put("date", m.date)
            .put("box", m.box)
            .put("read", m.read)
            .put("subId", m.subId)
            .put(
                "parts",
                JSONArray(
                    m.parts.map {
                        JSONObject()
                            .put("contentType", it.contentType)
                            .put("name", it.name)
                            .put("charset", it.charset)
                            .put("data", Base64.getEncoder().encodeToString(it.data))
                    },
                ),
            )

    private fun mms(o: JSONObject): BackupMms {
        val to = o.getJSONArray("to")
        val parts = o.getJSONArray("parts")
        return BackupMms(
            from = o.nullableString("from"),
            to = List(to.length()) { to.getString(it) },
            subject = o.nullableString("subject"),
            date = o.getLong("date"),
            box = o.getInt("box"),
            read = o.getBoolean("read"),
            subId = o.getInt("subId"),
            parts =
                List(parts.length()) {
                    val p = parts.getJSONObject(it)
                    BackupPart(
                        p.getString("contentType"),
                        p.nullableString("name"),
                        p.getInt("charset"),
                        Base64.getDecoder().decode(p.getString("data")),
                    )
                },
        )
    }

    private fun JSONObject.nullableString(name: String): String? = if (isNull(name)) null else getString(name)
}
