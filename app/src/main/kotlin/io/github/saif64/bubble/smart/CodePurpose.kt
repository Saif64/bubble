package io.github.saif64.bubble.smart

/** What a one-time code lets through: an amount, and who gets it when the text names them. */
data class CodePurpose(
    val amountMinor: Long,
    /** A shop, or a number already masked. */
    val party: String?,
)

/**
 * Reads what a code is for from its own text: "OTP for payment of Tk 1,250 to Foodpanda is 482913". An amount counts
 * only next to words that tie it to the code, so a fee, a limit, a balance or a payment already made says nothing.
 */
object CodePurposes {
    /** How far around an amount the words about it may be. Keeps the patterns below off the rest of a long text. */
    private const val WINDOW = 80

    private const val ACTION =
        """payment|purchase|transaction|transfer|txn|send money|cash[ -]?out|withdrawal|recharge|top[- ]?up|add money"""

    /** Words that may stand between an action and its amount: "payment of", "Visa card transaction amount is". */
    private const val FILLER =
        """of|for|is|worth|amount|the|your|an?|online|e-?commerce|mobile|merchant|bill|fund|bank|qr|pos|atm|card|credit|debit|""" +
            """prepaid|visa|mastercard|amex|bkash|nagad|rocket|upay|npsb|beftn|rtgs"""
    private const val ACTION_BN =
        """পেমেন্ট|সেন্ড মানি|ক্যাশ আউট|লেনদেন|ট্রানজেকশন|ট্রান্সফার|রিচার্জ|কেনাকাটা|অ্যাড মানি|উত্তোলন|পাঠাতে"""

    /** A name is words that start with a capital, up to the first of these. */
    private const val NOT_A_NAME =
        """do|don|never|not|your|you|is|if|valid|otp|code|pin|this|the|please|pls|dont|from|on|using|via|with|ref|card|expires?|""" +
            """use|will|by|for|it|time|date|tk|bdt|taka|atm|complete|confirm|proceed|verify|continue|call|a/c|x{2,}[0-9]*"""
    private const val NAME = """(?!(?i:$NOT_A_NAME)(?![A-Za-z0-9]))[a-z]?[A-Z][A-Za-z0-9\&'’.-]*"""

    /** A number of at least eight digits that isn't a date, or a name. */
    private const val PARTY = """((?![0-9]{1,4}-[0-9]{1,2}-)\+?[0-9][0-9Xx*-]{7,18}(?![0-9])|$NAME(?: (?:& )?$NAME){0,5})"""
    private const val PARTY_BN = """$PARTY[ -]?(?:নম্বরে|নাম্বারে|এ|তে|কে)\s*"""

    private val before =
        Regex(
            """(?<![A-Za-z])(?i:for|to (?:pay|send|transfer|withdraw)|$ACTION)(?![A-Za-z])""" +
                """(?:\s+(?i:$FILLER|$ACTION)(?![A-Za-z])){0,6}(?:\s+(?i:to|at)\s+$PARTY)?(?:\s+(?i:of|for|worth))?[\s:,-]*$""",
        )
    private val beforeBn = Regex("""(?:$ACTION_BN)(?:ের|এর|র)?(?:\s*(?:জন্য|বাবদ|পরিমাণ))?[\s:,-]*$""")
    private val after = Regex("""^(?:\s+(?:$FILLER)(?![a-z])){0,3}\s+(?:$ACTION)(?![a-z])""", RegexOption.IGNORE_CASE)
    private val afterBn = Regex("""^(?:র|এর)?\s*(?:$PARTY_BN)?(?:(?:আপনার|অনলাইন|মোবাইল|কার্ড|বিল)\s+){0,2}(?:$ACTION_BN|জন্য)""")

    private val partyAfter =
        Regex(
            """^(?:\s+(?i:$FILLER|$ACTION)(?![A-Za-z])){0,4}(?:\s+(?i:from|with|using|by|on|via)(?:\s+\S+){1,5}?)?\s+(?i:to|at)\s+""" +
                """(?i:(?:merchant|agent|a/c|account|number|no)[.:]?\s+){0,2}$PARTY""",
        )
    private val partyBeforeBn = Regex("""$PARTY_BN$""")

    /** What follows an amount that isn't the payment itself. */
    private val notTheAmount =
        Regex("""^\s*(?:(?:off|fees?|charges?|vat|balance)(?![a-z])|ফি|চার্জ|ভ্যাট|ব্যালেন্স)""", RegexOption.IGNORE_CASE)

    /** A code for a parcel or a refund lets no payment through. A text with a TrxID is about one already made. */
    private val otherUse =
        Regex(
            """(?<![a-z])(?:refund(?:ed)?|reversal|reversed|returned|parcel|deliver(?:y|ed)?|rider|courier|tr?xn? ?id)(?![a-z])""" +
                eitherSpelling("""|রিফান্ড|ফেরত|পার্সেল|ডেলিভারি|রাইডার|কুরিয়ার"""),
            RegexOption.IGNORE_CASE,
        )
    private val tollFree = Regex("""toll[ -]?free|টোল[ -]?ফ্রি""", RegexOption.IGNORE_CASE)

    /** "Do not share" is in nearly every code text and says nothing against the payment. */
    private val sharing =
        Regex(
            """(?:do not|don['’]?t|never) (?:ever )?(?:share|disclose|give|tell)""" +
                eitherSpelling("""|(?:শেয়ার করবেন|বলবেন|দেবেন|দিবেন|জানাবেন) না"""),
            RegexOption.IGNORE_CASE,
        )

    /** Where one statement ends. "Tk. 500" and "Md. Karim" go on, and "if" starts one of its own. */
    private val statementEnd =
        Regex("""(?<!\b(?:tk|bdt|no|md|mst|mrs?|dr))\.(?=\s|$)|[!?।;\n]|,?\s+(?=(?:if(?![a-z])|যদি))""", RegexOption.IGNORE_CASE)

    /** Conditions, limits, ranges, and payments that failed or are already made. */
    private val unsure =
        Regex(
            """(?<![a-z])(?:if|unless|not|never|can['’]?t|cannot|don['’]?t|without|failed|unsuccessful|declined|rejected|""" +
                """cancel(?:l?ed)?|expired|successful(?:ly)?|completed|received|credited|debited|paid|due|last|previous|""" +
                """limit|to (?:tk|bdt)|(?:or|and) (?:more|above)|will be(?! valid))(?![a-z])|(?<![\u0980-\u09FF])না(?![\u0980-\u09FF])""" +
                eitherSpelling("""|যদি|হয়নি|হয় নি|ব্যর্থ|বাতিল|সফল|সম্পন্ন(?! করতে)|পেয়েছেন|লিমিট|সীমা|সর্বোচ্চ|সর্বনিম্ন"""),
            RegexOption.IGNORE_CASE,
        )

    /** Null when the text has no code, or doesn't clearly say what it is for. */
    fun read(
        sender: String,
        body: String,
    ): CodePurpose? {
        val text = normalizeDigits(body)
        if (CodeExtractor.extract(sender, text) == null) return null
        if (otherUse.containsMatchIn(text) || SmartClassifier.isOffer(tollFree.replace(text, ""))) return null
        val found = sharing.replace(text, "").split(statementEnd).flatMap(::linked)
        // Two different amounts: no telling which one the code is for.
        val amount = found.map { it.amountMinor }.distinct().singleOrNull() ?: return null
        return CodePurpose(amount, found.mapNotNull { it.party }.distinct().singleOrNull())
    }

    /** The amounts one statement ties to the code. */
    private fun linked(statement: String): List<CodePurpose> {
        if (unsure.containsMatchIn(statement)) return emptyList()
        val found = mutableListOf<CodePurpose>()
        var rest = statement
        while (true) {
            val (at, minor) = MoneyParser.mainAmount(rest) ?: return found
            val left = statement.dropLast(rest.length - at.first).takeLast(WINDOW)
            val right = rest.substring(at.last + 1).removePrefix("/-").take(WINDOW)
            val cue = before.find(left)
            val tied = cue != null || beforeBn.containsMatchIn(left) || after.containsMatchIn(right) || afterBn.containsMatchIn(right)
            if (tied && minor > 0 && !notTheAmount.containsMatchIn(right)) {
                val party = listOf(cue, partyAfter.find(right), partyBeforeBn.find(left), afterBn.find(right))
                found += CodePurpose(minor, party.firstNotNullOfOrNull { it?.groupValues?.get(1)?.ifEmpty { null } }?.let(::shown))
            }
            // "01712345678 Tk 500" first reads as an amount of its own, so go on from the end of its digits.
            rest = rest.substring(rest.substring(0, at.last + 1).indexOfLast(Char::isDigit) + 1)
        }
    }

    /** A number masked, a shouted name in plain capitals: "DARAZ" is "Daraz", and "BRAC" stays. */
    private fun shown(party: String): String =
        if (party.first().isLetter()) {
            party.trimEnd('.', '-', '\'', '’', '&').split(' ').joinToString(" ") { word ->
                if (word.length > 4 && word.none(Char::isLowerCase)) word.take(1) + word.drop(1).lowercase() else word
            }
        } else {
            maskParty(party.trimEnd('-', '*'))
        }
}

/**
 * True when [text] holds [code], spaced or not: "482 913", "৪৮২৯১৩", "482-913". A longer number that only contains it
 * doesn't count: a phone number, an amount or a date.
 */
fun holdsCode(
    text: String,
    code: String,
): Boolean {
    val digits = code.toList().joinToString("""[\s-]{0,3}""")
    return Regex("""(?<![0-9])(?<![0-9][.,-])$digits(?![0-9]|[.,-][0-9])""").containsMatchIn(normalizeDigits(text))
}
