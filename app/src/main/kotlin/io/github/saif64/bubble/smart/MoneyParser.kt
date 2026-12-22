package io.github.saif64.bubble.smart

import kotlin.math.max

/**
 * Reads the main amount and its direction from a money SMS (spec §9, §10). Input must already be
 * digit-normalised. Amounts are exact poisha; fees and balances are skipped.
 */
internal object MoneyParser {
    data class Money(
        val amountMinor: Long?,
        val direction: MoneyDirection?,
    )

    // Lakh (1,00,000.00) and international (100,000.00) groupings both reduce to "digits and commas".
    // No repeated group: Java's regex engine recurses per group repetition and overflows on long input.
    private const val NUMBER = """[0-9](?:[0-9,]*[0-9])?(?:\.[0-9]+)?"""

    private val prefixed = Regex("""(?:(?<![A-Za-z])(?:tk|bdt|taka)\.?|৳)[\s:]*($NUMBER)""", RegexOption.IGNORE_CASE)

    // In "bill for Nov-2026 Tk 2,340" the amount is after the "Tk", not before it.
    private val suffixed =
        Regex(
            """($NUMBER)\s*(?:/-|(?:tk|bdt|taka)(?![A-Za-z])(?!\.?[\s:]*(?:[1-9]|0\.))|টাকা)""",
            RegexOption.IGNORE_CASE,
        )

    /** An amount right after one of these is a fee, a balance or a card's minimum, not the money that moved. */
    private val secondaryLabel =
        Regex(
            """(?:(?<![a-z])(?:fee|fees|charge|charges|vat|balance|bal|avl|available|limit""" +
                """|min(?:imum)?(?: payment| amount)?(?: due| payable)|minimum(?: payment| amount)?)|ফি|চার্জ|ভ্যাট|ব্যালেন্স|ব্যালান্স)[\s:.-]*(?:is\s*)?$""",
        )

    /** What is left, or what may be spent: no money that was asked for or moved. */
    private val balanceLabel =
        Regex("""(?:(?<![a-z])(?:balance|bal|avl|available|limit)|ব্যালেন্স|ব্যালান্স)[\s:.-]*(?:is\s*)?(?:now\s*)?$""")

    // At the same position the first alternative wins, so "payment received" beats "payment".
    private const val IN =
        """payment received|received payment|money received|received|credited|cash[ -]?in|deposit(?:ed)?|add(?:ed)? money|refund(?:ed)?"""
    private const val OUT =
        """send money|sent|spent|cash[ -]?out|payment|paid|debited|purchase|recharge|withdrawn|withdrawal|transferred|bill"""

    // Without "কার্ড" after it: a bill for a credit card is no credit.
    private const val IN_BN = """পেয়েছেন|ক্যাশ ইন|জমা|ক্রেডিট(?!\s*কার্ড)|রিফান্ড|অ্যাড মানি"""
    private const val OUT_BN = """সেন্ড মানি|ক্যাশ আউট|পেমেন্ট|ডেবিট(?!\s*কার্ড)|পাঠিয়েছেন|রিচার্জ|উত্তোলন|বিল"""
    private val direction =
        Regex(
            eitherSpelling(
                """(?<![a-z])(?:($IN)|($OUT))(?![a-z])|($IN_BN)|($OUT_BN)""",
            ),
            RegexOption.IGNORE_CASE,
        )

    /** What a text says of another day or another case: "if the payment failed", "will be debited". */
    private val unreal =
        Regex(
            """(?<![a-z])(?:(?:if|unless|in case)(?![a-z])[^.,;!?।]{0,80}|(?:will|shall|to) be(?: [a-z]+){0,2})""",
            RegexOption.IGNORE_CASE,
        )

    /** Money that came back, whatever the text says of the payment it was for. */
    private val returned =
        Regex(
            """(?<![a-z])(?<!not |not been )(?:refunded|reversed|refund(?! request).{0,60} (?:received|credited|successful|completed|processed))(?![a-z])""",
            RegexOption.IGNORE_CASE,
        )

    /** No money moved. */
    private val failed =
        Regex(
            eitherSpelling(
                """(?<![a-z])(?:failed|unsuccessful|declined|rejected|insufficient""" +
                    """|not (?:yet )?(?:been )?(?:successful|completed|processed|received|credited|debited|paid))(?![a-z])""" +
                    """|could not be|ব্যর্থ|অসফল|হয়নি""",
            ),
            RegexOption.IGNORE_CASE,
        )

    /** A bill or a card statement asks for money; nothing is paid yet, unless the text also says so in [moved]. */
    private val owed =
        Regex(
            eitherSpelling(
                """(?<![a-z])(?:due(?! to)|outstanding|payable|last date|pay by|pay before)(?![a-z])|বকেয়া|শেষ তারিখ""",
            ),
            RegexOption.IGNORE_CASE,
        )

    private val moved =
        Regex(
            eitherSpelling(
                """(?<![a-z])(?:received|credited|debited|(?<!already )paid|successful|successfully|trx ?id|txn ?id""" +
                    """|thank you for (?:your )?pay(?:ment|ing)""" +
                    """|refunded|withdrawn|purchase|transferred|deposited)(?![a-z])|সফল|পেয়েছেন|(?:ডেবিট|ক্রেডিট)(?!\s*কার্ড)""" +
                    """|পরিশোধিত|পরিশোধ (?:করা )?হয়েছে|পরিশোধ করেছেন|জমা হয়েছে""",
            ),
            RegexOption.IGNORE_CASE,
        )

    private val transactionMarker =
        Regex(
            """(?<![a-z])(?:trx ?id|txn ?id|transaction|balance|successful)(?![a-z])|ব্যালেন্স|ট্রানজেকশন|সফল""",
            RegexOption.IGNORE_CASE,
        )

    fun parse(text: String): Money = Money(amountMinor(text), direction(text))

    /** True when the SMS reports a completed transaction (as opposed to an offer from the same sender). */
    fun isTransaction(text: String): Boolean = transactionMarker.containsMatchIn(text)

    private fun amountMinor(text: String): Long? = mainMatch(text)?.let { toMinor(it.groupValues[1]) }

    /** The first amount that isn't a fee or a balance. */
    private fun mainMatch(text: String): MatchResult? =
        (prefixed.findAll(text) + suffixed.findAll(text))
            .sortedBy { it.range.first }
            .firstOrNull { m ->
                val before = text.substring(max(0, m.range.first - 32), m.range.first).lowercase()
                !secondaryLabel.containsMatchIn(before)
            }

    /** Where the main amount sits in [text], currency included, and its value in poisha: for highlighting it. */
    fun mainAmount(text: String): Pair<IntRange, Long>? = mainMatch(text)?.let { m -> toMinor(m.groupValues[1])?.let { m.range to it } }

    /** Every amount in [text], fees too but no balances, in order: where it sits, currency included, and its value in poisha. */
    fun amounts(text: String): List<Pair<IntRange, Long>> {
        val before = prefixed.findAll(text).toList()
        // In "2026 BDT 575" the currency is the second number's.
        val after = suffixed.findAll(text).filter { s -> before.none { it.range.first in s.range || s.range.first in it.range } }
        return (before + after)
            .sortedBy { it.range.first }
            .filterNot { balanceLabel.containsMatchIn(text.substring(max(0, it.range.first - 24), it.range.first).lowercase()) }
            .mapNotNull { m -> toMinor(m.groupValues[1])?.let { m.range to it } }
    }

    /** True when the text says that something didn't go through. */
    fun hasFailed(text: String): Boolean = failed.containsMatchIn(unreal.replace(text, ""))

    /** Null when the text doesn't say, and when no money moved: a payment that failed, or a bill still to pay. */
    private fun direction(text: String): MoneyDirection? {
        val stated = unreal.replace(text, "")
        if (returned.containsMatchIn(stated)) return MoneyDirection.In
        if (failed.containsMatchIn(stated) || (owed.containsMatchIn(stated) && !moved.containsMatchIn(stated))) return null
        val m = direction.find(stated) ?: return null
        return if (m.groups[1] != null || m.groups[3] != null) MoneyDirection.In else MoneyDirection.Out
    }

    /** "1,00,000.5" → 10000050. Null when it can't be held exactly in poisha or a [Long]. */
    internal fun toMinor(number: String): Long? {
        val whole = number.substringBefore('.').replace(",", "")
        val fraction = number.substringAfter('.', "")
        if (fraction.length > 2 && fraction.drop(2).any { it != '0' }) return null
        val units = whole.trimStart('0').ifEmpty { "0" }
        if (units.length > 16) return null
        return units.toLong() * 100 + fraction.take(2).padEnd(2, '0').toLong()
    }
}
