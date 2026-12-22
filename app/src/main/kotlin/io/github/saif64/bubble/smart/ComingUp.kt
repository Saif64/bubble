package io.github.saif64.bubble.smart

import java.time.LocalDate
import java.time.ZoneId

/** What happens on the day: something to pay, something that ends, or a journey. */
enum class UpcomingKind { Due, Ends, Trip }

/** A day still ahead that a text names. */
data class Upcoming(
    val kind: UpcomingKind,
    val day: LocalDate,
    /** What there is to pay, when the text says. */
    val amountMinor: Long?,
)

/**
 * Reads the day a business's text is about, on the phone: a bill to pay, a pack or card that ends, a journey. Like
 * [Notices] it takes only what the text states. Offers, codes and bills already paid aren't coming up.
 */
object ComingUp {
    /** Further off than this isn't worth a line yet. */
    const val DAYS_AHEAD = 60L
    private const val REMIND_HOUR = 9

    // যাত্রা on its own: যাত্রাবাড়ী is a place.
    private val trip =
        Regex(
            """(?<![a-z])(?:journey|travel date|departure|departs)(?![a-z])|(?<![\u0980-\u09FF])যাত্রার?(?![\u0980-\u09FF])""",
            RegexOption.IGNORE_CASE,
        )
    private val ends =
        Regex(eitherSpelling("""(?<![a-z])(?:expir(?:e|es|y|ing)|valid(?:ity)?)(?![a-z])|মেয়াদ"""), RegexOption.IGNORE_CASE)

    // In this order: a ticket may also say what is due, and a bill how long it is valid.
    private val cues =
        listOf(
            UpcomingKind.Trip to listOf(trip),
            UpcomingKind.Due to listOf(Notices.dueDate, Notices.due),
            UpcomingKind.Ends to listOf(ends),
        )

    /** "Valid till" is an offer's wording too; only the user's own pack or card is coming up. */
    private val yours = Regex("""(?<![a-z])your(?![a-z])|আপনার""", RegexOption.IGNORE_CASE)

    fun read(
        sender: String,
        body: String,
        today: LocalDate,
    ): Upcoming? {
        // A person's "pay by Friday" is a chat, and a stranger's is often a scam.
        if (!Senders.isAlphanumeric(sender) && !Senders.isShortCode(sender)) return null
        val text = normalizeDigits(body)
        val (kind, words) = cues.firstOrNull { (_, words) -> words.any { it.containsMatchIn(text) } } ?: return null
        val day = Notices.dateBy(words, text, today, anywhere = kind == UpcomingKind.Due) ?: return null
        if (day.isBefore(today) || day.isAfter(today.plusDays(DAYS_AHEAD))) return null
        if (SmartClassifier.isOffer(text) || CodeExtractor.extract(sender, text) != null) return null
        if (kind == UpcomingKind.Ends && !yours.containsMatchIn(text)) return null
        val money = MoneyParser.parse(text)
        if (kind == UpcomingKind.Due && money.direction != null) return null
        return Upcoming(kind, day, money.amountMinor.takeIf { kind == UpcomingKind.Due })
    }

    /** Nine in the morning the day before [day], or on the day once that has passed; null when both have. */
    fun remindAt(
        day: LocalDate,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long? =
        listOf(day.minusDays(1), day)
            .map {
                it
                    .atTime(REMIND_HOUR, 0)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()
            }.firstOrNull { it > now }
}
