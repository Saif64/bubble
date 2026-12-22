package io.github.saif64.bubble.smart

/**
 * Replaces Bangla digits (০–৯) with ASCII digits (0–9), one char for one char, so an index into
 * the result points at the same place in [text]. Search uses it on both the index and the query (spec §9).
 */
fun normalizeDigits(text: String): String {
    if (text.none { it in '০'..'৯' }) return text
    val chars = text.toCharArray()
    for (i in chars.indices) {
        if (chars[i] in '০'..'৯') chars[i] = '0' + (chars[i] - '০')
    }
    return String(chars)
}

/**
 * [pattern] for texts that write য় and ড় as one character or as a letter and a dot: phones and banks send both, and
 * a regex compares characters.
 */
internal fun eitherSpelling(pattern: String): String =
    pattern
        .replace("\u09AF\u09BC", "(?:\u09AF\u09BC|\u09DF)")
        .replace("\u09A1\u09BC", "(?:\u09A1\u09BC|\u09DC)")
