package io.github.saif64.bubble.inbox

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.Display
import io.github.saif64.bubble.design.OnPastel
import io.github.saif64.bubble.design.avatarColor
import io.github.saif64.bubble.design.avatarHeroKey
import io.github.saif64.bubble.design.avatarSoftInk
import io.github.saif64.bubble.design.hero
import io.github.saif64.bubble.design.heroText
import io.github.saif64.bubble.design.nameHeroKey
import io.github.saif64.bubble.design.pressSquash
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.squashClickable
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.mobileIn

/** Tap opens the chat; a long press picks it (select mode). The card squashes under the finger. */
@Composable
private fun Modifier.chatCard(
    surface: Modifier,
    threadId: Long,
    onEvent: (InboxEvent) -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    return pressSquash(source)
        .then(surface)
        .combinedClickable(
            interactionSource = source,
            indication = LocalIndication.current,
            onLongClickLabel = stringResource(R.string.inbox_more),
            onLongClick = { onEvent(InboxEvent.Menu(threadId)) },
        ) { onEvent(InboxEvent.Open(threadId)) }
}

/** The date over a sentence of what's new, with a single sender's name in the accent. */
@Composable
internal fun Heading(
    home: Home,
    onEvent: (InboxEvent) -> Unit,
) {
    val settings = stringResource(R.string.settings_title)
    val digest = home.digest
    val parts =
        buildList {
            if (digest.codes > 0) add(pluralStringResource(R.plurals.digest_codes, digest.codes, digest.codes))
            if (digest.payments > 0) add(pluralStringResource(R.plurals.digest_payments, digest.payments, digest.payments))
            if (digest.updates > 0) add(pluralStringResource(R.plurals.digest_updates, digest.updates, digest.updates))
            if (digest.texts > 0) {
                add(
                    if (digest.name != null) {
                        pluralStringResource(R.plurals.digest_texts_from, digest.texts, digest.texts, digest.name)
                    } else {
                        pluralStringResource(R.plurals.digest_texts_people, digest.texts, digest.texts, digest.people)
                    },
                )
            }
        }
    val sentence =
        when (parts.size) {
            0 -> stringResource(R.string.digest_nothing)
            1 -> stringResource(R.string.digest_one, parts[0])
            2 -> stringResource(R.string.digest_two, parts[0], parts[1])
            3 -> stringResource(R.string.digest_three, parts[0], parts[1], parts[2])
            else -> stringResource(R.string.digest_four, parts[0], parts[1], parts[2], parts[3])
        }
    val accent = BubbleColors.Accent
    val styled =
        buildAnnotatedString {
            append(sentence)
            val name = digest.name
            val at = if (name == null) -1 else sentence.lastIndexOf(name)
            if (name != null && at >= 0) addStyle(SpanStyle(color = accent), at, at + name.length)
        }
    Column(
        Modifier
            .padding(start = 16.pt, end = 16.pt, top = 10.pt, bottom = 14.pt)
            // As before, a long press on the heading opens Settings.
            .pointerInput(Unit) { detectTapGestures(onLongPress = { onEvent(InboxEvent.Settings) }) }
            .semantics {
                customActions =
                    listOf(
                        CustomAccessibilityAction(settings) {
                            onEvent(InboxEvent.Settings)
                            true
                        },
                    )
            },
    ) {
        Text(
            home.date,
            style = BubbleType.Default.copy(fontSize = 13.ptSp, fontWeight = FontWeight.SemiBold),
            color = BubbleColors.TextSecondary,
        )
        Text(
            styled,
            style =
                BubbleType.Default.copy(
                    fontFamily = Display,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 32.ptSp,
                    lineHeight = 35.ptSp,
                    letterSpacing = (-1).ptSp,
                ),
            color = BubbleColors.TextPrimary,
            modifier = Modifier.padding(top = 6.pt).semantics { heading() },
        )
    }
}

@Composable
internal fun SectionTitle(
    title: String,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    // The board's "Everyone · Mark all read": 15pt bold over the rows, the action in the accent.
    Row(
        Modifier.fillMaxWidth().padding(start = 20.pt, end = 12.pt, top = 16.pt, bottom = 4.pt).heightIn(min = 30.pt),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            title,
            style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.Bold),
            color = BubbleColors.TextPrimary,
            modifier = Modifier.semantics { heading() },
        )
        if (action != null) {
            Text(
                action,
                style = BubbleType.Default.copy(fontSize = 13.ptSp, fontWeight = FontWeight.SemiBold),
                color = BubbleColors.Accent,
                modifier = Modifier.squashClickable(Modifier.clip(CircleShape), onClick = onAction).padding(8.pt),
            )
        }
    }
}

/** "WAITING ON YOU · 3" over the stack of unread cards. */
@Composable
internal fun WaitingLabel(count: Int) {
    Text(
        stringResource(R.string.inbox_waiting_on_you, count),
        style = BubbleType.Default.copy(fontSize = 13.ptSp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.ptSp),
        color = BubbleColors.TextSecondary,
        modifier = Modifier.padding(start = 20.pt, end = 20.pt, top = 14.pt, bottom = 10.pt).semantics { heading() },
    )
}

/**
 * The newest unread chat (16 Dec 2026 Inbox board): the person's pastel card, round but for a tight bottom-start
 * corner, with their deep avatar, the text itself and Reply / Mark read; a rider's number also gets Call.
 */
@Composable
internal fun FeaturedCard(
    card: UnreadCard,
    /** The top card's picture and name fly to its chat; a card further down is also a row, which flies instead. */
    flies: Boolean,
    onEvent: (InboxEvent) -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = FeaturedShape,
) {
    val (item, count, category) = card
    val ink = OnPastel
    val soft = avatarSoftInk(item.title)
    val label = if (category == SmartCategory.People.name) null else stringResource(Filters.label(category))
    Column(
        modifier
            .fillMaxWidth()
            .height(160.pt)
            .chatCard(Modifier.clip(shape).background(avatarColor(item.title)), item.threadId, onEvent)
            .padding(horizontal = 16.pt, vertical = 14.pt),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.pt)) {
            Avatar(
                item.title,
                item.photoUri,
                36.pt,
                if (flies) Modifier.hero(avatarHeroKey(item.threadId)) else Modifier,
                initialSize = 14.ptSp,
                deep = true,
                shape = CircleShape,
            )
            // The name and its meta are two texts on one baseline, so the name keeps its own node to fly to the chat.
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.pt)) {
                Text(
                    item.title,
                    style = BubbleType.Default.copy(fontSize = 16.ptSp, fontWeight = FontWeight.Bold),
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .alignByBaseline()
                            .weight(1f, fill = false)
                            .then(if (flies) Modifier.heroText(nameHeroKey(item.threadId)) else Modifier),
                )
                Text(
                    stringResource(R.string.inbox_card_meta, listOfNotNull(label, item.time).joinToString(" · "), count),
                    style = BubbleType.Default.copy(fontSize = 13.ptSp, fontWeight = FontWeight.Medium),
                    color = soft,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        Text(
            boldAmounts(item.snippet),
            style = BubbleType.Default.copy(fontSize = 17.ptSp, lineHeight = 22.1.ptSp, fontWeight = FontWeight.Medium),
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.pt),
        )
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.pt)) {
            CardPill(stringResource(R.string.inbox_card_reply), BubbleColors.Ink, BubbleColors.OnInk) {
                onEvent(InboxEvent.Open(item.threadId))
            }
            CardPill(stringResource(R.string.inbox_card_mark_read), Color.White, ink) {
                onEvent(InboxEvent.MarkRead(listOf(item.threadId)))
            }
            val number =
                remember(item.snippet, category) {
                    if (category ==
                        SmartCategory.Deliveries.name
                    ) {
                        mobileIn(item.snippet)
                    } else {
                        null
                    }
                }
            if (number != null) {
                CardPill(stringResource(R.string.inbox_call, number), Color.White, ink) { onEvent(InboxEvent.Call(number)) }
            }
        }
    }
}

/** The featured card's shape: 28pt round but for an 8pt bottom-start corner. */
internal val FeaturedShape = RoundedCornerShape(28.pt, 28.pt, 28.pt, 8.pt)

/** A 34pt pill with 13pt bold text, as on the featured card. */
@Composable
internal fun CardPill(
    text: String,
    fill: Color,
    ink: Color,
    onClick: () -> Unit,
) {
    Text(
        text,
        style = BubbleType.Default.copy(fontSize = 13.ptSp, fontWeight = FontWeight.Bold),
        color = ink,
        maxLines = 1,
        modifier =
            Modifier
                .squashClickable(Modifier.height(34.pt).clip(CircleShape).background(fill), onClick = onClick)
                .wrapContentHeight()
                .padding(horizontal = 14.pt),
    )
}

private val AmountInText = Regex("""(৳|Tk\.?\s?|BDT\s?)[0-9][0-9,]*(\.[0-9]+)?""")

/** The text with each taka amount in bold, as the board writes the ৳1,200. */
internal fun boldAmounts(text: String): AnnotatedString =
    buildAnnotatedString {
        append(text)
        AmountInText.findAll(text).forEach { addStyle(SpanStyle(fontWeight = FontWeight.Bold), it.range.first, it.range.last + 1) }
    }

/** A row's second line: the newest text, unless a draft waits or the newest text didn't go out. */
@Composable
internal fun preview(item: ConversationItem): AnnotatedString =
    when {
        item.draft != null -> marked(stringResource(R.string.inbox_draft, item.draft.replace('\n', ' ')), BubbleColors.Accent)
        item.failed -> marked(stringResource(R.string.inbox_not_sent, item.snippet), BubbleColors.Destructive)
        else -> AnnotatedString(item.snippet)
    }

/** Colours the line's first word or two, up to the colon. */
private fun marked(
    line: String,
    color: Color,
) = buildAnnotatedString {
    append(line)
    addStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold), 0, line.indexOf(':') + 1)
}

/** Up to two pinned cards side by side, as tall as the taller one. */
@Composable
internal fun PinPair(
    pair: List<HomeRow>,
    onEvent: (InboxEvent) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.pt, vertical = 5.pt).height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.pt),
    ) {
        pair.forEach { PinCard(it, onEvent, Modifier.weight(1f).fillMaxHeight()) }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
    }
}

/** A pinned chat: person or service. A service shows its latest payment. */
@Composable
private fun PinCard(
    row: HomeRow,
    onEvent: (InboxEvent) -> Unit,
    modifier: Modifier,
) {
    val item = row.item
    val shape = RoundedCornerShape(22.pt)
    Column(
        modifier
            .chatCard(
                Modifier.clip(shape).background(BubbleColors.Surface).border(1.pt, BubbleColors.Border, shape),
                item.threadId,
                onEvent,
            ).padding(14.pt),
        verticalArrangement = Arrangement.spacedBy(8.pt),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Avatar(item.title, item.photoUri, 36.pt, Modifier.hero(avatarHeroKey(item.threadId)))
            Text(item.time, style = BubbleType.Default.copy(fontSize = 12.ptSp), color = BubbleColors.TextTertiary)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.pt)) {
            if (item.unread) UnreadDot()
            Text(
                item.title,
                style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.Bold),
                color = BubbleColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).heroText(nameHeroKey(item.threadId)),
            )
            if (item.muted) MuteIcon()
        }
        if (row.amount.isNotEmpty()) Amount(row, 15)
        Text(
            preview(item),
            style = BubbleType.Default.copy(fontSize = 13.ptSp, lineHeight = 18.ptSp),
            color = BubbleColors.TextSecondary,
            maxLines = if (row.amount.isEmpty()) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Amount(
    row: HomeRow,
    size: Int,
) {
    Text(
        row.amount,
        style = BubbleType.Default.copy(fontSize = size.ptSp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
        color = if (row.incoming) BubbleColors.MoneyIn else BubbleColors.TextPrimary,
    )
}

/** Tells why a chat stays quiet. */
@Composable
internal fun MuteIcon() {
    Icon(
        painterResource(BubbleIcons.Mute),
        stringResource(R.string.inbox_muted),
        tint = BubbleColors.TextTertiary,
        modifier = Modifier.size(14.pt),
    )
}

@Composable
private fun UnreadDot() {
    Box(Modifier.size(8.pt).background(BubbleColors.Accent, CircleShape))
}

/** One white card drawn as list rows, so each row can move on its own: only the ends are rounded. */
internal fun cardShape(
    first: Boolean,
    last: Boolean,
    radius: Dp,
): Shape {
    val zero = 0.dp
    return RoundedCornerShape(
        topStart = if (first) radius else zero,
        topEnd = if (first) radius else zero,
        bottomStart = if (last) radius else zero,
        bottomEnd = if (last) radius else zero,
    )
}

/**
 * A people or services row as the 16 Dec 2026 Inbox board draws it: no card, a 46pt pastel avatar, the name and
 * time, the newest text (ink while unread) and the accent dot. Swipes; a long press opens the chat's menu.
 * [shape] and [divider] are kept for callers but the board draws neither.
 */
@Composable
internal fun HomeRowView(
    row: HomeRow,
    @Suppress("UNUSED_PARAMETER") shape: Shape,
    @Suppress("UNUSED_PARAMETER") divider: Boolean,
    swipeRight: SwipeAction,
    swipeLeft: SwipeAction,
    onEvent: (InboxEvent) -> Unit,
) {
    val item = row.item
    SwipeRow(true, swipeRight, swipeLeft, { right -> onEvent(InboxEvent.Swipe(item.threadId, right)) }) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(BubbleColors.Background)
                .combinedClickable(
                    onLongClickLabel = stringResource(R.string.inbox_more),
                    onLongClick = { onEvent(InboxEvent.Menu(item.threadId)) },
                ) { onEvent(InboxEvent.Open(item.threadId)) }
                .padding(horizontal = 20.pt, vertical = 9.pt),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.pt),
        ) {
            Avatar(item.title, item.photoUri, 46.pt, Modifier.hero(avatarHeroKey(item.threadId)), initialSize = 17.ptSp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.pt)) {
                    Row(
                        Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.pt),
                    ) {
                        Text(
                            item.title,
                            style =
                                BubbleType.Default.copy(
                                    fontSize = 16.ptSp,
                                    fontWeight = if (item.unread) FontWeight.ExtraBold else FontWeight.SemiBold,
                                ),
                            color = BubbleColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).heroText(nameHeroKey(item.threadId)),
                        )
                        if (item.muted) MuteIcon()
                    }
                    Text(
                        item.time,
                        style = BubbleType.Default.copy(fontSize = 12.ptSp),
                        color = BubbleColors.TextSecondary,
                        maxLines = 1,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.pt)) {
                    Text(
                        preview(item),
                        style = BubbleType.Default.copy(fontSize = 14.ptSp),
                        color = if (item.unread) BubbleColors.TextPrimary else BubbleColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (row.amount.isNotEmpty()) Amount(row, 14)
                }
            }
            Box(
                Modifier
                    .size(10.pt)
                    .background(if (item.unread) BubbleColors.Accent else Color.Transparent, CircleShape),
            )
        }
    }
}

/** "3 promos tucked away": a folded row that opens its filter. */
@Composable
internal fun FoldedRow(
    icon: Int,
    text: String,
    @Suppress("UNUSED_PARAMETER") shape: Shape,
    @Suppress("UNUSED_PARAMETER") divider: Boolean,
    onClick: () -> Unit,
) {
    // A plain row under the others, as the board draws its list; [shape] and [divider] are no longer drawn.
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .squashClickable(Modifier, onClick = onClick)
                .heightIn(min = 48.pt)
                .padding(horizontal = 20.pt, vertical = 12.pt),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.pt),
        ) {
            Icon(painterResource(icon), null, tint = BubbleColors.TextSecondary, modifier = Modifier.size(18.pt))
            Text(
                text,
                style = BubbleType.Default.copy(fontSize = 14.ptSp),
                color = BubbleColors.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            Icon(painterResource(BubbleIcons.Chevron), null, tint = BubbleColors.TextTertiary, modifier = Modifier.size(16.pt))
        }
    }
}

/** "December so far  +৳7,500 in · ৳6,320 out", opening Money. */
@Composable
internal fun MonthRow(
    month: MonthLine,
    @Suppress("UNUSED_PARAMETER") shape: Shape,
    @Suppress("UNUSED_PARAMETER") divider: Boolean,
    onClick: () -> Unit,
) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .squashClickable(Modifier, onClick = onClick)
                .heightIn(min = 48.pt)
                .padding(horizontal = 20.pt, vertical = 13.pt),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(month.label, style = BubbleType.Default.copy(fontSize = 13.ptSp), color = BubbleColors.TextSecondary)
            Spacer(Modifier.weight(1f).width(8.pt))
            val green = BubbleColors.MoneyIn
            val totalIn = stringResource(R.string.month_in, month.moneyIn)
            val totalOut = stringResource(R.string.month_out, month.moneyOut)
            Text(
                buildAnnotatedString {
                    pushStyle(SpanStyle(color = green, fontWeight = FontWeight.Bold))
                    append("+")
                    append(totalIn)
                    pop()
                    append("  ·  ")
                    append(totalOut)
                },
                style = BubbleType.Default.copy(fontSize = 13.ptSp, fontFeatureSettings = "tnum"),
                color = BubbleColors.TextPrimary,
            )
        }
    }
}
