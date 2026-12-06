package io.github.saif64.bubble.smart

/**
 * Sorts one SMS into a smart inbox category, on the device and deterministically (spec §10).
 *
 * Order: Codes, then Money, then Promos, then Unknown, then People. The caller applies a saved
 * "Move to …" override and block rules before calling this. Pure Kotlin with no Android calls, and
 * it doesn't log, so it is safe to run in the receive path.
 */
object SmartClassifier {
    private val promoWords =
        Regex(
            """(?<![a-z])(?:offer|discount|cashback|bonus|free|win|winner|gift|deal|sale|limited""" +
                """|unsubscribe|dial|pack|buy|reward|campaign|prize|exclusive)(?![a-z])""" +
                """|[0-9]\s*(?:mb|gb|%)|\*[0-9]+[*#0-9]*#|অফার|ডিসকাউন্ট|ক্যাশব্যাক|বোনাস|ফ্রি|জিতুন|উপহার|প্যাক|ডায়াল|ক্যাম্পেইন|পুরস্কার|ছাড়""",
            RegexOption.IGNORE_CASE,
        )

    /**
     * @param sender the SMS address: a phone number, a short code or an alphanumeric sender ID.
     * @param body the full message text, English, Bangla or mixed.
     * @param isKnownContact true when [sender] is in the user's contacts.
     * @param hasOutgoing true when the user has ever sent a message to [sender].
     */
    fun classify(
        sender: String,
        body: String,
        isKnownContact: Boolean,
        hasOutgoing: Boolean,
    ): SmartResult {
        val text = normalizeDigits(body)
        CodeExtractor.extract(sender, text)?.let { return SmartResult(SmartCategory.Codes, code = it) }
        val promo = promoWords.containsMatchIn(text)
        if (Senders.isMoney(sender) && !(promo && !MoneyParser.isTransaction(text))) {
            val money = MoneyParser.parse(text)
            return SmartResult(SmartCategory.Money, amountMinor = money.amountMinor, direction = money.direction)
        }
        val alphanumeric = Senders.isAlphanumeric(sender)
        return when {
            alphanumeric && !Senders.isKnown(sender) -> SmartResult(SmartCategory.Promos)
            promo && (alphanumeric || Senders.isShortCode(sender)) -> SmartResult(SmartCategory.Promos)
            !alphanumeric && !isKnownContact && !hasOutgoing -> SmartResult(SmartCategory.Unknown)
            else -> SmartResult(SmartCategory.People)
        }
    }
}
