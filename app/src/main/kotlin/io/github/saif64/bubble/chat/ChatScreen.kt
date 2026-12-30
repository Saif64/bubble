package io.github.saif64.bubble.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleLook
import io.github.saif64.bubble.design.BubbleShapes
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.ChatWallpaper
import io.github.saif64.bubble.design.ConfirmSheet
import io.github.saif64.bubble.design.Display
import io.github.saif64.bubble.design.FloatingCircleButton
import io.github.saif64.bubble.design.MessageBubble
import io.github.saif64.bubble.design.UriImage
import io.github.saif64.bubble.design.Wallpaper
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.screenMotion
import io.github.saif64.bubble.design.squashClickable
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.smart.TextLink
import io.github.saif64.bubble.sms.Sim
import io.github.saif64.bubble.sms.SmsParts
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter

data class ChatUiState(
    val title: String = "",
    val photoUri: String? = null,
    /** Null for senders that can't be called back, like "bKash" or a group. */
    val callNumber: String? = null,
    val rows: List<ChatRow> = emptyList(),
    /** How many messages [rows] were made from: long chats load a page at a time. */
    val messageCount: Int = 0,
    /** The SIM this thread sends from; null on single-SIM phones, where no pill shows. */
    val sim: Sim? = null,
    /** Set once the draft needs more than one SMS. */
    val parts: SmsParts? = null,
    val canSend: Boolean = false,
    /** The long-press menu (screen 2), open on one message. */
    val menu: MessageMenu? = null,
    /** A message waiting for the delete confirmation (screen 27). */
    val deleting: Long? = null,
    /** A group chat made elsewhere: readable, but replying waits for v1.1. */
    val group: Boolean = false,
    /** A photo or contact waiting in the composer. */
    val attachment: Attachment? = null,
    /** Set for a money sender: the chat opens on these, with the SMS one tab away. */
    val receipts: List<ReceiptItem>? = null,
    /** What [receipts] add up to: the balance, the month, the places (v2.7). */
    val money: MoneySummary? = null,
)

sealed interface ChatEvent {
    data object Back : ChatEvent

    /** "I know this one" on a balance jump: the text with id [id] stops being flagged (v2.7). */
    data class KnowGap(
        val id: Long,
    ) : ChatEvent

    /** The balance under which a money text's notification says it is low. */
    data class LowBalance(
        val minor: Long,
    ) : ChatEvent

    data class LowAlert(
        val on: Boolean,
    ) : ChatEvent

    data object Call : ChatEvent

    data object Profile : ChatEvent

    data object Attach : ChatEvent

    data object Voice : ChatEvent

    data object Send : ChatEvent

    data object SwitchSim : ChatEvent

    /** Scrolled near the oldest message loaded. */
    data object Older : ChatEvent

    data class Retry(
        val id: Long,
    ) : ChatEvent

    data class ToggleInfo(
        val id: Long,
    ) : ChatEvent

    data class LongPress(
        val id: Long,
    ) : ChatEvent

    data class React(
        val emoji: String,
    ) : ChatEvent

    data object MoreReactions : ChatEvent

    data object Copy : ChatEvent

    data object CopyCode : ChatEvent

    data object CopyAmount : ChatEvent

    data object Forward : ChatEvent

    data object Info : ChatEvent

    /** "Hide" in the long-press menu: the message goes behind the phone's lock. */
    data object Hide : ChatEvent

    data object AskDelete : ChatEvent

    data object ConfirmDelete : ChatEvent

    /** Closes the menu or the delete sheet. */
    data object Dismiss : ChatEvent

    /** Long-press on send: the Send later sheet. */
    data object SendLater : ChatEvent

    /** Tap on a photo or file in a message. */
    data class OpenAttachment(
        val attachment: Attachment,
    ) : ChatEvent

    /** The × on a photo waiting in the composer. */
    data object RemoveAttachment : ChatEvent

    /** The "Copy ৳…" chip under a received amount. */
    data class CopyText(
        val text: String,
    ) : ChatEvent

    /** Tap on a web address, email or number inside a message. */
    data class OpenLink(
        val link: TextLink,
    ) : ChatEvent

    /** "Select text" in the long-press menu: the message on a sheet, to copy a part of it. */
    data object SelectText : ChatEvent

    /** "Remind me" in the long-press menu, or "Cancel reminder" when one is set. */
    data object Remind : ChatEvent

    /** Tap on a scheduled (dashed) bubble. */
    data class EditScheduled(
        val id: Long,
    ) : ChatEvent
}

/** Older messages are asked for this many rows before the list runs out, so the scroll never has to wait. */
internal const val NEAR_END = 30

/** Text inside the thread uses the mockup's 1.3 line height. */
private fun threadText(size: Int) = BubbleType.Default.copy(fontSize = size.sp, lineHeight = (size * 1.3f).sp)

private val MetaText = threadText(11)
private val CardText = threadText(14)

private val BadgeText = BubbleType.Default.copy(fontSize = 12.sp, fontWeight = FontWeight.Black)

/** The approved "Chat" screen and screen 4's states in `design/screens.html`. */
@Composable
fun ChatScreen(
    state: ChatUiState,
    draft: TextFieldState,
    onEvent: (ChatEvent) -> Unit,
    modifier: Modifier = Modifier,
    wallpaper: ChatWallpaper = ChatWallpaper(),
    avatarModifier: Modifier = Modifier,
    nameModifier: Modifier = Modifier,
    quickReplies: List<String> = emptyList(),
) {
    val density = LocalDensity.current
    // Over a wallpaper the header and composer fade into a soft shade instead of the background colour.
    val fade = if (wallpaper.choice == 0) BubbleColors.Background else Color.Black.copy(alpha = 0.45f)
    var headerHeight by remember { mutableStateOf(0.dp) }
    var composerHeight by remember { mutableStateOf(0.dp) }
    val list = rememberLazyListState()
    val focus = remember { FocusRequester() }
    var showReceipts by rememberSaveable { mutableStateOf(true) }
    val receipts = state.receipts.takeIf { showReceipts }
    var receiptFilter by rememberSaveable { mutableStateOf(ReceiptFilter.ALL) }
    var receiptPage by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(receipts != null && receiptPage != null) { receiptPage = null }
    // Where each bubble is, so the long-press menu can lift it in place. Only the lifted one is watched: the others
    // move on every frame of a scroll.
    val bounds = remember { HashMap<Long, Rect>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val menu = state.menu
    val lifted by rememberUpdatedState(menu?.id)
    var moved by remember { mutableStateOf<Pair<Long, Rect>?>(null) }
    val onBounds =
        remember {
            { id: Long, rect: Rect ->
                val place = rect.translate(-origin)
                bounds[id] = place
                if (id == lifted) moved = id to place
            }
        }
    // A chat opens on its newest message and stays there as texts arrive, the bars are measured and the keyboard
    // opens, until the user scrolls up.
    var following by rememberSaveable { mutableStateOf(true) }
    // The row "See the SMS" asked for, until the message box that shows with it is measured.
    var sought by remember { mutableIntStateOf(-1) }
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress }
            .drop(1)
            .filter { !it }
            .collect { following = !list.canScrollForward }
    }
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress && list.firstVisibleItemIndex < NEAR_END }
            .filter { it }
            .collect { onEvent(ChatEvent.Older) }
    }
    // A new text rises from behind the composer; opening the chat and measuring the bars jump straight there.
    var shownRows by remember { mutableIntStateOf(0) }
    SideEffect {
        if (shownRows == 0 && following && sought < 0 && state.rows.isNotEmpty()) {
            list.requestScrollToItem(state.rows.lastIndex, Int.MAX_VALUE / 2)
        }
    }
    LaunchedEffect(state.rows.size, headerHeight, composerHeight, receipts == null) {
        if (sought >= 0 && receipts == null) {
            list.scrollToItem(sought)
            if (composerHeight > 0.dp) {
                sought = -1
                following = !list.canScrollForward
            }
        }
        if (following && state.rows.isNotEmpty()) {
            // The new row is laid out behind the composer first; then the list rises by exactly its height.
            if (state.rows.size > shownRows && shownRows > 0) withFrameNanos { }
            val info = list.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            val rise = last?.let { it.offset + it.size - info.viewportEndOffset + info.afterContentPadding } ?: 0
            if (shownRows in 1 until state.rows.size && last?.index == state.rows.lastIndex && rise > 0) {
                list.animateScrollBy(rise.toFloat(), screenMotion())
            } else {
                list.scrollToItem(state.rows.lastIndex, Int.MAX_VALUE / 2)
            }
        }
        shownRows = state.rows.size
    }
    Box(modifier.fillMaxSize().background(BubbleColors.Background).onGloballyPositioned { origin = it.positionInRoot() }) {
        // Everything behind the long-press menu blurs (screen 2).
        val behind = if (menu != null) Modifier.blur(3.dp) else Modifier
        Wallpaper(wallpaper, Modifier.matchParentSize().then(behind))
        if (receipts != null) {
            ReceiptList(
                receipts,
                PaddingValues(
                    top = headerHeight + 8.dp,
                    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp,
                ),
                onCopy = { onEvent(ChatEvent.CopyText(it)) },
                onOriginal = { id ->
                    // An older receipt's text is further up than where the chat opens.
                    sought = state.rows.indexOfFirst { it is ChatRow.Bubble && it.id == id }
                    following = sought < 0
                    showReceipts = false
                },
                money = state.money,
                filter = receiptFilter,
                onFilter = { receiptFilter = it },
                onOpen = { receiptPage = it },
                onOlder = { onEvent(ChatEvent.Older) },
            )
        }
        // Laid out first with its messages in it, and at the newest: never at the oldest and then moved down.
        if (receipts == null && state.rows.isNotEmpty()) {
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize().then(behind),
                contentPadding = PaddingValues(start = 14.pt, end = 14.pt, top = headerHeight + 8.dp, bottom = composerHeight + 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(state.rows, key = { it.key }) {
                    Box(Modifier.animateItem()) { ThreadRow(it, onEvent, onBounds) }
                }
            }
        }
        Header(
            state,
            onEvent,
            fade,
            avatarModifier,
            nameModifier,
            Modifier.align(Alignment.TopCenter).then(behind).onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
            tabs = state.receipts?.let { { ReceiptTabs(showReceipts) { showReceipts = it } } },
        )
        // Nothing to type at a receipt.
        if (receipts == null) {
            Composer(
                draft = draft,
                placeholder =
                    stringResource(
                        when {
                            state.group -> R.string.chat_field_group
                            state.attachment != null -> R.string.chat_field_mms
                            else -> R.string.chat_field_sms
                        },
                    ),
                attachment = state.attachment,
                onRemoveAttachment = { onEvent(ChatEvent.RemoveAttachment) },
                sim = state.sim,
                parts = state.parts,
                canSend = state.canSend,
                onAttach = { onEvent(ChatEvent.Attach) },
                onVoice = { onEvent(ChatEvent.Voice) },
                onSend = { onEvent(ChatEvent.Send) },
                onSwitchSim = { onEvent(ChatEvent.SwitchSim) },
                focus = focus,
                fade = fade,
                onSendLater = { onEvent(ChatEvent.SendLater) },
                // Only a number can answer: bKash and groups get none.
                quickReplies = if (state.callNumber != null && !state.group) quickReplies else emptyList(),
                modifier =
                    Modifier.align(Alignment.BottomCenter).then(behind).onSizeChanged {
                        composerHeight =
                            with(density) { it.height.toDp() }
                    },
            )
        }
        if (menu != null) {
            MessageMenuOverlay(menu, moved?.takeIf { it.first == menu.id }?.second ?: bounds[menu.id], onEvent, onReply = {
                onEvent(ChatEvent.Dismiss)
                focus.requestFocus()
            })
        }
        if (state.deleting != null) {
            ConfirmSheet(
                message = stringResource(R.string.chat_delete_message),
                action = stringResource(R.string.chat_delete_action),
                onConfirm = { onEvent(ChatEvent.ConfirmDelete) },
                onDismiss = { onEvent(ChatEvent.Dismiss) },
            )
        }
        // The receipts' own pages over them (v2.7): the balance trail, where the money went, a receipt to share.
        val all = state.receipts
        AnimatedContent(
            targetState = receiptPage.takeIf { receipts != null },
            transitionSpec = {
                (fadeIn(screenMotion()) + slideInHorizontally(screenMotion()) { it / 6 }) togetherWith fadeOut(screenMotion())
            },
            label = "receiptPage",
        ) { page ->
            if (page != null && all != null) {
                ReceiptPage(
                    page,
                    all,
                    state.money,
                    state.title,
                    onBack = { receiptPage = null },
                    onEvent = onEvent,
                    onFilter = { receiptFilter = it },
                )
            }
        }
    }
}

@Composable
private fun ThreadRow(
    row: ChatRow,
    onEvent: (ChatEvent) -> Unit,
    onBounds: (Long, Rect) -> Unit,
) {
    when (row) {
        is ChatRow.Stamp -> {
            Text(
                if (row.first) stringResource(R.string.chat_stamp_first, row.text) else row.text,
                style = MetaText,
                color = BubbleColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
            )
        }

        is ChatRow.Bubble -> {
            BubbleRow(row, onEvent, onBounds)
        }

        is ChatRow.Delivered -> {
            val text = row.simSlot?.let { stringResource(R.string.chat_delivered_sim, it) } ?: stringResource(R.string.chat_delivered)
            Meta(text, BubbleColors.TextSecondary, icon = BubbleIcons.Delivered)
        }

        is ChatRow.Failed -> {
            // Grey, not red: the approved render's `.meta` colour wins over `.red`.
            Meta(
                stringResource(R.string.chat_failed),
                BubbleColors.TextSecondary,
                modifier = Modifier.clickable(role = Role.Button) { onEvent(ChatEvent.Retry(row.id)) },
            )
        }

        is ChatRow.Scheduled -> {
            Column(
                Modifier.fillMaxWidth().padding(top = 8.dp).clickable(role = Role.Button) { onEvent(ChatEvent.EditScheduled(row.id)) },
                horizontalAlignment = Alignment.End,
            ) {
                MessageBubble(row.text, outgoing = true, look = BubbleLook.Scheduled)
                Spacer(Modifier.height(2.dp))
                if (row.failed) {
                    Meta(stringResource(R.string.chat_scheduled_failed), BubbleColors.Destructive, icon = BubbleIcons.Clock)
                } else {
                    Meta(stringResource(R.string.chat_scheduled, row.time), BubbleColors.TextSecondary, icon = BubbleIcons.Clock)
                }
            }
        }

        is ChatRow.Info -> {
            InfoCard(row)
        }
    }
}

/** A message's photos and files, then its text; or the download prompt for an MMS not fetched yet. */
@Composable
private fun MessageContent(
    row: ChatRow.Bubble,
    onEvent: (ChatEvent) -> Unit,
    modifier: Modifier,
) {
    val dimmed = row.status == MessageStatus.Failed || row.status == MessageStatus.Pending
    val look = if (dimmed) BubbleLook.Dimmed else BubbleLook.Normal
    Column(modifier, horizontalAlignment = if (row.outgoing) Alignment.End else Alignment.Start) {
        row.attachments.forEach { attachment ->
            if (attachment.isImage) {
                UriImage(
                    attachment.uri,
                    Modifier
                        .padding(bottom = 2.dp)
                        .size(170.dp, 120.dp)
                        .clip(BubbleShapes.Bubble)
                        .clickable { onEvent(ChatEvent.OpenAttachment(attachment)) },
                )
            } else {
                val card = attachment.type.contains("vcard", ignoreCase = true)
                MessageBubble(
                    stringResource(if (card) R.string.chat_contact_card else R.string.chat_file),
                    row.outgoing,
                    modifier = Modifier.clickable { onEvent(ChatEvent.OpenAttachment(attachment)) },
                    look = look,
                )
            }
        }
        if (row.downloadable) {
            MessageBubble(
                stringResource(R.string.chat_mms_download),
                row.outgoing,
                tail = row.tail,
                modifier = Modifier.clickable { onEvent(ChatEvent.Retry(row.id)) },
            )
        } else if (row.text.isNotEmpty() || row.attachments.isEmpty()) {
            MessageBubble(
                row.text,
                row.outgoing,
                tail = row.tail,
                reaction = row.reaction,
                look = look,
                highlight = row.amount?.range,
                links = row.links,
                onLink = { onEvent(ChatEvent.OpenLink(it)) },
            )
        }
    }
}

/** "Copy ৳1,200" under a received amount; it says Copied once tapped. */
@Composable
private fun CopyAmountChip(
    amount: AmountSpan,
    onEvent: (ChatEvent) -> Unit,
) {
    var copied by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(if (copied) R.string.chat_copied_amount else R.string.chat_copy_amount, taka(amount.minor))
    Row(
        Modifier
            .padding(top = 6.pt)
            .squashClickable(
                Modifier.clip(CircleShape).background(BubbleColors.Surface).border(1.pt, BubbleColors.Border, CircleShape),
            ) {
                copied = true
                onEvent(ChatEvent.CopyText(plainAmount(amount.minor)))
            }.heightIn(min = 32.pt)
            .padding(horizontal = 12.pt),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.pt),
    ) {
        Icon(
            painterResource(if (copied) BubbleIcons.Check else BubbleIcons.Copy),
            null,
            tint = BubbleColors.TextPrimary,
            modifier = Modifier.size(14.pt),
        )
        Text(label, style = BubbleType.Default.copy(fontSize = 13.ptSp, fontWeight = FontWeight.SemiBold), color = BubbleColors.TextPrimary)
    }
}

@Composable
private fun BubbleRow(
    row: ChatRow.Bubble,
    onEvent: (ChatEvent) -> Unit,
    onBounds: (Long, Rect) -> Unit,
) {
    val failed = row.status == MessageStatus.Failed
    val info = stringResource(R.string.chat_info)
    val retry = stringResource(R.string.chat_retry)
    val notDelivered = stringResource(R.string.chat_failed_badge)
    // A new run starts 8dp lower; the mockup gives a failed message 10dp.
    val top =
        when {
            !row.gap -> 0.dp
            failed -> 10.dp
            else -> 8.dp
        }
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = top)
                // Swiping a message left shows its info card (screen 4); screen readers get it as an action.
                .pointerInput(row.id, onEvent) {
                    var dragged = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragEnd = { if (dragged < -48.dp.toPx()) onEvent(ChatEvent.ToggleInfo(row.id)) },
                    ) { _, amount -> dragged += amount }
                }.semantics {
                    customActions =
                        listOf(
                            CustomAccessibilityAction(info) {
                                onEvent(ChatEvent.ToggleInfo(row.id))
                                true
                            },
                        )
                },
        contentAlignment = if (row.outgoing) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Column {
            Row(
                modifier =
                    Modifier.combinedClickable(
                        onClickLabel = if (failed) retry else null,
                        onLongClickLabel = stringResource(R.string.chat_more_actions),
                        onLongClick = { onEvent(ChatEvent.LongPress(row.id)) },
                    ) { if (failed) onEvent(ChatEvent.Retry(row.id)) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MessageContent(row, onEvent, Modifier.onGloballyPositioned { onBounds(row.id, it.boundsInRoot()) })
                if (failed) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .size(20.dp)
                            .background(BubbleColors.Destructive, CircleShape)
                            .clearAndSetSemantics { contentDescription = notDelivered },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("!", style = BadgeText, color = BubbleColors.TextPrimary)
                    }
                }
            }
            row.amount?.let { CopyAmountChip(it, onEvent) }
            if (row.reminded) Meta(stringResource(R.string.chat_reminder_set), BubbleColors.TextSecondary, icon = BubbleIcons.Bell)
        }
    }
}

/** A small status line under a message, right-aligned like the mockup's `.meta`. */
@Composable
private fun Meta(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: Int? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(top = 2.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(12.dp))
        Text(text, style = MetaText, color = color)
    }
}

@Composable
private fun InfoCard(row: ChatRow.Info) {
    Box(Modifier.fillMaxWidth().padding(top = 14.dp), contentAlignment = if (row.outgoing) Alignment.TopEnd else Alignment.TopStart) {
        val shape = RoundedCornerShape(16.dp)
        Column(
            Modifier
                .width(200.dp)
                .dropShadow(shape, Shadow(radius = 30.dp, color = Color.Black, offset = DpOffset(0.dp, 12.dp), alpha = 0.8f))
                .background(BubbleColors.Surface2, shape),
        ) {
            row.entries.forEachIndexed { i, entry ->
                // A CSS 0.5px border draws as one device pixel.
                if (i > 0) HorizontalDivider(thickness = Dp.Hairline, color = BubbleColors.Surface3)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(entry.field.label), style = CardText, color = BubbleColors.TextSecondary)
                    val value =
                        when (entry.field) {
                            InfoField.Parts -> stringResource(R.string.chat_info_parts_value, entry.value)
                            else -> entry.value
                        }
                    Text(value, style = CardText, color = BubbleColors.TextPrimary)
                }
            }
        }
    }
}

private val InfoField.label
    get() =
        when (this) {
            InfoField.Sent -> R.string.chat_info_sent
            InfoField.Received -> R.string.chat_info_received
            InfoField.Delivered -> R.string.chat_info_delivered
            InfoField.From -> R.string.chat_info_from
            InfoField.To -> R.string.chat_info_to
            InfoField.Parts -> R.string.chat_info_parts
        }

/** One row (v2): back, the person, call. Messages fade out as they scroll up under it. */
@Composable
private fun Header(
    state: ChatUiState,
    onEvent: (ChatEvent) -> Unit,
    fade: Color,
    avatarModifier: Modifier,
    nameModifier: Modifier,
    modifier: Modifier,
    tabs: (@Composable () -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().background(fade)) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 12.pt, vertical = 6.pt),
            horizontalArrangement = Arrangement.spacedBy(10.pt),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingCircleButton(
                BubbleIcons.Back,
                stringResource(R.string.chat_back),
                { onEvent(ChatEvent.Back) },
                size = 44.pt,
                iconSize = 20.pt,
                tint = BubbleColors.TextPrimary,
            )
            Row(
                Modifier
                    .weight(1f)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.chat_open_profile)) {
                        onEvent(ChatEvent.Profile)
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.pt),
            ) {
                Avatar(state.title, state.photoUri, 40.pt, avatarModifier)
                Column {
                    Text(
                        state.title,
                        style = BubbleType.Default.copy(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 18.ptSp),
                        color = BubbleColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = nameModifier,
                    )
                    Text(
                        when {
                            state.group -> stringResource(R.string.chat_subtitle_group)
                            state.sim != null -> stringResource(R.string.chat_subtitle_sim, state.sim.slot)
                            else -> stringResource(R.string.chat_subtitle_sms)
                        },
                        style = BubbleType.Default.copy(fontSize = 13.ptSp),
                        color = BubbleColors.TextSecondary,
                        maxLines = 1,
                    )
                }
            }
            if (state.callNumber != null) {
                FloatingCircleButton(
                    BubbleIcons.Call,
                    stringResource(R.string.chat_call),
                    { onEvent(ChatEvent.Call) },
                    size = 44.pt,
                    iconSize = 19.pt,
                    tint = BubbleColors.TextPrimary,
                )
            }
        }
        tabs?.invoke()
        HorizontalDivider(thickness = 1.pt, color = BubbleColors.Separator)
    }
}
