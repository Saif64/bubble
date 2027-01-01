package io.github.saif64.bubble.schedule

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import android.widget.Toast
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.Repeat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** What the Send later sheet has chosen. [editing] is the scheduled text being changed, if any. */
data class SendLater(
    val sendAt: Long? = null,
    val repeat: Repeat = Repeat.None,
    val editing: Long? = null,
)

/** Quick times for the sheet: tonight at 8 (while it's still before 8), tomorrow at 8 and at 6. */
fun quickTimes(
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): List<Long> {
    val midnight =
        Instant
            .ofEpochMilli(now)
            .atZone(zone)
            .toLocalDate()
            .atStartOfDay(zone)

    fun at(
        days: Long,
        hour: Long,
    ) = midnight
        .plusDays(days)
        .plusHours(hour)
        .toInstant()
        .toEpochMilli()
    return listOfNotNull(at(0, 20).takeIf { it > now }, at(1, 8), at(1, 18))
}

/** Android's own date then time pickers, starting from [from]; reports the chosen moment, which is always ahead. */
fun pickDateTime(
    context: Context,
    from: Long,
    onPicked: (Long) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(from).atZone(zone)
    pickDate(context, start.toLocalDate(), first = LocalDate.now(zone)) { day ->
        TimePickerDialog(context, { _, h, min ->
            val at = ZonedDateTime.of(day, LocalTime.of(h, min), zone).toInstant().toEpochMilli()
            if (at > System.currentTimeMillis()) {
                onPicked(at)
            } else {
                // Earlier today: it would go out at once, so say why nothing was set.
                Toast.makeText(context, R.string.schedule_past, Toast.LENGTH_LONG).show()
            }
        }, start.hour, start.minute, DateFormat.is24HourFormat(context)).show()
    }
}

/** Android's own date picker, starting from [day]; days before [first] or after [last] can't be chosen. */
fun pickDate(
    context: Context,
    day: LocalDate,
    first: LocalDate? = null,
    last: LocalDate? = null,
    onPicked: (LocalDate) -> Unit,
) {
    fun millis(date: LocalDate) = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    DatePickerDialog(context, { _, y, m, d -> onPicked(LocalDate.of(y, m + 1, d)) }, day.year, day.monthValue - 1, day.dayOfMonth)
        .apply {
            first?.let { datePicker.minDate = millis(it) }
            last?.let { datePicker.maxDate = millis(it) }
        }.show()
}
