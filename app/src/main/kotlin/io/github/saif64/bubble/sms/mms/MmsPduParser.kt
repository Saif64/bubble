package io.github.saif64.bubble.sms.mms

/**
 * Parses the MMS PDUs Bubble receives (OMA-TS-MMS_ENC §6): `m-notification-ind` from the WAP push and
 * `m-retrieve-conf` from `SmsManager.downloadMultimediaMessage`. Behaviour follows AOSP's `PduParser`
 * (ADR-006). Pure Kotlin; never logs message content.
 */
object MmsPduParser {
    /** The parsed PDU, or `null` when [pdu] is malformed or of another message type. Never throws. */
    fun parse(pdu: ByteArray): MmsPdu? =
        try {
            read(PduReader(pdu))
        } catch (_: MalformedPduException) {
            null
        }

    private fun read(r: PduReader): MmsPdu? {
        if (r.byte() != Pdu.MESSAGE_TYPE) return null
        val type = r.byte()
        if (type != Pdu.TYPE_NOTIFICATION_IND && type != Pdu.TYPE_RETRIEVE_CONF) return null

        var transactionId: String? = null
        var contentLocation: String? = null
        var messageId: String? = null
        var from: String? = null
        var subject: String? = null
        var size: Long? = null
        var date: Long? = null
        val to = mutableListOf<String>()
        val cc = mutableListOf<String>()
        var contentType: PduReader.ContentType? = null
        // Content-Type is the last header; the body follows it.
        while (r.hasMore() && contentType == null) {
            when (val header = r.byte()) {
                Pdu.TRANSACTION_ID -> {
                    transactionId = r.text()
                }

                Pdu.CONTENT_LOCATION -> {
                    contentLocation = r.text()
                }

                Pdu.MESSAGE_ID -> {
                    messageId = r.text()
                }

                Pdu.FROM -> {
                    from = from(r)
                }

                Pdu.SUBJECT -> {
                    subject = r.encodedString()
                }

                Pdu.MESSAGE_SIZE -> {
                    size = r.integer()
                }

                Pdu.DATE -> {
                    date = r.integer()
                }

                Pdu.TO -> {
                    to += address(r.encodedString())
                }

                Pdu.CC -> {
                    cc += address(r.encodedString())
                }

                Pdu.CONTENT_TYPE -> {
                    contentType = r.contentType()
                }

                else -> {
                    if (header >= 0x80) {
                        r.skipValue()
                    } else {
                        r.pos--
                        r.skipApplicationHeader()
                    }
                }
            }
        }

        if (type == Pdu.TYPE_NOTIFICATION_IND) {
            return NotificationInd(transactionId ?: return null, contentLocation ?: return null, from, subject, size)
        }
        val ct = contentType ?: return null
        val parts =
            if (ct.media.startsWith("application/vnd.wap.multipart.") || ct.media.startsWith("multipart/")) {
                multipart(r)
            } else {
                listOf(MmsPart(ct.media, r.bytes(r.remaining()), ct.charset, ct.name))
            }
        return RetrieveConf(transactionId, messageId, from, to, cc, subject, date, ct.media, parts)
    }

    /** From: Value-length, then Address-present-token and the address, or Insert-address-token. */
    private fun from(r: PduReader): String? {
        val end = r.end(r.valueLength())
        val address = if (r.byte() == Pdu.ADDRESS_PRESENT) address(r.encodedString()) else null
        r.finish(end)
        return address
    }

    /** "+8801700000000/TYPE=PLMN" → "+8801700000000". */
    private fun address(raw: String): String = raw.indexOf("/TYPE=", ignoreCase = true).let { if (it < 0) raw else raw.substring(0, it) }

    /** Multipart body (WAP-230-WSP §8.5): a count, then headers length, data length, headers and data per part. */
    private fun multipart(r: PduReader): List<MmsPart> {
        val count = r.uintvar()
        // Each part takes at least three bytes, which also stops a huge count from allocating.
        if (count > r.remaining() / 3) throw MalformedPduException()
        return List(count) {
            val headersLength = r.uintvar()
            val dataLength = r.uintvar()
            val headersEnd = r.end(headersLength)
            val ct = r.contentType()
            var contentId: String? = null
            var contentLocation: String? = null
            while (r.pos < headersEnd) {
                when (val header = r.byte()) {
                    Pdu.H_CONTENT_ID -> {
                        contentId = r.text()
                    }

                    Pdu.H_CONTENT_LOCATION -> {
                        contentLocation = r.text()
                    }

                    else -> {
                        if (header >= 0x80) {
                            r.skipValue()
                        } else {
                            r.pos--
                            r.skipApplicationHeader()
                        }
                    }
                }
            }
            r.finish(headersEnd)
            MmsPart(ct.media, r.bytes(dataLength), ct.charset, ct.name, contentId, contentLocation)
        }
    }
}
