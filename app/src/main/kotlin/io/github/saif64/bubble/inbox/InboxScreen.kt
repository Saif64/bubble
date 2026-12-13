package io.github.saif64.bubble.inbox

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.shadow.Shadow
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.ConfirmSheet
import io.github.saif64.bubble.design.UndoBar
import io.github.saif64.bubble.design.FloatingCircleButton
import io.github.saif64.bubble.design.FloatingPill
import io.github.saif64.bubble.design.INTER_X_HEIGHT
import io.github.saif64.bubble.design.avatarHeroKey
import io.github.saif64.bubble.design.floatingSurface
import io.github.saif64.bubble.design.hero
import io.github.saif64.bubble.design.heroContainer
import io.github.saif64.bubble.design.heroText
import io.github.saif64.bubble.design.nameHeroKey
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.screenMotion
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
)

data class InboxUiState(
    val pinned: List<ConversationItem> = emptyList(),
    val conversations: List<ConversationItem> = emptyList(),
    val loading: Boolean = true,
    /** Select mode (screen 9): opened from Edit or by long-pressing a chat. */
    val selecting: Boolean = false,
    val selected: Set<Long> = emptySet(),
    val swipeRight: SwipeAction = SwipeAction.Pin,
    val swipeLeft: SwipeAction = SwipeAction.Delete,
    /** Chats waiting for the delete confirmation (screen 27). */
    val deleting: Set<Long> = emptySet(),
    /** The smart inbox filter (screen 6): [Filters.ALL] or a category. */
    val filter: String = Filters.ALL,
    val filterOpen: Boolean = false,
    val filters: List<FilterEntry> = emptyList(),
    /** The newest code under five minutes old (v2). */
    val ticket: CodeTicketState? = null,
    /** A deleted code can still be brought back. */
    val undo: Boolean = false,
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

    /** The ticket's Copy: the host puts the code on the clipboard, the ticket then offers Delete. */
    data class CopyCode(
        val id: Long,
        val code: String,
    ) : InboxEvent

    data class DeleteCode(
        val id: Long,
    ) : InboxEvent

    data object UndoDelete : InboxEvent

    /** "Move to People" for the chosen chats (in select mode while filtered). */
    data object MoveToPeople : InboxEvent
}

/** The approved "Inbox" screen in `design/screens.html`. */
@Composable
fun InboxScreen(
    state: InboxUiState,
    onEvent: (InboxEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val list = rememberLazyListState()
    val folded = rememberScrollingDown(list)
    Box(modifier.fillMaxSize().background(BubbleColors.Background)) {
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
            item(key = "title") { Title(state.selecting, state.filter, onEvent) }
            item(key = "ticket") {
                CodeTicketSlot(state.ticket.takeIf { !state.selecting && state.filter == Filters.ALL }, onEvent)
            }
            if (state.pinned.isNotEmpty() && !state.selecting) item(key = "pinned") { PinnedGrid(state.pinned, onEvent) }
            items(state.conversations, key = { it.threadId }) {
                // Rows slide to their new place when a message reorders the list.
                Box(Modifier.animateItem()) { ConversationRow(it, state, onEvent) }
            }
            if (!state.loading && state.conversations.isEmpty() && state.pinned.isEmpty()) {
                item(key = "empty") { EmptyInbox(onEvent) }
            }
        }
        if (state.selecting) {
            // Filtered to a smart category, a wrongly filed chat can be moved to People (the owner's choice).
            val canMove = state.filter != Filters.ALL && state.filter != SmartCategory.People.name
            SelectActions(canMove, onEvent, Modifier.align(Alignment.BottomCenter))
        } else {
            BottomBar(folded, onEvent, Modifier.align(Alignment.BottomCenter))
        }
        UndoBar(
            visible = state.undo,
            message = stringResource(R.string.code_deleted),
            onUndo = { onEvent(InboxEvent.UndoDelete) },
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(bottom = 18.dp + 68.pt),
        )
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

/** True while the last scroll of [list] went down. */
@Composable
private fun rememberScrollingDown(list: LazyListState): Boolean {
    var down by remember { mutableStateOf(false) }
    LaunchedEffect(list) {
        var index = 0
        var offset = 0
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { (i, o) ->
            down = i > index || (i == index && o > offset)
            index = i
            offset = o
        }
    }
    return down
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
    canMove: Boolean,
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
        if (canMove) BarAction(BubbleIcons.Users, R.string.filter_people, BubbleColors.Accent) { onEvent(InboxEvent.MoveToPeople) }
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
private fun PinnedGrid(
    pinned: List<ConversationItem>,
    onEvent: (InboxEvent) -> Unit,
) {
    Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        pinned.chunked(3).forEach { row ->
            // Bottom-aligned, so the pictures stay in line while a glimpse rises above one of them.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                row.forEach { item ->
                    Column(
                        modifier = Modifier.weight(1f).clickable { onEvent(InboxEvent.Open(item.threadId)) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Glimpse(item.snippet, visible = item.unread && item.snippet.isNotBlank())
                        Box {
                            Avatar(item.title, item.photoUri, 68.dp, Modifier.hero(avatarHeroKey(item.threadId)))
                            if (item.unread) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .size(17.dp)
                                        .border(2.dp, BubbleColors.Background, CircleShape)
                                        .background(BubbleColors.Accent, CircleShape),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            item.title,
                            style = BubbleType.Meta.copy(fontSize = 11.sp),
                            color = BubbleColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.heroText(nameHeroKey(item.threadId)),
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * As on iOS, an unread pinned chat shows its newest text in a small bubble that floats up over its picture, and
 * sinks away once the chat is read.
 */
@Composable
private fun Glimpse(
    text: String,
    visible: Boolean,
) {
    AnimatedVisibility(
        visible = visible,
        enter =
            expandVertically(screenMotion(), expandFrom = Alignment.Bottom) +
                scaleIn(screenMotion(), initialScale = 0.6f, transformOrigin = BottomCenter) +
                fadeIn(),
        exit =
            shrinkVertically(screenMotion(), shrinkTowards = Alignment.Bottom) +
                scaleOut(screenMotion(), targetScale = 0.6f, transformOrigin = BottomCenter) +
                fadeOut(),
    ) {
        Box(Modifier.padding(bottom = 4.dp), contentAlignment = Alignment.BottomCenter) {
            Text(
                text,
                style = BubbleType.Meta.copy(fontSize = 11.sp),
                color = BubbleColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .padding(bottom = 3.dp)
                        .widthIn(max = 104.dp)
                        .background(BubbleColors.IncomingBubble, RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
            )
            // The tail: a small turned square under the bubble, pointing at the picture.
            Box(Modifier.size(7.dp).rotate(45f).background(BubbleColors.IncomingBubble))
        }
    }
}

private val BottomCenter = TransformOrigin(0.5f, 1f)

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
            // A pinned chat's picture flies from the pinned circle instead: two with one key would fight.
            val pinnedAbove = !state.selecting && state.pinned.any { it.threadId == item.threadId }
            Avatar(item.title, item.photoUri, 40.dp, if (pinnedAbove) Modifier else Modifier.hero(avatarHeroKey(item.threadId)))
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
                            modifier = if (pinnedAbove) Modifier else Modifier.heroText(nameHeroKey(item.threadId)),
                        )
                    }
                    Text(item.time, style = BubbleType.Meta, color = BubbleColors.TextSecondary)
                }
                // One line, as the approved mockup (`white-space: nowrap`).
                Text(
                    item.snippet,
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
 * underneath. [folded] shrinks New to a circle while the list scrolls down.
 */
@Composable
private fun BottomBar(
    folded: Boolean,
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
                style = BubbleType.Default.copy(fontSize = 16.ptSp),
                color = BubbleColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(painterResource(BubbleIcons.Mic), null, tint = BubbleColors.TextSecondary, modifier = Modifier.size(19.pt))
        }
        NewButton(folded) { onEvent(InboxEvent.NewMessage) }
    }
}

@Composable
private fun NewButton(
    folded: Boolean,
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
            visible = !folded,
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
