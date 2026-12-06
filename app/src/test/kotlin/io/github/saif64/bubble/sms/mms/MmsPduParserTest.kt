package io.github.saif64.bubble.sms.mms

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Hand-built PDUs per OMA-TS-MMS_ENC §7 and WAP-230-WSP §8.4. */
class MmsPduParserTest {
    private val from = arrayOf<Any>(0x89, 26, 0x80, "+8801700000001/TYPE=PLMN", 0)

    private val notification =
        pdu(
            0x8C,
            0x82, // X-Mms-Message-Type: m-notification-ind
            0x98,
            "T0001",
            0, // X-Mms-Transaction-ID
            0x8D,
            0x92, // X-Mms-MMS-Version: 1.2
            *from,
            0x96,
            "Photo",
            0, // Subject
            0x8A,
            0x80, // X-Mms-Message-Class: Personal
            0x8E,
            0x02,
            0x01,
            0xF4, // X-Mms-Message-Size: 500 (Long-integer)
            0x88,
            0x05,
            0x81,
            0x03,
            0x09,
            0x3A,
            0x80, // X-Mms-Expiry: relative 604800 s (skipped)
            0x83,
            "http://mmsc.example/m/abc",
            0, // X-Mms-Content-Location
        )

    @Test fun notificationInd() =
        assertEquals(
            NotificationInd("T0001", "http://mmsc.example/m/abc", "+8801700000001", "Photo", 500),
            MmsPduParser.parse(notification),
        )

    @Test fun notificationInd_insertAddressAndBanglaSubject() {
        val subject = "ছবি".toByteArray()
        val pdu =
            pdu(
                0x8C,
                0x82,
                0x98,
                "T2",
                0,
                0x8D,
                0x92,
                0x89,
                0x01,
                0x81, // From: Insert-address-token
                0x96,
                subject.size + 3,
                0xEA,
                127,
                subject,
                0, // Subject: UTF-8, Quote before a high first byte
                0x83,
                "http://m/x",
                0,
            )
        assertEquals(NotificationInd("T2", "http://m/x", null, "ছবি", null), MmsPduParser.parse(pdu))
    }

    @Test fun ucs2Subject_keepsTheZeroBytes() {
        val pdu =
            pdu(
                0x8C,
                0x82,
                0x98,
                "T3",
                0,
                0x8D,
                0x92,
                0x96,
                0x08,
                0x02,
                0x03,
                0xE8,
                0x00,
                0x48,
                0x00,
                0x69,
                0x00, // Subject: UCS-2 (MIBenum 1000) "Hi"
                0x83,
                "http://m/x",
                0,
            )
        assertEquals("Hi", (MmsPduParser.parse(pdu) as NotificationInd).subject)
    }

    @Test fun notificationWithoutContentLocation_isNull() = assertNull(MmsPduParser.parse(pdu(0x8C, 0x82, 0x98, "T4", 0, 0x8D, 0x92)))

    private val banglaText = "আমরা পৌঁছেছি"
    private val jpeg = pdu(0xFF, 0xD8, 0xFF, 0xD9)

    private val retrieveConf =
        pdu(
            0x8C,
            0x84, // m-retrieve-conf
            0x98,
            "T0002",
            0,
            0x8D,
            0x92,
            0x8B,
            "msg-77",
            0, // Message-ID
            0x85,
            0x04,
            0x68,
            0xB4,
            0x6A,
            0x00, // Date: 1756654080
            *from,
            0x97,
            "+8801700000002/TYPE=PLMN",
            0, // To
            0x97,
            "+8801700000003/TYPE=PLMN",
            0, // To
            0x82,
            "friend@example.com",
            0, // Cc
            0x96,
            "Trip",
            0,
            0x99,
            0x80, // X-Mms-Retrieve-Status: Ok (skipped)
            0x84,
            lengthPrefixed(0xB3, 0x8A, "<smil>", 0, 0x89, "application/smil", 0), // multipart.related; start; type
            0x03, // three parts
            entry(pdu("application/smil", 0, 0xC0, '"'.code, "<smil>", 0), pdu("<smil/>")),
            entry(
                pdu(
                    lengthPrefixed(0x83, 0x81, 0xEA, 0x85, "text_0.txt", 0), // text/plain; charset=utf-8; name
                    0xC0,
                    '"'.code,
                    "<text_0>",
                    0, // Content-ID
                    0x8E,
                    "text_0.txt",
                    0, // Content-Location
                ),
                banglaText.toByteArray(),
            ),
            entry(
                pdu(0x9E, "X-Note", 0, "yes", 0, 0xC0, '"'.code, "<img>", 0), // image/jpeg, an application header
                jpeg,
            ),
        )

    @Test fun retrieveConf_headers() {
        val conf = MmsPduParser.parse(retrieveConf) as RetrieveConf
        assertEquals("T0002", conf.transactionId)
        assertEquals("msg-77", conf.messageId)
        assertEquals("+8801700000001", conf.from)
        assertEquals(listOf("+8801700000002", "+8801700000003"), conf.to)
        assertEquals(listOf("friend@example.com"), conf.cc)
        assertEquals("Trip", conf.subject)
        assertEquals(1_756_654_080L, conf.date)
        assertEquals("application/vnd.wap.multipart.related", conf.contentType)
    }

    @Test fun retrieveConf_parts() {
        val (smil, text, image) = (MmsPduParser.parse(retrieveConf) as RetrieveConf).parts
        assertEquals("application/smil", smil.contentType)
        assertEquals("<smil>", smil.contentId)
        assertEquals("<smil/>", smil.text())

        assertEquals("text/plain", text.contentType)
        assertEquals(106, text.charset)
        assertEquals("text_0.txt", text.name)
        assertEquals("<text_0>", text.contentId)
        assertEquals("text_0.txt", text.contentLocation)
        assertEquals(banglaText, text.text())

        assertEquals("image/jpeg", image.contentType)
        assertEquals("<img>", image.contentId)
        assertArrayEquals(jpeg, image.data)
    }

    @Test fun retrieveConf_singlePartBodyAndTwoByteLengths() {
        val body = ByteArray(130) { it.toByte() }
        val multipart = pdu(0x8C, 0x84, 0x8D, 0x92, 0x84, 0xA3, 0x01, 0x01, 0x81, 0x02, 0x9E, body) // data length 130 as uintvar
        assertArrayEquals(body, (MmsPduParser.parse(multipart) as RetrieveConf).parts.single().data)

        val plain = MmsPduParser.parse(pdu(0x8C, 0x84, 0x8D, 0x92, 0x84, 0x83, "hello")) as RetrieveConf
        assertEquals("text/plain", plain.contentType)
        assertEquals("hello", plain.parts.single().text())
    }

    @Test fun otherMessageTypes_areNull() = assertNull(MmsPduParser.parse(pdu(0x8C, 0x81, 0x98, "T", 0)))

    @Test fun empty_isNull() = assertNull(MmsPduParser.parse(ByteArray(0)))

    @Test fun notAnMmsPdu_isNull() = assertNull(MmsPduParser.parse("hello".toByteArray()))

    @Test fun everyTruncation_isNullNotACrash() {
        for (length in retrieveConf.indices) assertNull("cut at $length", MmsPduParser.parse(retrieveConf.copyOf(length)))
    }

    @Test fun wellKnownContentTypes_matchTheWspTable() {
        assertEquals(83, Pdu.contentTypes.size)
        assertEquals("text/plain", Pdu.contentTypes[0x03])
        assertEquals("image/jpeg", Pdu.contentTypes[0x1E])
        assertEquals("image/png", Pdu.contentTypes[0x20])
        assertEquals(Pdu.MULTIPART_MIXED, Pdu.contentTypes[0x23])
        assertEquals(Pdu.MULTIPART_RELATED, Pdu.contentTypes[0x33])
        assertEquals("application/mikey", Pdu.contentTypes[0x52])
    }

    @Test fun hugePartCount_isNull() = assertNull(MmsPduParser.parse(pdu(0x8C, 0x84, 0x84, 0xA3, 0x8F, 0xFF, 0xFF, 0x7F)))

    @Test fun uintvarOverflow_isNull() = assertNull(MmsPduParser.parse(pdu(0x8C, 0x84, 0x84, 0xA3, 0xFF, 0xFF, 0xFF, 0xFF, 0x7F)))

    @Test fun dataLongerThanThePdu_isNull() = assertNull(MmsPduParser.parse(pdu(0x8C, 0x84, 0x84, 0xA3, 0x01, 0x01, 0x10, 0x9E, 0x01)))
}
