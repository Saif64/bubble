package io.github.saif64.bubble.smart

/** How often a service charges. */
enum class ChargePeriod { Day, Week, Month }

/** What an operator's text says of a service it charges for. */
data class PaidService(
    /** Null when the text only says "your service". */
    val name: String?,
    val costMinor: Long?,
    val period: ChargePeriod?,
    /** What to send, and where, to stop it: "STOP NA" to 21213. Both or neither. */
    val stopText: String?,
    val stopNumber: String?,
    /** True when the text says that the service has ended. */
    val stopped: Boolean,
) {
    /** Only a short, plain text to a short code gets a button; anything else could be a trap. */
    val canStop: Boolean
        get() = stopText != null && stopText.length <= MAX_STOP_TEXT && stopNumber != null && Senders.isShortCode(stopNumber)

    private companion object {
        const val MAX_STOP_TEXT = 20
    }
}

/**
 * Reads the services operators charge for again and again (v2.8): a news alert, a caller tune. The text must say that
 * it was started, renewed, charged or stopped; "To subscribe send START" is an offer, and a data pack bought once
 * ends by itself.
 */
object PaidServices {
    /** Group 1 matches when the service ended. */
    private val changed =
        Regex(
            eitherSpelling(
                """((?<![a-z])(?:de-?activated|un-?subscribed""" +
                    """|(?:service|subscription|been|was|is|now|successfully)\s+""" +
                    """(?:stopped|cancell?ed|discontinued|terminated))(?![a-z])""" +
                    """|(?:বন্ধ|বাতিল|নিষ্ক্রিয়|আনসাবস্ক্রাইব)\s+(?:(?:করা\s+)?হয়েছে|করেছেন))""" +
                    """|(?<![a-z-])(?:(?:re-?|auto-?)?(?:activated|renewed)""" +
                    """|(?:you(?:\s+have|'ve|\s+are)|been|successfully|now)\s+subscribed""" +
                    """|(?:service|subscription)(?:\s+has|\s+is|\s+was)?(?:\s+been)?\s+started)(?![a-z])""" +
                    """|(?:চালু|সক্রিয়|নবায়ন|রিনিউ|সাবস্ক্রাইব)\s+(?:(?:করা\s+)?হয়েছে|করেছেন)""",
            ),
            RegexOption.IGNORE_CASE,
        )
    private val charged =
        Regex(eitherSpelling("""(?<![a-z])charged(?![a-z])|(?:চার্জ|কাটা)\s+(?:করা\s+)?হয়েছে"""), RegexOption.IGNORE_CASE)

    /** Before the verb, these make it a wish, a condition or a plan. */
    private val notSo =
        Regex(
            """(?<![a-z])(?:will|shall|would|if|unless|until|not|never|once|when|upon|to be|get|want""" +
                """|can|cannot|may|might|could)(?![a-z])|যদি""",
            RegexOption.IGNORE_CASE,
        )
    private val invites =
        Regex(
            """(?<![a-z])to\s+(?:subscribe|activate|start|register|join)(?![a-z])""" +
                """|(?<![a-z])(?:start|sub)\s+(?:[a-z0-9]+\s+)?(?:to\s+[0-9]|লিখে)|(?:চালু|সাবস্ক্রাইব)\s+করতে""",
            RegexOption.IGNORE_CASE,
        )
    private val service =
        Regex(
            """(?<![a-z])(?:service|subscription|(?:un)?subscribed|auto[- ]?renewal)(?![a-z])""" +
                """|সার্ভিস|সাবস্ক্রিপশন|সাবস্ক্রাইব|সেবা""",
            RegexOption.IGNORE_CASE,
        )
    private val pack =
        Regex(
            """[0-9]\s*(?:mb|gb|min|mins|minutes?|sms)(?![a-z])|(?<![a-z])(?:packs?|bundles?)(?![a-z])|প্যাক|বান্ডেল|মিনিট""",
            RegexOption.IGNORE_CASE,
        )
    private val renews =
        Regex(
            eitherSpelling(
                """(?<![a-z])(?:auto(?:matic(?:ally)?)?[- ]?renew(?:ed|al|s)?|renewed|renews? automatically)(?![a-z])""" +
                    """|নবায়ন|রিনিউ""",
            ),
            RegexOption.IGNORE_CASE,
        )
    private val renewsNot =
        Regex(
            eitherSpelling(
                """(?<![a-z])(?:no|not|without|non)[- ](?:be[- ])?(?:auto(?:matic(?:ally)?)?[- ]?)?renew""" +
                    """|(?<![a-z])renew(?:al)?\s*(?::|is|has(?: not)? been)?\s*(?:off|disabled|not)(?![a-z])""" +
                    """|(?:নবায়ন|রিনিউ)\s+(?:হবে\s*না|হয়\s*না|(?:বন্ধ|অফ)(?!\s+কর(?:তে|ার)))""",
            ),
            RegexOption.IGNORE_CASE,
        )
    private val free = Regex("""(?<![a-z])(?<!toll[ -])free(?![a-z])|ফ্রি|বিনামূল্যে""", RegexOption.IGNORE_CASE)
    private val wayOut =
        Regex(
            """(?<![a-z])to\s+(?:stop|de-?activate|un-?subscribe|cancel|opt out|turn off)(?![a-z])|(?:বন্ধ|বাতিল|আনসাবস্ক্রাইব)\s+করতে""",
            RegexOption.IGNORE_CASE,
        )

    /** What [body] says of a service that charges, or that did and has ended; null when it isn't clear. */
    fun read(
        sender: String,
        body: String,
    ): PaidService? {
        if (!Senders.isAlphanumeric(sender) && !Senders.isShortCode(sender)) return null
        val text = normalizeDigits(body)
        val sentences = sentencesOf(text)
        val change = said(changed, sentences)
        val (sentence, verb) = change ?: said(charged, sentences) ?: return null
        val name = nameIn(sentence, verb.range)
        val named = service.containsMatchIn(text)
        if (verb.groups.size > 1 && verb.groups[1] != null) {
            return if (name == null && !named) null else PaidService(name, null, null, null, null, stopped = true)
        }
        // A bank says "charged" of a card's purchases.
        if (invites.containsMatchIn(text) || (change == null && Senders.isMoney(sender))) return null
        val (cost, period) = costIn(text)
        val stop = stopIn(text)
        val renewed = renews.containsMatchIn(text) && !renewsNot.containsMatchIn(text)
        val lasts =
            when {
                pack.containsMatchIn(text) -> stop != null || renewed
                else -> period != null || stop != null || wayOut.containsMatchIn(text) || (cost != null && renewed)
            }
        if (!lasts) return null
        // Without a price, only an operator's service may be charging: not a free one, nor a bank's or an app's.
        if (cost == null && (!named || free.containsMatchIn(text) || Senders.isKnown(sender))) return null
        return PaidService(name, cost, period, stop?.first, stop?.second, stopped = false)
    }

    /** The first sentence where [verb] states a fact, and the verb in it. */
    private fun said(
        verb: Regex,
        sentences: List<String>,
    ): Pair<String, MatchResult>? =
        sentences.firstNotNullOfOrNull { s ->
            verb
                .find(s)
                ?.takeUnless { notSo.containsMatchIn(s.substring(0, it.range.first)) || MoneyParser.hasFailed(s) }
                ?.let { s to it }
        }

    private const val VAT = """(?:[\s+(),.&]|inc(?:l|luding|lusive)?|with|of|all|vat|sd|sc|tax(?:es)?|[0-9.]+%){0,14}"""
    private val periodAfter =
        Regex(
            """^$VAT(?:(?:/|(?<![a-z])(?:per|a|every|each)\s|প্রতি)\s*(?:(day|দিন)|(week|7\s*days|সপ্তাহ)|(month|30\s*days|মাস))""" +
                """|(?<![a-z])(?:(daily|দৈনিক|প্রতিদিন)|(weekly|সাপ্তাহিক)|(monthly|মাসিক)))(?![a-z])""",
            RegexOption.IGNORE_CASE,
        )
    private val periodBefore =
        Regex(
            """(?:(?<![a-z])(?:(daily)|(weekly)|(monthly))|(প্রতিদিন|প্রতি দিন|দৈনিক)|(প্রতি সপ্তাহে|সাপ্তাহিক)|(প্রতি মাসে|মাসিক))""" +
                """\s*(?:(?:subscription|service|সার্ভিস)\s+)?(?:charge|fee|price|rate|cost|চার্জ|ফি|মূল্য)?""" +
                """[\s:=-]{0,3}(?:(?:is|of|only|মাত্র)\s+)?$""",
            RegexOption.IGNORE_CASE,
        )

    /** "Tk 0.50/min" is what a call costs, not the service. */
    private val perUse = Regex("""^\s*/\s*(?:min|sec|sms|msg|message|call|mb|gb|pulse)""", RegexOption.IGNORE_CASE)

    /** The cost and how often, or the one amount the text names; nulls when it names several. */
    private fun costIn(text: String): Pair<Long?, ChargePeriod?> {
        val amounts =
            MoneyParser
                .amounts(text)
                .filter { (_, minor) -> minor > 0 }
                .filterNot { (at, _) -> perUse.containsMatchIn(text.substring(at.last + 1)) }
        val repeated = amounts.mapNotNull { (at, minor) -> periodOf(text, at)?.let { minor to it } }.distinct()
        if (repeated.isNotEmpty()) return repeated.singleOrNull() ?: (null to null)
        return amounts.map { it.second }.distinct().singleOrNull() to null
    }

    private fun periodOf(
        text: String,
        at: IntRange,
    ): ChargePeriod? {
        val m =
            periodAfter.find(text.substring(at.last + 1))
                ?: periodBefore.find(text.substring(maxOf(0, at.first - 48), at.first))
                ?: return null
        // Both patterns name day, week, month in this order, twice.
        return ChargePeriod.entries[(1..6).first { m.groups[it] != null }.let { (it - 1) % 3 }]
    }

    private const val COMMAND = """["'“‘]?([a-z0-9][a-z0-9 ]{0,39}?)["'”’]?"""
    private const val NUMBER = """([0-9]{3,14})(?![0-9])"""
    private val stopCommands =
        listOf(
            """(?<![a-z])(?:send|type|write|sms|text)\s+(?:(?:an?\s+)?sms\s+)?$COMMAND\s*""" +
                """(?:(?:,|&|and|then)?\s*(?:and\s+)?(?:send|sms)(?:\s+it)?\s+|\s)to\s+$NUMBER""",
            """(?<![a-z0-9])$COMMAND\s*(?:লিখে|টাইপ করে)\s*(?:(?:sms|এসএমএস)\s*)?(?:(?:করুন|পাঠান|পাঠিয়ে দিন)[\s,:-]*)?$NUMBER""",
        ).map { Regex(eitherSpelling(it), RegexOption.IGNORE_CASE) }
    private val stopWord = Regex("""(?<![a-z])(?:stop|unsub|off|cancel|deact|end|quit)|(?:stop|off)(?![a-z])""", RegexOption.IGNORE_CASE)
    private val startWord = Regex("""^(?:start|sub|on|yes|act|reg|join|buy)(?![a-z])""", RegexOption.IGNORE_CASE)

    /** What to send to stop the service, and to which number. */
    private fun stopIn(text: String): Pair<String, String>? =
        stopCommands.firstNotNullOfOrNull { pattern ->
            pattern
                .findAll(text)
                .firstOrNull { m ->
                    val command = m.groupValues[1]
                    val before = text.substring(maxOf(0, m.range.first - 48), m.groups[1]!!.range.first)
                    !startWord.containsMatchIn(command) && (stopWord.containsMatchIn(command) || wayOut.containsMatchIn(before))
                }?.let { it.groupValues[1].trim() to it.groupValues[2] }
        }

    private const val NAME = """((?<![\p{L}\p{M}0-9])\p{L}[\p{L}\p{M}0-9&'+ -]{0,59}?)"""
    private const val NAME_ENDS =
        """(?=\s+(?:service|subscription|has|have|is|was|at|for|on|with|and|from|by|daily|সার্ভিস|সেবা)|\s*[.,;:(!।]|\s*$)"""
    private val names =
        listOf(
            """(?:subscription\s+(?:to|of|for)|subscribed\s+(?:to|from)""" +
                """|charged(?:\s+(?:with\s+)?(?:tk|bdt|৳)\.?\s*[0-9.]+)?\s+for)\s+$NAME$NAME_ENDS""",
            """$NAME\s*(?:(?<![a-z])(?:service|subscription)(?![a-z])|সার্ভিস|সেবা|সাবস্ক্রিপশন)""",
        ).map { Regex(it, RegexOption.IGNORE_CASE) }
    private val nameBefore = Regex("""$NAME(?:\s+(?:has|have|is|was|been|now|successfully|auto))*\s*$""", RegexOption.IGNORE_CASE)
    private val filler =
        Regex(
            eitherSpelling(
                """^(?:(?:dear|valued|customer|user|subscriber|sir|your|you|we|have|has|been|successfully|subscribed""" +
                    """|activated|renewed|the|our|this|আপনার|আপনি|প্রিয়|গ্রাহক|সফলভাবে)(?:\s+|$))+""",
            ),
            RegexOption.IGNORE_CASE,
        )
    private val noName =
        Regex(
            """(?:services?|subscription|auto[- ]?renewal|request|order|account|number|sim|it|vas|sms|plan|package""" +
                """|connection|tk|bdt|taka|সার্ভিস|সেবা|টাকা)(?:\s.*)?""",
            RegexOption.IGNORE_CASE,
        )

    /** The service's name as the sentence with the [verb] gives it; null rather than half a sentence. */
    private fun nameIn(
        sentence: String,
        verb: IntRange,
    ): String? =
        (names.asSequence().map { it.find(sentence) } + sequenceOf(nameBefore.find(sentence.substring(0, verb.first))))
            .filterNotNull()
            .map { it.groupValues[1].replace(filler, "").trim() }
            .firstOrNull { it.length > 1 && !noName.matches(it) && it.count(Char::isWhitespace) < 4 }
}
