package io.github.saif64.bubble.schedule

import android.content.res.Resources
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.Repeat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Words for schedule labels, from resources: "Today", "Tomorrow", "Every %1$s", "Every day %1$s". */
data class ScheduleWords(
    val today: String,
    val tomorrow: String,
    val every: String,
    val everyDay: String,
)

/** When a scheduled text goes: "Tomorrow 8:00 AM", "Mon 9:30 AM", "4 Jan 9:30 AM", "Every Fri 6:00 PM". */
fun scheduleLabel(
    sendAt: Long,
    repeat: Repeat,
    words: ScheduleWords,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): String {
    val at = Instant.ofEpochMilli(sendAt).atZone(zone)
    val clock = at.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
    val weekday = at.format(DateTimeFormatter.ofPattern("EEE", locale))
    return when (repeat) {
        Repeat.Daily -> {
            words.everyDay.format(clock)
        }

        Repeat.Weekly -> {
            words.every.format("$weekday $clock")
        }

        Repeat.None -> {
            val days = ChronoUnit.DAYS.between(Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), at.toLocalDate())
            val day =
                when {
                    days <= 0 -> words.today
                    days == 1L -> words.tomorrow
                    days < 7 -> weekday
                    else -> at.format(DateTimeFormatter.ofPattern("d MMM", locale))
                }
            "$day $clock"
        }
    }
}

/** The words [scheduleLabel] needs; [lowercase] for mid-sentence use ("Sends tomorrow 8:00 AM"). */
fun scheduleWords(
    res: Resources,
    lowercase: Boolean = false,
) = ScheduleWords(
    today = res.getString(if (lowercase) R.string.schedule_today_lower else R.string.schedule_today),
    tomorrow = res.getString(if (lowercase) R.string.schedule_tomorrow_lower else R.string.schedule_tomorrow),
    every = res.getString(R.string.schedule_every),
    everyDay = res.getString(R.string.schedule_every_day),
)
