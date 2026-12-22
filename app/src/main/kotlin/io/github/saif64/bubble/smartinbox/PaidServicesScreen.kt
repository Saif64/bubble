package io.github.saif64.bubble.smartinbox

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.EmptyState
import io.github.saif64.bubble.design.Note
import io.github.saif64.bubble.smart.ChargePeriod

/** Keeps "12 Dec" on one line. */
private const val NO_BREAK = '\u00A0'

/** What to send, and where, to stop a service. */
data class StopText(
    val number: String,
    val text: String,
)

/** One service that charges (v2.8), already formatted for display. */
data class PaidServiceRow(
    val threadId: Long,
    val id: Long,
    val sender: String,
    /** The service, or the sender when the text names none. */
    val name: String,
    val cost: String?,
    val period: ChargePeriod?,
    /** When its newest text came. */
    val date: String,
    /** Null when the text gives no safe way to stop it by SMS. */
    val stop: StopText?,
)

/** The services that charge again and again: a tap opens the chat, Stop opens a new message. [rows] is null until they are read. */
@Composable
fun PaidServicesScreen(
    rows: List<PaidServiceRow>?,
    onOpen: (Long) -> Unit,
    onStop: (StopText) -> Unit,
    onBack: () -> Unit,
) {
    val emptyTitle = stringResource(R.string.paid_empty_title)
    val emptyBody = stringResource(R.string.paid_empty_body)
    SmartPage(stringResource(R.string.paid_title), onBack) {
        if (rows == null) return@SmartPage
        if (rows.isEmpty()) item(key = "empty") { EmptyState(BubbleIcons.Updates, emptyTitle, emptyBody) }
        items(rows, key = { it.id }) { ServiceRow(it, onOpen, onStop) }
        item(key = "note") { Note(stringResource(R.string.paid_note), Modifier.padding(top = 8.dp).navigationBarsPadding()) }
    }
}

@Composable
private fun ServiceRow(
    row: PaidServiceRow,
    onOpen: (Long) -> Unit,
    onStop: (StopText) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(row.threadId) }.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(row.sender, null, 40.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).padding(bottom = 8.dp)) {
                    Text(
                        row.name,
                        style = BubbleType.RowName,
                        color = BubbleColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(costOf(row), row.date.replace(' ', NO_BREAK)).joinToString(" · "),
                        style = BubbleType.Preview,
                        color = BubbleColors.TextSecondary,
                        // Large text on a narrow phone needs a second line for the date.
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (row.stop != null) StopButton(row.name) { onStop(row.stop) }
            }
            HorizontalDivider(thickness = Dp.Hairline, color = BubbleColors.Separator)
        }
    }
}

@Composable
private fun StopButton(
    service: String,
    onClick: () -> Unit,
) {
    Text(
        stringResource(R.string.paid_stop),
        style = BubbleType.Default.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
        color = BubbleColors.OnAccent,
        maxLines = 1,
        modifier =
            Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(14.dp))
                .background(BubbleColors.Accent)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.paid_stop_service, service), onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun costOf(row: PaidServiceRow): String? =
    row.cost?.let {
        when (row.period) {
            ChargePeriod.Day -> stringResource(R.string.paid_per_day, it)
            ChargePeriod.Week -> stringResource(R.string.paid_per_week, it)
            ChargePeriod.Month -> stringResource(R.string.paid_per_month, it)
            null -> it
        }
    }
