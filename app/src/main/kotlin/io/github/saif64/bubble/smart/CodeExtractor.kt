package io.github.saif64.bubble.smart

import kotlin.math.max

/**
 * Finds a one-time code (spec §9, §10): a 4–8 digit token, or 3+3 digits split by a space or hyphen,
 * within 40 characters of a code keyword. From a known sender (bank, MFS or OTP service) the keyword may
 * be further away, or replaced by wording such as "valid for 3 minutes". Input must already be digit-normalised.
 */
internal object CodeExtractor {
    private const val WINDOW = 40

    private val keyword =
        Regex(
            """(?<![A-Za-z])(?:code|otp|pin|passcode|verification|one[- ]?time)(?![A-Za-z])|কোড|ওটিপি|পিন|ভেরিফিকেশন""",
            RegexOption.IGNORE_CASE,
        )

    /** "promo code", "zip code" and the like name a code nobody needs to copy. */
    private val notACode =
        Regex(
            """(?:promo|coupon|voucher|referral|discount|gift|zip|postal|area|country|প্রোমো|কুপন|ভাউচার|রেফারেল|ডিসকাউন্ট)[\s-]*(?:code|কোড)""",
            RegexOption.IGNORE_CASE,
        )

    private val codeContext =
        Regex(
            eitherSpelling(
                """(?<![A-Za-z])(?:verify|valid|expires?|minutes?|log ?in|sign ?in|confirm\w*|password|do not share|don't share)(?![A-Za-z])|মিনিট|মেয়াদ""",
            ),
            RegexOption.IGNORE_CASE,
        )

    private val token = Regex("""(?<![0-9])(?:[0-9]{4,8}|[0-9]{3}[- ][0-9]{3})(?![0-9])""")

    /** Currency next to the digits makes them an amount. */
    private val currencyBefore = Regex("""(?:(?<![a-z])(?:tk|bdt|taka)\.?|৳|টাকা)[\s:]*$""")
    private val currencyAfter = Regex("""^\s*(?:/-|(?:tk|bdt|taka)(?![a-z])|টাকা)""")

    /** Labels that make the digits a phone number, a transaction or an account. */
    private val labelBefore =
        Regex(
            eitherSpelling(
                """(?:(?<![a-z])(?:trx ?id|txn ?id|trx|txn|ref|invoice|order|call|dial|hotline|helpline|a/c|account|id""" +
                    """|pnr|ticket(?: no)?|ending(?: with| in)?)|কল|ডায়াল|হটলাইন|হেল্পলাইন|আইডি)[\s:.#-]*$""",
            ),
        )

    /** The year of "24-Dec-2026" isn't a code; the code in "Dear Marium, 482913" is. */
    private val monthBefore = Regex("""(?<![a-z])(?:$MONTH)[\s,.'-]*$""")

    private val meterWords = Regex("""(?<![a-z])(?:tokens?|meter|prepaid)(?![a-z])|টোকেন|মিটার""", RegexOption.IGNORE_CASE)
    private val meterToken = Regex("""(?<![0-9])(?:[0-9]{4}[ -]?){4}[0-9]{4}(?![0-9])""")

    /** A prepaid meter's 20-digit token as the meter takes it, one per line when a text carries several; null without one. */
    fun meterToken(text: String): String? =
        meterToken
            .findAll(text)
            .joinToString("\n") { it.value.filter(Char::isDigit) }
            .takeIf { it.isNotEmpty() && meterWords.containsMatchIn(text) }

    fun extract(
        sender: String,
        text: String,
    ): String? {
        // Four digits of a meter token aren't a code, and a token mustn't be deleted with old codes.
        if (meterToken(text) != null) return null
        val tokens =
            token
                .findAll(text)
                .map { it.range }
                .filter { plausible(text, it) }
                .toList()
        if (tokens.isEmpty()) return null
        val excluded = notACode.findAll(text).map { it.range }.toList()
        val keywords =
            keyword
                .findAll(text)
                .map { it.range }
                .filter { k -> excluded.none { k.first in it } }
                .toList()
        val near =
            tokens
                .map { t -> t to (keywords.minOfOrNull { gap(t, it) } ?: Int.MAX_VALUE) }
                .filter { it.second <= WINDOW }
                .minByOrNull { it.second }
                ?.first
        val found =
            near ?: tokens.first().takeIf {
                Senders.isKnown(sender) && (keywords.isNotEmpty() || codeContext.containsMatchIn(text))
            }
        return found?.let { text.substring(it).filter(Char::isDigit) }
    }

    private fun gap(
        a: IntRange,
        b: IntRange,
    ): Int =
        when {
            b.last < a.first -> a.first - b.last - 1
            a.last < b.first -> b.first - a.last - 1
            else -> 0
        }

    private fun plausible(
        text: String,
        range: IntRange,
    ): Boolean {
        val b1 = text.getOrNull(range.first - 1)
        val b2 = text.getOrNull(range.first - 2)
        val a1 = text.getOrNull(range.last + 1)
        val a2 = text.getOrNull(range.last + 2)
        // Part of a longer number: a time, a date, a decimal or a grouped amount.
        if (b1 != null && b1 in NUMBER_JOINERS && b2?.isDigit() == true) return false
        if (a1 != null && a1 in NUMBER_JOINERS && a2?.isDigit() == true) return false
        // Part of an ID such as "A/C XXXX1234", a phone number, a USSD string or a percentage.
        if (b1 != null && (b1.isAsciiLetter() || b1 == '+' || b1 == '*')) return false
        if (a1 != null && (a1.isAsciiLetter() || a1 == '%' || a1 == '#' || a1 == '*')) return false
        val before = text.substring(max(0, range.first - 16), range.first).lowercase()
        if (currencyBefore.containsMatchIn(before) || labelBefore.containsMatchIn(before)) return false
        val year = range.last - range.first == 3 && text.startsWith("20", range.first)
        if (year && monthBefore.containsMatchIn(before)) return false
        return !currencyAfter.containsMatchIn(text.substring(range.last + 1).take(8).lowercase())
    }

    private fun Char.isAsciiLetter() = this in 'a'..'z' || this in 'A'..'Z'

    private const val NUMBER_JOINERS = ".,:/-"
}
