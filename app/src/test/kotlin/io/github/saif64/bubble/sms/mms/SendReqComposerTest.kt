package io.github.saif64.bubble.sms.mms

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SendReqComposerTest {
    /** Reads a composed m-send-req back by relabelling it as m-retrieve-conf, whose layout is the same. */
    private fun readBack(pdu: ByteArray): RetrieveConf = MmsPduParser.parse(pdu.copyOf().also { it[1] = 0x84.toByte() }) as RetrieveConf

    @Test fun headers_areEncodedExactly() {
        val pdu = SendReqComposer.compose("T1", listOf("+880 1700-000001"), listOf(MmsPart.text("Hi")))
        val expected =
            pdu(
                0x8C,
                0x80, // m-send-req
                0x98,
                "T1",
                0,
                0x8D,
                0x92,
                0x89,
                0x01,
                0x81, // From: insert address
                0x97,
                "+8801700000001/TYPE=PLMN",
                0,
                0x8A,
                0x80,
                0x84,
                lengthPrefixed(0xB3, 0x8A, "<smil>", 0, 0x89, "application/smil", 0),
                0x02, // SMIL plus one part
            )
        assertArrayEquals(expected, pdu.copyOf(expected.size))
    }

    @Test fun textPart_isEncodedExactly() {
        val pdu = SendReqComposer.compose("T1", listOf("01700000001"), listOf(MmsPart.text("Hi")))
        val expected =
            entry(
                pdu(
                    lengthPrefixed(0x83, 0x85, "text_0.txt", 0, 0x81, 0xEA), // text/plain; name; charset=utf-8
                    0xC0,
                    '"'.code,
                    "<text_0>",
                    0,
                    0x8E,
                    "text_0.txt",
                    0,
                ),
                pdu("Hi"),
            )
        assertArrayEquals(expected, pdu.copyOfRange(pdu.size - expected.size, pdu.size))
    }

    @Test fun groupWithImage_roundTrips() {
        val image = ByteArray(300) { (it * 7).toByte() } // over 127 bytes: a two-byte uintvar length
        val pdu =
            SendReqComposer.compose(
                transactionId = "T2",
                to = listOf("01700000002", "+8801700000003", "friend@example.com"),
                parts = listOf(MmsPart("image/jpeg", image), MmsPart.text("আমরা পৌঁছেছি")),
                subject = "ঘুরতে যাওয়া",
            )
        val conf = readBack(pdu)
        assertEquals(listOf("01700000002", "+8801700000003", "friend@example.com"), conf.to)
        assertEquals("ঘুরতে যাওয়া", conf.subject)

        val (smil, photo, text) = conf.parts
        assertEquals("application/smil", smil.contentType)
        assertEquals("<smil>", smil.contentId)
        assertTrue(smil.text().contains("""<img src="part_0" region="Image"/>"""))
        assertTrue(smil.text().contains("""<text src="text_1.txt" region="Text"/>"""))

        assertEquals("image/jpeg", photo.contentType)
        assertEquals("<part_0>", photo.contentId)
        assertArrayEquals(image, photo.data)

        assertEquals("আমরা পৌঁছেছি", text.text())
        assertEquals("text_1.txt", text.contentLocation)
    }

    @Test fun givenNamesAreKeptAndEscapedInSmil() {
        val conf =
            readBack(
                SendReqComposer.compose("T3", listOf("01700000001"), listOf(MmsPart("image/png", byteArrayOf(1), name = "a\"b&c.png"))),
            )
        assertEquals("a\"b&c.png", conf.parts[1].name)
        assertEquals("<a\"b&c>", conf.parts[1].contentId)
        assertTrue(conf.parts[0].text().contains("""<img src="a&quot;b&amp;c.png" region="Image"/>"""))
    }

    @Test fun unknownMediaType_isSentAsText() {
        val conf =
            readBack(SendReqComposer.compose("T4", listOf("01700000001"), listOf(MmsPart("text/x-vcard", "BEGIN:VCARD".toByteArray()))))
        assertEquals("text/x-vcard", conf.parts[1].contentType)
    }

    @Test fun nulsInStrings_cannotEndAHeaderEarly() {
        val conf = readBack(SendReqComposer.compose("T5", listOf("0170\u00000000001"), listOf(MmsPart.text("x"))))
        assertEquals(listOf("01700000001"), conf.to)
    }

    @Test fun rejectsEmptyRecipients() {
        assertThrows(IllegalArgumentException::class.java) { SendReqComposer.compose("T", emptyList(), listOf(MmsPart.text("x"))) }
    }

    @Test fun rejectsEmptyParts() {
        assertThrows(IllegalArgumentException::class.java) { SendReqComposer.compose("T", listOf("01700000001"), emptyList()) }
    }

    @Test fun rejectsAnAddressWithoutDigits() {
        assertThrows(IllegalArgumentException::class.java) { SendReqComposer.compose("T", listOf("Mum"), listOf(MmsPart.text("x"))) }
    }
}
