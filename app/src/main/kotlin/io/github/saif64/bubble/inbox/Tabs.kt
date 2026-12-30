package io.github.saif64.bubble.inbox

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import io.github.saif64.bubble.design.LocalHeroVisibility
import io.github.saif64.bubble.design.avatarHeroKey
import io.github.saif64.bubble.design.glass
import io.github.saif64.bubble.design.hero
import io.github.saif64.bubble.design.heroText
import io.github.saif64.bubble.design.nameHeroKey
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.squashClickable
import io.github.saif64.bubble.smart.Parcel
import io.github.saif64.bubble.smart.Senders
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.UpcomingKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor

/** Rows, widgets and the stack all round to this, as on the boards. */
private const val TILE = 26

/** For you shows this many balances; Money shows them all. */
private const val FOR_YOU_BALANCES = 3

/**
 * v2.4's tabbed home: the tab names as one big word and its neighbours, then the tabs themselves, swiped sideways.
 * The first time the inbox opens, the words and the first page fly in from the right, a little apart. [home] is null
 * while the chats are read: the names fly in meanwhile, and the page follows as soon as there is one.
 */
@Composable
internal fun TabbedHome(
    home: Home?,
    state: InboxUiState,
    pager: PagerState,
    onEvent: (InboxEvent) -> Unit,
    bottom: Dp,
    /** False for the first time the inbox opens, when it flies in; [onEntered] as that begins. */
    entered: Boolean,
    onEntered: () -> Unit,
    header: @Composable () -> Unit,
) {
    val entrance = remember { Animatable(if (entered) 1f else 0f) }
    val filled = home != null
    val arrival = remember { Animatable(if (entered && filled) 1f else 0f) }
    var landed by remember { mutableStateOf(false) }
    val visibility = LocalHeroVisibility.current
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        onEntered()
        io.github.saif64.bubble.PerfLog.mark("names fly in")
        entrance.animateTo(1f, spec)
    }
    LaunchedEffect(filled) {
        if (!filled) return@LaunchedEffect
        io.github.saif64.bubble.PerfLog.mark("cards fly in")
        arrival.animateTo(1f, spec)
        io.github.saif64.bubble.PerfLog.mark("cards landed")
        // On the way back from a chat, its picture is still flying home.
        snapshotFlow { visibility == null || visibility.transition.run { currentState == targetState } }.first { it }
        landed = true
    }
    val scope = rememberCoroutineScope()
    // Back from another tab goes to For you first, as on bubblePhone (v2.5.1). Not while a chat is opening over the
    // inbox: that back belongs to the chat.
    val shown = visibility == null || visibility.transition.targetState == EnterExitState.Visible
    BackHandler(enabled = shown && pager.settledPage != 0) { scope.launch { pager.animateScrollToPage(0) } }
    // The status bar's height is read while measuring: it isn't known yet when the very first frame is composed.
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        header()
        TabHeader(pager, home?.tabs?.unread.orEmpty(), entrance) { scope.launch { pager.animateScrollToPage(it) } }
        HorizontalPager(
            state = pager,
            modifier =
                Modifier.fillMaxSize().graphicsLayer {
                    // Read while drawing only: the entrance recomposes nothing.
                    val p = arrival.value
                    translationX = (1f - p) * 220.dp.toPx()
                    alpha = (p * READABLE).coerceIn(0f, 1f)
                },
            key = { InboxTab.entries[it].name },
            // The pages either side are composed and laid out ahead, so a swipe never builds one mid-drag. Not while this
            // one flies in or a chat closes: those frames have enough to do.
            beyondViewportPageCount = if (landed) 1 else 0,
        ) { page ->
            val tab = InboxTab.entries[page]
            // Only what the pages show: a ticking code redraws its ticket, not every row (v2.5.1).
            val ticket = state.ticket
            val parcel = state.parcel
            val bill = state.bill
            val hidden = state.filters.find { it.key == Filters.HIDDEN }?.count
            val balances = state.balances
            val questions = state.questions
            val comingUp = state.comingUp
            val cleanUp = state.cleanUp
            // Pages either side are laid out off screen; only the page in view may fly a picture into a chat, or a
            // chat that shows on two pages could fly from the one you can't see (v2.5.1).
            CompositionLocalProvider(LocalHeroVisibility provides visibility.takeIf { page == pager.settledPage }) {
                val list = rememberLazyListState()
                LazyColumn(
                    Modifier.fillMaxSize().fadeUnderTabs(list),
                    state = list,
                    contentPadding = PaddingValues(top = 6.pt, bottom = bottom + 96.dp),
                ) {
                    if (home == null) return@LazyColumn
                    if (tab == InboxTab.ForYou) {
                        forYou(home, ticket, parcel, bill, balances, questions, comingUp, onEvent) {
                            scope.launch { pager.animateScrollToPage(it.ordinal) }
                        }
                    } else {
                        senderTab(tab, home, ticket, parcel, hidden, balances, cleanUp, onEvent)
                    }
                }
            }
        }
    }
}

/** What flies in is fully there this many times sooner than it lands, so it can be read on the way. */
private const val READABLE = 2f

/** How far below the tab names a scrolled list fades out. */
private const val FADE = 22

/**
 * Fades a scrolled page out just under the tab names, where it used to end in a hard line (v2.9). Only this strip is
 * drawn into a layer of its own, and none is made at the top of the list. The page is drawn from its own layer both
 * times, so scrolling records nothing twice.
 */
private fun Modifier.fadeUnderTabs(list: LazyListState): Modifier =
    drawWithContent {
        val strip = FADE.pt.toPx()
        // Comes in with the first few points of the scroll.
        val fade = if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / strip).coerceAtMost(1f)
        if (fade == 0f) {
            drawContent()
            return@drawWithContent
        }
        clipRect(top = strip) { this@drawWithContent.drawContent() }
        clipRect(bottom = strip) {
            drawContext.canvas.saveLayer(Rect(0f, 0f, size.width, strip), Paint())
            this@drawWithContent.drawContent()
            drawRect(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 1f - fade), Color.Black), endY = strip),
                size = Size(size.width, strip),
                blendMode = BlendMode.DstIn,
            )
            drawContext.canvas.restore()
        }
    }.graphicsLayer()

/**
 * The tab names, Windows Phone style: all one size, the current one bright and the others dimmed, and the row slides
 * with the finger so the current name stays at the start. Tapping a name opens its tab; a dot counts what's unread.
 *
 * v2.5.1: everything that follows the swipe (the row's slide, each name's brightness, the page dots) is read from
 * [pager] while drawing, so a swipe recomposes and measures nothing here. Only a settled page changes semantics.
 */
@Composable
private fun TabHeader(
    pager: PagerState,
    unread: Map<InboxTab, Int>,
    entrance: Animatable<Float, AnimationVector1D>,
    onPick: (Int) -> Unit,
) {
    // Where each name starts. Written when the names are placed and read only while drawing, so a change redraws
    // the row and recomposes nothing.
    val starts = remember { mutableStateListOf(*Array(InboxTab.entries.size) { 0f }) }
    val settled = pager.settledPage
    Column(Modifier.fillMaxWidth().padding(top = 6.pt)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clipToBounds()
                .graphicsLayer {
                    // The row's slide: between the two names the swipe is between.
                    val at = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, starts.lastIndex.toFloat())
                    val i = floor(at).toInt()
                    val next = (i + 1).coerceAtMost(starts.lastIndex)
                    translationX = -(starts[i] + (starts[next] - starts[i]) * (at - i) - starts[0])
                }.wrapContentWidth(Alignment.Start, unbounded = true)
                .padding(start = 20.pt),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(16.pt),
        ) {
            InboxTab.entries.forEachIndexed { i, tab ->
                val count = unread[tab] ?: 0
                val label = stringResource(tab.label)
                Row(
                    Modifier
                        .onPlaced { it.positionInParent().x.let { x -> if (starts[i] != x) starts[i] = x } }
                        .graphicsLayer {
                            val p = entrance.value
                            // The names fly in one after another the first time.
                            translationX = (1f - p) * (160 + 60 * i).dp.toPx()
                            alpha = (p * READABLE).coerceIn(0f, 1f)
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }.semantics { selected = i == settled }
                        .squashClickable(Modifier.clip(RoundedCornerShape(12.pt)), onClickLabel = label) { onPick(i) },
                    horizontalArrangement = Arrangement.spacedBy(3.pt),
                ) {
                    Text(
                        label,
                        style =
                            BubbleType.Default.copy(
                                fontFamily = Display,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 36.ptSp,
                                letterSpacing = (-1.2f).ptSp(),
                            ),
                        color = BubbleColors.TextPrimary,
                        maxLines = 1,
                        modifier =
                            Modifier.graphicsLayer {
                                // The swipe dims the names it leaves, and never the counts: those are why one looks over.
                                val away = abs(i - (pager.currentPage + pager.currentPageOffsetFraction)).coerceAtMost(1f)
                                alpha = 1f - 0.55f * away
                                // One line of text: dimmed as it is drawn, without a layer of its own for each name.
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            },
                    )
                    if (count > 0) {
                        Text(
                            count.toString(),
                            style = BubbleType.Default.copy(fontSize = 11.ptSp, fontWeight = FontWeight.Bold),
                            color = BubbleColors.OnAccent,
                            textAlign = TextAlign.Center,
                            // Beside the top of the name, where it covers no letter.
                            modifier =
                                Modifier
                                    .padding(top = 5.pt)
                                    .widthIn(min = 18.pt)
                                    .clip(CircleShape)
                                    .background(BubbleColors.Accent)
                                    .padding(horizontal = 5.pt, vertical = 1.pt),
                        )
                    }
                }
            }
        }
        PageDots(pager)
    }
}

/** A dot per tab; the wide one slides with the swipe, drawn in one pass with no recomposition. */
@Composable
private fun PageDots(pager: PagerState) {
    val on = BubbleColors.TextPrimary
    val off = BubbleColors.TextTertiary.copy(alpha = 0.45f)
    Spacer(
        Modifier
            .padding(start = 20.pt, top = 10.pt, bottom = 4.pt)
            .size(width = (24 + (InboxTab.entries.size - 1) * 12).pt, height = 4.pt)
            .drawBehind {
                val at = pager.currentPage + pager.currentPageOffsetFraction
                val gap = 4.pt.toPx()
                val small = 8.pt.toPx()
                val wide = 24.pt.toPx()
                var x = 0f
                repeat(InboxTab.entries.size) { i ->
                    val grow = (1f - abs(i - at)).coerceIn(0f, 1f)
                    val w = small + (wide - small) * grow
                    drawRoundRect(
                        color = if (grow > 0.5f) on else off,
                        topLeft = Offset(x, 0f),
                        size = Size(w, size.height),
                        cornerRadius = CornerRadius(size.height / 2),
                    )
                    x += w + gap
                }
            },
    )
}

/**
 * A card that fades in where it belongs while the ones under it make room. The cards are read one after another, each
 * from other texts, and used to push the page down in one jump.
 */
private fun LazyListScope.card(
    key: String,
    contentType: Any? = null,
    content: @Composable () -> Unit,
) = item(key, contentType) { Box(Modifier.settling(this)) { content() } }

/** Moves an item of a list to its new place, and fades it in or out. */
@Composable
private fun Modifier.settling(item: LazyItemScope): Modifier =
    with(item) {
        val motion = MaterialTheme.motionScheme
        this@settling.animateItem(motion.defaultEffectsSpec(), motion.defaultSpatialSpec(), motion.defaultEffectsSpec())
    }

/** For you: the pinned faces, the fresh code, the unread chats as a stack of cards, then the widgets. */
private fun LazyListScope.forYou(
    home: Home,
    ticket: CodeTicketState?,
    parcel: Parcel?,
    bill: BillLine?,
    balances: List<BalanceRow>,
    questions: List<QuestionRow>,
    comingUp: List<ComingUpRow>,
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
    // At one glance: each account's last balance, above everything else (v2.5.1).
    if (balances.isNotEmpty()) {
        card(key = "balances", contentType = "balances") {
            BalancesCard(balances.take(FOR_YOU_BALANCES), balances.size, onEvent) { openTab(InboxTab.Money) }
        }
    }
    if (tabs.pinned.isNotEmpty()) card(key = "pinned") { PinnedFaces(tabs.pinned, onEvent) }
    item(key = "ticket") { CodeTicketSlot(ticket, onEvent, Modifier.padding(top = 6.pt)) }
    if (home.stack.isNotEmpty()) {
        card(key = "stack") { Box(Modifier.padding(top = 6.pt)) { UnreadStack(home.stack, onEvent) } }
    } else if (ticket == null && questions.isEmpty()) {
        card(key = "caught-up") { CaughtUp() }
    }
    if (questions.isNotEmpty()) card(key = "needs-reply", contentType = "needs-reply") { NeedsReplyCard(questions, onEvent) }
    val ahead = comingUp.take(COMING_UP_SHOWN)
    if (ahead.isNotEmpty()) card(key = "coming-up", contentType = "coming-up") { ComingUpCard(ahead, onEvent) }
    val month = home.month
    val delivery = tabs.widgets.delivery
    if (month != null || delivery != null) {
        card(key = "widgets") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.pt, vertical = 6.pt).height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.pt),
            ) {
                if (month != null) MonthWidget(month, Modifier.weight(1f).fillMaxHeight()) { openTab(InboxTab.Money) }
                if (delivery != null) DeliveryWidget(delivery, parcel, Modifier.weight(1f).fillMaxHeight(), onEvent)
            }
        }
    }
    if (tabs.widgets.scheduled > 0) {
        card(key = "scheduled") {
            WideWidget(
                BubbleIcons.Scheduled,
                stringResource(R.string.filter_scheduled),
                pluralStringResource(R.plurals.tab_scheduled, tabs.widgets.scheduled, tabs.widgets.scheduled),
            ) { onEvent(InboxEvent.PickFilter(Filters.SCHEDULED)) }
        }
    }
    // A bill Coming up already lists isn't shown twice; another bill from the same sender still is.
    val billThread =
        tabs.widgets.bill
            ?.item
            ?.threadId
    val listed =
        ahead.any {
            it.threadId == billThread &&
                it.kind == UpcomingKind.Due &&
                (bill?.amount == null || bill.amount == it.amount)
        }
    tabs.widgets.bill?.takeUnless { listed }?.let { chat ->
        card(key = "bill") {
            val read = bill
            val line =
                when {
                    read?.amount != null && read.due != null -> stringResource(R.string.bill_amount_due, read.amount, read.due)
                    read?.amount != null -> read.amount
                    read?.due != null -> stringResource(R.string.bill_due, read.due)
                    else -> chat.item.snippet
                }
            WideWidget(BubbleIcons.Bill, chat.item.title, line) { onEvent(InboxEvent.Open(chat.item.threadId)) }
        }
    }
}

/** A sender tab: Money opens with the code and the month, then each group as one frosted card of rows. */
private fun LazyListScope.senderTab(
    tab: InboxTab,
    home: Home,
    ticket: CodeTicketState?,
    parcel: Parcel?,
    hidden: Int?,
    balances: List<BalanceRow>,
    cleanUp: Map<SmartCategory, Int>,
    onEvent: (InboxEvent) -> Unit,
) {
    if (tab == InboxTab.Money && balances.isNotEmpty()) {
        card(key = "balances", contentType = "balances") {
            Box(Modifier.padding(top = 10.pt)) { BalancesCard(balances, balances.size, onEvent, more = null) }
        }
    }
    if (tab == InboxTab.Money) {
        item(key = "ticket") { CodeTicketSlot(ticket, onEvent, Modifier.padding(top = 10.pt)) }
        home.month?.let { month ->
            card(key = "month") {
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
        card(key = "tiles") {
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
        if (cleanUp.isNotEmpty()) {
            card(key = "clean-up") {
                WideWidget(BubbleIcons.Trash, stringResource(R.string.clean_up_title), cleanUpLine(cleanUp)) {
                    onEvent(InboxEvent.AskCleanUp)
                }
            }
        }
    }
    if (tab == InboxTab.Deliveries) {
        val delivery = home.tabs.widgets.delivery
        if (delivery != null && parcel != null) card(key = "parcel") { ParcelCard(delivery, parcel, onEvent) }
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
    groups.forEach { group(it, onEvent, save = tab == InboxTab.Unknown) }
    if (tab == InboxTab.Money) {
        card(key = "money-pages") { Box(Modifier.padding(top = 10.pt)) { MoneyPagesCard(onEvent) } }
    }
}

private fun LazyListScope.group(
    group: TabGroup,
    onEvent: (InboxEvent) -> Unit,
    save: Boolean,
) {
    val more = group.count > group.rows.size
    val lines = group.rows.size + if (more) 1 else 0
    val key = group.title.toString() + group.seeAll
    item(key = "title-$key", contentType = "title") {
        val title = stringResource(group.title)
        Box(Modifier.padding(top = 10.pt)) {
            if (group.unread.isEmpty()) {
                SectionTitle(title)
            } else {
                SectionTitle(title, stringResource(R.string.inbox_mark_read)) { onEvent(InboxEvent.MarkRead(group.unread)) }
            }
        }
    }
    itemsIndexed(group.rows, key = { _, row -> "$key/${row.item.threadId}" }, contentType = { _, _ -> "row" }) { i, row ->
        Box(Modifier.settling(this)) {
            TabRow(row, cardShape(i == 0, i == lines - 1, TILE.pt), i > 0, onEvent, save && Senders.isNumber(row.item.title))
        }
    }
    if (more) {
        item(key = "more-$key", contentType = "more") {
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

/** A frosted card under a small title. */
@Composable
internal fun TitledCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .padding(horizontal = 16.pt, vertical = 6.pt)
            .fillMaxWidth()
            .glass(RoundedCornerShape(28.pt))
            .padding(vertical = 10.pt),
    ) {
        Text(
            title,
            style = BubbleType.Default.copy(fontSize = 12.5f.ptSp(), fontWeight = FontWeight.SemiBold),
            color = BubbleColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 16.pt, vertical = 6.pt),
        )
        content()
    }
}

/**
 * Each bank account's and wallet's last balance, with the account's last four digits and when the text came (v2.5.1).
 * A tap opens that chat; [more], when given, opens Money for the rest.
 */
@Composable
private fun BalancesCard(
    lines: List<BalanceRow>,
    total: Int,
    onEvent: (InboxEvent) -> Unit,
    more: (() -> Unit)?,
) {
    TitledCard(stringResource(R.string.balances_title)) {
        lines.forEach { line ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .squashClickable(Modifier) { onEvent(InboxEvent.Open(line.threadId)) }
                    .padding(horizontal = 16.pt, vertical = 8.pt),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.pt),
            ) {
                Avatar(line.sender, null, 36.pt, shape = ExpressiveShapes.forKey(line.threadId))
                Column(Modifier.weight(1f)) {
                    Text(
                        line.sender,
                        style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.SemiBold),
                        color = BubbleColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        line.detail,
                        style = BubbleType.Default.copy(fontSize = 12.ptSp),
                        color = BubbleColors.TextTertiary,
                        maxLines = 1,
                    )
                }
                Text(
                    line.amount,
                    style = BubbleType.Default.copy(fontSize = 17.ptSp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    color = BubbleColors.TextPrimary,
                    maxLines = 1,
                )
            }
        }
        if (more != null && total > lines.size) {
            Text(
                stringResource(R.string.balances_more, total),
                style = BubbleType.Default.copy(fontSize = 13.ptSp, fontWeight = FontWeight.SemiBold),
                color = BubbleColors.Accent,
                modifier =
                    Modifier
                        .padding(horizontal = 8.pt)
                        .squashClickable(Modifier.clip(RoundedCornerShape(12.pt)), onClick = more)
                        .padding(horizontal = 8.pt, vertical = 8.pt),
            )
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
    /** An unknown number: offers Android's contact editor with the number filled in. Bubble never writes contacts. */
    save: Boolean = false,
) {
    val item = row.item
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = 16.pt).glassSegment(shape)) {
        if (divider) HorizontalDivider(Modifier.padding(start = 70.pt), thickness = 1.pt, color = BubbleColors.Separator)
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onLongClickLabel = stringResource(R.string.inbox_more),
                    onLongClick = { onEvent(InboxEvent.Menu(item.threadId)) },
                ) { onEvent(InboxEvent.Open(item.threadId)) }
                // The picture and its 11pt above and below. The texts keep that margin themselves, so Save's 48dp touch
                // target reaches into it and a row with Save is as tall as any other (v2.9).
                .heightIn(min = 66.pt)
                .padding(horizontal = 14.pt),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.pt),
        ) {
            Avatar(item.title, item.photoUri, 44.pt, Modifier.hero(avatarHeroKey(item.threadId)))
            Column(Modifier.weight(1f).padding(vertical = 11.pt)) {
                Text(
                    item.title,
                    style =
                        BubbleType.Default.copy(
                            fontSize = 15.5f.ptSp(),
                            fontWeight = if (item.unread) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                    color = BubbleColors.TextPrimary,
                    maxLines = 1,
                    // A number keeps its last digits, which tell it apart.
                    overflow = if (item.title.any(Char::isLetter)) TextOverflow.Ellipsis else TextOverflow.MiddleEllipsis,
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
            if (save) {
                Text(
                    stringResource(R.string.tab_save_contact),
                    style = BubbleType.Default.copy(fontSize = 13.ptSp, fontWeight = FontWeight.Bold),
                    color = BubbleColors.OnInk,
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .squashClickable(Modifier.clip(CircleShape).background(BubbleColors.Ink)) {
                                val insert =
                                    Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
                                        .putExtra(ContactsContract.Intents.Insert.PHONE, item.title)
                                try {
                                    context.startActivity(insert)
                                } catch (e: ActivityNotFoundException) {
                                    // No contacts app on this phone: the tap does nothing.
                                }
                            }.padding(horizontal = 12.pt, vertical = 7.pt),
                )
            }
            Column(
                Modifier.padding(vertical = 11.pt),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.pt),
            ) {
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
            style = BubbleType.Default.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
            color = color,
            maxLines = 1,
            softWrap = false,
            // A long amount gets smaller: one that loses its end reads as another amount.
            autoSize = TextAutoSize.StepBased(minFontSize = 11.ptSp, maxFontSize = 20.ptSp),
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
