package io.github.saif64.bubble.sms.mms

/** Raised for input that breaks the encoding; [MmsPduParser.parse] turns it into `null`. */
internal class MalformedPduException : Exception()

/** Reads WSP-encoded values (WAP-230-WSP §8.4) from [bytes], checking every bound. */
internal class PduReader(
    private val bytes: ByteArray,
) {
    var pos = 0

    fun hasMore(): Boolean = pos < bytes.size

    fun remaining(): Int = bytes.size - pos

    fun peek(): Int = if (pos < bytes.size) bytes[pos].toInt() and 0xFF else throw MalformedPduException()

    fun byte(): Int = peek().also { pos++ }

    fun bytes(count: Int): ByteArray {
        if (count < 0 || count > remaining()) throw MalformedPduException()
        return bytes.copyOfRange(pos, pos + count).also { pos += count }
    }

    /** The end of a value that is [length] bytes long, checked to lie inside the PDU. */
    fun end(length: Int): Int = if (length <= remaining()) pos + length else throw MalformedPduException()

    /** Moves to [end], failing if a value read past it. */
    fun finish(end: Int) {
        if (pos > end) throw MalformedPduException()
        pos = end
    }

    fun uintvar(): Int {
        var value = 0L
        repeat(5) {
            val b = byte()
            value = (value shl 7) or (b and 0x7F).toLong()
            if (b and 0x80 == 0) return if (value <= Int.MAX_VALUE) value.toInt() else throw MalformedPduException()
        }
        throw MalformedPduException()
    }

    /** Value-length: a short length (0–30), or 31 followed by a uintvar. */
    fun valueLength(): Int =
        when (val b = byte()) {
            in 0..30 -> b
            31 -> uintvar()
            else -> throw MalformedPduException()
        }

    /** Text-string or Quoted-string: up to a NUL, without a leading Quote (127) or quote mark. */
    fun textBytes(): ByteArray {
        if (peek() == 127 || peek() == '"'.code) pos++
        val start = pos
        while (byte() != 0) continue
        return bytes.copyOfRange(start, pos - 1)
    }

    fun text(): String = String(textBytes(), Charsets.UTF_8)

    /** Short-integer or Long-integer (up to 8 bytes). */
    fun integer(): Long {
        val first = byte()
        if (first >= 0x80) return (first and 0x7F).toLong()
        if (first > 8) throw MalformedPduException()
        var value = 0L
        repeat(first) { value = (value shl 8) or byte().toLong() }
        return value
    }

    /** Encoded-string-value: a Text-string, or Value-length, Charset and the text in that charset. */
    fun encodedString(): String {
        val first = peek()
        if (first == 0 || first > 31) return text()
        val end = end(valueLength())
        val charset = integer().toInt()
        // Bounded by the length rather than a NUL, so UTF-16 text with zero bytes survives.
        var raw = bytes(end - pos)
        if (raw.firstOrNull()?.toInt() == 127) raw = raw.copyOfRange(1, raw.size)
        if (raw.lastOrNull()?.toInt() == 0) raw = raw.copyOfRange(0, raw.size - 1)
        return String(raw, MmsCharsets.forMibEnum(charset))
    }

    /** Skips one value of any WSP encoding: length-prefixed, short-integer or text. */
    fun skipValue() {
        val first = peek()
        when {
            first <= 31 -> finish(end(valueLength()))
            first >= 0x80 -> pos++
            else -> textBytes()
        }
    }

    /** Skips an application header: a Token-text name and its value. */
    fun skipApplicationHeader() {
        textBytes()
        skipValue()
    }

    class ContentType(
        val media: String,
        val charset: Int,
        val name: String?,
    )

    /** Content-type-value: a well-known code, a media type string, or the general form with parameters. */
    fun contentType(): ContentType {
        val first = peek()
        if (first >= 0x80) return ContentType(wellKnown(byte() and 0x7F), 0, null)
        if (first == 0 || first > 31) return ContentType(text(), 0, null)
        val end = end(valueLength())
        val media =
            when {
                peek() >= 0x80 -> wellKnown(byte() and 0x7F)
                peek() <= 30 -> wellKnown(integer().toInt())
                else -> text()
            }
        var charset = 0
        var name: String? = null
        while (pos < end) {
            when (byte()) {
                Pdu.P_CHARSET -> {
                    charset = if (peek() in 32..127) charsetByName(text()) else integer().toInt()
                }

                Pdu.P_NAME, Pdu.P_NAME_V14, Pdu.P_FILENAME, Pdu.P_FILENAME_V14 -> {
                    name = name ?: text()
                }

                in 0x80..0xFF -> {
                    skipValue()
                }

                else -> {
                    pos--
                    skipApplicationHeader()
                }
            }
        }
        finish(end)
        return ContentType(media, charset, name)
    }

    private fun wellKnown(code: Int): String = Pdu.contentTypes.getOrNull(code) ?: "application/octet-stream"

    private fun charsetByName(name: String): Int = if (name.equals("utf-8", ignoreCase = true)) MmsCharsets.UTF_8 else 0
}
