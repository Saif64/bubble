package io.github.saif64.bubble.smart

/**
 * Sorts one SMS into a smart inbox category, on the device and deterministically (spec §10).
 *
 * Order: Codes, Money, Deliveries, Bills, Promos, Updates for businesses; Unknown or People for numbers. A business
 * text is a promo only when it reads like one. The caller applies block rules and a saved "Move to …".
 * Pure Kotlin with no Android calls, and it doesn't log, so it is safe to run in the receive path.
 */
object SmartClassifier {
    private val promoWords =
        Regex(
            eitherSpelling(
                """(?<![a-z])(?:offer|discount|cashback|bonus|(?<!toll[ -]|feel )free|win|winner|gift|deal|sale|limited""" +
                    """|unsubscribe|dial|pack|buy|reward|campaign|prize|exclusive)(?![a-z])""" +
                    """|[0-9]\s*(?:mb|gb|%)|\*[0-9]+[*#0-9]*#|অফার|ডিসকাউন্ট|ক্যাশব্যাক|বোনাস|ফ্রি|জিতুন|উপহার|প্যাক|ডায়াল|ক্যাম্পেইন|পুরস্কার|ছাড়(?!া|বে)""",
            ),
            RegexOption.IGNORE_CASE,
        )

    /**
     * Wording only an offer uses: it makes a text a promo even when it also mentions a delivery or a bill. Not a
     * toll-free number, and not a bus that leaves ("ছাড়বে").
     */
    private val offerWords =
        Regex(
            eitherSpelling(
                """(?<![a-z])(?:offer|discount|cashback|bonus""" +
                    """|(?<!toll[ -]|feel )free|win|winner|won|prize|voucher|sale|campaign|promo)(?![a-z])""" +
                    """|অফার|ডিসকাউন্ট|ক্যাশব্যাক|বোনাস|ফ্রি|জিতুন|ক্যাম্পেইন|পুরস্কার|ছাড়(?!া|বে)""",
            ),
            RegexOption.IGNORE_CASE,
        )

    private val deliveryWords =
        Regex(
            eitherSpelling(
                """(?<![a-z])(?:parcel|shipment|consignment|courier|out for delivery|delivery (?:man|agent|hero|rider)""" +
                    """|(?:your|the) (?:order|rider|package)|(?:been|be|is) delivered)(?![a-z])""" +
                    """|পার্সেল|কুরিয়ার|ডেলিভারি|আপনার অর্ডার""",
            ),
            RegexOption.IGNORE_CASE,
        )

    private val billWords =
        Regex(
            eitherSpelling(
                """(?<![a-z])(?:bill|due date|last date|overdue|payable|prepaid token|meter)(?![a-z])""" +
                    """|(?<![a-z])(?:your|new|main|current)(?: [a-z]+)? balance""" +
                    """|(?<![a-z])(?:recharge|top[- ]?up).{0,40}(?:success|complet)""" +
                    """|(?<![a-z])your .{0,40}expire""" +
                    """|বিল|রিচার্জ.{0,40}সফল|মেয়াদ.{0,20}শেষ""",
            ),
            RegexOption.IGNORE_CASE,
        )

    /** True for an offer; [text] must already be digit-normalised. */
    internal fun isOffer(text: String): Boolean = offerWords.containsMatchIn(text)

    /** Codes that are used up the minute they come. */
    private val oneTime =
        Regex("""(?<![a-z])(?:otp|one[- ]?time|verification|verify)(?![a-z])|ওটিপি|ভেরিফিকেশন|যাচাই""", RegexOption.IGNORE_CASE)

    /** A card's new PIN or a statement's password is needed again. */
    private val lasting =
        Regex("""(?<![a-z])(?<!one[- ]?time[- ]|verification )(?:pin|password)\s*(?:is(?![a-z])|:)""", RegexOption.IGNORE_CASE)

    /** Shop wording [offerWords] leaves out: those also decide how a text is filed. */
    private val cutPrice = Regex("""%\s*off(?![a-z])|(?<![a-z])buy (?:1|one) get(?![a-z])""", RegexOption.IGNORE_CASE)

    /** A ticket, a booking or a bill is needed until its day, even when it names a discount. */
    private val booked =
        Regex(
            """(?<![a-z])(?:pnr|journey|(?:ticket|booking|order|appointment).{0,60}confirmed""" +
                """|(?:total|min(?:imum)?|payment) due|(?:due|last) date)(?![a-z])|কনফার্ম|নিশ্চিত (?:করা )?হ|যাত্রার|শেষ তারিখ""",
            RegexOption.IGNORE_CASE,
        )

    /**
     * True when Clean up may offer to delete a text filed under [category]: only what is surely an offer or a used-up
     * code. "Dial 16374" files a ticket under Promos too, and a booking's code is needed until the day.
     */
    fun isClutter(
        category: SmartCategory,
        sender: String,
        body: String,
    ): Boolean {
        val text = normalizeDigits(body)
        if (category == SmartCategory.Promos) return (isOffer(text) || cutPrice.containsMatchIn(text)) && !booked.containsMatchIn(text)
        // The number must stand beside the word for it: "Never share your OTP. For help call us at 16221" holds no code.
        return !isOffer(text) &&
            !lasting.containsMatchIn(text) &&
            sentencesOf(text).any {
                (oneTime.containsMatchIn(it) && CodeExtractor.extract(sender, it) != null) ||
                    (Senders.isOtpService(sender) && CodeExtractor.extract("", it) != null)
            }
    }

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
        val business = Senders.isAlphanumeric(sender) || (Senders.isShortCode(sender) && !isKnownContact)
        val stranger = !business && !isKnownContact && !hasOutgoing
        val offer = isOffer(text)
        val delivery = !offer && (deliveryWords.containsMatchIn(text) || Senders.isCourier(sender))
        return SmartResult(
            when {
                delivery && (business || stranger) -> SmartCategory.Deliveries
                stranger -> SmartCategory.Unknown
                !business -> SmartCategory.People
                !offer && billWords.containsMatchIn(text) -> SmartCategory.Bills
                promo || offer -> SmartCategory.Promos
                else -> SmartCategory.Updates
            },
        )
    }
}
