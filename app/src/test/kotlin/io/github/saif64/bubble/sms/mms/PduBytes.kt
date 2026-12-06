package io.github.saif64.bubble.sms.mms

/**
 * Builds PDUs by hand for tests: an Int is one octet, a String its UTF-8 bytes, a ByteArray itself.
 * Kept independent of the production writer so tests check the encoding, not the code against itself.
 */
internal fun pdu(vararg items: Any): ByteArray =
    items
        .flatMap { item ->
            when (item) {
                is Int -> listOf(item.toByte())
                is String -> item.toByteArray().toList()
                is ByteArray -> item.toList()
                else -> error("Unsupported item $item")
            }
        }.toByteArray()

/** A Value-length (short form) followed by [items]. */
internal fun lengthPrefixed(vararg items: Any): ByteArray {
    val inner = pdu(*items)
    require(inner.size <= 30)
    return pdu(inner.size, inner)
}

/** One multipart entry with single-byte uintvar lengths. */
internal fun entry(
    headers: ByteArray,
    data: ByteArray,
): ByteArray {
    require(headers.size < 128 && data.size < 128)
    return pdu(headers.size, data.size, headers, data)
}
