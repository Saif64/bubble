package io.github.saif64.bubble.chat

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.Display
import io.github.saif64.bubble.design.Note
import io.github.saif64.bubble.design.Segmented
import io.github.saif64.bubble.design.SettingsPage
import io.github.saif64.bubble.design.Toggle
import io.github.saif64.bubble.design.avatarColor
import io.github.saif64.bubble.design.initialOf
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.taka
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs

/** The pages a receipt list opens over itself (v2.7), named so the open one survives rotation. */
internal object ReceiptPages {
    const val TRAIL = "trail"
    const val PLACES = "places"
    private const val SHARE = "share:"

    fun share(id: Long) = SHARE + id

    fun shareOf(page: String) = page.takeIf { it.startsWith(SHARE) }?.removePrefix(SHARE)?.toLongOrNull()
}

/** The page [page] names, over the receipts; nothing when what it shows has gone. */
@Composable
internal fun ReceiptPage(
    page: String,
    receipts: List<ReceiptItem>,
    money: MoneySummary?,
    sender: String,
    onBack: () -> Unit,
    onEvent: (ChatEvent) -> Unit,
    onFilter: (String) -> Unit,
) {
    when {
        page == ReceiptPages.TRAIL && money != null -> {
            TrailPage(money, onBack, onEvent)
        }

        page == ReceiptPages.PLACES && money != null -> {
            PlacesPage(money, onBack) {
                onFilter(ReceiptFilter.place(it))
                onBack()
            }
        }

        else -> {
            val id = ReceiptPages.shareOf(page)
            receipts.find { it.id == id }?.let { SharePage(it, sender, onBack) { text -> onEvent(ChatEvent.CopyText(text)) } }
        }
    }
}

private const val DAY_MS = 24 * 60 * 60 * 1000L
private val RANGES = listOf(7, 30, 90)

/** Lines a user can pick as "low", in taka. */
private val LOW_LINES = listOf(500L, 1_000L, 2_000L, 5_000L, 10_000L)

private fun shortDay(
    millis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
) = Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern("d MMM"))

/** Idea 1: the balance over 7, 30 or 90 days, the jumps no text explains, and the low line. */
@Composable
private fun TrailPage(
    money: MoneySummary,
    onBack: () -> Unit,
    onEvent: (ChatEvent) -> Unit,
) {
    SettingsPage(stringResource(R.string.trail_title), onBack) {
        var range by rememberSaveable { mutableIntStateOf(1) }
        Segmented(RANGES.map { pluralStringResource(R.plurals.trail_days, it, it) }, range, { range = it })
        val newest = money.trail.lastOrNull()?.date ?: 0L
        val points = money.trail.filter { it.date >= newest - RANGES[range] * DAY_MS }
        PageCard {
            Text(
                stringResource(R.string.receipt_balance_now),
                style = BubbleType.Default.copy(fontSize = 13.ptSp),
                color = BubbleColors.TextSecondary,
            )
            Text(
                money.balanceMinor?.let(::taka).orEmpty(),
                style = BubbleType.Default.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
                color = BubbleColors.TextPrimary,
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 20.ptSp, maxFontSize = 40.ptSp),
            )
            if (points.size > 1) {
                val change = points.last().minor - points.first().minor
                Text(
                    stringResource(
                        if (change < 0) R.string.trail_down else R.string.trail_up,
                        taka(abs(change)),
                        shortDay(points.first().date),
                    ),
                    style = BubbleType.Default.copy(fontSize = 13.ptSp),
                    color = BubbleColors.TextSecondary,
                )
                val gaps = money.gaps.mapNotNull { g -> points.indexOfFirst { it.id == g.id }.takeIf { it > 0 } }.toSet()
                BalanceLine(
                    points.map { it.minor },
                    money.lowMinor.takeIf { money.lowAlert },
                    Modifier.padding(top = 14.pt).fillMaxWidth().height(150.pt),
                    gaps,
                )
                Row(Modifier.fillMaxWidth().padding(top = 6.pt)) {
                    Text(
                        shortDay(points.first().date),
                        style = BubbleType.Meta,
                        color = BubbleColors.TextTertiary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(shortDay(points.last().date), style = BubbleType.Meta, color = BubbleColors.TextTertiary)
                }
            }
        }
        money.gaps.forEach { gap ->
            PageCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.pt)) {
                    Box(
                        Modifier.size(40.pt).clip(RoundedCornerShape(14.pt)).background(BubbleColors.Orange.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(BubbleIcons.Alert), null, tint = BubbleColors.TextPrimary, modifier = Modifier.size(18.pt))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            pluralStringResource(R.plurals.receipt_missing, 1, 1),
                            style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.Bold),
                            color = BubbleColors.TextPrimary,
                        )
                        Text(
                            stringResource(
                                if (gap.missingMinor > 0) R.string.trail_gap_out else R.string.trail_gap_in,
                                gap.day,
                                taka(gap.fromMinor),
                                taka(gap.toMinor),
                                taka(abs(gap.missingMinor)),
                            ),
                            style = BubbleType.Default.copy(fontSize = 14.ptSp, lineHeight = 19.ptSp),
                            color = BubbleColors.TextSecondary,
                            modifier = Modifier.padding(top = 3.pt),
                        )
                        ReceiptButton(
                            stringResource(R.string.trail_gap_known),
                            filled = false,
                            Modifier.padding(top = 12.pt).fillMaxWidth(),
                        ) { onEvent(ChatEvent.KnowGap(gap.id)) }
                    }
                }
            }
        }
        PageCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.trail_low_title),
                        style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.Bold),
                        color = BubbleColors.TextPrimary,
                    )
                    Text(
                        stringResource(R.string.trail_low_note, taka(money.lowMinor)),
                        style = BubbleType.Default.copy(fontSize = 13.ptSp),
                        color = BubbleColors.TextSecondary,
                    )
                }
                Toggle(money.lowAlert, { onEvent(ChatEvent.LowAlert(it)) }, stringResource(R.string.trail_low_title))
            }
            Row(
                Modifier.padding(top = 12.pt).fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.pt),
            ) {
                LOW_LINES.forEach { line ->
                    val minor = line * 100
                    Chip(taka(minor), minor == money.lowMinor) { onEvent(ChatEvent.LowBalance(minor)) }
                }
            }
        }
        Note(stringResource(R.string.trail_note))
    }
}

/** Idea 2: this month's spending by shop, or by kind of payment when no shop is named. A tap filters the receipts. */
@Composable
private fun PlacesPage(
    money: MoneySummary,
    onBack: () -> Unit,
    onPick: (String) -> Unit,
) {
    SettingsPage(stringResource(R.string.places_title), onBack) {
        Spacer(Modifier.height(12.pt))
        PageCard {
            Text(
                stringResource(R.string.places_total),
                style = BubbleType.Default.copy(fontSize = 13.ptSp),
                color = BubbleColors.TextSecondary,
            )
            Text(
                taka(money.monthOutMinor),
                style = BubbleType.Default.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
                color = BubbleColors.TextPrimary,
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 20.ptSp, maxFontSize = 40.ptSp),
            )
            if (money.places.isNotEmpty() && money.monthOutMinor > 0) {
                Row(
                    Modifier
                        .padding(top = 12.pt)
                        .fillMaxWidth()
                        .height(12.pt)
                        .clip(CircleShape),
                    horizontalArrangement = Arrangement.spacedBy(3.pt),
                ) {
                    money.places.forEach { p ->
                        Box(Modifier.weight(p.totalMinor.coerceAtLeast(1).toFloat()).height(12.pt).background(avatarColor(p.name)))
                    }
                }
            }
            money.lastMonthOutMinor?.let { last ->
                val diff = money.monthOutMinor - last
                if (diff != 0L) {
                    Text(
                        stringResource(if (diff > 0) R.string.places_more else R.string.places_less, taka(abs(diff))),
                        style = BubbleType.Default.copy(fontSize = 13.ptSp),
                        color = BubbleColors.TextSecondary,
                        modifier = Modifier.padding(top = 10.pt),
                    )
                }
            }
        }
        if (money.places.isNotEmpty()) {
            val top = money.places.maxOf { it.totalMinor }.coerceAtLeast(1)
            PageCard(padding = 4.pt) {
                money.places.forEachIndexed { i, p ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onPick(p.name) }
                            .padding(horizontal = 14.pt, vertical = 12.pt),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.pt)) {
                            LetterTile(p.name, 40.pt)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    p.name,
                                    style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.SemiBold),
                                    color = BubbleColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    pluralStringResource(R.plurals.places_count, p.count, p.count),
                                    style = BubbleType.Default.copy(fontSize = 13.ptSp),
                                    color = BubbleColors.TextSecondary,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    taka(p.totalMinor),
                                    style =
                                        BubbleType.Default.copy(
                                            fontSize = 15.ptSp,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                    color = BubbleColors.TextPrimary,
                                )
                                p.lastMonthMinor?.let { last ->
                                    Text(
                                        stringResource(R.string.places_was, taka(last)),
                                        style = BubbleType.Default.copy(fontSize = 12.ptSp),
                                        color = BubbleColors.TextTertiary,
                                    )
                                }
                            }
                        }
                        Box(
                            Modifier
                                .padding(
                                    start = 52.pt,
                                    top = 10.pt,
                                ).fillMaxWidth()
                                .height(6.pt)
                                .clip(CircleShape)
                                .background(BubbleColors.Separator),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(p.totalMinor.toFloat() / top)
                                    .height(6.pt)
                                    .clip(CircleShape)
                                    .background(avatarColor(p.name)),
                            )
                        }
                    }
                    if (i < money.places.lastIndex) HorizontalDivider(thickness = 1.pt, color = BubbleColors.Separator)
                }
            }
        }
        Note(stringResource(R.string.places_note))
    }
}

/** Idea 3: one payment as a clean picture, with the balance and account hidden unless the user shows them. */
@Composable
private fun SharePage(
    receipt: ReceiptItem,
    sender: String,
    onBack: () -> Unit,
    onCopy: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var showBalance by rememberSaveable { mutableStateOf(false) }
    var showAccount by rememberSaveable { mutableStateOf(false) }
    var showReference by rememberSaveable { mutableStateOf(true) }
    val chooser = stringResource(R.string.share_title)
    val words = shareWords(receipt, sender)
    SettingsPage(chooser, onBack) {
        ShareCard(
            receipt,
            words,
            showBalance,
            showAccount,
            showReference,
            Modifier
                .padding(horizontal = 20.pt, vertical = 12.pt)
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
        )
        PageCard(padding = 4.pt) {
            ShareSwitch(
                stringResource(R.string.share_show_balance),
                stringResource(R.string.share_show_balance_note),
                showBalance,
                last = receipt.account.isEmpty() && receipt.trxId.isEmpty(),
            ) { showBalance = it }
            if (receipt.account.isNotEmpty()) {
                ShareSwitch(stringResource(R.string.share_show_account), null, showAccount, last = receipt.trxId.isEmpty()) {
                    showAccount = it
                }
            }
            if (receipt.trxId.isNotEmpty()) {
                ShareSwitch(stringResource(R.string.share_show_reference), null, showReference, last = true) { showReference = it }
            }
        }
        Row(Modifier.padding(horizontal = 16.pt, vertical = 4.pt), horizontalArrangement = Arrangement.spacedBy(8.pt)) {
            ReceiptButton(stringResource(R.string.share_image), filled = true, Modifier.weight(1f)) {
                scope.launch {
                    val bitmap = runCatching { layer.toImageBitmap().asAndroidBitmap() }.getOrNull() ?: return@launch
                    shareImage(context, bitmap, chooser)
                }
            }
            ReceiptButton(stringResource(R.string.share_text), filled = false, Modifier.weight(1f)) {
                onCopy(shareText(receipt, words, showBalance, showAccount, showReference))
            }
        }
        Note(stringResource(R.string.share_note), Modifier.padding(top = 12.pt))
    }
}

/** The receipt's words, as the picture and the text both say them. */
private data class ShareWords(
    val header: String,
    val party: String,
    val paidWith: String,
    val reference: String,
    val balance: String,
    val from: String,
    val stamp: String,
)

@Composable
private fun shareWords(
    receipt: ReceiptItem,
    sender: String,
) = ShareWords(
    header = stringResource(R.string.share_header),
    party =
        headline(receipt).let {
            stringResource(if (receipt.incoming == true) R.string.share_from_party else R.string.share_to_party, it)
        },
    paidWith = stringResource(R.string.share_paid_with),
    reference = stringResource(R.string.share_reference),
    balance = stringResource(R.string.receipt_balance),
    from = stringResource(R.string.share_from_sms, sender),
    stamp =
        if (receipt.date > 0) {
            Instant
                .ofEpochMilli(receipt.date)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
        } else {
            receipt.time
        },
)

private fun plainAmount(receipt: ReceiptItem) = receipt.amountMinor?.let(::taka) ?: receipt.amount.trimStart('+', '−', '-')

private fun shareText(
    receipt: ReceiptItem,
    words: ShareWords,
    showBalance: Boolean,
    showAccount: Boolean,
    showReference: Boolean,
) = listOfNotNull(
    "${plainAmount(receipt)} ${words.party}",
    words.stamp,
    receipt.account.takeIf { showAccount && it.isNotEmpty() }?.let { "${words.paidWith}: $it" },
    receipt.trxId.takeIf { showReference && it.isNotEmpty() }?.let { "${words.reference}: $it" },
    receipt.balance.takeIf { showBalance && it.isNotEmpty() }?.let { "${words.balance}: $it" },
    words.from,
).joinToString("\n")

@Composable
private fun ShareCard(
    receipt: ReceiptItem,
    words: ShareWords,
    showBalance: Boolean,
    showAccount: Boolean,
    showReference: Boolean,
    modifier: Modifier,
) {
    Column(modifier.fillMaxWidth().then(cardSurface()).padding(22.pt)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                words.header.uppercase(),
                style = BubbleType.Default.copy(fontSize = 12.ptSp, fontWeight = FontWeight.Bold),
                color = BubbleColors.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(words.stamp, style = BubbleType.Default.copy(fontSize = 12.ptSp), color = BubbleColors.TextSecondary)
        }
        Text(
            plainAmount(receipt),
            style =
                BubbleType.Default.copy(
                    fontFamily = Display,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 40.ptSp,
                    fontFeatureSettings = "tnum",
                ),
            color = BubbleColors.TextPrimary,
            modifier = Modifier.padding(top = 12.pt),
        )
        Text(
            words.party,
            style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.SemiBold),
            color = BubbleColors.TextPrimary,
        )
        Perforation()
        val fields =
            listOfNotNull(
                receipt.account.takeIf { showAccount && it.isNotEmpty() }?.let { words.paidWith to it },
                receipt.trxId.takeIf { showReference && it.isNotEmpty() }?.let { words.reference to it },
                receipt.balance.takeIf { showBalance && it.isNotEmpty() }?.let { words.balance to it },
            )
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
                                    fontFamily = if (label == words.reference) FontFamily.Monospace else BubbleType.Default.fontFamily,
                                ),
                            color = BubbleColors.TextPrimary,
                        )
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
        Text(words.from, style = BubbleType.Default.copy(fontSize = 12.ptSp), color = BubbleColors.TextTertiary)
    }
}

@Composable
private fun ShareSwitch(
    label: String,
    note: String?,
    on: Boolean,
    last: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.pt).padding(horizontal = 14.pt, vertical = 8.pt),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.SemiBold),
                    color = BubbleColors.TextPrimary,
                )
                note?.let { Text(it, style = BubbleType.Default.copy(fontSize = 13.ptSp), color = BubbleColors.TextSecondary) }
            }
            Toggle(on, onChange, label)
        }
        if (!last) HorizontalDivider(thickness = 1.pt, color = BubbleColors.Separator)
    }
}

/** Saves the picture where only Bubble's file provider reaches, and offers it to any app that takes images. */
private suspend fun shareImage(
    context: Context,
    bitmap: Bitmap,
    title: String,
) {
    val file =
        withContext(Dispatchers.IO) {
            runCatching {
                File(context.cacheDir, "shared").apply { mkdirs() }.resolve("receipt.png").also { f ->
                    f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }.getOrNull()
        } ?: return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send =
        Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    runCatching { context.startActivity(Intent.createChooser(send, title)) }
}

/** A page's card: the receipts' surface, 16 in from the sides. */
@Composable
private fun PageCard(
    padding: Dp = 18.pt,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier
            .padding(start = 16.pt, end = 16.pt, bottom = 12.pt)
            .fillMaxWidth()
            .then(cardSurface(RoundedCornerShape(24.dp)))
            .padding(padding),
    ) { content() }
}

@Composable
private fun LetterTile(
    name: String,
    size: Dp,
) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.34f)).background(avatarColor(name)), contentAlignment = Alignment.Center) {
        Text(
            initialOf(name),
            style = BubbleType.Default.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 17.ptSp),
            color = Color.White,
        )
    }
}

@Composable
private fun Chip(
    label: String,
    on: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .heightIn(min = 36.pt)
            .clip(CircleShape)
            .background(if (on) BubbleColors.Ink else BubbleColors.Surface2)
            .border(1.pt, if (on) Color.Transparent else BubbleColors.Border, CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { selected = on }
            .padding(horizontal = 14.pt),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = BubbleType.Default.copy(fontSize = 13.ptSp, fontWeight = FontWeight.SemiBold),
            color = if (on) BubbleColors.OnInk else BubbleColors.TextPrimary,
        )
    }
}
