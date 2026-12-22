package io.github.saif64.bubble.smart

/** A received text, as [PersonMoney] reads it. */
data class MoneyText(
    val body: String,
    val date: Long,
    val threadId: Long,
)

/** Money that went between the user and one person, or money that person asked for. */
data class PersonLine(
    val amountMinor: Long,
    /** Null for a request: nothing has moved yet. */
    val direction: MoneyDirection?,
    val date: Long,
    /** The chat of the text it is read from. */
    val threadId: Long,
    /** When a request was paid; null while it hasn't been. */
    val paidOn: Long? = null,
)

/**
 * Reads what went between the user and one phone number, on the phone: payments out of the bank and wallet texts that
 * name the number, and requests out of the person's own texts. It takes only what a text states, and one that could
 * mean something else is left out.
 */
object PersonMoney {
    /** More than a person asks for by text: the "amount" is a phone number or an ID. */
    private const val MOST_MINOR = 1_00_00_000_00L

    /** Nagad names the other side on a line of its own, "Sender: 017…"; the receipt reader knows only "to" and "from". */
    private val labelled = Regex("""(?<![a-z])(?:sender|receiver)\s*:\s*(\+?[0-9][0-9-]{8,}[0-9])""", RegexOption.IGNORE_CASE)

    /** Sent back, only asked for, or still to come: not a payment between the two. */
    private val unsettled =
        Regex(
            """(?<![a-z])(?:revers(?:ed|al)|refund(?:ed)?|returned|cancel(?:l?ed)|pending|requested""" +
                """|(?:money|payment) request(?!.{0,60}success)""" +
                """|(?:will|to) be (?:sent|paid|transferred|credited|debited|received)""" +
                """|not (?:been |yet )?(?:sent|paid|transferred|credited|debited|received))(?![a-z])|ফেরত|বাতিল|রিফান্ড""",
            RegexOption.IGNORE_CASE,
        )

    /** Money that had gone out and came back. */
    private val sentBack = Regex("""(?<![a-z])(?:revers(?:ed|al)|refunded)(?![a-z])|রিফান্ড""", RegexOption.IGNORE_CASE)

    /** The payer's own words, which say nothing of the payment: "Ref refund". */
    private val note = Regex("""(?<![a-z])ref(?![a-z])[\s:.]*[^.\n]*""", RegexOption.IGNORE_CASE)

    private val asks =
        Regex(
            // Pathao is also a ride: "Pathao e 250 taka" asks for nothing.
            """(?<![a-z])(?:lagbe|dorkar|pathao(?! (?:te|e|er|bike|car|ride|food|courier|parcel)(?![a-z]))|pathan|dao|den""" +
                """|dite parb(?:a|e|en)|send me|(?:please|pls|plz|(?:can|could) (?:you|u)) (?:send|give|pay|lend|transfer|bkash|nagad)""" +
                """|need(?! (?:to|ur|your)(?![a-z]))|(?:send|bkash|nagad) kor(?:o|en|un|ba|ben))(?![a-z])""" +
                """|(?<![\u0980-\u09FF])(?:লাগবে|দরকার|পাঠাও|পাঠান|দাও|দেন|দিতে (?:পারবা|পারবে|পারবেন))(?![\u0980-\u09FF])""" +
                """|^\s*send (?=tk|bdt|৳|[0-9])""",
            RegexOption.IGNORE_CASE,
        )

    /** The money has moved already, isn't needed, or is the writer's own to send: "you'll get 500 taka, number dao". */
    private val asksNothing =
        Regex(
            """(?<![a-z])(?:sent|paid|received|gave|got (?:the|your|my|it)|path(?:iye(?:ch|s)|ai(?:ch|s))[a-z]*|pathalam|pathabo""" +
                """|diye(?:ch|s)[a-z]*|di(?:s|ch)i|dilam|(?:taka|tk) (?:dibo|debo)""" +
                """|peye(?:ch|s)[a-z]*|pai(?:s|ch)(?:i|o|en|e|ilam)|pelam""" +
                """|(?:lagbe|dorkar) ?(?:na|nai|nei|hobe na)|no need|(?:not|don['’]?t) (?:need|send)|you need|did (?:you|u) send""" +
                """|(?:send|bkash|nagad|pay(?! korbo)|transfer) (?:kor(?:lam|bo)|kor(?:e|i)?(?:ch|s)[a-z]*|kore (?:dilam|dibo|debo))""" +
                """|transferred|given|parb(?:e|a|en) na|(?:tomar|apnar) (?:ki )?(?:(?:[0-9,]+ ?)?(?:taka|tk) )?(?:lagbe|dorkar|lagle)""" +
                """|(?:will|[a-z]+['’]ll|to|i|we|i can) send|paba|paben|(?:i|we) owe|(?:number|numbar) (?:ta )?(?:dao|den)""" +
                """|your (?:[a-z]+ )?number)(?![a-z])""" +
                eitherSpelling(
                    """|(?:বিকাশ|সেন্ড|মানি|নগদ|রিচার্জ|পেমেন্ট|ট্রান্সফার) (?:করেছি|করছি|করলাম)""" +
                        """|পারবে(?:ন)? না|(?:তোমার|আপনার) (?:কি|কী)(?![\u0980-\u09FF])""" +
                        """|পাঠিয়েছ|পাঠাইছ|পাঠাইসি|পাঠালাম|পাঠাব|দিয়েছ|দিছি|দিলাম|টাকা (?:দিব|দেব)|পেয়েছ|পাইছ|পাইসি|পেলাম""" +
                        """|(?<![\u0980-\u09FF])(?:পাবা|পাবে|পাবেন|(?:নম্বর|নাম্বার)(?:টা)? (?:দাও|দেন))(?![\u0980-\u09FF])""" +
                        """|(?:লাগবে|দরকার) (?:না|নাই|নেই)(?![\u0980-\u09FF])|দিতে (?:পারব|পারবো|পারি|চাই)(?![\u0980-\u09FF])""",
                ),
            RegexOption.IGNORE_CASE,
        )

    /** What makes "Tk 5" more than five taka, or the number a day or a time: "Tk 5 lakh", "taka 5 tarikh er age". */
    private val notTheAmount =
        Regex(
            """^\s*(?:(?:k|hajar|hazar|thousand|lakh|lac|crore|koti|ta|tarikh|th|st|nd|rd|din|days?|am|pm)(?![a-z])""" +
                """|হাজার|লাখ|লক্ষ|কোটি|টা|তারিখ|দিন)|^[:/.-][0-9]""",
            RegexOption.IGNORE_CASE,
        )

    /** The first half of "500-600 taka". */
    private val rangeStart = Regex("""[0-9]\s*(?:-|–|/|to|theke|থেকে)\s*$""", RegexOption.IGNORE_CASE)

    /** The last ten digits, which are the same however a number is written. Null for a name, a short code or a masked number. */
    fun key(number: String): String? =
        number
            .filter(Char::isDigit)
            .takeIf { it.length >= 10 && number.none { c -> c.isLetter() || c == '*' } }
            ?.takeLast(10)

    /** Payments with [number] in the bank and wallet texts [money], and requests in the person's own [texts], newest first. */
    fun read(
        number: String,
        money: List<MoneyText>,
        texts: List<MoneyText>,
    ): List<PersonLine> {
        val person = key(number) ?: return emptyList()
        val about = money.map { it to ReceiptParser.parse(it.body) }.filter { (text, said) -> partyOf(text, said)?.let(::key) == person }
        val payments = about.mapNotNull { (text, said) -> payment(text, said) }.toMutableList()
        // One that came back takes the payment it undoes off the list.
        for ((text, said) in about.sortedBy { it.first.date }) {
            if (!sentBack.containsMatchIn(text.body.replace(note, ""))) continue
            payments
                .filter { it.direction == MoneyDirection.Out && it.amountMinor == said.amountMinor && it.date <= text.date }
                .maxByOrNull { it.date }
                ?.let(payments::remove)
        }
        return (payments + settled(texts.mapNotNull(::request), payments)).sortedByDescending { it.date }
    }

    private fun partyOf(
        text: MoneyText,
        receipt: Receipt,
    ): String? = receipt.party ?: labelled.find(normalizeDigits(text.body))?.groupValues?.get(1)

    private fun payment(
        text: MoneyText,
        receipt: Receipt,
    ): PersonLine? {
        if (unsettled.containsMatchIn(text.body.replace(note, ""))) return null
        return PersonLine(receipt.amountMinor ?: return null, receipt.direction ?: return null, text.date, text.threadId)
    }

    private fun request(text: MoneyText): PersonLine? {
        val body = normalizeDigits(text.body)
        if (!asks.containsMatchIn(body) || asksNothing.containsMatchIn(body)) return null
        val (at, amount) = MoneyParser.mainAmount(body) ?: return null
        if (amount !in 1..MOST_MINOR || rangeStart.containsMatchIn(body.take(at.first))) return null
        val rest = body.substring(at.last + 1)
        if (body[at.last].isDigit() && notTheAmount.containsMatchIn(rest)) return null
        // With two amounts, which one is asked for is a guess.
        if (MoneyParser.mainAmount(rest)?.let { it.second != amount } == true) return null
        return PersonLine(amount, null, text.date, text.threadId)
    }

    /** Each payment out settles the oldest request still open for exactly its amount. */
    private fun settled(
        requests: List<PersonLine>,
        payments: List<PersonLine>,
    ): List<PersonLine> {
        val lines = requests.sortedBy { it.date }.toMutableList()
        payments.filter { it.direction == MoneyDirection.Out }.sortedBy { it.date }.forEach { paid ->
            val i = lines.indexOfFirst { it.paidOn == null && it.amountMinor == paid.amountMinor && it.date < paid.date }
            if (i >= 0) lines[i] = lines[i].copy(paidOn = paid.date)
        }
        return lines
    }
}
