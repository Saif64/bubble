package io.github.saif64.bubble.island

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.Display
import io.github.saif64.bubble.design.Inter
import io.github.saif64.bubble.design.avatarColor
import io.github.saif64.bubble.design.initialOf
import io.github.saif64.bubble.notify.NotifyPalette
import io.github.saif64.bubble.smartinbox.spacedCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The island's colours: black, whatever the theme, as the camera is. */
private object IslandColors {
    val Black = Color(0xFF000000)
    val Soft = Color(0xFFB9B8B3)
    val Soft2 = Color(0xFFC9C8C3)
    val Dark = Color(0xFF2A2A2E)
    val Ink = Color(NotifyPalette.INK)
    val Lime = Color(NotifyPalette.LIME)
}

/** Avatars as speech bubbles: round, with the tail's small corner at the bottom left. */
private val FaceShape = RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 50, bottomStartPercent = 15)

/** A received bubble, as in the chat. */
private val TextShape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp)

/** The send button's own bubble: its tail at the bottom right. */
private val SendShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomEnd = 6.dp, bottomStart = 22.dp)

private fun style(
    size: Float,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.White,
) = TextStyle(color = color, fontFamily = Inter, fontWeight = weight, fontSize = size.sp)

/** The sender's colour: their pastel, or lime for a code. */
private fun colourOf(text: IslandText) = if (text.code != null) IslandColors.Lime else avatarColor(text.name)

/** Words and icons on [colour]: ink on a light one, white on a deep one. */
private fun inkOn(colour: Color) = Color(NotifyPalette.inkOn(colour.toArgb()))

/** Everything the island's window shows, for [island]'s phase. */
@Composable
internal fun IslandContent(island: TextIsland) {
    val view = islandView(island.pending)
    when (island.phase) {
        IslandPhase.Collapsed -> {
            LaunchedEffect(island.arrivals) {
                delay(COLLAPSE_AFTER_MS)
                island.toDot()
            }
            Pill(island, view, dot = false)
        }

        IslandPhase.Dot -> {
            Pill(island, view, dot = true)
        }

        IslandPhase.Expanded -> {
            if (island.openedByItself) {
                LaunchedEffect(island.arrivals) {
                    delay(AUTO_OPEN_MS)
                    island.toDot()
                }
            }
            Card(island) {
                when (view) {
                    is IslandView.Code -> CodeCard(island, view.text)
                    is IslandView.One -> TextCard(island, view.text)
                    is IslandView.Several -> SeveralCard(island, view.texts)
                    IslandView.None -> Unit
                }
            }
        }

        IslandPhase.Replying -> {
            island.replying?.let { to -> Card(island) { ReplyCard(island, to) } }
        }

        IslandPhase.Sent -> {
            LaunchedEffect(Unit) {
                delay(SENT_TICK_MS)
                island.afterSent()
            }
            Card(island) { SentCard(island.replying) }
        }
    }
}

/** Collapsed: faces left of the camera, the count right of it. As a [dot], one small dot beside the camera. */
@Composable
private fun Pill(
    island: TextIsland,
    view: IslandView,
    dot: Boolean,
) {
    val faces = view.faces()
    val newest = faces.firstOrNull() ?: return
    val density = island.density
    val cameraWidth = island.camera.width / density
    val height = pillHeight(island.camera.height / density)
    val count = view.unread()
    val names = faces.joinToString { it.name }
    val description = pluralStringResource(R.plurals.island_from, count, count, names)
    val tap = stringResource(R.string.island_show)
    val width = if (dot) cameraWidth + DOT_ROOM_DP * 2 else pillWidth(cameraWidth, faces.size)
    val base =
        Modifier
            .size(width.dp, height.dp)
            .clip(RoundedCornerShape(50))
            .background(IslandColors.Black)
            .clickable(onClickLabel = tap, role = Role.Button, onClick = island::expand)
            .semantics { contentDescription = description }
    if (dot) {
        Box(base, contentAlignment = Alignment.CenterEnd) {
            Box(
                Modifier
                    .padding(end = 8.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colourOf(newest)),
            )
        }
        return
    }
    Box(base.padding(horizontal = 5.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) {
            // The newest on top, at the left.
            faces.indices.reversed().forEach { i -> Face(faces[i], FACE_DP.dp, Modifier.offset(x = (STACK_DP * i).dp)) }
        }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .heightIn(min = FACE_DP.dp)
                .widthIn(min = FACE_DP.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colourOf(newest))
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(count.toString(), style = style(12f, FontWeight.Bold, inkOn(colourOf(newest))))
        }
    }
}

/** A face: the contact's photo, or their initial on their colour in the shape of a speech bubble. */
@Composable
private fun Face(
    text: IslandText,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    if (text.code == null && text.photoUri != null) {
        Avatar(text.name, text.photoUri, size, modifier)
        return
    }
    Box(modifier.size(size).clip(FaceShape).background(colourOf(text)), contentAlignment = Alignment.Center) {
        BasicText(initialOf(text.name), style = style(size.value * 0.42f, FontWeight.Bold, inkOn(colourOf(text))))
    }
}

/**
 * The open island: a black card from the camera down, 8dp in from the sides, with room kept for the camera at its
 * top. Swipe it up to put it away.
 */
@Composable
private fun Card(
    island: TextIsland,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = island.density
    val top = island.pillTop() / density
    val cameraBottom = (island.camera.centerY + island.camera.height / 2) / density
    val inside = maxOf(CARD_TOP_DP, cameraBottom - top + 10f)
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val away = with(LocalDensity.current) { SWIPE_AWAY.toPx() }
    val dismiss = stringResource(R.string.island_dismiss)
    val moved = rememberDraggableState { by -> scope.launch { offset.snapTo((offset.value + by).coerceAtMost(0f)) } }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = top.dp)
            .graphicsLayer { translationY = offset.value }
            .draggable(
                moved,
                Orientation.Vertical,
                onDragStopped = { velocity ->
                    if (offset.value < -away || velocity < -away * 3) {
                        island.dismiss()
                    } else {
                        offset.animateTo(0f, spring(Spring.DampingRatioLowBouncy), velocity)
                    }
                },
            ).semantics {
                customActions =
                    listOf(
                        CustomAccessibilityAction(dismiss) {
                            island.dismiss()
                            true
                        },
                    )
            }.clip(RoundedCornerShape(32.dp))
            .background(IslandColors.Black)
            .padding(start = 16.dp, end = 16.dp, top = inside.dp, bottom = 16.dp),
        content = content,
    )
}

/** One text: who and when, the text in their colour's bubble, then Reply, Mark read and Open. */
@Composable
private fun TextCard(
    island: TextIsland,
    text: IslandText,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Face(text, 40.dp)
        val detail = stringResource(R.string.island_detail, age(text), pluralStringResource(R.plurals.island_new, text.unread, text.unread))
        BasicText(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp)) { append(text.name) }
                append(' ')
                withStyle(SpanStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, color = IslandColors.Soft)) { append(detail) }
            },
            style = style(16f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
    Spacer(Modifier.height(10.dp))
    BasicText(
        text.body,
        style = style(15f, color = inkOn(colourOf(text))).copy(lineHeight = 20.sp),
        maxLines = 6,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(TextShape).background(colourOf(text)).padding(horizontal = 12.dp, vertical = 10.dp),
    )
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IslandButton(stringResource(R.string.notify_reply), light = true) { island.startReply(text) }
        IslandButton(stringResource(R.string.notify_mark_read)) { island.markRead(listOf(text.threadId)) }
        IslandButton(stringResource(R.string.island_open)) { island.open(text.threadId) }
    }
}

/** Several chats: how many texts, Mark all read, and a row each; a row's tap opens its reply. */
@Composable
private fun SeveralCard(
    island: TextIsland,
    texts: List<IslandText>,
) {
    val count = texts.sumOf { it.unread }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        BasicText(pluralStringResource(R.plurals.island_new_texts, count, count), style = style(15f, FontWeight.Bold))
        IslandButton(stringResource(R.string.island_mark_all_read), height = 32.dp) { island.markRead(texts.map { it.threadId }) }
    }
    texts.take(MAX_ROWS).forEach { text ->
        Row(
            Modifier
                .padding(top = 10.dp)
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.notify_reply), role = Role.Button) { island.startReply(text) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Face(text, 34.dp)
            Column(Modifier.weight(1f)) {
                BasicText(text.name, style = style(14f, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(
                    text.body.replace('\n', ' '),
                    style = style(13f, color = IslandColors.Soft2),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A code, big and lime, with Copy: the inbox's ticket in the island. */
@Composable
private fun CodeCard(
    island: TextIsland,
    text: IslandText,
) {
    val code = text.code ?: return
    BasicText(
        stringResource(R.string.island_code_label, text.name, age(text)),
        style = style(12f, color = IslandColors.Soft2),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            spacedCode(code),
            style =
                TextStyle(
                    color = IslandColors.Lime,
                    fontFamily = Display,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 40.sp,
                    letterSpacing = 3.sp,
                    fontFeatureSettings = "tnum",
                ),
            maxLines = 1,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (island.copyButton) {
            Box(
                Modifier
                    .padding(start = 8.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(IslandColors.Lime)
                    .clickable(role = Role.Button) { island.copy(text) }
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(stringResource(R.string.island_copy), style = style(14f, FontWeight.Bold, IslandColors.Ink))
            }
        }
    }
}

/** Reply in place: the text again in a line, the quick replies, the field and Send, and which SIM it goes from. */
@Composable
private fun ReplyCard(
    island: TextIsland,
    to: IslandText,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(to.threadId) {
        // The window turns focusable with this phase; give it a moment before asking for the keyboard.
        delay(FOCUS_DELAY_MS)
        focus.requestFocus()
        keyboard?.show()
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Face(to, 32.dp)
        BasicText(
            to.body.replace('\n', ' '),
            style = style(13f, color = IslandColors.Soft2),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
    if (island.quickReplies.isNotEmpty()) {
        Row(
            Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            island.quickReplies.forEach { reply ->
                IslandButton(reply, height = 32.dp, small = true) { island.draft.setTextAndPlaceCursorAtEnd(reply) }
            }
        }
    }
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val hint = stringResource(R.string.notify_reply_hint, to.name)
        Box(
            Modifier
                .weight(1f)
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(IslandColors.Dark)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                state = island.draft,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                        .semantics { contentDescription = hint },
                textStyle = style(15f),
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                onKeyboardAction = { island.send() },
                decorator = { field ->
                    Box {
                        if (island.draft.text.isEmpty()) {
                            BasicText(hint, style = style(15f, color = IslandColors.Soft), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        field()
                    }
                },
            )
        }
        Box(
            Modifier
                .size(44.dp)
                .clip(SendShape)
                .background(colourOf(to))
                .clickable(role = Role.Button, onClick = island::send),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(BubbleIcons.Send),
                contentDescription = stringResource(R.string.island_send),
                colorFilter = ColorFilter.tint(inkOn(colourOf(to))),
                modifier = Modifier.size(20.dp),
            )
        }
    }
    island.sim?.let { sim ->
        BasicText(
            stringResource(R.string.island_sends_from, sim),
            style = style(11f, color = IslandColors.Soft),
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** The tick for a second after a reply goes. */
@Composable
private fun SentCard(to: IslandText?) {
    val colour = to?.let(::colourOf) ?: IslandColors.Lime
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(colour),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(BubbleIcons.Check),
                contentDescription = null,
                colorFilter = ColorFilter.tint(inkOn(colour)),
                modifier = Modifier.size(18.dp),
            )
        }
        BasicText(stringResource(R.string.island_sent), style = style(15f, FontWeight.Bold))
    }
}

/** A round button: white for the main one, dark grey for the rest. */
@Composable
private fun IslandButton(
    label: String,
    light: Boolean = false,
    height: Dp = 40.dp,
    small: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(if (light) Color.White else IslandColors.Dark)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (small) 10.dp else 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = style(if (small) 12f else 13f, FontWeight.Bold, if (light) IslandColors.Ink else Color.White),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "now", or "4 min", since the text came. */
@Composable
private fun age(text: IslandText): String {
    val minutes = minutesSince(text.at, System.currentTimeMillis())
    return if (minutes == 0) stringResource(R.string.island_now) else pluralStringResource(R.plurals.island_minutes, minutes, minutes)
}

/** Room either side of the camera for the dot. */
private const val DOT_ROOM_DP = 16f

/** The least room at the card's top, so the camera never covers its first line. */
private const val CARD_TOP_DP = 38f
private const val MAX_ROWS = 4
private const val FOCUS_DELAY_MS = 120L

/** How far up a card must go to be put away. */
private val SWIPE_AWAY = 48.dp
