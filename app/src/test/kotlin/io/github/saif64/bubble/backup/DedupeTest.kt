package io.github.saif64.bubble.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DedupeTest {
    private val key = dedupeKey("01700000001", 1_765_000_000_000, "আসছি")

    @Test fun isThirtyTwoHexDigits() = assertEquals(true, Regex("[0-9a-f]{32}").matches(key))

    @Test fun countryCodeAndSpacing_areTheSameNumber() {
        assertEquals(key, dedupeKey("+8801700000001", 1_765_000_000_000, "আসছি"))
        assertEquals(key, dedupeKey("880 1700-000001", 1_765_000_000_000, "আসছি"))
    }

    @Test fun senderIds_ignoreCase() = assertEquals(dedupeKey("bKash", 1, "x"), dedupeKey("BKASH", 1, "x"))

    @Test fun differentDateBodyOrAddress_differ() {
        assertNotEquals(key, dedupeKey("01700000001", 1_765_000_000_001, "আসছি"))
        assertNotEquals(key, dedupeKey("01700000001", 1_765_000_000_000, "আসছি!"))
        assertNotEquals(key, dedupeKey("01700000002", 1_765_000_000_000, "আসছি"))
    }

    @Test fun fieldsCannotRunTogether() = assertNotEquals(dedupeKey("017", 11, "2"), dedupeKey("017", 1, "12"))

    @Test fun sms_usesAddressDateAndBody() =
        assertEquals(
            key,
            BackupSms("+8801700000001", "আসছি", 1_765_000_000_000, 0, 1, true, 1).dedupeKey(),
        )

    @Test fun mms_ignoresAddressOrderAndUsesTextParts() {
        val text = BackupPart("text/plain", null, 106, "hi".toByteArray())
        val image = BackupPart("image/jpeg", null, 0, byteArrayOf(1, 2))
        val mms = BackupMms("01700000001", listOf("01700000002", "01700000003"), null, 1_765_000_000, 1, true, 1, listOf(image, text))
        assertEquals(mmsDedupeKey(listOf("+8801700000003", "01700000001", "01700000002"), 1_765_000_000, "hi"), mms.dedupeKey())
    }
}
