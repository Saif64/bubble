package io.github.saif64.bubble.schedule

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.Repeat
import io.github.saif64.bubble.design.BottomSheet
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.Group
import io.github.saif64.bubble.design.GroupRow
import io.github.saif64.bubble.design.PrimaryButton
import io.github.saif64.bubble.design.SectionHeader
import io.github.saif64.bubble.design.Segmented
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

/**
 * "Send later" (long-press send, spec §7): quick times or any date and time, and a repeat. Editing a scheduled text
 * adds Send now and Delete.
 */
@Composable
fun BoxScope.SendLaterSheet(
    state: SendLater,
    label: (Long) -> String,
    onChange: (SendLater) -> Unit,
    onPickCustom: () -> Unit,
    onSave: () -> Unit,
    onSendNow: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    times: List<Long> = quickTimes(),
) {
    BottomSheet(onDismiss, title = stringResource(if (state.editing != null) R.string.schedule_edit_title else R.string.schedule_title)) {
        Group(color = BubbleColors.Surface2) {
            times.forEach { t ->
                GroupRow(label(t), onClick = { onChange(state.copy(sendAt = t)) }, trailing = { if (state.sendAt == t) Check() })
            }
            val custom = state.sendAt?.takeIf { it !in times }
            GroupRow(
                stringResource(R.string.schedule_pick),
                onClick = onPickCustom,
                value = custom?.let(label),
                chevron = custom == null,
                last = true,
                trailing = { if (custom != null) Check() },
            )
        }
        SectionHeader(stringResource(R.string.schedule_repeat), top = 0.dp)
        val repeats = Repeat.entries
        Segmented(
            listOf(
                stringResource(R.string.schedule_never),
                stringResource(R.string.schedule_daily),
                stringResource(R.string.schedule_weekly),
            ),
            repeats.indexOf(state.repeat),
            { onChange(state.copy(repeat = repeats[it])) },
        )
        Spacer(Modifier.height(8.dp))
        PrimaryButton(
            stringResource(if (state.editing != null) R.string.schedule_save else R.string.schedule_action),
            { if (state.sendAt != null) onSave() },
            Modifier.padding(horizontal = 16.dp),
        )
        if (state.editing != null) {
            Spacer(Modifier.height(12.dp))
            Group(color = BubbleColors.Surface2) {
                GroupRow(stringResource(R.string.schedule_send_now), onClick = onSendNow)
                GroupRow(stringResource(R.string.schedule_delete), onClick = onDelete, color = BubbleColors.Destructive, last = true)
            }
        }
    }
}

@Composable
private fun Check() = Icon(painterResource(BubbleIcons.Check), null, tint = BubbleColors.Accent, modifier = Modifier.size(18.dp))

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
