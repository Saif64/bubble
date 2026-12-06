package io.github.saif64.bubble.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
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
import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleLook
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.FloatingCircleButton
import io.github.saif64.bubble.design.MessageBubble
import io.github.saif64.bubble.design.floatingSurface
import io.github.saif64.bubble.sms.Sim
import io.github.saif64.bubble.sms.SmsParts

data class ChatUiState(
    val title: String = "",
    val photoUri: String? = null,
    /** Null for senders that can't be called back, like "bKash" or a group. */
    val callNumber: String? = null,
    val rows: List<ChatRow> = emptyList(),
    /** The SIM this thread sends from; null on single-SIM phones, where no pill shows. */
    val sim: Sim? = null,
    /** Set once the draft needs more than one SMS. */
    val parts: SmsParts? = null,
    val canSend: Boolean = false,
)

sealed interface ChatEvent {
    data object Back : ChatEvent

    data object Call : ChatEvent

    data object Profile : ChatEvent

    data object Attach : ChatEvent

    data object Voice : ChatEvent

    data object Send : ChatEvent

    data object SwitchSim : ChatEvent

    data class Retry(
        val id: Long,
    ) : ChatEvent

    data class ToggleInfo(
        val id: Long,
    ) : ChatEvent
}

/** Text inside the thread uses the mockup's 1.3 line height. */
private fun threadText(size: Int) = BubbleType.Default.copy(fontSize = size.sp, lineHeight = (size * 1.3f).sp)

private val MetaText = threadText(11)
private val CardText = threadText(14)

// Outside the thread the mockup uses CSS's "normal" line height.
private val NameText = BubbleType.Default.copy(fontSize = 11.sp)
private val PillText = BubbleType.Default.copy(fontSize = 12.sp)
private val FieldText = BubbleType.Default.copy(color = BubbleColors.TextPrimary)
private val BadgeText = BubbleType.Default.copy(fontSize = 12.sp, fontWeight = FontWeight.Black)

/** The approved "Chat" screen and screen 4's states in `design/screens.html`. */
@Composable
fun ChatScreen(
    state: ChatUiState,
    draft: TextFieldState,
    onEvent: (ChatEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var headerHeight by remember { mutableStateOf(0.dp) }
    var composerHeight by remember { mutableStateOf(0.dp) }
    val list = rememberLazyListState()
    // Follow new messages and the keyboard opening, but only if the thread was already at its newest message.
    LaunchedEffect(state.rows.size, composerHeight) {
        if (state.rows.isNotEmpty() && !list.canScrollForward) list.scrollToItem(state.rows.lastIndex)
    }
    Box(modifier.fillMaxSize().background(BubbleColors.Background)) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = headerHeight + 8.dp, bottom = composerHeight + 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(state.rows, key = { it.key }) { ThreadRow(it, onEvent) }
        }
        Header(
            state,
            onEvent,
            Modifier.align(Alignment.TopCenter).onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
        )
        Composer(
            state,
            draft,
            onEvent,
            Modifier.align(Alignment.BottomCenter).onSizeChanged { composerHeight = with(density) { it.height.toDp() } },
        )
    }
}

@Composable
private fun ThreadRow(
    row: ChatRow,
    onEvent: (ChatEvent) -> Unit,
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
            BubbleRow(row, onEvent)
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
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.End) {
                MessageBubble(row.text, outgoing = true, look = BubbleLook.Scheduled)
                Spacer(Modifier.height(2.dp))
                Meta(stringResource(R.string.chat_scheduled, row.time), BubbleColors.TextSecondary, icon = BubbleIcons.Clock)
            }
        }

        is ChatRow.Info -> {
            InfoCard(row)
        }
    }
}

@Composable
private fun BubbleRow(
    row: ChatRow.Bubble,
    onEvent: (ChatEvent) -> Unit,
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
        Row(
            modifier = if (failed) Modifier.clickable(onClickLabel = retry) { onEvent(ChatEvent.Retry(row.id)) } else Modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val dimmed = failed || row.status == MessageStatus.Pending
            MessageBubble(
                row.text,
                row.outgoing,
                tail = row.tail,
                reaction = row.reaction,
                look = if (dimmed) BubbleLook.Dimmed else BubbleLook.Normal,
            )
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

@Composable
private fun Header(
    state: ChatUiState,
    onEvent: (ChatEvent) -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                // Messages fade out as they scroll up under the header.
                .background(Brush.verticalGradient(0.8f to BubbleColors.Background, 1f to Color.Transparent))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                // The buttons' 48dp touch targets add 5dp round each 38dp circle; the mockup pads 6/12/10.
                .padding(start = 7.dp, end = 7.dp, top = 1.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        FloatingCircleButton(BubbleIcons.Back, stringResource(R.string.chat_back), { onEvent(ChatEvent.Back) }, iconSize = 20.dp)
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .padding(top = 5.dp)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.chat_open_profile),
                    ) { onEvent(ChatEvent.Profile) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Avatar(state.title, state.photoUri, 42.dp)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.chat_name, state.title),
                style = NameText,
                color = BubbleColors.TextBright,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.floatingSurface(RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        if (state.callNumber != null) {
            FloatingCircleButton(BubbleIcons.Call, stringResource(R.string.chat_call), { onEvent(ChatEvent.Call) })
        } else {
            Spacer(Modifier.size(48.dp))
        }
    }
}

@Composable
private fun Composer(
    state: ChatUiState,
    draft: TextFieldState,
    onEvent: (ChatEvent) -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to BubbleColors.Background))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            // 18dp from the bottom to the field, as in the mockup, less the + button's 5dp touch-target margin.
            .padding(top = 16.dp, bottom = 13.dp),
    ) {
        if (state.sim != null || state.parts != null) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val sim = state.sim
                if (sim != null) {
                    SmallPill(stringResource(R.string.chat_from_sim, sim.label), icon = BubbleIcons.Sim) { onEvent(ChatEvent.SwitchSim) }
                } else {
                    Spacer(Modifier)
                }
                state.parts?.let { SmallPill(stringResource(R.string.chat_parts, it.used, it.capacity, it.parts)) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 7.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            FloatingCircleButton(
                BubbleIcons.Plus,
                stringResource(R.string.chat_attach),
                { onEvent(ChatEvent.Attach) },
                tint = BubbleColors.IconSoft,
            )
            Spacer(Modifier.width(3.dp))
            Field(state.canSend, draft, onEvent, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Field(
    canSend: Boolean,
    draft: TextFieldState,
    onEvent: (ChatEvent) -> Unit,
    modifier: Modifier,
) {
    val typing = draft.text.isNotEmpty()
    Row(
        modifier
            .heightIn(min = 38.dp)
            .floatingSurface(RoundedCornerShape(19.dp))
            .padding(start = 14.dp, end = if (typing) 4.dp else 12.dp),
        // A long draft grows the field upwards; send and mic stay on its last line.
        verticalAlignment = Alignment.Bottom,
    ) {
        BasicTextField(
            state = draft,
            modifier = Modifier.weight(1f).align(Alignment.CenterVertically).padding(vertical = 9.dp),
            textStyle = FieldText,
            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
            cursorBrush = SolidColor(BubbleColors.Accent),
            decorator = { field ->
                Box {
                    if (!typing) {
                        Text(
                            stringResource(R.string.chat_field_sms),
                            style = FieldText,
                            color = BubbleColors.TextTertiary,
                            maxLines = 1,
                        )
                    }
                    field()
                }
            },
        )
        if (typing) {
            Box(
                Modifier
                    .padding(bottom = 5.dp)
                    .size(28.dp)
                    .background(BubbleColors.Accent, CircleShape)
                    .clickable(
                        enabled = canSend,
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.chat_send),
                    ) { onEvent(ChatEvent.Send) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(BubbleIcons.Send),
                    stringResource(R.string.chat_send),
                    tint = BubbleColors.TextPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            Icon(
                painterResource(BubbleIcons.Mic),
                stringResource(R.string.chat_voice),
                tint = BubbleColors.TextSecondary,
                modifier = Modifier.padding(bottom = 11.dp).size(16.dp).clickable(role = Role.Button) { onEvent(ChatEvent.Voice) },
            )
        }
    }
}

/** The mockup's `.simp`: a 12sp label on a floating surface, used for the SIM and the part counter. */
@Composable
private fun SmallPill(
    text: String,
    icon: Int? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .floatingSurface(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, tint = BubbleColors.TextSoft, modifier = Modifier.size(14.dp))
        Text(text, style = PillText, color = BubbleColors.TextSoft, modifier = Modifier.widthIn(max = 220.dp), maxLines = 1)
    }
}
