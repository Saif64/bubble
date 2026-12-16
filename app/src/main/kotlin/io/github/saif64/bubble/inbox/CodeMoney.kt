package io.github.saif64.bubble.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.Display
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.squashClickable
import io.github.saif64.bubble.smart.ReceiptParser
import io.github.saif64.bubble.smartinbox.spacedCode
import java.util.Locale

/** The newest payment, for the money tile beside the code. */
data class MoneyTile(
    val threadId: Long,
    val sender: String,
    val time: String,
    /** Signed, as the row shows it: "+৳2,500". */
    val amount: String,
    val incoming: Boolean,
    /** "৳8,140", when the text says it. */
    val balance: String?,
)

/** The newest payment in the Money section, with the balance its text gives. */
internal fun moneyTile(home: Home): MoneyTile? {
    val row =
        home.sections
            .firstOrNull { it.section == HomeSection.Banking }
            ?.rows
            ?.firstOrNull { it.amount.isNotEmpty() } ?: return null
    val balance = ReceiptParser.parse(row.item.snippet).balanceMinor?.let { "৳" + String.format(Locale.US, "%,d", it / 100) }
    return MoneyTile(row.item.threadId, row.item.title, row.item.time, row.amount, row.incoming, balance)
}

private val TileShape = RoundedCornerShape(20.pt)

/**
 * The 16 Dec 2026 Inbox board's pair of tiles under the stack: the lime code with Copy, and the newest payment with
 * the balance. Either can stand alone; with neither the row is gone.
 */
@Composable
internal fun CodeMoneyRow(
    ticket: CodeTicketState?,
    money: MoneyTile?,
    onEvent: (InboxEvent) -> Unit,
) {
    if (ticket == null && money == null) return
    Row(
        Modifier.padding(start = 20.pt, end = 20.pt, top = 14.pt).height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.pt),
    ) {
        if (ticket != null) CodeTile(ticket, onEvent, Modifier.weight(1f).fillMaxHeight())
        if (money != null) MoneyTileView(money, onEvent, Modifier.weight(1f).fillMaxHeight())
        // One tile keeps its half, as on the board.
        if (ticket == null || money == null) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun CodeTile(
    ticket: CodeTicketState,
    onEvent: (InboxEvent) -> Unit,
    modifier: Modifier,
) {
    val ink = BubbleColors.OnHighlight
    Column(
        modifier
            .squashClickable(
                Modifier.clip(TileShape).background(BubbleColors.Highlight),
                onClickLabel = stringResource(R.string.code_open),
            ) { onEvent(InboxEvent.Open(ticket.threadId)) }
            .padding(horizontal = 14.pt, vertical = 12.pt),
    ) {
        Text(
            stringResource(R.string.inbox_code_from, ticket.sender),
            style = BubbleType.Default.copy(fontSize = 12.ptSp, fontWeight = FontWeight.SemiBold),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            spacedCode(ticket.code),
            style =
                BubbleType.Default.copy(
                    fontFamily = Display,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 28.ptSp,
                    letterSpacing = 2.ptSp,
                    fontFeatureSettings = "tnum",
                ),
            color = ink,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            stringResource(if (ticket.copied) R.string.code_delete else R.string.inbox_copy),
            style = BubbleType.Default.copy(fontSize = 12.ptSp, fontWeight = FontWeight.Bold),
            color = BubbleColors.OnInk,
            maxLines = 1,
            modifier =
                Modifier
                    .padding(top = 4.pt)
                    .squashClickable(
                        Modifier
                            .height(30.pt)
                            .clip(CircleShape)
                            .background(if (ticket.copied) BubbleColors.Destructive else BubbleColors.Ink),
                    ) {
                        onEvent(if (ticket.copied) InboxEvent.DeleteCode(ticket.id) else InboxEvent.CopyCode(ticket.id, ticket.code))
                    }.wrapContentHeight()
                    .padding(horizontal = 12.pt),
        )
    }
}

@Composable
private fun MoneyTileView(
    money: MoneyTile,
    onEvent: (InboxEvent) -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier
            .squashClickable(
                Modifier
                    .clip(TileShape)
                    .background(BubbleColors.Surface)
                    .border(1.pt, BubbleColors.Border, TileShape),
            ) { onEvent(InboxEvent.Open(money.threadId)) }
            .padding(horizontal = 14.pt, vertical = 12.pt),
    ) {
        Text(
            stringResource(R.string.inbox_money_from, money.sender, money.time),
            style = BubbleType.Default.copy(fontSize = 12.ptSp, fontWeight = FontWeight.SemiBold),
            color = BubbleColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            money.amount,
            style = BubbleType.Default.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 28.ptSp),
            color = if (money.incoming) BubbleColors.MoneyIn else BubbleColors.TextPrimary,
            maxLines = 1,
            softWrap = false,
        )
        val kind = stringResource(if (money.incoming) R.string.inbox_money_cash_in else R.string.inbox_money_cash_out)
        Text(
            if (money.balance != null) stringResource(R.string.inbox_money_balance, kind, money.balance) else kind,
            style = BubbleType.Default.copy(fontSize = 12.ptSp),
            color = BubbleColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.pt),
        )
    }
}
