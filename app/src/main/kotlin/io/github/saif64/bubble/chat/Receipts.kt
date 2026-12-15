package io.github.saif64.bubble.chat

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.Display
import io.github.saif64.bubble.design.MessageBubble
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.squashClickable
import io.github.saif64.bubble.smart.maskParty
import kotlinx.coroutines.flow.filter

/** One money text as a receipt, already formatted. Empty fields are left out. */
data class ReceiptItem(
    val id: Long,
    /** "Cash In"; empty when the text doesn't say. */
    val title: String,
    val time: String,
    /** Signed; empty when no amount could be read, so the text is shown instead. */
    val amount: String,
    /** Null when the text doesn't say which way the money went. */
    val incoming: Boolean?,
    val fee: String = "",
    val balance: String = "",
    val trxId: String = "",
    val party: String = "",
    val text: String,
)

/** "Receipts | Original SMS", its thumb sliding on the expressive spring. */
@Composable
internal fun ReceiptTabs(
    receipts: Boolean,
    onPick: (Boolean) -> Unit,
) {
    val labels = listOf(stringResource(R.string.receipts_tab), stringResource(R.string.receipts_original))
    BoxWithConstraints(
        Modifier
            .padding(start = 16.pt, end = 16.pt, bottom = 10.pt)
            .fillMaxWidth()
            .clip(CircleShape)
            .background(BubbleColors.Surface)
            .border(1.pt, BubbleColors.Border, CircleShape)
            .padding(3.pt),
    ) {
        val half = maxWidth / 2
        val x by animateDpAsState(if (receipts) 0.dp else half, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "tab")
        Box(
            Modifier
                .offset(x = x)
                .width(half)
                .height(40.pt)
                .background(BubbleColors.Ink, CircleShape),
        )
        Row(Modifier.fillMaxWidth().height(40.pt)) {
            labels.forEachIndexed { i, label ->
                val on = (i == 0) == receipts
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(role = Role.Tab) { onPick(i == 0) }
                        .semantics { selected = on },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = BubbleType.Default.copy(fontSize = 14.ptSp, fontWeight = FontWeight.SemiBold),
                        color = if (on) BubbleColors.OnInk else BubbleColors.TextSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** A money sender's texts as receipts, newest first: the latest in full, older ones as rows. */
@Composable
internal fun ReceiptList(
    receipts: List<ReceiptItem>,
    padding: PaddingValues,
    onCopy: (String) -> Unit,
    onOriginal: () -> Unit,
    modifier: Modifier = Modifier,
    onOlder: () -> Unit = {},
) {
    val list = rememberLazyListState()
    LaunchedEffect(list) {
        snapshotFlow {
            val last =
                list.layoutInfo.visibleItemsInfo
                    .lastOrNull()
                    ?.index ?: 0
            list.isScrollInProgress && last > list.layoutInfo.totalItemsCount - NEAR_END
        }.filter { it }.collect { onOlder() }
    }
    LazyColumn(modifier.fillMaxSize(), state = list, contentPadding = padding) {
        itemsIndexed(receipts, key = { _, r -> r.id }) { i, receipt ->
            Box(Modifier.padding(horizontal = 16.pt)) {
                when {
                    receipt.amount.isEmpty() -> {
                        Box(Modifier.padding(vertical = 6.pt)) { MessageBubble(receipt.text, outgoing = false) }
                    }

                    i == 0 -> {
                        FullReceipt(receipt, onCopy, onOriginal)
                    }

                    else -> {
                        // Texts without an amount break the card, so its ends are rounded around them.
                        ReceiptRow(
                            receipt,
                            first = i == 1 || receipts[i - 1].amount.isEmpty(),
                            last = receipts.getOrNull(i + 1)?.amount.isNullOrEmpty(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun title(receipt: ReceiptItem) =
    receipt.title.ifEmpty {
        stringResource(
            when (receipt.incoming) {
                true -> R.string.money_received
                false -> R.string.money_paid
                null -> R.string.money_notice
            },
        )
    }

@Composable
private fun DirectionTile(
    incoming: Boolean?,
    size: Dp,
) {
    val tint = if (incoming == true) BubbleColors.MoneyIn else BubbleColors.TextPrimary
    Box(
        Modifier.size(size).clip(RoundedCornerShape(14.pt)).background(tint.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(
                when (incoming) {
                    true -> BubbleIcons.MoneyIn
                    false -> BubbleIcons.MoneyOut
                    null -> BubbleIcons.Money
                },
            ),
            null,
            tint = tint,
            modifier = Modifier.size(20.pt),
        )
    }
}

@Composable
private fun FullReceipt(
    receipt: ReceiptItem,
    onCopy: (String) -> Unit,
    onOriginal: () -> Unit,
) {
    var copied by rememberSaveable(receipt.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.pt)
    Column(
        Modifier
            .padding(top = 4.pt, bottom = 16.pt)
            .fillMaxWidth()
            .clip(shape)
            .background(BubbleColors.Surface)
            .border(1.pt, BubbleColors.Border, shape)
            .padding(18.pt),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.pt)) {
            DirectionTile(receipt.incoming, 44.pt)
            Column {
                Text(
                    title(receipt),
                    style = BubbleType.Default.copy(fontSize = 16.ptSp, fontWeight = FontWeight.Bold),
                    color = BubbleColors.TextPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                Text(receipt.time, style = BubbleType.Default.copy(fontSize = 13.ptSp), color = BubbleColors.TextSecondary)
            }
        }
        Text(
            receipt.amount,
            style =
                BubbleType.Default.copy(
                    fontFamily = Display,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 42.ptSp,
                    fontFeatureSettings = "tnum",
                ),
            color = if (receipt.incoming == true) BubbleColors.MoneyIn else BubbleColors.TextPrimary,
            modifier = Modifier.padding(top = 14.pt),
        )
        Perforation()
        val fields =
            listOfNotNull(
                receipt.party.takeIf { it.isNotEmpty() }?.let {
                    stringResource(if (receipt.incoming == true) R.string.receipt_from else R.string.receipt_to) to maskParty(it)
                },
                receipt.fee.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.receipt_fee) to it },
                receipt.balance.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.receipt_balance) to it },
                receipt.trxId.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.receipt_trx) to it },
            )
        val trx = stringResource(R.string.receipt_trx)
        fields.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().padding(bottom = 12.pt), horizontalArrangement = Arrangement.spacedBy(16.pt)) {
                pair.forEach { (label, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(label, style = BubbleType.Default.copy(fontSize = 12.ptSp), color = BubbleColors.TextTertiary)
                        Text(
                            value,
                            style =
                                BubbleType.Default.copy(
                                    fontSize = 14.ptSp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                    fontFamily = if (label == trx) FontFamily.Monospace else BubbleType.Default.fontFamily,
                                ),
                            color = BubbleColors.TextPrimary,
                            modifier = Modifier.padding(top = 3.pt),
                        )
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.pt)) {
            if (receipt.trxId.isNotEmpty()) {
                ReceiptButton(
                    stringResource(if (copied) R.string.receipt_copied else R.string.receipt_copy_trx),
                    filled = true,
                    Modifier.weight(1f),
                ) {
                    copied = true
                    onCopy(receipt.trxId)
                }
            }
            ReceiptButton(stringResource(R.string.receipt_see_sms), filled = false, Modifier.weight(1f), onOriginal)
        }
    }
}

@Composable
private fun ReceiptButton(
    label: String,
    filled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val surface =
        if (filled) {
            Modifier.clip(CircleShape).background(BubbleColors.Ink)
        } else {
            Modifier.clip(CircleShape).border(1.pt, BubbleColors.Border, CircleShape)
        }
    Box(modifier.squashClickable(surface, onClick = onClick).heightIn(min = 44.pt), contentAlignment = Alignment.Center) {
        Text(
            label,
            style = BubbleType.Default.copy(fontSize = 14.ptSp, fontWeight = FontWeight.SemiBold),
            color = if (filled) BubbleColors.OnInk else BubbleColors.TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** The torn edge between the amount and the details, with a notch on each side of the card. */
@Composable
private fun Perforation() {
    val line = BubbleColors.Border
    val hole = BubbleColors.Background
    Canvas(Modifier.padding(vertical = 16.pt).fillMaxWidth().height(2.pt)) {
        val y = size.height / 2
        val pad = 18.pt.toPx()
        drawLine(
            line,
            Offset(0f, y),
            Offset(size.width, y),
            strokeWidth = size.height,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(size.height * 4, size.height * 3)),
        )
        drawCircle(hole, 10.pt.toPx(), Offset(-pad, y))
        drawCircle(hole, 10.pt.toPx(), Offset(size.width + pad, y))
    }
}

/** One older receipt: a row in the card under the latest. */
@Composable
private fun ReceiptRow(
    receipt: ReceiptItem,
    first: Boolean,
    last: Boolean,
) {
    val top = if (first) 24.pt else 0.dp
    val bottom = if (last) 24.pt else 0.dp
    Column(
        Modifier
            .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
            .background(BubbleColors.Surface),
    ) {
        if (!first) HorizontalDivider(thickness = 1.pt, color = BubbleColors.Separator)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.pt, vertical = 12.pt),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.pt),
        ) {
            DirectionTile(receipt.incoming, 40.pt)
            Column(Modifier.weight(1f)) {
                Text(
                    title(receipt),
                    style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.SemiBold),
                    color = BubbleColors.TextPrimary,
                    maxLines = 1,
                )
                Text(
                    listOfNotNull(receipt.party.takeIf { it.isNotEmpty() }?.let(::maskParty), receipt.time).joinToString(" · "),
                    style = BubbleType.Default.copy(fontSize = 13.ptSp),
                    color = BubbleColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    receipt.amount,
                    style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    color = if (receipt.incoming == true) BubbleColors.MoneyIn else BubbleColors.TextPrimary,
                )
                if (receipt.balance.isNotEmpty()) {
                    Text(
                        receipt.balance,
                        style = BubbleType.Default.copy(fontSize = 12.ptSp, fontFeatureSettings = "tnum"),
                        color = BubbleColors.TextTertiary,
                    )
                }
            }
        }
    }
}
