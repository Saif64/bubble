package io.github.saif64.bubble.chat

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import io.github.saif64.bubble.design.avatarColor
import io.github.saif64.bubble.design.initialOf
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.squashClickable
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.smart.maskParty
import kotlinx.coroutines.flow.filter
import kotlin.math.abs

/** One money text as a receipt, already formatted. Empty fields are left out. */
data class ReceiptItem(
    val id: Long,
    /** "Cash In"; empty when the text doesn't say. */
    val title: String,
    val time: String,
    /** Signed; empty when no amount could be read, so the text is shown instead. */
    val amount: String,
    /** Null when neither the text nor its balance says which way the money went. */
    val incoming: Boolean?,
    val fee: String = "",
    val balance: String = "",
    val trxId: String = "",
    val party: String = "",
    val text: String,
    val amountMinor: Long? = null,
    val balanceMinor: Long? = null,
    val feeMinor: Long? = null,
    val date: Long = 0,
    /** The shop or number as people say it: "Foodpanda", "017••••512". */
    val name: String = "",
    /** What "Where it went" groups it under: the shop, or the kind of payment. */
    val place: String = "",
    /** The day it is listed under: "Yesterday", "Sunday", "4 December". */
    val day: String = "",
    val clock: String = "",
    /** "••4412" when the text names an account or card. */
    val account: String = "",
    /** "Pay by 5 Jan" for a bill still to pay. */
    val due: String = "",
    /** Set when this text's balance doesn't follow from the one before. */
    val gap: BalanceGap? = null,
    /** This text's balance followed from the one before. */
    val addsUp: Boolean = false,
)

/** What the receipts list shows: all of them, one way, or one place. */
internal object ReceiptFilter {
    const val ALL = "all"
    const val OUT = "out"
    const val IN = "in"
    private const val PLACE = "place:"

    fun place(name: String) = PLACE + name

    fun placeOf(filter: String) = filter.removePrefix(PLACE).takeIf { filter.startsWith(PLACE) }

    fun keeps(
        filter: String,
        r: ReceiptItem,
    ) = when (filter) {
        ALL -> true
        OUT -> r.incoming == false
        IN -> r.incoming == true
        else -> r.place == placeOf(filter)
    }
}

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

/** One line of the list: a day's heading, a receipt row, or a text with no amount. */
private sealed interface Line {
    val key: String

    data class Day(
        val label: String,
        val total: Long?,
    ) : Line {
        override val key = "day/$label"
    }

    data class Receipt(
        val item: ReceiptItem,
        val first: Boolean,
        val last: Boolean,
        /** In full, in place of its row. */
        val open: Boolean,
    ) : Line {
        override val key = "r/${item.id}"
    }

    data class Plain(
        val item: ReceiptItem,
    ) : Line {
        override val key = "t/${item.id}"
    }
}

/** The older receipts under days, each day with what it added up to, the latest receipt's day counting it too. */
private fun linesOf(
    older: List<ReceiptItem>,
    latest: ReceiptItem?,
    opened: Long?,
): List<Line> {
    // Texts without an amount and the receipt open in full break the card, so its ends are rounded around them.
    fun isRow(r: ReceiptItem?) = r != null && r.amount.isNotEmpty() && r.id != opened
    val lines = mutableListOf<Line>()
    var i = 0
    while (i < older.size) {
        val label = older[i].day
        var end = i
        while (end < older.size && older[end].day == label) end++
        val day = older.subList(i, end)
        val signed = (day + listOfNotNull(latest?.takeIf { it.day == label })).filter { it.amountMinor != null && it.incoming != null }
        if (label.isNotEmpty()) {
            val total = signed.sumOf { if (it.incoming == true) it.amountMinor ?: 0 else -(it.amountMinor ?: 0) }
            lines += Line.Day(label, total.takeIf { signed.isNotEmpty() })
        }
        day.forEachIndexed { j, r ->
            lines +=
                if (r.amount.isEmpty()) {
                    Line.Plain(r)
                } else {
                    Line.Receipt(r, first = !isRow(day.getOrNull(j - 1)), last = !isRow(day.getOrNull(j + 1)), open = r.id == opened)
                }
        }
        i = end
    }
    return lines
}

/**
 * A money sender's texts as receipts, newest first (v2.7): the balance now on top, as the biggest number, then this
 * month, filters, the latest receipt in full, and older ones by day.
 */
@Composable
internal fun ReceiptList(
    receipts: List<ReceiptItem>,
    padding: PaddingValues,
    onCopy: (String) -> Unit,
    onOriginal: (id: Long) -> Unit,
    modifier: Modifier = Modifier,
    money: MoneySummary? = null,
    filter: String = ReceiptFilter.ALL,
    onFilter: (String) -> Unit = {},
    onOpen: (String) -> Unit = {},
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
    val shown = remember(receipts, filter) { receipts.filter { ReceiptFilter.keeps(filter, it) } }
    val latest = shown.firstOrNull { it.amount.isNotEmpty() }
    // One older receipt at a time is open in full, for its details and to share it.
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }
    val lines =
        remember(shown, latest, opened) {
            linesOf(shown.filter { it !== latest && (filter == ReceiptFilter.ALL || it.amount.isNotEmpty()) }, latest, opened)
        }
    LazyColumn(modifier.fillMaxSize(), state = list, contentPadding = padding) {
        if (money?.balanceMinor != null) {
            item(key = "balance") { BalanceCard(money) { onOpen(ReceiptPages.TRAIL) } }
        }
        if (money != null && (money.monthOutMinor > 0 || money.monthInMinor > 0)) {
            item(key = "month") { MonthCard(money) { onOpen(ReceiptPages.PLACES) } }
        }
        if (receipts.count { it.amount.isNotEmpty() } > 2) {
            item(key = "filters") {
                Filters(
                    filter,
                    money
                        ?.places
                        .orEmpty()
                        .take(2)
                        .map { it.name },
                    onFilter,
                )
            }
        }
        if (latest != null) {
            item(key = "latest/${latest.id}") {
                Box(Modifier.padding(horizontal = 16.pt)) {
                    FullReceipt(latest, onCopy, { onOriginal(latest.id) }) { onOpen(ReceiptPages.share(latest.id)) }
                }
            }
        }
        items(lines, key = { it.key }) { line ->
            Box(Modifier.padding(horizontal = 16.pt)) {
                when (line) {
                    is Line.Day -> {
                        DayHeading(line)
                    }

                    is Line.Plain -> {
                        Box(Modifier.padding(vertical = 6.pt)) { MessageBubble(line.item.text, outgoing = false) }
                    }

                    is Line.Receipt -> {
                        if (line.open) {
                            FullReceipt(line.item, onCopy, { onOriginal(line.item.id) }, onClose = { opened = null }) {
                                onOpen(ReceiptPages.share(line.item.id))
                            }
                        } else {
                            ReceiptRow(line.item, line.first, line.last) { opened = line.item.id }
                        }
                    }
                }
            }
        }
    }
}

private val CardShape = RoundedCornerShape(28.dp)

@Composable
internal fun cardSurface(shape: RoundedCornerShape = CardShape): Modifier =
    Modifier
        .clip(shape)
        .background(BubbleColors.Surface)
        .border(1.pt, BubbleColors.Border, shape)

/** A small tag with a soft fill: "Low". */
@Composable
internal fun Tag(
    text: String,
    tint: Color,
) {
    Text(
        text,
        style = BubbleType.Default.copy(fontSize = 12.ptSp, fontWeight = FontWeight.Bold),
        color = BubbleColors.TextPrimary,
        modifier = Modifier.clip(CircleShape).background(tint.copy(alpha = 0.28f)).padding(horizontal = 9.pt, vertical = 3.pt),
    )
}

/** The balance now, the biggest number on the screen, with its line and whether the balances add up. Opens the trail. */
@Composable
private fun BalanceCard(
    money: MoneySummary,
    onOpen: () -> Unit,
) {
    val balance = money.balanceMinor ?: return
    Column(
        Modifier
            .padding(start = 16.pt, end = 16.pt, top = 4.pt, bottom = 10.pt)
            .fillMaxWidth()
            .squashClickable(cardSurface(), onClickLabel = stringResource(R.string.trail_title), onClick = onOpen)
            .padding(18.pt),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.receipt_balance_now),
                style = BubbleType.Default.copy(fontSize = 13.ptSp),
                color = BubbleColors.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            if (money.low) Tag(stringResource(R.string.receipt_low), BubbleColors.Orange)
        }
        Text(
            taka(balance),
            style = BubbleType.Default.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
            color = BubbleColors.TextPrimary,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 22.ptSp, maxFontSize = 44.ptSp),
            modifier = Modifier.padding(top = 2.pt).semantics { heading() },
        )
        val points = money.trail.takeLast(SPARK_POINTS).map { it.minor }
        if (points.size > 1) {
            BalanceLine(points, money.lowMinor.takeIf { money.low }, Modifier.padding(top = 10.pt).fillMaxWidth().height(52.pt))
        }
        Row(Modifier.padding(top = 10.pt), verticalAlignment = Alignment.CenterVertically) {
            val gaps = money.gaps.size
            when {
                gaps > 0 -> {
                    Status(BubbleIcons.Alert, pluralStringResource(R.plurals.receipt_missing, gaps, gaps), BubbleColors.Orange)
                }

                money.checked > 0 -> {
                    Status(
                        BubbleIcons.Check,
                        pluralStringResource(R.plurals.receipt_add_up, money.checked, money.checked),
                        BubbleColors.MoneyIn,
                    )
                }
            }
            Box(Modifier.weight(1f))
            Icon(painterResource(BubbleIcons.Trail), null, tint = BubbleColors.TextSecondary, modifier = Modifier.size(18.pt))
        }
    }
}

@Composable
private fun Status(
    icon: Int,
    text: String,
    tint: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.pt)) {
        Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(15.pt))
        Text(text, style = BubbleType.Default.copy(fontSize = 13.ptSp, fontWeight = FontWeight.SemiBold), color = BubbleColors.TextPrimary)
    }
}

/**
 * Balances as one drawn line, oldest on the left, with the low line dashed when the balance is under it. One path,
 * drawn once per change: nothing animates while it sits on screen.
 */
@Composable
internal fun BalanceLine(
    points: List<Long>,
    low: Long?,
    modifier: Modifier = Modifier,
    gaps: Set<Int> = emptySet(),
) {
    val line = BubbleColors.Accent
    val warn = BubbleColors.Orange
    val dash = BubbleColors.TextTertiary
    val dot = BubbleColors.Surface
    Canvas(modifier) {
        val min = minOf(points.min(), low ?: Long.MAX_VALUE)
        val max = maxOf(points.max(), (low ?: 0) + 1, min + 1)
        val inset = 6.dp.toPx()

        fun x(i: Int) = inset + i * (size.width - 2 * inset) / (points.size - 1)

        fun y(v: Long) = inset + (max - v).toFloat() / (max - min) * (size.height - 2 * inset)
        if (low != null) {
            drawLine(
                dash,
                Offset(0f, y(low)),
                Offset(size.width, y(low)),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
        }
        val path = Path()
        points.forEachIndexed { i, v -> if (i == 0) path.moveTo(x(i), y(v)) else path.lineTo(x(i), y(v)) }
        drawPath(path, line, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        gaps.filter { it in 1 until points.size }.forEach { i ->
            drawLine(
                warn,
                Offset(x(i - 1), y(points[i - 1])),
                Offset(x(i), y(points[i])),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        val end = Offset(x(points.lastIndex), y(points.last()))
        drawCircle(dot, 6.dp.toPx(), end)
        drawCircle(line, 4.dp.toPx(), end)
    }
}

/** This month in a line: spent, came in, fees. Opens "Where it went". */
@Composable
private fun MonthCard(
    money: MoneySummary,
    onOpen: () -> Unit,
) {
    Row(
        Modifier
            .padding(start = 16.pt, end = 16.pt, bottom = 12.pt)
            .fillMaxWidth()
            .squashClickable(cardSurface(RoundedCornerShape(22.dp)), onClickLabel = stringResource(R.string.places_title), onClick = onOpen)
            .padding(horizontal = 16.pt, vertical = 12.pt),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.pt),
    ) {
        Figure(stringResource(R.string.receipt_month_out), taka(money.monthOutMinor), BubbleColors.TextPrimary)
        if (money.monthInMinor > 0) Figure(stringResource(R.string.receipt_month_in), taka(money.monthInMinor), BubbleColors.MoneyIn)
        if (money.monthFeesMinor > 0) Figure(stringResource(R.string.receipt_fees), taka(money.monthFeesMinor), BubbleColors.TextPrimary)
        Box(Modifier.weight(1f))
        Icon(painterResource(BubbleIcons.Chevron), null, tint = BubbleColors.TextTertiary, modifier = Modifier.size(16.pt))
    }
}

@Composable
private fun Figure(
    label: String,
    value: String,
    tint: Color,
) {
    Column {
        Text(label, style = BubbleType.Default.copy(fontSize = 12.ptSp), color = BubbleColors.TextSecondary, maxLines = 1)
        Text(
            value,
            style = BubbleType.Default.copy(fontSize = 16.ptSp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = tint,
            maxLines = 1,
        )
    }
}

/** All, Spending, Money in, and the two places most spent at this month. */
@Composable
private fun Filters(
    filter: String,
    places: List<String>,
    onFilter: (String) -> Unit,
) {
    val picked = ReceiptFilter.placeOf(filter)?.takeIf { it !in places }
    val chips =
        listOf(
            ReceiptFilter.ALL to stringResource(R.string.receipt_filter_all),
            ReceiptFilter.OUT to stringResource(R.string.receipt_filter_out),
            ReceiptFilter.IN to stringResource(R.string.receipt_filter_in),
        ) + (places + listOfNotNull(picked)).map { ReceiptFilter.place(it) to it }
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 16.pt, end = 16.pt, bottom = 12.pt),
        horizontalArrangement = Arrangement.spacedBy(8.pt),
    ) {
        chips.forEach { (key, label) ->
            val on = key == filter
            Box(
                Modifier
                    .heightIn(min = 36.pt)
                    .clip(CircleShape)
                    .background(if (on) BubbleColors.Ink else BubbleColors.Surface)
                    .border(1.pt, if (on) Color.Transparent else BubbleColors.Border, CircleShape)
                    .clickable(role = Role.Tab) { onFilter(if (on) ReceiptFilter.ALL else key) }
                    .semantics { selected = on }
                    .padding(horizontal = 14.pt),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = BubbleType.Default.copy(fontSize = 13.ptSp, fontWeight = FontWeight.SemiBold),
                    color = if (on) BubbleColors.OnInk else BubbleColors.TextPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun title(receipt: ReceiptItem) =
    receipt.title.ifEmpty {
        stringResource(
            when (receipt.incoming) {
                true -> R.string.money_received
                false -> R.string.money_paid
                null -> R.string.money_notice
            },
        )
    }

/** The shop or person when the text names one, else the kind of payment. */
@Composable
internal fun headline(receipt: ReceiptItem) = receipt.name.ifEmpty { title(receipt) }

/** A named shop gets its letter on its colour; a payment with no name gets its direction. */
@Composable
internal fun ReceiptTile(
    receipt: ReceiptItem,
    size: Dp,
) {
    val shape = RoundedCornerShape(size * 0.34f)
    if (receipt.name.any(Char::isLetter)) {
        Box(Modifier.size(size).clip(shape).background(avatarColor(receipt.name)), contentAlignment = Alignment.Center) {
            Text(
                initialOf(receipt.name),
                style = BubbleType.Default.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 18.ptSp),
                color = Color.White,
            )
        }
        return
    }
    val tint = if (receipt.incoming == true) BubbleColors.MoneyIn else BubbleColors.TextPrimary
    Box(Modifier.size(size).clip(shape).background(tint.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        Icon(
            painterResource(
                when {
                    receipt.due.isNotEmpty() -> BubbleIcons.Bill
                    receipt.incoming == true -> BubbleIcons.MoneyIn
                    receipt.incoming == false -> BubbleIcons.MoneyOut
                    else -> BubbleIcons.Money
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
    onClose: (() -> Unit)? = null,
    onShare: () -> Unit,
) {
    val close = stringResource(R.string.receipt_close)
    var copied by rememberSaveable(receipt.id) { mutableStateOf(false) }
    Column(
        Modifier
            .padding(bottom = 16.pt)
            .fillMaxWidth()
            .then(cardSurface())
            .then(if (onClose == null) Modifier else Modifier.clickable(onClickLabel = close, onClick = onClose))
            .padding(18.pt),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.pt)) {
            ReceiptTile(receipt, 44.pt)
            Column(Modifier.weight(1f)) {
                Text(
                    headline(receipt),
                    style = BubbleType.Default.copy(fontSize = 16.ptSp, fontWeight = FontWeight.Bold),
                    color = BubbleColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(title(receipt).takeIf { receipt.name.isNotEmpty() }, receipt.time).joinToString(" · "),
                    style = BubbleType.Default.copy(fontSize = 13.ptSp),
                    color = BubbleColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            receipt.amount,
            style =
                BubbleType.Default.copy(
                    fontFamily = Display,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 32.ptSp,
                    fontFeatureSettings = "tnum",
                ),
            color = if (receipt.incoming == true) BubbleColors.MoneyIn else BubbleColors.TextPrimary,
            modifier = Modifier.padding(top = 12.pt),
        )
        Perforation()
        val fields =
            listOfNotNull(
                receipt.due.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.receipt_due) to it },
                receipt.balance.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.receipt_balance) to it },
                receipt.fee.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.receipt_fee) to it },
                receipt.party.takeIf { it.isNotEmpty() && receipt.name.none(Char::isLetter) }?.let {
                    stringResource(if (receipt.incoming == true) R.string.receipt_from else R.string.receipt_to) to maskParty(it)
                },
                receipt.account.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.receipt_account) to it },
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.pt), verticalAlignment = Alignment.CenterVertically) {
            val share = stringResource(R.string.share_title)
            Box(
                Modifier
                    .size(44.pt)
                    .squashClickable(Modifier.clip(CircleShape).border(1.pt, BubbleColors.Border, CircleShape), onClick = onShare)
                    .semantics { contentDescription = share },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(BubbleIcons.Share), null, tint = BubbleColors.TextPrimary, modifier = Modifier.size(18.pt))
            }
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
internal fun ReceiptButton(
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
internal fun Perforation() {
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

/** A signed amount for a total: "+৳2,500", "−৳1,539". */
internal fun signed(minor: Long) =
    (
        if (minor > 0) {
            "+"
        } else if (minor < 0) {
            "−"
        } else {
            ""
        }
    ) + taka(abs(minor))

/** "Sunday" with what the day came to, "−৳2,562.50". */
@Composable
private fun DayHeading(day: Line.Day) {
    Row(Modifier.fillMaxWidth().padding(start = 6.pt, end = 6.pt, top = 8.pt, bottom = 8.pt)) {
        Text(
            day.label,
            style = BubbleType.Default.copy(fontSize = 13.ptSp, fontWeight = FontWeight.SemiBold),
            color = BubbleColors.TextSecondary,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        day.total?.let {
            Text(
                signed(it),
                style = BubbleType.Default.copy(fontSize = 13.ptSp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                color = BubbleColors.TextSecondary,
            )
        }
    }
}

/** One older receipt: a row in its day's card. A tap opens it in full. */
@Composable
private fun ReceiptRow(
    receipt: ReceiptItem,
    first: Boolean,
    last: Boolean,
    onOpen: () -> Unit,
) {
    val top = if (first) 24.pt else 0.dp
    val bottom = if (last) 24.pt else 0.dp
    Column(
        Modifier
            .padding(bottom = if (last) 6.pt else 0.dp)
            .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
            .background(BubbleColors.Surface)
            .clickable(onClickLabel = stringResource(R.string.receipt_open), role = Role.Button, onClick = onOpen),
    ) {
        if (!first) HorizontalDivider(thickness = 1.pt, color = BubbleColors.Separator)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.pt, vertical = 12.pt),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.pt),
        ) {
            ReceiptTile(receipt, 40.pt)
            Column(Modifier.weight(1f)) {
                Text(
                    headline(receipt),
                    style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.SemiBold),
                    color = BubbleColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        title(receipt).takeIf { receipt.name.isNotEmpty() },
                        receipt.due.ifEmpty { receipt.clock.ifEmpty { receipt.time } },
                    ).joinToString(" · "),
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

/** The balance line on the card shows this many of the newest balances. */
private const val SPARK_POINTS = 14
