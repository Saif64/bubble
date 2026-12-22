package io.github.saif64.bubble.smart

/** What a bank or wallet takes a fee for, in the order the page lists them. */
enum class FeeKind { Card, Sms, Excise, Account, Transfer }

/** One fee a text says was taken. */
data class Fee(
    val kind: FeeKind,
    val amountMinor: Long,
)

/**
 * Reads the fees a bank's or wallet's text says it took (v2.8): the text is about the fee itself ("BDT 575.00 debited
 * for Annual Card Fee"), or a payment names its fee ("Fee Tk 5.00"). Never both, so no fee counts twice. A fee still to
 * come, waived or given back isn't one.
 * shortcut: VAT given as an amount of its own isn't added, add it if the totals should match a bank statement.
 */
object Fees {
    private const val FEE = """(?:fees?|charges?|ফি|চার্জ)"""
    private const val TERM =
        """(?:annual|yearly|renewal|replacement|issuance|reissue|maintenance|service|activation|late|payment|বার্ষিক|নবায়ন)"""
    private const val PERIOD = """(?:half[- ]?yearly|yearly|annual|monthly|বার্ষিক|মাসিক)"""
    private const val ACCOUNT = """(?:account|a/c|অ্যাকাউন্ট|একাউন্ট|হিসাব)"""
    private const val MONTH = """(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*"""

    /** A BRTA smart card or a student ID card is someone else's to charge for. */
    private const val NOT_ANOTHERS = """(?<!(?:smart|nid|[^a-z]id|student|membership|licen[cs]e|passport|school|college) )"""

    /** What the fee is for: one group for each [FeeKind], in its order. */
    private val label =
        Regex(
            eitherSpelling(
                """(?<![a-z\u0980-\u09FF])(?:""" +
                    """((?:$TERM\s+)?(?:(?:credit|debit|prepaid|visa)\s+){0,2}""" +
                    """$NOT_ANOTHERS(?:card|কার্ড|কার্ডের)\s+(?:$TERM\s+){0,3}$FEE""" +
                    """|(?<!card )$NOT_ANOTHERS(?:annual|yearly|renewal|late\s+payment|বার্ষিক)\s+(?:fees?|ফি))""" +
                    """|((?:sms|এস\s?এম\s?এস)\s+(?:(?:banking|alerts?|notification|service""" +
                    """|ব্যাংকিং|এলার্ট|অ্যালার্ট|সার্ভিস)\s+){0,3}$FEE""" +
                    """|$FEE\s+(?:for|of)\s+sms)""" +
                    """|(excise(?:\s+duty)?|(?:আবগারি|এক্সাইজ)(?:\s+(?:শুল্ক|ডিউটি))?)""" +
                    """|((?:$ACCOUNT\s+)?(?:$PERIOD\s+)?""" +
                    """(?<!(?:flat|apartment|building|society) )(?:maintenance|service|ledger|cheque\s?book""" +
                    """|statement|রক্ষণাবেক্ষণ|মেইনটেন্যান্স|সার্ভিস|চেক\s?বই)\s+$FEE""" +
                    """|$ACCOUNT\s+(?:$PERIOD\s+)?$FEE)""" +
                    """|((?:transfer|beftn|npsb|rtgs|eft|atm|withdrawal|cash[- ]?out|send\s?money""" +
                    """|ট্রান্সফার|ক্যাশ\s?আউট|সেন্ড\s?মানি|উত্তোলন)""" +
                    """\s+(?:(?:transfer|withdrawal|transaction|service)\s+){0,2}$FEE)""" +
                    """)(?![a-z\u0980-\u09FF])""",
            ),
            RegexOption.IGNORE_CASE,
        )

    private const val TAKEN = """(?:debited|deducted|charged|reali[sz]ed|recovered|collected)"""
    private val taken =
        Regex(
            eitherSpelling(
                """(?<![a-z])$TAKEN(?![a-z])""" +
                    """|(?:কাটা|কেটে নেওয়া|কেটে নেয়া|কর্তন|ডেবিট|আদায়|চার্জ)(?:\s+করা)?\s+হয়েছে""",
            ),
            RegexOption.IGNORE_CASE,
        )

    /** A sentence about what may come, or what holds for everyone. */
    private val notYet =
        Regex(
            eitherSpelling(
                """(?<![a-z])(?:will|shall|would|if|unless|not|effective|applicable|payable|every|each|(?:may|might|can|could|to) be""" +
                    """|per (?:year|annum|month|transaction))(?![a-z])""" +
                    """|(?<![\u0980-\u09FF])(?:হবে|যদি|হলে|কার্যকর|প্রযোজ্য|প্রতি)(?![\u0980-\u09FF])""",
            ),
            RegexOption.IGNORE_CASE,
        )

    private val givenBack =
        Regex(
            """(?<![a-z])(?:refund(?:ed)?|reversed|reversal|waived?|waiver|exempted)(?![a-z])|ফেরত|রিফান্ড|মওকুফ""",
            RegexOption.IGNORE_CASE,
        )

    /** A school's or an embassy's fee is a payment, not something the bank kept. */
    private val anothersFee =
        Regex(
            """(?<![a-z])(?:tuition|admission|school|college|university|education|exam|registration|course|semester""" +
                """|passport|toll|doctor|membership)\s+(?:[a-z]+\s+)?fees?(?![a-z])""" +
                """|(?:টিউশন|ভর্তি|স্কুল|কলেজ|পরীক্ষার|রেজিস্ট্রেশন|সেমিস্টার)\s+ফি""",
            RegexOption.IGNORE_CASE,
        )

    private const val VAT = """(?:[0-9.]+%\s*)?vat"""

    /** What may stand between a fee's name and its amount: "SMS charge for Jan-Jun 2026 has been deducted BDT 115". */
    private val leadsTo =
        Regex(
            """[\s:=(.-]{0,4}(?:(?:of|is|amount|amounting to|has been|was|$TAKEN|বাবদ|হিসেবে|হিসাবে|for|the|year|period|month|quarter""" +
                """|$MONTH|20[0-9]{2}|(?:with|incl\.?|including|\+)\s*$VAT)[\s:,/)-]{1,3}){0,6}""",
            RegexOption.IGNORE_CASE,
        )

    /** Between an amount and a fee's name, these make the amount something else, or more than the fee. */
    private val partsFrom =
        Regex(
            """(?<![a-z])(?:and|plus|with|incl(?:uding|usive)?)(?![a-z])(?!\.?\s*(?:of\s+)?$VAT)""" +
                """|(?<![a-z])(?:credited|deposited|received)(?![a-z])|[&+]|এবং|সহ|জমা""",
            RegexOption.IGNORE_CASE,
        )

    /** The fees [body] says were taken; none when it isn't sure. */
    fun read(body: String): List<Fee> {
        val text = normalizeDigits(body)
        if (givenBack.containsMatchIn(text) || MoneyParser.hasFailed(text)) return emptyList()
        val said = sentencesOf(text).filterNot(notYet::containsMatchIn)
        val named = said.filter(taken::containsMatchIn).flatMap(::named)
        if (named.isNotEmpty() || anothersFee.containsMatchIn(text)) return named
        val payment = ReceiptParser.parse(said.joinToString(" "))
        val fee = payment.feeMinor ?: return emptyList()
        // Without a payment beside it, a bare "Fee" doesn't say whose it is.
        val inPayment = payment.direction != null && fee in 1 until (payment.amountMinor ?: 0)
        return if (inPayment) listOf(Fee(FeeKind.Transfer, fee)) else emptyList()
    }

    /** Each fee the sentence names, with the amount right after the name, or else the one before it. */
    private fun named(sentence: String): List<Fee> {
        val amounts = MoneyParser.amounts(sentence).toMutableList()
        return label
            .findAll(sentence)
            .mapNotNull { name ->
                val amount =
                    amounts.find { (at, _) ->
                        at.first > name.range.last && leadsTo.matches(sentence.substring(name.range.last + 1, at.first))
                    } ?: amounts.lastOrNull { (at, _) ->
                        at.last < name.range.first && !partsFrom.containsMatchIn(sentence.substring(at.last + 1, name.range.first))
                    }
                amounts.remove(amount)
                val kind = FeeKind.entries.first { name.groups[it.ordinal + 1] != null }
                amount?.let { (_, minor) -> Fee(kind, minor) }
            }.filter { it.amountMinor > 0 }
            .toList()
    }
}
