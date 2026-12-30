package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask
import java.time.LocalDate
import java.time.ZoneId

/** What happens on the day: something to pay, something that ends, or a journey. In the order of `coming_up.rs`. */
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

    /** Null when nothing in the text is coming up. The rules are in `coming_up.rs`. */
    fun read(
        sender: String,
        body: String,
        today: LocalDate,
    ): Upcoming? =
        ask(Call.ComingUp, sender, body, today.toEpochDay(), DAYS_AHEAD) {
            int()?.let { kind -> Upcoming(UpcomingKind.entries[kind], LocalDate.ofEpochDay(long() ?: 0), long()) }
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
