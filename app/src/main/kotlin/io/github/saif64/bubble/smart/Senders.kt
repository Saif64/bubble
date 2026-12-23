package io.github.saif64.bubble.smart

/**
 * Known sender IDs (spec §10). Senders are compared as lowercase letters and digits only, so
 * "BRAC BANK", "BracBank" and "brac-bank" are the same sender.
 */
internal object Senders {
    /** Mobile financial services and their short codes. */
    private val mfs =
        setOf(
            "bkash",
            "nagad",
            "rocket",
            "upay",
            "mcash",
            "okwallet",
            "surecash",
            "tap",
            "cellfin",
            "nexuspay",
            "16247",
            "16167",
            "16216",
        )

    /** Bank IDs that don't contain the word "bank" (those are matched by name). */
    private val banks =
        setOf(
            "dbbl",
            "ebl",
            "mtb",
            "ucb",
            "ucbl",
            "scb",
            "hsbc",
            "nrbc",
            "sibl",
            "tbl",
            "citytouch",
            "standardchartered",
        )

    /** Services that send one-time codes but no money alerts. */
    private val otpServices =
        setOf(
            "google",
            "facebook",
            "fb",
            "whatsapp",
            "telegram",
            "microsoft",
            "apple",
            "amazon",
            "instagram",
            "x",
            "uber",
            "pathao",
            "daraz",
            "foodpanda",
            "shohoz",
            "chaldal",
            "rokomari",
            "obhai",
            "imo",
            "viber",
            "paypal",
        )

    private val couriers =
        setOf("steadfast", "redx", "paperfly", "ecourier", "sundarban", "saparibahan", "pathaocourier", "carrybee", "deliverytiger")

    /** What stands in for the sender of a picture message that came without one. */
    private val nameless = setOf("unknown", "unknownsender")

    fun isCourier(sender: String): Boolean = key(sender) in couriers

    fun key(sender: String): String = sender.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }

    fun isMoney(sender: String): Boolean = key(sender).let { it in mfs || it in banks || "bank" in it }

    fun isOtpService(sender: String): Boolean = key(sender) in otpServices

    /** Any sender in the lists above. */
    fun isKnown(sender: String): Boolean = isMoney(sender) || isOtpService(sender)

    /** A sender ID with letters in it; nobody can reply to one. */
    fun isAlphanumeric(sender: String): Boolean = sender.any { it.isLetter() }

    /** A phone number: neither a sender ID nor a short code. */
    fun isNumber(sender: String): Boolean = !isAlphanumeric(sender) && !isShortCode(sender)

    /** What SMS apps store when a picture message came with no sender: Bubble's "Unknown", others' "ʼUNKNOWN_SENDER!ʼ". */
    fun isNameless(sender: String): Boolean = key(sender) in nameless

    /** A numeric short code (up to 6 digits), which usually can't be replied to either. */
    fun isShortCode(sender: String): Boolean = sender.removePrefix("+").let { it.length in 1..6 && it.all(Char::isDigit) }
}
