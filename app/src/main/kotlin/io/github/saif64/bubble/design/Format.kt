package io.github.saif64.bubble.design

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Inbox timestamps like the mockups: "9:12", "Yesterday", "Mon", "4 Dec". */
fun listTime(
    millis: Long,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
    yesterday: String = "Yesterday",
): String {
    val time = Instant.ofEpochMilli(millis).atZone(zone)
    val days = ChronoUnit.DAYS.between(time.toLocalDate(), Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
    return when {
        days <= 0 -> time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
        days == 1L -> yesterday
        days < 7 -> time.format(DateTimeFormatter.ofPattern("EEE", locale))
        else -> time.format(DateTimeFormatter.ofPattern("d MMM", locale))
    }
}

/** First letter for an avatar, "#" for numbers and short codes. */
fun initialOf(title: String): String =
    title
        .trim()
        .firstOrNull()
        ?.takeIf { it.isLetter() }
        ?.uppercase() ?: "#"

/** Chat date stamps like the mockups: "Today 8:47 PM", "Yesterday 6:10 PM", "Mon 9:30 AM", "4 Dec 9:30 AM". */
fun chatStamp(
    millis: Long,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
    today: String = "Today",
    yesterday: String = "Yesterday",
): String {
    val time = Instant.ofEpochMilli(millis).atZone(zone)
    val days = ChronoUnit.DAYS.between(time.toLocalDate(), Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
    val clock = time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
    val day =
        when {
            days <= 0 -> today
            days == 1L -> yesterday
            days < 7 -> time.format(DateTimeFormatter.ofPattern("EEE", locale))
            else -> time.format(DateTimeFormatter.ofPattern("d MMM", locale))
        }
    return "$day $clock"
}
