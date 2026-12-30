package io.github.saif64.bubble.inbox

import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.ConfirmSheet
import io.github.saif64.bubble.design.FloatingCircleButton
import io.github.saif64.bubble.design.FloatingPill
import io.github.saif64.bubble.design.GlassBackdrop
import io.github.saif64.bubble.design.INTER_X_HEIGHT
import io.github.saif64.bubble.design.UndoBar
import io.github.saif64.bubble.design.avatarHeroKey
import io.github.saif64.bubble.design.floatingSurface
import io.github.saif64.bubble.design.hero
import io.github.saif64.bubble.design.heroContainer
import io.github.saif64.bubble.design.heroText
import io.github.saif64.bubble.design.nameHeroKey
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.squashClickable
import io.github.saif64.bubble.smart.SmartCategory

/** One inbox row, already formatted for display (keeps the screen stateless and screenshot-stable). */
data class ConversationItem(
    val threadId: Long,
    val title: String,
    val snippet: String,
    val time: String,
    val unread: Boolean,
    val photoUri: String? = null,
    val muted: Boolean = false,
    /** Typed here and not sent yet. */
    val draft: String? = null,
    /** The newest text didn't go out. */
    val failed: Boolean = false,
)

data class InboxUiState(
    /** v2's sorted home; null while filtered or selecting, when [conversations] lists chats instead. */
    val home: Home? = null,
    val conversations: List<ConversationItem> = emptyList(),
    val pinnedIds: Set<Long> = emptySet(),
    val loading: Boolean = true,
    /** Select mode (screen 9): opened from Edit or by long-pressing a chat. */
    val selecting: Boolean = false,
    val selected: Set<Long> = emptySet(),
    val swipeRight: SwipeAction = SwipeAction.Pin,
    val swipeLeft: SwipeAction = SwipeAction.Delete,
    /** Chats waiting for the delete confirmation (screen 27). */
    val deleting: Set<Long> = emptySet(),
    /** Chats waiting for a category from the "Move to …" sheet. */
    val moving: Set<Long> = emptySet(),
    /** The smart inbox filter (screen 6): [Filters.ALL] or a category. */
    val filter: String = Filters.ALL,
    val filterOpen: Boolean = false,
    val filters: List<FilterEntry> = emptyList(),
    /** The newest code under five minutes old (v2). */
    val ticket: CodeTicketState? = null,
    /** A deleted code, or the [cleaned] texts, can still be brought back. */
    val undo: Boolean = false,
    /** How many texts a clean up waiting for its Undo takes; 0 when it's the ticket's code that waits. */
    val cleaned: Int = 0,
    /** v2.8: how many old offers and expired codes Clean up can delete; a kind with none isn't in it. */
    val cleanUp: Map<SmartCategory, Int> = emptyMap(),
    /** The Clean up sheet is open. */
    val cleaning: Boolean = false,
    /** The menu a long press on a home card or row opens. */
    val menu: ChatMenu? = null,
    /** v2.4: the newest parcel, read from its courier's texts. */
    val parcel: io.github.saif64.bubble.smart.Parcel? = null,
    /** v2.4: the unread bill's amount and due date, when its text gives them. */
    val bill: BillLine? = null,
    /** v2.5.1: each bank account's and wallet's last balance, newest first. */
    val balances: List<BalanceRow> = emptyList(),
    /** v2.8: chats whose newest text, already read, asks something; newest first. */
    val questions: List<QuestionRow> = emptyList(),
    /** v2.6: the days ahead that texts name, soonest first. */
    val comingUp: List<ComingUpRow> = emptyList(),
)

/** One account's last balance as the balances card shows it (v2.5.1). */
data class BalanceRow(
    val threadId: Long,
    /** "bKash", "DBBL". */
    val sender: String,
    /** "••7890 · 9:12", or just the time for a wallet. */
    val detail: String,
    /** "৳10,000". */
    val amount: String,
)

/** A bill as the For you widget shows it: both already formatted, each null when the text didn't say. */
data class BillLine(
    val amount: String?,
    val due: String?,
)

sealed interface InboxEvent {
    data class Open(
        val threadId: Long,
    ) : InboxEvent

    data object NewMessage : InboxEvent

    data object Search : InboxEvent

    data object Filter : InboxEvent

    data object Edit : InboxEvent

    data object Done : InboxEvent

    data object SelectAll : InboxEvent

    data class ToggleSelect(
        val threadId: Long,
    ) : InboxEvent

    data class LongPress(
        val threadId: Long,
    ) : InboxEvent

    data class Swipe(
        val threadId: Long,
        val right: Boolean,
    ) : InboxEvent

    data object Read : InboxEvent

    data object Pin : InboxEvent

    data object Mute : InboxEvent

    data object Delete : InboxEvent

    data object ConfirmDelete : InboxEvent

    data object Dismiss : InboxEvent

    /** A long press on the title opens Settings (the owner's choice: the mockups have no Settings button). */
    data object Settings : InboxEvent

    data class PickFilter(
        val key: String,
    ) : InboxEvent

    data object CloseFilter : InboxEvent

    /** A row of the card at the end of Money. */
    data class OpenPage(
        val page: Route,
    ) : InboxEvent

    /** The ticket's Copy: the host puts the code on the clipboard, the ticket then offers Delete. */
    data class CopyCode(
        val id: Long,
        val code: String,
    ) : InboxEvent

    data class DeleteCode(
        val id: Long,
    ) : InboxEvent

    data object UndoDelete : InboxEvent

    /** Opens the Clean up sheet. */
    data object AskCleanUp : InboxEvent

    data class CleanUp(
        val kinds: Set<SmartCategory>,
    ) : InboxEvent

    /** The tick on a Needs a reply line: takes it off for good. */
    data class ReplyDone(
        val row: QuestionRow,
    ) : InboxEvent

    /** The bell on a Coming up line: sets its reminder, or takes it away. */
    data class ToggleReminder(
        val row: ComingUpRow,
    ) : InboxEvent

    /** "Call" on a delivery's big card. */
    data class Call(
        val number: String,
    ) : InboxEvent

    /** Opens "Move to …" for one chat, or for the selected ones. */
    data class AskMove(
        val threadId: Long? = null,
    ) : InboxEvent

    data class Move(
        val category: SmartCategory,
    ) : InboxEvent

    /** A long press on the home screen: the chat's menu, instead of select mode. */
    data class Menu(
        val threadId: Long,
    ) : InboxEvent

    data object CloseMenu : InboxEvent

    /** A menu choice; the same actions a swipe can run. */
    data class Act(
        val threadId: Long,
        val action: SwipeAction,
    ) : InboxEvent

    /** Puts a chat behind the phone's lock. */
    data class Hide(
        val threadId: Long,
    ) : InboxEvent

    /** A section's "Mark read". */
    data class MarkRead(
        val threadIds: List<Long>,
    ) : InboxEvent
}

/** The approved "Inbox" screen in `design/screens.html`. */
@Composable
fun InboxScreen(
    state: InboxUiState,
    onEvent: (InboxEvent) -> Unit,
    modifier: Modifier = Modifier,
    /** A tab asked for from outside (the home-screen widget opens Money); [onTabOpened] once it's shown. */
    openTab: InboxTab? = null,
    onTabOpened: () -> Unit = {},
) {
    // Tells Android when Bubble is really there, not only its first frame.
    ReportDrawnWhen { !state.loading }
    androidx.compose.runtime.LaunchedEffect(state.loading) { io.github.saif64.bubble.PerfLog.mark("screen: loading = ${state.loading}") }
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val list = rememberLazyListState()
    val scroll = remember { ScrollDirection() }
    // "All 6" and the folded rows open a filtered list; back returns to the sorted home.
    BackHandler(enabled = state.filter != Filters.ALL && !state.filterOpen && !state.selecting) {
        onEvent(InboxEvent.PickFilter(Filters.ALL))
    }
    // Once per process: neither a return from a chat nor the end of a filter plays the entrance again.
    var entered by rememberSaveable { mutableStateOf(false) }
    // Kept here so the tab survives a trip to a chat and back.
    val pager = rememberPagerState { InboxTab.entries.size }
    LaunchedEffect(openTab) {
        if (openTab == null) return@LaunchedEffect
        if (state.filter != Filters.ALL) onEvent(InboxEvent.PickFilter(Filters.ALL))
        pager.scrollToPage(openTab.ordinal)
        onTabOpened()
    }
    // While the chats are read, the tabs are already here: they only have to fill, not take another screen's place.
    val tabbed = !state.selecting && state.filter == Filters.ALL && (state.loading || state.home != null)
    LaunchedEffect(tabbed, pager.settledPage) { scroll.down = false }
    Box(modifier.fillMaxSize().background(BubbleColors.Background).nestedScroll(scroll)) {
        if (tabbed) {
            GlassBackdrop()
            TabbedHome(
                home = state.home,
                state = state,
                pager = pager,
                onEvent = onEvent,
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                bottom = bottomInset,
                entered = entered,
                onEntered = { entered = true },
            ) { TopBar(onEvent) }
        }
        val placement = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
        if (!tabbed) {
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize(),
                contentPadding =
                    PaddingValues(
                        top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                        bottom = bottomInset + 96.dp,
                    ),
            ) {
                item(key = "bar") { if (state.selecting) SelectBar(state.selected.size, onEvent) else TopBar(onEvent) }
                val home = state.home.takeIf { !state.selecting && state.filter == Filters.ALL }
                item(key = "title") {
                    if (home != null) Heading(home, onEvent) else Title(state.selecting, state.filter, onEvent)
                }
                item(key = "ticket") { CodeTicketSlot(state.ticket.takeIf { home != null }, onEvent) }
                if (home != null) {
                    homeItems(home, state, onEvent, placement)
                } else {
                    items(state.conversations, key = { it.threadId }) {
                        // Rows slide to their new place when a message reorders the list.
                        Box(Modifier.animateItem(placementSpec = placement)) { ConversationRow(it, state, onEvent) }
                    }
                }
                val homeHasRows =
                    home != null && (home.sections.isNotEmpty() || home.pinned.isNotEmpty() || home.stack.isNotEmpty() || home.unknown > 0)
                if (!state.loading && state.conversations.isEmpty() && !homeHasRows) {
                    item(key = "empty") { EmptyInbox(onEvent) }
                }
            }
        }
        if (state.selecting) {
            SelectActions(onEvent, Modifier.align(Alignment.BottomCenter))
        } else {
            BottomBar({ scroll.down }, onEvent, Modifier.align(Alignment.BottomCenter))
        }
        UndoBar(
            visible = state.undo,
            message =
                if (state.cleaned > 0) {
                    pluralStringResource(R.plurals.clean_up_done, state.cleaned, state.cleaned)
                } else {
                    stringResource(R.string.code_deleted)
                },
            onUndo = { onEvent(InboxEvent.UndoDelete) },
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(bottom = 18.dp + 68.pt),
        )
        state.menu?.let { ChatMenuSheet(it, onEvent) }
        if (state.moving.isNotEmpty()) MoveSheet(onEvent)
        if (state.cleaning && state.cleanUp.isNotEmpty()) CleanUpSheet(state.cleanUp, onEvent)
        if (state.filterOpen) {
            FilterMenu(
                state.filters,
                state.filter,
                { onEvent(InboxEvent.PickFilter(it)) },
                { onEvent(InboxEvent.CloseFilter) },
            )
        }
        if (state.deleting.isNotEmpty()) {
            ConfirmSheet(
                message = pluralStringResource(R.plurals.delete_conversations_message, state.deleting.size, state.deleting.size),
                action = pluralStringResource(R.plurals.delete_conversations_action, state.deleting.size, state.deleting.size),
                onConfirm = { onEvent(InboxEvent.ConfirmDelete) },
                onDismiss = { onEvent(InboxEvent.Dismiss) },
            )
        }
    }
}

/** The big cards, the pinned grid, then a card of rows per section. */
private fun LazyListScope.homeItems(
    home: Home,
    state: InboxUiState,
    onEvent: (InboxEvent) -> Unit,
    placement: FiniteAnimationSpec<IntOffset>,
) {
    if (home.stack.isNotEmpty()) {
        item(key = "stack") { Box(Modifier.animateItem(placementSpec = placement)) { UnreadStack(home.stack, onEvent) } }
    }
    if (home.pinned.isNotEmpty()) {
        item(key = "pinned-title") { SectionTitle(stringResource(R.string.inbox_pinned)) }
        items(home.pinned.chunked(2), key = { pair -> "pair-" + pair.joinToString { it.item.threadId.toString() } }) { pair ->
            Box(Modifier.animateItem(placementSpec = placement)) { PinPair(pair, onEvent) }
        }
    }
    home.sections.forEach { section(it, home, state, onEvent, placement) }
    // A home without people still says that strangers wrote.
    if (home.unknown > 0 && home.sections.none { it.section == HomeSection.People }) {
        item(key = "unknown") { UnknownRow(home.unknown, cardShape(true, true, 24.pt), false, onEvent) }
    }
}

/** One section as a card of rows: its newest chats, then "See all" and the lines that belong to it. */
private fun LazyListScope.section(
    shown: SectionRows,
    home: Home,
    state: InboxUiState,
    onEvent: (InboxEvent) -> Unit,
    placement: FiniteAnimationSpec<IntOffset>,
) {
    val section = shown.section
    val more = shown.count > shown.rows.size
    val unknown = home.unknown.takeIf { section == HomeSection.People && it > 0 }
    val month = home.month?.takeIf { section == HomeSection.Banking }
    val lines = shown.rows.size + listOf(more, unknown != null, month != null).count { it }
    item(key = section.name) { SectionTitle(stringResource(section.label), shown.unread, onEvent) }
    itemsIndexed(shown.rows, key = { _, row -> row.item.threadId }) { i, row ->
        Box(Modifier.animateItem(placementSpec = placement)) {
            HomeRowView(row, cardShape(i == 0, i == lines - 1, 24.pt), i > 0, state.swipeRight, state.swipeLeft, onEvent)
        }
    }
    var line = shown.rows.size
    if (more) {
        val last = ++line == lines
        item(key = section.filter) {
            FoldedRow(section.icon, stringResource(R.string.inbox_see_all, shown.count), cardShape(false, last, 24.pt), true) {
                onEvent(InboxEvent.PickFilter(section.filter))
            }
        }
    }
    if (unknown != null) {
        val last = ++line == lines
        item(key = "unknown") { UnknownRow(unknown, cardShape(false, last, 24.pt), true, onEvent) }
    }
    if (month != null) {
        item(key = "month") {
            MonthRow(month, cardShape(false, true, 24.pt), true) { onEvent(InboxEvent.PickFilter(SmartCategory.Money.name)) }
        }
    }
}

@Composable
private fun UnknownRow(
    count: Int,
    shape: Shape,
    divider: Boolean,
    onEvent: (InboxEvent) -> Unit,
) = FoldedRow(BubbleIcons.Unknown, pluralStringResource(R.plurals.inbox_unknown_folded, count, count), shape, divider) {
    onEvent(InboxEvent.PickFilter(SmartCategory.Unknown.name))
}

/** A section title with "Mark read" while any of [unread] is unread. */
@Composable
private fun SectionTitle(
    title: String,
    unread: List<Long>,
    onEvent: (InboxEvent) -> Unit,
) {
    if (unread.isEmpty()) {
        SectionTitle(title)
    } else {
        SectionTitle(title, stringResource(R.string.inbox_mark_read)) { onEvent(InboxEvent.MarkRead(unread)) }
    }
}

/** Which way the last scroll went, in whichever tab or list was under the finger. */
private class ScrollDirection : NestedScrollConnection {
    var down by mutableStateOf(false)

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (consumed.y != 0f) down = consumed.y < 0f
        return Offset.Zero
    }
}

@Composable
private fun Title(
    selecting: Boolean,
    filter: String,
    onEvent: (InboxEvent) -> Unit,
) {
    val settings = stringResource(R.string.settings_title)
    Text(
        // A filtered inbox is titled by its filter ("People").
        stringResource(if (filter == Filters.ALL) R.string.inbox_title else Filters.label(filter)),
        // Select mode shrinks the title to 24dp (screen 9).
        style = if (selecting) BubbleType.LargeTitle.copy(fontSize = 24.sp) else BubbleType.LargeTitle,
        color = BubbleColors.TextPrimary,
        // The mockup's 4dp above the title is already in the top bar's 48dp touch targets.
        modifier =
            Modifier
                .padding(start = 16.dp, bottom = 8.dp)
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
    )
}

/** Screen 9's bar: Done, "n selected", All. */
@Composable
private fun SelectBar(
    count: Int,
    onEvent: (InboxEvent) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FloatingPill(onClick = { onEvent(InboxEvent.Done) }) {
            Text(
                stringResource(R.string.select_done),
                color = BubbleColors.Accent,
                style = BubbleType.RowName.copy(fontWeight = FontWeight.SemiBold),
            )
        }
        Text(
            pluralStringResource(R.plurals.select_count, count, count),
            style = BubbleType.Default.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            color = BubbleColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        FloatingPill(onClick = { onEvent(InboxEvent.SelectAll) }) {
            Text(
                stringResource(R.string.select_all),
                color = BubbleColors.Accent,
                style = BubbleType.Default.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

/** Screen 9's floating bar: Read, Pin, Mute, Delete. */
@Composable
private fun SelectActions(
    onEvent: (InboxEvent) -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = 12.dp, end = 12.dp, bottom = 18.dp)
            .fillMaxWidth()
            .height(58.dp)
            .floatingSurface(RoundedCornerShape(29.dp)),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarAction(BubbleIcons.Delivered, R.string.select_read, BubbleColors.Accent) { onEvent(InboxEvent.Read) }
        BarAction(BubbleIcons.Pin, R.string.select_pin, BubbleColors.Accent) { onEvent(InboxEvent.Pin) }
        BarAction(BubbleIcons.Mute, R.string.select_mute, BubbleColors.Accent) { onEvent(InboxEvent.Mute) }
        BarAction(BubbleIcons.Move, R.string.move_short, BubbleColors.Accent) { onEvent(InboxEvent.AskMove()) }
        BarAction(BubbleIcons.Trash, R.string.select_delete, BubbleColors.Destructive) { onEvent(InboxEvent.Delete) }
    }
}

@Composable
private fun BarAction(
    icon: Int,
    label: Int,
    color: Color,
    onClick: () -> Unit,
) {
    Column(
        Modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(18.dp))
        Text(stringResource(label), style = BubbleType.Default.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), color = color)
    }
}

@Composable
private fun TopBar(onEvent: (InboxEvent) -> Unit) {
    Row(
        // The mockup pads 10/14; the filter button's 48dp touch target adds 5dp round its 38dp circle.
        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 9.dp, top = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FloatingPill(onClick = { onEvent(InboxEvent.Edit) }) {
            Text(
                stringResource(R.string.inbox_edit),
                color = BubbleColors.Accent,
                style = BubbleType.RowName.copy(fontWeight = FontWeight.SemiBold),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            FloatingCircleButton(BubbleIcons.Filter, stringResource(R.string.inbox_filter), { onEvent(InboxEvent.Filter) })
            FloatingCircleButton(BubbleIcons.Sliders, stringResource(R.string.settings_title), { onEvent(InboxEvent.Settings) })
        }
    }
}

@Composable
private fun ConversationRow(
    item: ConversationItem,
    state: InboxUiState,
    onEvent: (InboxEvent) -> Unit,
) {
    // The unread dot sits on the middle of the name's x-height, like CSS `vertical-align: middle`.
    val dotLift = with(LocalDensity.current) { (BubbleType.RowName.fontSize * INTER_X_HEIGHT / 2).roundToPx() }
    val selected = item.threadId in state.selected
    SwipeRow(
        enabled = !state.selecting,
        right = state.swipeRight,
        left = state.swipeLeft,
        onSwipe = { right -> onEvent(InboxEvent.Swipe(item.threadId, right)) },
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(BubbleColors.Background)
                    .combinedClickable(
                        onLongClick = { onEvent(InboxEvent.LongPress(item.threadId)) },
                        onLongClickLabel = stringResource(R.string.select_title),
                    ) { onEvent(if (state.selecting) InboxEvent.ToggleSelect(item.threadId) else InboxEvent.Open(item.threadId)) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.selecting) {
                Check(selected)
                Spacer(Modifier.width(10.dp))
            }
            Avatar(item.title, item.photoUri, 40.dp, Modifier.hero(avatarHeroKey(item.threadId)))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row {
                    if (item.unread) {
                        Box(
                            Modifier
                                .alignBy { it.measuredHeight / 2 + dotLift }
                                .size(8.dp)
                                .background(BubbleColors.Accent, CircleShape),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    // The name hugs its glyphs, so it flies at its own size rather than the row's width.
                    Box(Modifier.weight(1f).alignByBaseline()) {
                        Text(
                            item.title,
                            style = BubbleType.RowName,
                            color = BubbleColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.heroText(nameHeroKey(item.threadId)),
                        )
                    }
                    if (item.muted) {
                        Box(Modifier.align(Alignment.CenterVertically).padding(end = 6.dp)) { MuteIcon() }
                    }
                    Text(item.time, style = BubbleType.Meta, color = BubbleColors.TextSecondary)
                }
                // One line, as the approved mockup (`white-space: nowrap`).
                Text(
                    preview(item),
                    style = BubbleType.Preview,
                    color = BubbleColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                // A CSS 0.5px border draws as one device pixel.
                HorizontalDivider(thickness = Dp.Hairline, color = BubbleColors.Separator)
            }
        }
    }
}

/** `.chk`: a 22dp circle with a 2dp ring (26dp in all, as CSS draws it), green with a check when selected. */
@Composable
private fun Check(on: Boolean) {
    val shape = CircleShape
    Box(
        Modifier
            .size(26.dp)
            .background(if (on) BubbleColors.Accent else Color.Transparent, shape)
            .border(2.dp, if (on) BubbleColors.Accent else BubbleColors.Muted, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(painterResource(BubbleIcons.Check), null, tint = BubbleColors.OnAccent, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun EmptyInbox(onEvent: (InboxEvent) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 110.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FloatingCircleButton(BubbleIcons.Chat, stringResource(R.string.inbox_compose), {
            onEvent(InboxEvent.NewMessage)
        }, size = 84.dp, iconSize = 38.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.inbox_empty_title),
            color = BubbleColors.TextPrimary,
            style = BubbleType.Default.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.inbox_empty_body),
            color = BubbleColors.TextSecondary,
            style = BubbleType.Default.copy(fontSize = 13.sp),
        )
        Spacer(Modifier.height(18.dp))
        Row(
            modifier =
                Modifier
                    .height(42.dp)
                    .background(BubbleColors.Accent, RoundedCornerShape(21.dp))
                    .clickable { onEvent(InboxEvent.NewMessage) }
                    .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(painterResource(BubbleIcons.Compose), null, tint = BubbleColors.OnAccent, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.inbox_compose), color = BubbleColors.OnAccent, fontWeight = FontWeight.ExtraBold)
        }
    }
}

/**
 * The floating search pill and New button (v2): both solid, their shadows drawn outside them, the list passing
 * underneath. [folded] shrinks New to a circle while a list scrolls down.
 */
@Composable
private fun BottomBar(
    folded: () -> Boolean,
    onEvent: (InboxEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(start = 16.pt, end = 16.pt, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.pt),
    ) {
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .heroContainer("search")
                    .squashClickable(Modifier.floatingSurface(RoundedCornerShape(27.pt))) { onEvent(InboxEvent.Search) }
                    .heightIn(min = 54.pt)
                    .padding(horizontal = 18.pt),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.pt),
        ) {
            Icon(painterResource(BubbleIcons.Search), null, tint = BubbleColors.TextSecondary, modifier = Modifier.size(19.pt))
            Text(
                stringResource(R.string.inbox_search_messages),
                style = BubbleType.Default,
                color = BubbleColors.TextSecondary,
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.ptSp, maxFontSize = 16.ptSp),
                modifier = Modifier.weight(1f),
            )
            Icon(painterResource(BubbleIcons.Mic), null, tint = BubbleColors.TextSecondary, modifier = Modifier.size(19.pt))
        }
        NewButton(folded) { onEvent(InboxEvent.NewMessage) }
    }
}

@Composable
private fun NewButton(
    folded: () -> Boolean,
    onClick: () -> Unit,
) {
    val shape = CircleShape
    val compose = stringResource(R.string.inbox_compose)
    val motion = MaterialTheme.motionScheme
    Row(
        modifier =
            Modifier
                .heroContainer("compose")
                .squashClickable(
                    Modifier
                        .dropShadow(shape, Shadow(radius = 20.pt, color = Color.Black, offset = DpOffset(0.dp, 8.pt), alpha = 0.3f))
                        .clip(shape)
                        .background(BubbleColors.Ink),
                    onClickLabel = compose,
                    onClick = onClick,
                ).heightIn(min = 54.pt)
                .padding(horizontal = 17.pt),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(BubbleIcons.Compose), compose, tint = BubbleColors.OnInk, modifier = Modifier.size(20.pt))
        AnimatedVisibility(
            visible = !folded(),
            enter = expandHorizontally(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkHorizontally(motion.defaultSpatialSpec()) + fadeOut(motion.defaultEffectsSpec()),
        ) {
            Text(
                stringResource(R.string.inbox_new),
                style = BubbleType.Default.copy(fontSize = 16.ptSp, fontWeight = FontWeight.Bold),
                color = BubbleColors.OnInk,
                maxLines = 1,
                modifier = Modifier.padding(start = 8.pt, end = 4.pt).clearAndSetSemantics {},
            )
        }
    }
}
