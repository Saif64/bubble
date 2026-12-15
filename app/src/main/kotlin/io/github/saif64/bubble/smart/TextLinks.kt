package io.github.saif64.bubble.smart

/** Something in a text that another app opens. [target] is what that app gets: a web address, an email or a number. */
data class TextLink(
    val range: IntRange,
    val kind: Kind,
    val target: String,
) {
    enum class Kind { Web, Email, Phone }
}

private const val TLDS = "com|net|org|info|biz|io|co|app|dev|me|ly|gl|link|shop|store|online|site|xyz|news|tv|bd"

private val email = Regex("""(?<![A-Za-z0-9._%+-])[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,}""")
private val web =
    Regex(
        """(?<![A-Za-z0-9@.-])(?:https?://[^\s<>"]+|(?:[a-z0-9-]+\.)+(?:$TLDS)(?![a-z0-9-]|\.[a-z])(?:[/?][^\s<>"]*)?)""",
        RegexOption.IGNORE_CASE,
    )

/** Bangladeshi mobiles and landlines, and full international numbers. Never a USSD string, an amount or an ID. */
private val phone =
    Regex(
        """(?<![0-9A-Za-z*#+./-])(?:(?:\+?88)?0[1-9][0-9]{2,3}[- ]?[0-9]{5,6}|\+[1-9][0-9]{9,13})""" +
            """(?![0-9A-Za-z*#-]|\.[0-9])""",
    )
private val mobile = Regex("""(?<![0-9])(?:\+?88)?01[3-9][0-9]{8}(?![0-9])""")

/** The links in [text], in order and never overlapping. Runs off the main thread with the chat's rows. */
fun linksIn(text: String): List<TextLink> {
    // Bangla digits become ASCII one for one, so the ranges still fit [text].
    val plain = normalizeDigits(text)
    val found =
        email.findAll(plain).map { TextLink(it.range, TextLink.Kind.Email, it.value) } +
            web.findAll(plain).map { m ->
                // A full stop or bracket after an address belongs to the sentence.
                val address = m.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '\'', '।')
                val target = if (address.startsWith("http", ignoreCase = true)) address else "https://$address"
                TextLink(m.range.first until m.range.first + address.length, TextLink.Kind.Web, target)
            } +
            phone.findAll(plain).map { m -> TextLink(m.range, TextLink.Kind.Phone, m.value.filter { it.isDigit() || it == '+' }) }
    val kept = mutableListOf<TextLink>()
    found.forEach { link -> if (kept.none { it.range.first <= link.range.last && link.range.first <= it.range.last }) kept += link }
    return kept.sortedBy { it.range.first }
}

/** The first mobile number in [text]: whom to call about a delivery. */
fun mobileIn(text: String): String? = mobile.find(normalizeDigits(text))?.value
