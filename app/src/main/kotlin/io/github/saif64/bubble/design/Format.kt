package io.github.saif64.bubble.design

import java.time.Instant
import java.time.LocalDate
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
    val days = ChronoUnit.DAYS.between(time.toLocalDate(), LocalDate.ofInstant(Instant.ofEpochMilli(now), zone))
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
