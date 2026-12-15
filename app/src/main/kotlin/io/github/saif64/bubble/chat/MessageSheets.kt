package io.github.saif64.bubble.chat

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.Repeat
import io.github.saif64.bubble.design.BottomSheet
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.Group
import io.github.saif64.bubble.design.GroupRow
import io.github.saif64.bubble.schedule.pickDateTime
import io.github.saif64.bubble.schedule.quickTimes
import io.github.saif64.bubble.schedule.rememberScheduleWords
import io.github.saif64.bubble.schedule.scheduleLabel

/** The message as selectable text: press and hold to copy a part of it, like a TrxID or an address. */
@Composable
internal fun BoxScope.SelectTextSheet(
    text: String,
    onDismiss: () -> Unit,
) {
    BottomSheet(onDismiss, title = stringResource(R.string.menu_select_text)) {
        SelectionContainer(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            Text(
                text,
                style = BubbleType.Default.copy(fontSize = 16.sp, lineHeight = 23.sp),
                color = BubbleColors.TextPrimary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
    }
}

/** When to bring a message back: tonight, tomorrow morning or evening, or a picked time. */
@Composable
internal fun BoxScope.RemindSheet(
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit,
) {
    val context = LocalContext.current
    val words = rememberScheduleWords()
    BottomSheet(onDismiss, title = stringResource(R.string.menu_remind)) {
        Group(Modifier.padding(horizontal = 12.dp)) {
            quickTimes().forEach { at -> TimeRow(scheduleLabel(at, Repeat.None, words), BubbleIcons.Clock) { onPick(at) } }
            TimeRow(stringResource(R.string.remind_pick), BubbleIcons.Scheduled, last = true) {
                // A time already past would remind at once, so it isn't accepted.
                pickDateTime(context, System.currentTimeMillis() + HOUR_MS) { if (it > System.currentTimeMillis()) onPick(it) }
            }
        }
    }
}

@Composable
private fun TimeRow(
    title: String,
    icon: Int,
    last: Boolean = false,
    onClick: () -> Unit,
) {
    GroupRow(
        title,
        onClick = onClick,
        last = last,
        leading = { Icon(painterResource(icon), null, tint = BubbleColors.Accent, modifier = Modifier.size(18.dp)) },
    )
}

private const val HOUR_MS = 3_600_000L
