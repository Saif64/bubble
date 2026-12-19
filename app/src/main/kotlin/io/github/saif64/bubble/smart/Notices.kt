package io.github.saif64.bubble.smart

import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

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

    private val dueWords =
        Regex(
            """(?<![a-z])(?:due(?: date)?|last date(?: of payment)?|pay(?:able)? by|before|within|deadline|শেষ তারিখ|পরিশোধের তারিখ)""",
            RegexOption.IGNORE_CASE,
        )

    private val months = Month.entries.associateBy { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase() }

    /** 22/12/2026, 22-12-26, 22.12.2026 */
    private val numeric = Regex("""(?<![0-9])([0-3]?[0-9])[/.-]([01]?[0-9])[/.-]([0-9]{2}|[0-9]{4})(?![0-9])""")

    /** 22 Dec 2026, 22-Dec-26, 22nd December, Dec 22, 2026 */
    private val worded =
        Regex(
            """(?<![0-9])([0-3]?[0-9])(?:st|nd|rd|th)?[\s-]*([A-Za-z]{3})[a-z]*\.?(?:[\s,-]*([0-9]{4}|[0-9]{2}))?(?![0-9])""" +
                """|(?<![A-Za-z])([A-Za-z]{3})[a-z]*\.?\s+([0-3]?[0-9])(?:st|nd|rd|th)?(?:,?\s*([0-9]{4}))?(?![0-9])""",
        )

    /** Reads a bill text. [today] places a date that has no year. */
    fun bill(
        body: String,
        today: LocalDate,
    ): Bill {
        val text = normalizeDigits(body)
        val amount = MoneyParser.parse(text).amountMinor
        // The date nearest after a due word; a text with one date and a due word anywhere counts too.
        val cue = dueWords.find(text)
        val due =
            if (cue == null) {
                null
            } else {
                val after = text.substring(cue.range.first)
                date(after, today) ?: date(text, today)
            }
        return Bill(amount, due)
    }

    private fun date(
        text: String,
        today: LocalDate,
    ): LocalDate? {
        val n = numeric.find(text)
        val w = worded.findAll(text).firstOrNull { m -> monthOf(m.groupValues[2].ifEmpty { m.groupValues[4] }) != null }
        val first = listOfNotNull(n, w).minByOrNull { it.range.first } ?: return null
        return if (first === n) {
            val (d, m, y) = n.destructured
            make(d.toInt(), m.toInt(), y, today)
        } else {
            val g = first.groupValues
            val day = g[1].ifEmpty { g[5] }.toIntOrNull() ?: return null
            val month = monthOf(g[2].ifEmpty { g[4] }) ?: return null
            make(day, month.value, g[3].ifEmpty { g[6] }, today)
        }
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
