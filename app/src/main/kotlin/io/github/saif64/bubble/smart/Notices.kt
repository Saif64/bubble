package io.github.saif64.bubble.smart

import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** Month names as texts write them, whole: "Marium" and "market" aren't March. */
internal const val MONTH =
    "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"

/** One courier text as a line of a parcel's story: when it came and its first sentence. */
data class ParcelLine(
    val text: String,
    val date: Long,
)

/**
 * A parcel as its courier's texts tell it (v2.4): the newest first sentence leads, the texts before it follow, and a
 * code the rider asks for is lifted out of whichever recent text carries it.
 */
data class Parcel(
    val lines: List<ParcelLine>,
    val code: String?,
)

/** A bill as its text gives it: the amount and the due date, each null when the text doesn't say. */
data class Bill(
    val amountMinor: Long?,
    val due: LocalDate?,
)

/**
 * Reads parcels and bills out of texts, on the phone. Only what a text states is taken: no status is guessed from
 * wording that isn't there, and a date without a year is placed in the next twelve months.
 */
object Notices {
    /** How many of a courier's texts a parcel shows. */
    const val PARCEL_LINES = 3

    /** A code older than this has done its job. */
    private const val CODE_AGE_MS = 3L * 24 * 60 * 60 * 1000

    private val sentenceEnd = Regex("""(?<=[.!?।])\s+""")

    /**
     * [texts] are a courier's texts, oldest first, as `(sender, body, date)`. Null when none came in.
     * [now] bounds how old the rider's code may be.
     */
    fun parcel(
        texts: List<Triple<String, String, Long>>,
        now: Long,
    ): Parcel? {
        if (texts.isEmpty()) return null
        val recent = texts.takeLast(PARCEL_LINES).reversed()
        val code =
            texts
                .asReversed()
                .asSequence()
                .filter { now - it.third <= CODE_AGE_MS }
                .firstNotNullOfOrNull { (sender, body, _) -> CodeExtractor.extract(sender, normalizeDigits(body)) }
        return Parcel(recent.map { (_, body, date) -> ParcelLine(firstSentence(body), date) }, code)
    }

    /** The text's first sentence, or its first 90 characters, on one line. */
    fun firstSentence(body: String): String {
        val flat = body.replace(Regex("""\s+"""), " ").trim()
        val first = flat.split(sentenceEnd, limit = 2).first()
        return if (first.length <= 90) first else first.take(89).trimEnd() + "…"
    }

    /** Wording that names the last day to pay. */
    internal val dueDate =
        Regex(
            """(?<![a-z])(?:due date|last date|pay(?:able)? (?:by|before|within)|deadline)(?![a-z])|শেষ তারিখ|পরিশোধের তারিখ""",
            RegexOption.IGNORE_CASE,
        )

    /** Looser: "total due as on 22 Dec" isn't the last day, so [dueDate] is tried first. */
    internal val due = Regex("""(?<![a-z])due(?! to)(?![a-z])""", RegexOption.IGNORE_CASE)
    private val before = Regex("""(?<![a-z])(?:before|within)(?![a-z])""", RegexOption.IGNORE_CASE)

    private val months = Month.entries.associateBy { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase() }

    /** 22/12/2026, 22-12-26, 22.12.2026 */
    private val numeric = Regex("""(?<![0-9])([0-3]?[0-9])[/.-]([01]?[0-9])[/.-]([0-9]{2}|[0-9]{4})(?![0-9])""")

    /**
     * 22 Dec 2026, 22-Dec-26, 22nd December, Dec 22, 2026. Month names only, or "due 22 Dec" would read as "due 22". Two
     * digits are a year only when they aren't the time: "24 Dec 10:30 PM".
     */
    private val worded =
        Regex(
            """(?<![0-9])([0-3]?[0-9])(?:st|nd|rd|th)?[\s-]*($MONTH)(?![a-z])""" +
                """(?:\.?[\s,-]*([0-9]{4})|[\s,'-]*([0-9]{2})(?![0-9:.]|\s*(?:[ap]\.?m|hour|hrs|টা)))?(?![0-9])""" +
                """|(?<![a-z])($MONTH)(?![a-z])\.?\s+([0-3]?[0-9])(?:st|nd|rd|th)?(?:,?\s*([0-9]{4}))?(?![0-9:])""",
            RegexOption.IGNORE_CASE,
        )

    /** The day a bill was made or a pack began, not the day it is about. */
    private val otherDay =
        Regex(
            """(?:(?<![a-z])(?:as (?:on|of|at)|from|(?:bill|issue|statement) date|dated|issued(?: on)?)|বিলের তারিখ)[\s:.-]*$""",
            RegexOption.IGNORE_CASE,
        )
    private val fromBangla = Regex("""^\s*(?:তারিখ\s*)?(?:থেকে|হতে)""")

    /** A new sentence is about something else; the dot of "Tk. 500" doesn't start one. */
    private val newSentence = Regex("""(?<!tk|no)[.!?।]\s""", RegexOption.IGNORE_CASE)

    /** How far a date may be from the word it belongs to. */
    private const val REACH = 60

    /** Reads a bill text. [today] places a date that has no year. */
    fun bill(
        body: String,
        today: LocalDate,
    ): Bill {
        val text = normalizeDigits(body)
        val amount = MoneyParser.parse(text).amountMinor
        return Bill(amount, dateBy(listOf(dueDate, due, before), text, today, anywhere = true))
    }

    /**
     * The date that belongs to one of [cues], the first of them that has one: the next date in the same sentence, or in
     * Bangla the one just before. With [anywhere], a text's only date counts wherever it stands. Null without a cue.
     * [text] must already be digit-normalised.
     */
    internal fun dateBy(
        cues: List<Regex>,
        text: String,
        today: LocalDate,
        anywhere: Boolean,
    ): LocalDate? {
        val dates = dates(text, today)
        val days =
            dates.filterNot { (at, _) ->
                otherDay.containsMatchIn(text.substring(maxOf(0, at.first - 24), at.first)) ||
                    fromBangla.containsMatchIn(text.substring(at.last + 1))
            }

        fun sameSentence(
            from: Int,
            to: Int,
        ) = to - from in 0..REACH && !newSentence.containsMatchIn(text.substring(from, to))

        val found = cues.flatMap { it.findAll(text) }
        return found.firstNotNullOfOrNull { cue ->
            val next = days.firstOrNull { (at, _) -> sameSentence(cue.range.last + 1, at.first) }
            val last = days.lastOrNull { (at, _) -> cue.value[0] in '\u0980'..'\u09FF' && sameSentence(at.last + 1, cue.range.first) }
            (next ?: last)?.second
        } ?: days.singleOrNull()?.second?.takeIf { anywhere && dates.size == 1 && found.isNotEmpty() }
    }

    /** Every date in [text] and where it stands, in order. */
    private fun dates(
        text: String,
        today: LocalDate,
    ): List<Pair<IntRange, LocalDate>> {
        val numbers =
            numeric.findAll(text).map { n ->
                val (d, m, y) = n.destructured
                n.range to make(d.toInt(), m.toInt(), y, today)
            }
        val words =
            worded.findAll(text).map { w ->
                val g = w.groupValues
                val month = monthOf(g[2].ifEmpty { g[5] })
                w.range to month?.let { make(g[1].ifEmpty { g[6] }.toInt(), it.value, g[3].ifEmpty { g[4] }.ifEmpty { g[7] }, today) }
            }
        return (numbers + words).mapNotNull { (at, day) -> day?.let { at to it } }.sortedBy { it.first.first }.toList()
    }

    private fun monthOf(word: String): Month? = months[word.lowercase().take(3)]

    private fun make(
        day: Int,
        month: Int,
        year: String,
        today: LocalDate,
    ): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        val y =
            when (year.length) {
                4 -> year.toInt()
                2 -> 2000 + year.toInt()
                else -> today.year
            }
        val date = runCatching { LocalDate.of(y, month, day) }.getOrNull() ?: return null
        // Without a year, a date long past is next year's.
        return if (year.isEmpty() && date.isBefore(today.minusMonths(1))) date.plusYears(1) else date
    }
}
