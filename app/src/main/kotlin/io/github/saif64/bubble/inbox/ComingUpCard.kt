package io.github.saif64.bubble.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.Repeat
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.squashClickable
import io.github.saif64.bubble.schedule.rememberScheduleWords
import io.github.saif64.bubble.schedule.scheduleLabel
import io.github.saif64.bubble.smart.UpcomingKind
import java.time.LocalDate

/** For you shows this many; the later ones move up as days pass. */
internal const val COMING_UP_SHOWN = 4

/** One line of Coming up: a day a text names, already formatted for display. */
data class ComingUpRow(
    /** The texts it is read from, newest first; a reminder goes on the newest. */
    val messageIds: List<Long>,
    /** The chat a tap opens. */
    val threadId: Long,
    val sender: String,
    val kind: UpcomingKind,
    /** "Thu" and "24". */
    val weekday: String,
    val date: String,
    /** Days from today, 0 for today. */
    val days: Int,
    /** "৳2,340", when there is something to pay. */
    val amount: String? = null,
    /** The day the bell reminds of; null once it is too late to remind. */
    val remindOf: LocalDate? = null,
    /** When a reminder on one of these texts will ring, set here or in the chat. */
    val reminder: Long? = null,
)

/** Bills, endings and journeys the texts name, soonest first (v2.6). A tap opens the text's chat; the bell reminds. */
@Composable
internal fun ComingUpCard(
    rows: List<ComingUpRow>,
    onEvent: (InboxEvent) -> Unit,
) {
    TitledCard(stringResource(R.string.coming_up_title)) {
        rows.forEach { row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .squashClickable(Modifier) { onEvent(InboxEvent.Open(row.threadId)) }
                    .padding(start = 16.pt, end = 10.pt, top = 5.pt, bottom = 5.pt),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.pt),
            ) {
                Day(row)
                Column(Modifier.weight(1f)) {
                    Text(
                        row.sender,
                        style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.SemiBold),
                        color = BubbleColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        detail(row),
                        style = BubbleType.Default.copy(fontSize = 12.ptSp),
                        color = BubbleColors.TextTertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (row.remindOf != null || row.reminder != null) Bell(row, onEvent)
            }
        }
    }
}

/** The day as a calendar leaf; today and tomorrow stand out. */
@Composable
private fun Day(row: ComingUpRow) {
    val soon = row.days <= 1
    val ink = if (soon) BubbleColors.OnAccent else BubbleColors.TextPrimary
    Column(
        Modifier
            .width(44.pt)
            .clip(RoundedCornerShape(14.pt))
            .background(if (soon) BubbleColors.Accent else BubbleColors.ChipFill)
            .padding(vertical = 5.pt),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(row.weekday, style = BubbleType.Default.copy(fontSize = 11.ptSp, fontWeight = FontWeight.SemiBold), color = ink, maxLines = 1)
        Text(row.date, style = BubbleType.Default.copy(fontSize = 17.ptSp, fontWeight = FontWeight.Bold), color = ink, maxLines = 1)
    }
}

/**
 * "Due in 4 days · ৳2,340", and when its reminder rings: "… · Reminder Wed 9:00 AM". The amount is here rather than
 * beside the name, so a long name keeps its room.
 */
@Composable
private fun detail(row: ComingUpRow): String {
    val words = rememberScheduleWords(lowercase = true)
    val day =
        when (row.days) {
            0 -> words.today
            1 -> words.tomorrow
            else -> pluralStringResource(R.plurals.coming_up_days, row.days, row.days)
        }
    val line =
        stringResource(
            when (row.kind) {
                UpcomingKind.Due -> R.string.coming_up_due
                UpcomingKind.Ends -> R.string.coming_up_ends
                UpcomingKind.Trip -> R.string.coming_up_trip
            },
            day,
        )
    val reminder = row.reminder?.let { stringResource(R.string.coming_up_reminder, scheduleLabel(it, Repeat.None, words)) }
    return listOfNotNull(line, row.amount, reminder).joinToString(" · ")
}

@Composable
private fun Bell(
    row: ComingUpRow,
    onEvent: (InboxEvent) -> Unit,
) {
    val on = row.reminder != null
    // The circle is 36; the target is 48dp on a phone 360dp wide, and more on a wider one.
    Box(
        Modifier.size(52.pt).squashClickable(Modifier.clip(CircleShape)) { onEvent(InboxEvent.ToggleReminder(row)) },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(36.pt).background(if (on) BubbleColors.Accent else BubbleColors.ChipFill, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(BubbleIcons.Bell),
                stringResource(if (on) R.string.menu_remind_cancel else R.string.menu_remind),
                tint = if (on) BubbleColors.OnAccent else BubbleColors.TextPrimary,
                modifier = Modifier.size(17.pt),
            )
        }
    }
}
