package io.github.saif64.bubble.backup

import java.security.MessageDigest

/**
 * A short key for "this message is already on the phone", from its address, date and text. Restore
 * skips a message whose key the provider already has, so restoring twice adds nothing. "+8801…" and
 * "01…" are the same number.
 */
fun dedupeKey(
    address: String,
    date: Long,
    body: String,
): String {
    val digest = MessageDigest.getInstance("SHA-256").digest("${normalizeAddress(address)}\u0000$date\u0000$body".toByteArray())
    return digest.take(16).joinToString("") { "%02x".format(it) }
}

/** An MMS's key: all its addresses in any order, its date and its text parts joined by newlines. */
fun mmsDedupeKey(
    addresses: Collection<String>,
    date: Long,
    text: String,
): String = dedupeKey(addresses.map(::normalizeAddress).sorted().joinToString(","), date, text)

fun BackupSms.dedupeKey(): String = dedupeKey(address, date, body)

fun BackupMms.dedupeKey(): String =
    mmsDedupeKey(
        listOfNotNull(from) + to,
        date,
        parts.filter { it.contentType.startsWith("text/") }.joinToString("\n") { String(it.data) },
    )

/** Bangladeshi numbers to their local form; sender IDs and e-mail addresses to lowercase letters and digits. */
internal fun normalizeAddress(address: String): String {
    if (address.any { it.isLetter() }) return address.lowercase().filter { it.isLetterOrDigit() }
    val digits = address.filter { it in '0'..'9' }
    return if (digits.length == 13 && digits.startsWith("880")) "0" + digits.substring(3) else digits
}
