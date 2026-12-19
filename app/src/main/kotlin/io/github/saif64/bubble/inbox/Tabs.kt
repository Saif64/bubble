package io.github.saif64.bubble.inbox

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import io.github.saif64.bubble.design.Display
import io.github.saif64.bubble.design.ExpressiveShapes
import io.github.saif64.bubble.design.avatarHeroKey
import io.github.saif64.bubble.design.glass
import io.github.saif64.bubble.design.hero
import io.github.saif64.bubble.design.heroText
import io.github.saif64.bubble.design.nameHeroKey
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.squashClickable
import io.github.saif64.bubble.smart.Parcel
import kotlinx.coroutines.launch

/** Rows, widgets and the stack all round to this, as on the boards. */
private const val TILE = 26

/**
 * v2.4's tabbed home: the tab names as one big word and its neighbours, then the tabs themselves, swiped sideways.
 * The first time the inbox opens, the words and the first page fly in from the right, a little apart.
 */
@Composable
internal fun TabbedHome(
    home: Home,
    state: InboxUiState,
    pager: PagerState,
    onEvent: (InboxEvent) -> Unit,
    top: Dp,
    bottom: Dp,
    header: @Composable () -> Unit,
) {
    // Once per process: a return from a chat shouldn't replay it.
    var entered by rememberSaveable { mutableIntStateOf(0) }
    val entrance = remember { Animatable(if (entered == 1) 1f else 0f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        entrance.animateTo(1f, spec)
        entered = 1
    }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(top = top)) {
        header()
        TabHeader(pager, home.tabs.unread, entrance) { scope.launch { pager.animateScrollToPage(it) } }
        HorizontalPager(
            state = pager,
            modifier =
                Modifier.fillMaxSize().graphicsLayer {
                    // Read while drawing only: the entrance recomposes nothing.
                    val p = entrance.value
                    translationX = (1f - p) * 220.dp.toPx()
                    alpha = p
                },
            key = { InboxTab.entries[it].name },
        ) { page ->
            val tab = InboxTab.entries[page]
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 6.pt, bottom = bottom + 96.dp),
            ) {
                if (tab == InboxTab.ForYou) {
                    forYou(home, state, onEvent) { scope.launch { pager.animateScrollToPage(it.ordinal) } }
                } else {
                    senderTab(tab, home, state, onEvent)
                }
            }
        }
    }
}

/**
 * The tab names, Windows Phone style: the current one big, the others small beside it, and the row slides to keep
 * the current one at the start. Tapping a name opens its tab; a dot counts what's unread there.
 */
@Composable
private fun TabHeader(
    pager: PagerState,
    unread: Map<InboxTab, Int>,
    entrance: Animatable<Float, AnimationVector1D>,
    onPick: (Int) -> Unit,
) {
    val scroll = rememberScrollState()
    // Where each name starts. They move while the names grow and shrink, and the row follows them there.
    val starts = remember { mutableStateListOf(*Array(InboxTab.entries.size) { 0 }) }
    val current = pager.currentPage
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val target = starts[current] - starts[0]
    LaunchedEffect(target) { scroll.animateScrollTo(target) }
    Column(Modifier.fillMaxWidth().padding(top = 6.pt)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(scroll, enabled = false).padding(start = 20.pt, end = 120.pt),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(18.pt),
        ) {
            InboxTab.entries.forEachIndexed { i, tab ->
                val on = i == current
                val grow by animateFloatAsState(if (on) 1f else 0f, spec, label = "tab")
                val count = unread[tab] ?: 0
                Box(
                    Modifier
                        .onGloballyPositioned { starts[i] = it.positionInParent().x.toInt() }
                        .graphicsLayer {
                            // The words fly in one after another.
                            val p = entrance.value
                            translationX = (1f - p) * (160 + 60 * i).dp.toPx()
                            alpha = p
                        }.semantics { selected = on }
                        .squashClickable(Modifier.clip(RoundedCornerShape(12.pt)), onClickLabel = stringResource(tab.label)) { onPick(i) },
                ) {
                    Text(
                        stringResource(tab.label),
                        style =
                            BubbleType.Default.copy(
                                fontFamily = Display,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = (26 + 14 * grow).toInt().ptSp,
                                letterSpacing = (-0.6f - 0.8f * grow).ptSp(),
                            ),
                        color = if (on) BubbleColors.TextPrimary else BubbleColors.TextSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(end = if (count > 0 && !on) 10.pt else 0.pt),
                    )
                    if (count > 0 && !on) {
                        Text(
                            count.toString(),
                            style = BubbleType.Default.copy(fontSize = 11.ptSp, fontWeight = FontWeight.Bold),
                            color = BubbleColors.OnAccent,
                            modifier =
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .widthIn(min = 18.pt)
                                    .clip(CircleShape)
                                    .background(BubbleColors.Accent)
                                    .padding(horizontal = 5.pt, vertical = 1.pt),
                        )
                    }
                }
            }
        }
        Row(Modifier.padding(start = 20.pt, top = 10.pt, bottom = 4.pt), horizontalArrangement = Arrangement.spacedBy(4.pt)) {
            InboxTab.entries.forEachIndexed { i, _ ->
                val on = i == current
                Box(
                    Modifier
                        .height(4.pt)
                        .width(if (on) 24.pt else 8.pt)
                        .clip(CircleShape)
                        .background(if (on) BubbleColors.TextPrimary else BubbleColors.TextTertiary.copy(alpha = 0.45f)),
                )
            }
        }
    }
}

/** For you: the pinned faces, the fresh code, the unread chats as a stack of cards, then the widgets. */
private fun LazyListScope.forYou(
    home: Home,
    state: InboxUiState,
    onEvent: (InboxEvent) -> Unit,
    openTab: (InboxTab) -> Unit,
) {
    val tabs = home.tabs
    item(key = "date") {
        val unread =
            tabs.unread
                .filterKeys { it != InboxTab.ForYou }
                .values
                .sum()
        Text(
            if (unread > 0) home.date + " · " + pluralStringResource(R.plurals.tab_unread, unread, unread) else home.date,
            style = BubbleType.Default.copy(fontSize = 14.ptSp, fontWeight = FontWeight.SemiBold),
            color = BubbleColors.TextSecondary,
            modifier = Modifier.padding(start = 20.pt, end = 20.pt, top = 10.pt, bottom = 10.pt),
        )
    }
    if (tabs.pinned.isNotEmpty()) item(key = "pinned") { PinnedFaces(tabs.pinned, onEvent) }
    item(key = "ticket") { CodeTicketSlot(state.ticket, onEvent, Modifier.padding(top = 6.pt)) }
    if (home.stack.isNotEmpty()) {
        item(key = "stack") { Box(Modifier.padding(top = 6.pt)) { UnreadStack(home.stack, onEvent) } }
    } else if (state.ticket == null) {
        item(key = "caught-up") { CaughtUp() }
    }
    val month = home.month
    val delivery = tabs.widgets.delivery
    if (month != null || delivery != null) {
        item(key = "widgets") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.pt, vertical = 6.pt).height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.pt),
            ) {
                if (month != null) MonthWidget(month, Modifier.weight(1f).fillMaxHeight()) { openTab(InboxTab.Money) }
                if (delivery != null) DeliveryWidget(delivery, state.parcel, Modifier.weight(1f).fillMaxHeight(), onEvent)
            }
        }
    }
    if (tabs.widgets.scheduled > 0) {
        item(key = "scheduled") {
            WideWidget(
                BubbleIcons.Scheduled,
                stringResource(R.string.filter_scheduled),
                pluralStringResource(R.plurals.tab_scheduled, tabs.widgets.scheduled, tabs.widgets.scheduled),
            ) { onEvent(InboxEvent.PickFilter(Filters.SCHEDULED)) }
        }
    }
    tabs.widgets.bill?.let { bill ->
        item(key = "bill") {
            val read = state.bill
            val line =
                when {
                    read?.amount != null && read.due != null -> stringResource(R.string.bill_amount_due, read.amount, read.due)
                    read?.amount != null -> read.amount
                    read?.due != null -> stringResource(R.string.bill_due, read.due)
                    else -> bill.item.snippet
                }
            WideWidget(BubbleIcons.Bill, bill.item.title, line) { onEvent(InboxEvent.Open(bill.item.threadId)) }
        }
    }
}

/** A sender tab: Money opens with the code and the month, then each group as one frosted card of rows. */
private fun LazyListScope.senderTab(
    tab: InboxTab,
    home: Home,
    state: InboxUiState,
    onEvent: (InboxEvent) -> Unit,
) {
    if (tab == InboxTab.Money) {
        item(key = "ticket") { CodeTicketSlot(state.ticket, onEvent, Modifier.padding(top = 10.pt)) }
        home.month?.let { month ->
            item(key = "month") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.pt, vertical = 8.pt),
                    horizontalArrangement = Arrangement.spacedBy(10.pt),
                ) {
                    Stat(stringResource(R.string.money_in), "+" + month.moneyIn, true, Modifier.weight(1f))
                    Stat(stringResource(R.string.money_out), month.moneyOut, false, Modifier.weight(1f))
                }
            }
        }
    }
    if (tab == InboxTab.Other) {
        val groups = home.tabs.groups[InboxTab.Other].orEmpty()
        val offers = groups.find { it.title == R.string.group_offers }?.count ?: 0
        val spam = groups.find { it.title == R.string.filter_blocked }?.count ?: 0
        val hidden = state.filters.find { it.key == Filters.HIDDEN }?.count
        item(key = "tiles") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.pt, vertical = 10.pt),
                horizontalArrangement = Arrangement.spacedBy(10.pt),
            ) {
                Tile(BubbleIcons.Tag, stringResource(R.string.group_offers), offers.toString(), Modifier.weight(1f)) {
                    onEvent(InboxEvent.PickFilter(HomeSection.Promos.filter))
                }
                Tile(BubbleIcons.Block, stringResource(R.string.filter_blocked), spam.toString(), Modifier.weight(1f)) {
                    onEvent(InboxEvent.PickFilter(HomeSection.Spam.filter))
                }
                Tile(BubbleIcons.Lock, stringResource(R.string.filter_hidden), hidden?.toString().orEmpty(), Modifier.weight(1f)) {
                    onEvent(InboxEvent.PickFilter(Filters.HIDDEN))
                }
            }
        }
    }
    if (tab == InboxTab.Deliveries) {
        val delivery = home.tabs.widgets.delivery
        val parcel = state.parcel
        if (delivery != null && parcel != null) item(key = "parcel") { ParcelCard(delivery, parcel, onEvent) }
    }
    val groups = home.tabs.groups[tab].orEmpty()
    if (groups.isEmpty()) {
        item(key = "empty") {
            Text(
                stringResource(R.string.tab_empty),
                style = BubbleType.Default.copy(fontSize = 15.ptSp),
                color = BubbleColors.TextSecondary,
                modifier = Modifier.padding(horizontal = 20.pt, vertical = 40.pt),
            )
        }
    }
    groups.forEach { group(it, onEvent) }
}

private fun LazyListScope.group(
    group: TabGroup,
    onEvent: (InboxEvent) -> Unit,
) {
    val more = group.count > group.rows.size
    val lines = group.rows.size + if (more) 1 else 0
    val key = group.title.toString() + group.seeAll
    item(key = "title-$key") {
        val title = stringResource(group.title)
        Box(Modifier.padding(top = 10.pt)) {
            if (group.unread.isEmpty()) {
                SectionTitle(title)
            } else {
                SectionTitle(title, stringResource(R.string.inbox_mark_read)) { onEvent(InboxEvent.MarkRead(group.unread)) }
            }
        }
    }
    itemsIndexed(group.rows, key = { _, row -> "$key/${row.item.threadId}" }) { i, row ->
        TabRow(row, cardShape(i == 0, i == lines - 1, TILE.pt), i > 0, onEvent)
    }
    if (more) {
        item(key = "more-$key") {
            Column(Modifier.padding(horizontal = 16.pt).glassSegment(cardShape(group.rows.isEmpty(), true, TILE.pt))) {
                HorizontalDivider(thickness = 1.pt, color = BubbleColors.Separator)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .squashClickable(Modifier) { onEvent(InboxEvent.PickFilter(group.seeAll)) }
                        .heightIn(min = 48.pt)
                        .padding(horizontal = 16.pt, vertical = 12.pt),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.pt),
                ) {
                    Icon(painterResource(BubbleIcons.Plus), null, tint = BubbleColors.TextSecondary, modifier = Modifier.size(16.pt))
                    Text(
                        stringResource(R.string.inbox_see_all, group.count),
                        style = BubbleType.Default.copy(fontSize = 14.ptSp),
                        color = BubbleColors.TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(painterResource(BubbleIcons.Chevron), null, tint = BubbleColors.TextTertiary, modifier = Modifier.size(16.pt))
                }
            }
        }
    }
}

/** A piece of a frosted card: only its tint, so stacked pieces read as one card. */
@Composable
private fun Modifier.glassSegment(shape: Shape): Modifier = clip(shape).background(BubbleColors.Glass, shape)

/**
 * A chat in a tab. Rows don't swipe here, so a sideways swipe always changes tab; the long-press menu has the same
 * actions. The picture and name fly to the chat.
 */
@Composable
private fun TabRow(
    row: HomeRow,
    shape: Shape,
    divider: Boolean,
    onEvent: (InboxEvent) -> Unit,
) {
    val item = row.item
    Column(Modifier.padding(horizontal = 16.pt).glassSegment(shape)) {
        if (divider) HorizontalDivider(Modifier.padding(start = 70.pt), thickness = 1.pt, color = BubbleColors.Separator)
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onLongClickLabel = stringResource(R.string.inbox_more),
                    onLongClick = { onEvent(InboxEvent.Menu(item.threadId)) },
                ) { onEvent(InboxEvent.Open(item.threadId)) }
                .padding(horizontal = 14.pt, vertical = 11.pt),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.pt),
        ) {
            Avatar(item.title, item.photoUri, 44.pt, Modifier.hero(avatarHeroKey(item.threadId)))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style =
                        BubbleType.Default.copy(
                            fontSize = 15.5f.ptSp(),
                            fontWeight = if (item.unread) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                    color = BubbleColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heroText(nameHeroKey(item.threadId)),
                )
                Text(
                    preview(item),
                    style = BubbleType.Default.copy(fontSize = 13.ptSp),
                    color = BubbleColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.pt)) {
                if (row.amount.isNotEmpty()) {
                    Text(
                        row.amount,
                        style = BubbleType.Default.copy(fontSize = 14.ptSp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        color = if (row.incoming) BubbleColors.MoneyIn else BubbleColors.TextPrimary,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.pt)) {
                    if (item.muted) MuteIcon()
                    Text(item.time, style = BubbleType.Default.copy(fontSize = 12.ptSp), color = BubbleColors.TextTertiary)
                }
                if (item.unread) Box(Modifier.size(9.pt).background(BubbleColors.Accent, CircleShape))
            }
        }
    }
}

/** Pinned chats as faces in the M3 Expressive shapes; a tap opens the chat, a long press its menu. */
@Composable
private fun PinnedFaces(
    pinned: List<HomeRow>,
    onEvent: (InboxEvent) -> Unit,
) {
    Column(
        Modifier
            .padding(horizontal = 16.pt, vertical = 6.pt)
            .fillMaxWidth()
            .glass(RoundedCornerShape(28.pt))
            .padding(16.pt),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.pt)) {
            Icon(painterResource(BubbleIcons.Pin), null, tint = BubbleColors.TextSecondary, modifier = Modifier.size(14.pt))
            Text(
                stringResource(R.string.inbox_pinned),
                style = BubbleType.Default.copy(fontSize = 12.5f.ptSp()),
                color = BubbleColors.TextSecondary,
                modifier = Modifier.semantics { heading() },
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.pt),
            horizontalArrangement = Arrangement.spacedBy(14.pt),
        ) {
            pinned.forEach { row ->
                val item = row.item
                Column(
                    Modifier
                        .width(64.pt)
                        .combinedClickable(
                            role = Role.Button,
                            onLongClickLabel = stringResource(R.string.inbox_more),
                            onLongClick = { onEvent(InboxEvent.Menu(item.threadId)) },
                        ) { onEvent(InboxEvent.Open(item.threadId)) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.pt),
                ) {
                    Box {
                        Avatar(item.title, item.photoUri, 56.pt, shape = ExpressiveShapes.forKey(item.threadId))
                        if (item.unread) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(14.pt)
                                    .background(BubbleColors.Background, CircleShape)
                                    .padding(2.pt)
                                    .background(BubbleColors.Accent, CircleShape),
                            )
                        }
                    }
                    Text(
                        item.title,
                        style = BubbleType.Default.copy(fontSize = 12.5f.ptSp(), fontWeight = FontWeight.SemiBold),
                        color = BubbleColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CaughtUp() {
    Text(
        stringResource(R.string.digest_nothing),
        style = BubbleType.Default.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 26.ptSp),
        color = BubbleColors.TextPrimary,
        modifier = Modifier.padding(horizontal = 20.pt, vertical = 16.pt).semantics { heading() },
    )
}

/** This month's money in and out, read from the bank and wallet texts on the phone. Opens Money. */
@Composable
private fun MonthWidget(
    month: MonthLine,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .squashClickable(Modifier.glass(RoundedCornerShape(28.pt)), onClick = onClick)
            .padding(16.pt),
    ) {
        Text(month.label, style = BubbleType.Default.copy(fontSize = 12.5f.ptSp()), color = BubbleColors.TextSecondary)
        Spacer(Modifier.height(10.pt))
        Figure(BubbleIcons.MoneyIn, "+" + month.moneyIn, true)
        Spacer(Modifier.height(4.pt))
        Figure(BubbleIcons.MoneyOut, month.moneyOut, false)
    }
}

@Composable
private fun Figure(
    icon: Int,
    text: String,
    incoming: Boolean,
) {
    val color = if (incoming) BubbleColors.MoneyIn else BubbleColors.TextPrimary
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.pt)) {
        Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(16.pt))
        Text(
            text,
            style =
                BubbleType.Default.copy(
                    fontFamily = Display,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.ptSp,
                    fontFeatureSettings = "tnum",
                ),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The newest parcel: its courier, the newest line of its texts, and the rider's code when one came. Opens the chat. */
@Composable
private fun DeliveryWidget(
    row: HomeRow,
    parcel: Parcel?,
    modifier: Modifier,
    onEvent: (InboxEvent) -> Unit,
) {
    val item = row.item
    Column(
        modifier
            .squashClickable(Modifier.glass(RoundedCornerShape(28.pt))) { onEvent(InboxEvent.Open(item.threadId)) }
            .padding(16.pt),
    ) {
        Avatar(item.title, item.photoUri, 40.pt, shape = ExpressiveShapes.Sunny)
        Spacer(Modifier.height(10.pt))
        Text(
            item.title + " · " + item.time,
            style = BubbleType.Default.copy(fontSize = 12.5f.ptSp()),
            color = BubbleColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            parcel?.lines?.firstOrNull()?.text ?: item.snippet,
            style = BubbleType.Default.copy(fontSize = 14.ptSp, fontWeight = FontWeight.SemiBold, lineHeight = 18.ptSp),
            color = BubbleColors.TextPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.pt),
        )
        parcel?.code?.let { code ->
            Text(
                stringResource(R.string.parcel_code_short, code),
                style = BubbleType.Default.copy(fontSize = 12.5f.ptSp(), fontWeight = FontWeight.Bold),
                color = BubbleColors.OnHighlight,
                modifier =
                    Modifier
                        .padding(top = 8.pt)
                        .clip(CircleShape)
                        .background(BubbleColors.Highlight)
                        .padding(horizontal = 10.pt, vertical = 4.pt),
            )
        }
    }
}

/**
 * The newest parcel, big: its courier, the newest line, the rider's code ready to copy, then its earlier texts as
 * a short timeline. Every line is one of the courier's own texts.
 */
@Composable
private fun ParcelCard(
    row: HomeRow,
    parcel: Parcel,
    onEvent: (InboxEvent) -> Unit,
) {
    val item = row.item
    Column(
        Modifier
            .padding(horizontal = 16.pt, vertical = 10.pt)
            .fillMaxWidth()
            .squashClickable(Modifier.glass(RoundedCornerShape(30.pt))) { onEvent(InboxEvent.Open(item.threadId)) }
            .padding(18.pt),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.pt)) {
            Avatar(item.title, item.photoUri, 48.pt, Modifier.hero(avatarHeroKey(item.threadId)), shape = ExpressiveShapes.Sunny)
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = BubbleType.Default.copy(fontSize = 16.5f.ptSp(), fontWeight = FontWeight.Bold),
                    color = BubbleColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heroText(nameHeroKey(item.threadId)),
                )
                Text(item.time, style = BubbleType.Default.copy(fontSize = 12.5f.ptSp()), color = BubbleColors.TextSecondary)
            }
            if (item.unread) Box(Modifier.size(9.pt).background(BubbleColors.Accent, CircleShape))
        }
        val (newest, earlier) = parcel.lines.first() to parcel.lines.drop(1)
        Text(
            newest.text,
            style =
                BubbleType.Default.copy(
                    fontFamily = Display,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 24.ptSp,
                    lineHeight = 28.ptSp,
                    letterSpacing = (-0.5f).ptSp(),
                ),
            color = BubbleColors.TextPrimary,
            modifier = Modifier.padding(top = 14.pt),
        )
        parcel.code?.let { code ->
            Row(
                Modifier
                    .padding(top = 14.pt)
                    .fillMaxWidth()
                    .squashClickable(Modifier.clip(RoundedCornerShape(22.pt)).background(BubbleColors.Highlight)) {
                        onEvent(InboxEvent.CopyCode(-item.threadId, code))
                    }.padding(horizontal = 14.pt, vertical = 12.pt),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.parcel_code),
                        style = BubbleType.Default.copy(fontSize = 11.5f.ptSp(), fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
                        color = BubbleColors.OnHighlight,
                    )
                    Text(
                        code,
                        style =
                            BubbleType.Default.copy(
                                fontFamily = Display,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 28.ptSp,
                                letterSpacing = 2.sp,
                                fontFeatureSettings = "tnum",
                            ),
                        color = BubbleColors.OnHighlight,
                    )
                }
                Icon(painterResource(BubbleIcons.Copy), null, tint = BubbleColors.OnHighlight, modifier = Modifier.size(18.pt))
                Spacer(Modifier.width(6.pt))
                Text(
                    stringResource(R.string.menu_copy),
                    style = BubbleType.Default.copy(fontSize = 13.5f.ptSp(), fontWeight = FontWeight.Bold),
                    color = BubbleColors.OnHighlight,
                )
            }
        }
        if (earlier.isNotEmpty()) {
            Column(Modifier.padding(top = 14.pt), verticalArrangement = Arrangement.spacedBy(10.pt)) {
                earlier.forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.pt)) {
                        Box(
                            Modifier
                                .padding(top = 5.pt)
                                .size(10.pt)
                                .clip(CircleShape)
                                .background(BubbleColors.TextTertiary.copy(alpha = 0.5f)),
                        )
                        Text(
                            line.text,
                            style = BubbleType.Default.copy(fontSize = 14.ptSp),
                            color = BubbleColors.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** A full-width widget: an icon, a caption and one line. */
@Composable
private fun WideWidget(
    icon: Int,
    caption: String,
    line: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .padding(horizontal = 16.pt, vertical = 5.pt)
            .fillMaxWidth()
            .squashClickable(Modifier.glass(RoundedCornerShape(28.pt)), onClick = onClick)
            .padding(16.pt),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.pt),
    ) {
        Box(
            Modifier.size(44.pt).clip(ExpressiveShapes.Clover).background(BubbleColors.ChipFill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), null, tint = BubbleColors.Accent, modifier = Modifier.size(20.pt))
        }
        Column(Modifier.weight(1f)) {
            Text(caption, style = BubbleType.Default.copy(fontSize = 12.5f.ptSp()), color = BubbleColors.TextSecondary, maxLines = 1)
            Text(
                line,
                style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.Bold),
                color = BubbleColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(painterResource(BubbleIcons.Chevron), null, tint = BubbleColors.TextTertiary, modifier = Modifier.size(16.pt))
    }
}

/** Other's square tiles: an icon, a count and a name, opening that list. */
@Composable
private fun Tile(
    icon: Int,
    label: String,
    count: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .height(96.pt)
            .squashClickable(Modifier.glass(RoundedCornerShape(TILE.pt)), onClick = onClick)
            .padding(14.pt),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, tint = BubbleColors.TextPrimary, modifier = Modifier.size(20.pt))
            Text(
                count,
                style = BubbleType.Default.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 20.ptSp),
                color = BubbleColors.TextPrimary,
            )
        }
        Text(
            label,
            style = BubbleType.Default.copy(fontSize = 14.ptSp, fontWeight = FontWeight.SemiBold),
            color = BubbleColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Stat(
    label: String,
    value: String,
    incoming: Boolean,
    modifier: Modifier,
) {
    Column(modifier.glass(RoundedCornerShape(TILE.pt)).padding(16.pt)) {
        Text(label, style = BubbleType.Default.copy(fontSize = 13.ptSp), color = BubbleColors.TextSecondary)
        Spacer(Modifier.height(6.pt))
        Figure(if (incoming) BubbleIcons.MoneyIn else BubbleIcons.MoneyOut, value, incoming)
    }
}

/** For the boards' half sizes (12.5, 15.5), as [ptSp] does for whole ones. */
private fun Float.ptSp() = (this / 1.3f).sp
