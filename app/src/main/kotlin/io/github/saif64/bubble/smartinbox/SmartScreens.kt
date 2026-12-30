package io.github.saif64.bubble.smartinbox

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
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
import io.github.saif64.bubble.design.BubbleShapes
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.EmptyState
import io.github.saif64.bubble.design.FloatingCircleButton
import io.github.saif64.bubble.design.Note

/** One card of screen 7. [faded] once it's older than the deletion window. */
data class CodeCard(
    val threadId: Long,
    val id: Long,
    val code: String,
    /** "16216 · Login code · 8:30 AM". */
    val detail: String,
    val faded: Boolean = false,
)

/** One row of screen 8: "Cash In", "+৳2,500", "bKash · Today 9:12". */
data class MoneyRow(
    val threadId: Long,
    val id: Long,
    val title: String,
    val amount: String,
    val incoming: Boolean,
    val sender: String,
    val detail: String,
)

/** Screen 8's month card: "December so far", money in and out, and the share that came in. */
data class MoneyMonth(
    val label: String = "",
    val moneyIn: String = "৳0",
    val moneyOut: String = "৳0",
    val inShare: Float = 0f,
)

private val CodeText = BubbleType.Default.copy(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp)
internal val SmallText = BubbleType.Default.copy(fontSize = 12.sp)

// "In" and "Out" sit in their 14px parent's line box in the mockup (14 × Inter's 1.21 normal height).
private val LabelText = SmallText.copy(lineHeight = 16.94.sp)

/** The bar of screens 7 and 8: back on the left, the filter menu on the right. The pages Money opens have no filter. */
@Composable
internal fun SmartPage(
    title: String,
    onBack: () -> Unit,
    onFilter: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(BubbleColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        // The mockup's bar: 10dp down, 39dp tall; the 48dp touch targets overflow it.
        Row(
            Modifier.fillMaxWidth().padding(start = 9.dp, end = 9.dp, top = 10.dp).height(39.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FloatingCircleButton(BubbleIcons.Back, stringResource(R.string.chat_back), onBack, iconSize = 20.dp)
            if (onFilter != null) FloatingCircleButton(BubbleIcons.Filter, stringResource(R.string.inbox_filter), onFilter)
        }
        Text(
            title,
            style = BubbleType.LargeTitle,
            color = BubbleColors.TextPrimary,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp),
        )
        LazyColumn(Modifier.fillMaxSize(), content = content)
    }
}

/** A page's leading card, as on screen 8. */
@Composable
internal fun SmartCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            .fillMaxWidth()
            .clip(BubbleShapes.Card)
            .background(BubbleColors.Surface)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        content = content,
    )
}

/** Screen 7: every code in large digits with a Copy button; older ones fade. */
@Composable
fun CodesScreen(
    cards: List<CodeCard>,
    note: String,
    onCopy: (CodeCard) -> Unit,
    onOpen: (Long) -> Unit,
    onBack: () -> Unit,
    onFilter: () -> Unit,
) {
    val emptyTitle = stringResource(R.string.codes_empty_title)
    val emptyBody = stringResource(R.string.codes_empty_body)
    SmartPage(stringResource(R.string.filter_codes), onBack, onFilter) {
        if (cards.isEmpty()) item(key = "empty") { EmptyState(BubbleIcons.Key, emptyTitle, emptyBody) }
        items(cards, key = { it.id }) { card ->
            Column(
                Modifier
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                    .fillMaxWidth()
                    .alpha(if (card.faded) 0.55f else 1f)
                    .clip(BubbleShapes.Card)
                    .background(BubbleColors.Surface)
                    .clickable { onOpen(card.threadId) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(spacedCode(card.code), style = CodeText, color = BubbleColors.TextPrimary, modifier = Modifier.weight(1f))
                    val copy = stringResource(R.string.menu_copy)
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (card.faded) BubbleColors.Surface3 else BubbleColors.Accent)
                            .clickable(role = Role.Button, onClickLabel = copy) { onCopy(card) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val ink = if (card.faded) BubbleColors.TextSoft else BubbleColors.OnAccent
                        Icon(painterResource(BubbleIcons.Copy), null, tint = ink, modifier = Modifier.size(14.dp))
                        Text(copy, style = BubbleType.Default.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold), color = ink)
                    }
                }
                Text(card.detail, style = SmallText, color = BubbleColors.TextSecondary, modifier = Modifier.padding(top = 4.dp))
            }
        }
        item(key = "note") { Note(note, Modifier.padding(top = 4.dp)) }
    }
}

/** Screen 8: this month's money in and out, then each money text. */
@Composable
fun MoneyScreen(
    month: MoneyMonth,
    rows: List<MoneyRow>,
    onOpen: (Long) -> Unit,
    onBack: () -> Unit,
    onFilter: () -> Unit,
) {
    SmartPage(stringResource(R.string.filter_money), onBack, onFilter) {
        item(key = "month") {
            SmartCard {
                Text(month.label, style = SmallText, color = BubbleColors.TextSecondary)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(stringResource(R.string.money_in), style = LabelText, color = BubbleColors.TextSecondary)
                        Text(
                            month.moneyIn,
                            style = BubbleType.Default.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                            color = BubbleColors.MoneyIn,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(stringResource(R.string.money_out), style = LabelText, color = BubbleColors.TextSecondary)
                        Text(
                            month.moneyOut,
                            style = BubbleType.Default.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                            color = BubbleColors.TextPrimary,
                        )
                    }
                }
                Box(
                    Modifier
                        .padding(
                            top = 8.dp,
                        ).fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(BubbleColors.Surface3),
                ) {
                    Box(Modifier.fillMaxWidth(month.inShare).height(6.dp).background(BubbleColors.MoneyIn))
                }
            }
        }
        items(rows, key = { it.id }) { MoneyTextRow(it, onOpen) }
        item(key = "note") { Note(stringResource(R.string.money_note), Modifier.padding(top = 8.dp)) }
    }
}

/** One money text: a tap opens its chat. A long title gives way to the amount. */
@Composable
internal fun MoneyTextRow(
    row: MoneyRow,
    onOpen: (Long) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(row.threadId) }.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(row.sender, null, 40.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    row.title,
                    style = BubbleType.RowName,
                    color = BubbleColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    row.amount,
                    style = BubbleType.Default.copy(fontWeight = FontWeight.Bold),
                    color = if (row.incoming) BubbleColors.MoneyIn else BubbleColors.TextPrimary,
                )
            }
            Text(
                row.detail,
                style = BubbleType.Preview,
                color = BubbleColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            HorizontalDivider(thickness = Dp.Hairline, color = BubbleColors.Separator)
        }
    }
}
