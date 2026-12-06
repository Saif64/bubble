package io.github.saif64.bubble.sms

/** The Bangladeshi operator a mobile number belongs to, from its prefix ("GP" for 017…), or null if it isn't one. */
fun carrierOf(number: String): String? {
    val digits = number.filter(Char::isDigit)
    val local =
        when {
            digits.startsWith("880") -> "0" + digits.drop(3)
            digits.startsWith("0") -> digits
            else -> return null
        }
    if (local.length != 11) return null
    return when (local.take(3)) {
        "013", "017" -> "GP"
        "018" -> "Robi"
        "016" -> "Airtel"
        "014", "019" -> "Banglalink"
        "015" -> "Teletalk"
        else -> null
    }
}
