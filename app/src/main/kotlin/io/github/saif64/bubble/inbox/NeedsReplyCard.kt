package io.github.saif64.bubble.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.squashClickable

/** For you shows this many; the older ones move up as these are answered or ticked off. */
internal const val QUESTIONS_SHOWN = 3

/** One line of Needs a reply: a person's question, already formatted for display. */
data class QuestionRow(
    /** The chat a tap opens. */
    val threadId: Long,
    val name: String,
    val photoUri: String?,
    val question: String,
    /** "9:12", "Yest." */
    val time: String,
    /** When the question came. A later one from the same person shows again after a tick. */
    val date: Long,
) {
    /** What the tick stores. */
    val key: String get() = "$threadId:$date"
}

/** Questions the user has read and not answered, newest first (v2.8). A tap opens the chat; the tick takes one off. */
@Composable
internal fun NeedsReplyCard(
    rows: List<QuestionRow>,
    onEvent: (InboxEvent) -> Unit,
) {
    TitledCard(stringResource(R.string.needs_reply_title)) {
        rows.forEach { row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .squashClickable(Modifier) { onEvent(InboxEvent.Open(row.threadId)) }
                    .padding(start = 16.pt, end = 10.pt, top = 5.pt, bottom = 5.pt),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.pt),
            ) {
                Avatar(row.name, row.photoUri, 44.pt)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.pt)) {
                        Text(
                            row.name,
                            style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.SemiBold),
                            color = BubbleColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(row.time, style = BubbleType.Default.copy(fontSize = 12.ptSp), color = BubbleColors.TextTertiary, maxLines = 1)
                    }
                    Text(
                        row.question,
                        style = BubbleType.Default.copy(fontSize = 13.ptSp),
                        color = BubbleColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Tick { onEvent(InboxEvent.ReplyDone(row)) }
            }
        }
    }
}

@Composable
private fun Tick(onClick: () -> Unit) {
    // The circle is 36; the target is 48dp on the narrowest phones, where everything is drawn smaller.
    Box(
        Modifier.size(52.pt).squashClickable(Modifier.clip(CircleShape), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(36.pt).background(BubbleColors.ChipFill, CircleShape), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(BubbleIcons.Check),
                stringResource(R.string.needs_reply_done),
                tint = BubbleColors.TextPrimary,
                modifier = Modifier.size(17.pt),
            )
        }
    }
}
