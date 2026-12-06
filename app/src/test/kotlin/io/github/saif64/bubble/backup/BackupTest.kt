package io.github.saif64.bubble.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Robolectric supplies Android's `org.json`. */
@RunWith(RobolectricTestRunner::class)
class BackupTest {
    private val password = "পাসওয়ার্ড 123".toCharArray()

    private val sms =
        listOf(
            BackupSms("bKash", "Cash In Tk 1,000.00 from 01XXXXXXXXX successful.", 1_765_000_000_000, 1_764_999_999_000, 1, true, 1),
            BackupSms("+8801700000001", "আসছি 🙂\n\"quoted\" \\ back\\slash", 1_765_000_100_000, 0, 2, true, 2),
            BackupSms("01700000002", "", 1_765_000_200_000, 0, 1, false, -1),
        )

    private val photo = ByteArray(200_000).also(Random(1)::nextBytes) // spans several encrypted segments

    private val mms =
        listOf(
            BackupMms(
                "+8801700000001",
                listOf("01700000002", "friend@example.com"),
                "ঘুরতে যাওয়া",
                1_765_000_300,
                1,
                false,
                1,
                listOf(
                    BackupPart("application/smil", "smil.xml", 106, "<smil/>".toByteArray()),
                    BackupPart("image/jpeg", "part_0", 0, photo),
                    BackupPart("text/plain", null, 106, "আমরা পৌঁছেছি".toByteArray()),
                ),
            ),
            BackupMms(null, listOf("01700000003"), null, 1_765_000_400, 2, true, 2, emptyList()),
        )

    private fun backup(
        smsRecords: Sequence<BackupSms> = sms.asSequence(),
        mmsRecords: Sequence<BackupMms> = mms.asSequence(),
    ): ByteArray = ByteArrayOutputStream().also { Backup.write(it, password, 1_765_100_000_000, smsRecords, mmsRecords) }.toByteArray()

    private fun restore(
        file: ByteArray,
        pw: CharArray = password,
    ): Triple<BackupInfo, List<BackupSms>, List<BackupMms>> {
        val s = mutableListOf<BackupSms>()
        val m = mutableListOf<BackupMms>()
        val info = Backup.read(ByteArrayInputStream(file), pw, { s += it }, { m += it })
        return Triple(info, s, m)
    }

    @Test fun roundTrip() {
        val (info, restoredSms, restoredMms) = restore(backup())
        assertEquals(BackupInfo(1, 1_765_100_000_000, 3, 2), info)
        assertEquals(sms, restoredSms)
        assertEquals(mms.size, restoredMms.size)
        for ((expected, actual) in mms.zip(restoredMms)) {
            assertEquals(expected.copy(parts = emptyList()), actual.copy(parts = emptyList()))
            assertEquals(expected.parts.size, actual.parts.size)
            for ((p, q) in expected.parts.zip(actual.parts)) {
                assertEquals(listOf(p.contentType, p.name, p.charset), listOf(q.contentType, q.name, q.charset))
                assertArrayEquals(p.data, q.data)
            }
        }
    }

    @Test fun writeReportsCounts() {
        val out = ByteArrayOutputStream()
        assertEquals(BackupInfo(1, 7, 3, 2), Backup.write(out, password, 7, sms.asSequence(), mms.asSequence()))
    }

    @Test fun empty_roundTrips() {
        val (info, s, m) = restore(backup(emptySequence(), emptySequence()))
        assertEquals(BackupInfo(1, 1_765_100_000_000, 0, 0), info)
        assertEquals(0, s.size + m.size)
    }

    @Test fun wrongPassword() {
        assertThrows(BackupPasswordException::class.java) { restore(backup(), "wrong".toCharArray()) }
    }

    @Test fun failedWrite_leavesAnUnreadableFile() {
        val out = ByteArrayOutputStream()
        val failing =
            sequence {
                yield(sms[0])
                error("provider went away")
            }
        assertThrows(IllegalStateException::class.java) { Backup.write(out, password, 1, failing, emptySequence()) }
        assertThrows(IOException::class.java) { restore(out.toByteArray()) }
    }

    private fun encryptedZip(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(EncryptingOutputStream(out, password)).use { zip ->
            for ((name, text) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
        return out.toByteArray()
    }

    @Test fun newerManifestVersion() {
        val file = encryptedZip("manifest.json" to """{"format":"bubble-backup","version":2,"createdAt":1}""")
        assertThrows(BackupFormatException::class.java) { restore(file) }
    }

    @Test fun missingManifest() {
        assertThrows(BackupFormatException::class.java) { restore(encryptedZip("sms.jsonl" to "")) }
    }

    @Test fun damagedJson() {
        val file = encryptedZip("manifest.json" to """{"format":"bubble-backup","version":1,"createdAt":1}""", "sms.jsonl" to "{not json")
        assertThrows(BackupFormatException::class.java) { restore(file) }
    }

    @Test fun unknownEntriesFromANewerMinorFormat_areSkipped() {
        val file =
            encryptedZip(
                "manifest.json" to """{"format":"bubble-backup","version":1,"createdAt":5}""",
                "extras.jsonl" to """{"pin":1}""",
                "sms.jsonl" to """{"address":"a","body":"b","date":1,"dateSent":0,"type":1,"read":true,"subId":1}""",
            )
        val (info, s, _) = restore(file)
        assertEquals(BackupInfo(1, 5, 1, 0), info)
        assertEquals(listOf(BackupSms("a", "b", 1, 0, 1, true, 1)), s)
    }
}
