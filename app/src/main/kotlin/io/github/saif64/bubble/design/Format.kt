package io.github.saif64.bubble.design

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

// Building a formatter costs far more than using one, and lists format hundreds of times.
private val formatters = ConcurrentHashMap<Pair<String, Locale>, DateTimeFormatter>()

private fun pattern(
    pattern: String,
    locale: Locale,
) = formatters.getOrPut(pattern to locale) { DateTimeFormatter.ofPattern(pattern, locale) }

private fun shortTime(locale: Locale) =
    formatters.getOrPut("" to locale) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale) }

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
        days <= 0 -> time.format(shortTime(locale))
        days == 1L -> yesterday
        days < 7 -> time.format(pattern("EEE", locale))
        else -> time.format(pattern("d MMM", locale))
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
    val clock = time.format(shortTime(locale))
    val day =
        when {
            days <= 0 -> today
            days == 1L -> yesterday
            days < 7 -> time.format(pattern("EEE", locale))
            else -> time.format(pattern("d MMM", locale))
        }
    return "$day $clock"
}

/** Taka like the mockups: "৳2,500", "৳1,00,000", "৳12.50". Lakh grouping; poisha only when there are any. */
fun taka(minor: Long): String {
    val whole = (abs(minor) / 100).toString()
    val poisha = abs(minor) % 100
    val grouped =
        if (whole.length <= 3) {
            whole
        } else {
            whole
                .dropLast(3)
                .reversed()
                .chunked(2)
                .joinToString(",")
                .reversed() + "," + whole.takeLast(3)
        }
    val sign = if (minor < 0) "-" else ""
    return "$sign৳$grouped" + if (poisha > 0) "." + poisha.toString().padStart(2, '0') else ""
}

/** A Bangladeshi mobile number with its middle hidden, as on the profile: "+880 1••• ••• 456". Others are shown as they are. */
fun maskedNumber(address: String): String {
    val digits = address.filter(Char::isDigit)
    val local =
        when {
            digits.startsWith("880") -> "0" + digits.drop(3)
            digits.startsWith("0") -> digits
            else -> return address
        }
    if (local.length != 11) return address
    return "+880 ${local[1]}••• ••• ${local.takeLast(3)}"
}
