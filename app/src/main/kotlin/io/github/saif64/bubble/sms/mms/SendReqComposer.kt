package io.github.saif64.bubble.sms.mms

import java.io.ByteArrayOutputStream

/**
 * Builds `m-send-req` PDUs (OMA-TS-MMS_ENC §6.1.1) for `SmsManager.sendMultimediaMessage`. Encoding
 * choices follow AOSP's `PduComposer` (ADR-006). Pure Kotlin; never logs message content.
 */
object SendReqComposer {
    /**
     * @param transactionId unique for each send, e.g. "T" plus random hex; the MMSC echoes it in `m-send-conf`.
     * @param to phone numbers or e-mail addresses; two or more make a group MMS.
     * @param parts text and media in display order. A SMIL part that lays them out is added first.
     * @throws IllegalArgumentException when [to] or [parts] is empty, or an address has no digits and no "@".
     */
    fun compose(
        transactionId: String,
        to: List<String>,
        parts: List<MmsPart>,
        subject: String? = null,
    ): ByteArray {
        require(to.isNotEmpty()) { "An MMS needs at least one recipient" }
        require(parts.isNotEmpty()) { "An MMS needs at least one part" }
        val entries = parts.mapIndexed(::entry)
        val smil = Entry("application/smil", smil(entries).toByteArray(), 0, "smil.xml", "<smil>", "smil.xml")

        val w = PduWriter()
        w.octet(Pdu.MESSAGE_TYPE).octet(Pdu.TYPE_SEND_REQ)
        w.octet(Pdu.TRANSACTION_ID).text(transactionId)
        w.octet(Pdu.MMS_VERSION).octet(Pdu.VERSION_1_2)
        w.octet(Pdu.FROM).octet(1).octet(Pdu.INSERT_ADDRESS)
        to.forEach { w.octet(Pdu.TO).encodedString(address(it)) }
        subject?.let { w.octet(Pdu.SUBJECT).encodedString(it) }
        w.octet(Pdu.MESSAGE_CLASS).octet(Pdu.CLASS_PERSONAL)
        w.octet(Pdu.CONTENT_TYPE).lengthPrefixed {
            media(Pdu.MULTIPART_RELATED)
            octet(Pdu.P_START).text("<smil>")
            octet(Pdu.P_TYPE).text("application/smil")
        }
        val all = listOf(smil) + entries
        w.uintvar(all.size)
        for (e in all) {
            val headers =
                PduWriter()
                    .apply {
                        lengthPrefixed {
                            media(e.contentType)
                            octet(Pdu.P_NAME).text(e.name)
                            if (e.charset != 0) octet(Pdu.P_CHARSET).integer(e.charset.toLong())
                        }
                        octet(Pdu.H_CONTENT_ID).quoted(e.contentId)
                        octet(Pdu.H_CONTENT_LOCATION).text(e.location)
                    }.toByteArray()
            w
                .uintvar(headers.size)
                .uintvar(e.data.size)
                .bytes(headers)
                .bytes(e.data)
        }
        return w.toByteArray()
    }

    /** A part with the name, Content-ID and Content-Location every sent part needs. */
    private class Entry(
        val contentType: String,
        val data: ByteArray,
        val charset: Int,
        val name: String,
        val contentId: String,
        val location: String,
    )

    private fun entry(
        index: Int,
        part: MmsPart,
    ): Entry {
        val name = clean(part.name ?: if (part.contentType.startsWith("text/")) "text_$index.txt" else "part_$index")
        val contentId = clean(part.contentId ?: "<${name.substringBeforeLast('.')}>")
        return Entry(part.contentType, part.data, part.charset, name, contentId, part.contentLocation?.let(::clean) ?: name)
    }

    private fun clean(value: String): String = value.replace("\u0000", "")

    /** A phone number as "+8801700000000/TYPE=PLMN"; an e-mail address as is. */
    internal fun address(raw: String): String {
        val address = clean(raw.trim())
        if ('@' in address) return address
        val number = address.filterIndexed { i, c -> c in '0'..'9' || (c == '+' && i == 0) }
        require(number.any { it in '0'..'9' }) { "Recipient is not a phone number or e-mail address" }
        return "$number/TYPE=PLMN"
    }

    /** One `<par>` per part, image or video above text, as AOSP Messaging lays out slides. */
    private fun smil(entries: List<Entry>): String =
        buildString {
            append("<smil><head><layout><root-layout/>")
            append("""<region id="Image" fit="meet" top="0" left="0" height="80%" width="100%"/>""")
            append("""<region id="Text" fit="meet" top="80%" left="0" height="20%" width="100%"/>""")
            append("</layout></head><body>")
            for (e in entries) {
                val src = xml(e.location)
                val element =
                    when (e.contentType.substringBefore('/')) {
                        "text" -> """<text src="$src" region="Text"/>"""
                        "image" -> """<img src="$src" region="Image"/>"""
                        "video" -> """<video src="$src" region="Image"/>"""
                        "audio" -> """<audio src="$src"/>"""
                        else -> """<ref src="$src"/>"""
                    }
                append("""<par dur="5000ms">""").append(element).append("</par>")
            }
            append("</body></smil>")
        }

    private fun xml(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}

/** Writes WSP-encoded values (WAP-230-WSP §8.4). */
private class PduWriter {
    private val out = ByteArrayOutputStream()

    fun octet(value: Int) = apply { out.write(value) }

    fun bytes(value: ByteArray) = apply { out.write(value) }

    fun uintvar(value: Int) =
        apply {
            var shift = 28
            while (shift > 0 && (value ushr shift) == 0) shift -= 7
            while (shift > 0) {
                out.write(((value ushr shift) and 0x7F) or 0x80)
                shift -= 7
            }
            out.write(value and 0x7F)
        }

    /** Text-string; a leading Quote (127) marks text whose first byte is 128 or more. */
    fun text(value: String) =
        apply {
            val raw = value.toByteArray()
            if (raw.isNotEmpty() && raw[0].toInt() and 0x80 != 0) out.write(127)
            out.write(raw)
            out.write(0)
        }

    fun quoted(value: String) =
        apply {
            out.write('"'.code)
            out.write(value.toByteArray())
            out.write(0)
        }

    /** Short-integer when it fits in 7 bits, else Long-integer. */
    fun integer(value: Long) =
        apply {
            if (value in 0..127) {
                out.write(0x80 or value.toInt())
            } else {
                val raw = ArrayDeque<Int>()
                var rest = value
                while (rest != 0L) {
                    raw.addFirst((rest and 0xFF).toInt())
                    rest = rest ushr 8
                }
                out.write(raw.size)
                raw.forEach(out::write)
            }
        }

    /** Plain Text-string for ASCII; otherwise Value-length, charset UTF-8 and the text. */
    fun encodedString(value: String) =
        apply {
            if (value.all { it.code < 128 }) {
                text(value)
            } else {
                lengthPrefixed {
                    integer(MmsCharsets.UTF_8.toLong())
                    text(value)
                }
            }
        }

    /** A well-known short-integer code, or the media type as text. */
    fun media(type: String) =
        apply {
            val code = Pdu.contentTypes.indexOf(type)
            if (code >= 0) integer(code.toLong()) else text(type)
        }

    /** Writes [block] behind its Value-length. */
    fun lengthPrefixed(block: PduWriter.() -> Unit) =
        apply {
            val inner = PduWriter().apply(block).toByteArray()
            if (inner.size <= 30) out.write(inner.size) else octet(31).uintvar(inner.size)
            out.write(inner)
        }

    fun toByteArray(): ByteArray = out.toByteArray()
}
