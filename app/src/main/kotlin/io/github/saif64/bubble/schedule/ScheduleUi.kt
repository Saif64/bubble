package io.github.saif64.bubble.schedule

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.Repeat

/** The words [scheduleLabel] needs; [lowercase] for mid-sentence use ("Sends tomorrow 8:00 AM"). */
@Composable
fun rememberScheduleWords(lowercase: Boolean = false) =
    ScheduleWords(
        today = stringResource(if (lowercase) R.string.schedule_today_lower else R.string.schedule_today),
        tomorrow = stringResource(if (lowercase) R.string.schedule_tomorrow_lower else R.string.schedule_tomorrow),
        every = stringResource(R.string.schedule_every),
        everyDay = stringResource(R.string.schedule_every_day),
    )

/** The Send later sheet with its pickers. Every action closes it; [onChange] with null means dismissed. */
@Composable
fun BoxScope.SendLaterOverlay(
    later: SendLater,
    onChange: (SendLater?) -> Unit,
    onSave: (SendLater) -> Unit,
    onSendNow: (Long) -> Unit = {},
    onDelete: (Long) -> Unit = {},
) {
    val context = LocalContext.current
    val words = rememberScheduleWords()

    fun finish(action: () -> Unit) {
        action()
        onChange(null)
    }
    SendLaterSheet(
        later,
        label = { scheduleLabel(it, Repeat.None, words) },
        onChange = onChange,
        onPickCustom = {
            val from = later.sendAt ?: (System.currentTimeMillis() + HOUR_MS)
            // A time already past would send at once, so it isn't accepted.
            pickDateTime(context, from) { if (it > System.currentTimeMillis()) onChange(later.copy(sendAt = it)) }
        },
        onSave = { finish { onSave(later) } },
        onSendNow = { finish { later.editing?.let(onSendNow) } },
        onDelete = { finish { later.editing?.let(onDelete) } },
        onDismiss = { onChange(null) },
    )
}

private const val HOUR_MS = 3_600_000L
