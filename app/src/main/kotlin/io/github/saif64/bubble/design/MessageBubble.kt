package io.github.saif64.bubble.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.smart.TextLink

/**
 * The colour of your own bubbles here: the theme's by default, or a person's own colour inside their chat
 * (spec §6: per-person colours override through a CompositionLocal).
 */
val LocalOwnBubble = staticCompositionLocalOf { BubbleColors.Green }

/**
 * Text on your own bubble: white on the approved green (spec §17), otherwise white only while it stays readable
 * (4.5:1), else black.
 */
fun textOnBubble(fill: Color): Color =
    if (fill == BubbleColors.Green ||
        1.05f / (fill.luminance() + 0.05f) >= 4.5f
    ) {
        Color.White
    } else {
        Color.Black
    }

/** How a bubble is drawn: sent or received, waiting to send (dimmed, like a failed one), or scheduled (dashed). */
enum class BubbleLook { Normal, Dimmed, Scheduled }

private val underlined = SpanStyle(textDecoration = TextDecoration.Underline)

private val BubbleText = BubbleType.Default.copy(lineHeight = 18.2.sp)

/**
 * One message bubble (spec §6). [tail] goes on the last bubble of a sender's run. [reaction] adds the badge on the
 * top outer corner and the 14dp of room above it, so it covers neither the bubble before nor this one's words.
 * The caller decides alignment; the bubble sizes itself like the mockup: up to 76% of the width it's given.
 */
@Composable
fun MessageBubble(
    text: String,
    outgoing: Boolean,
    modifier: Modifier = Modifier,
    tail: Boolean = false,
    reaction: String? = null,
    look: BubbleLook = BubbleLook.Normal,
    /** A part of [text] to mark in the highlight colour: a received amount. */
    highlight: IntRange? = null,
    /** Web, email and phone links in [text]; a tap hands one to [onLink]. */
    links: List<TextLink> = emptyList(),
    onLink: (TextLink) -> Unit = {},
) {
    val shape = bubbleShape(outgoing, tail)
    val own = LocalOwnBubble.current.let { if (LocalPalette.current.highContrast) it.readableUnderWhite() else it }
    val fill = if (outgoing) own else BubbleColors.IncomingBubble
    Box(modifier.padding(top = if (reaction != null) 14.dp else 0.dp)) {
        val bordered = !outgoing && LocalPalette.current.light
        Box(
            Modifier
                .fitContent()
                // Dims like CSS opacity.
                .graphicsLayer { alpha = if (look == BubbleLook.Dimmed) 0.75f else 1f }
                .then(if (look == BubbleLook.Scheduled) Modifier.dashedOutline(shape, fill) else Modifier.background(fill, shape))
                // A white bubble on the light background needs its edge drawn.
                .then(if (bordered) Modifier.border(1.pt, BubbleColors.Border, shape) else Modifier)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            val ink = if (outgoing) textOnBubble(fill) else BubbleColors.TextPrimary
            val mark = SpanStyle(color = BubbleColors.OnHighlight, background = BubbleColors.Highlight, fontWeight = FontWeight.SemiBold)
            val styled =
                buildAnnotatedString {
                    append(text)
                    if (highlight != null && highlight.last < text.length) addStyle(mark, highlight.first, highlight.last + 1)
                    links.filter { it.range.last < text.length }.forEach { addStyle(underlined, it.range.first, it.range.last + 1) }
                }
            val layout = remember { arrayOfNulls<TextLayoutResult>(1) }
            Text(
                styled,
                style = BubbleText,
                color = if (look == BubbleLook.Scheduled) BubbleColors.TextSoft else ink,
                onTextLayout = { layout[0] = it },
                modifier = if (links.isEmpty()) Modifier else Modifier.tappableLinks(links, { layout[0] }, onLink),
            )
        }
        if (reaction != null) ReactionBadge(reaction, outgoing, Modifier.align(if (outgoing) Alignment.TopStart else Alignment.TopEnd))
    }
}

/**
 * Opens the link under a tap. A long press anywhere, a link included, stays with the bubble and opens its menu, which
 * Compose's own link annotations don't allow. Screen readers get each link as an action.
 */
@Composable
private fun Modifier.tappableLinks(
    links: List<TextLink>,
    layout: () -> TextLayoutResult?,
    onLink: (TextLink) -> Unit,
): Modifier {
    val open = links.map { it to stringResource(R.string.chat_open_link, it.target) }
    return semantics {
        customActions =
            open.map { (link, label) ->
                CustomAccessibilityAction(label) {
                    onLink(link)
                    true
                }
            }
    }.pointerInput(links) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val text = layout() ?: return@awaitEachGesture
            val at = text.getOffsetForPosition(down.position)
            val link = links.find { at in it.range && text.getBoundingBox(at).inflate(8.dp.toPx()).contains(down.position) }
            if (link == null) return@awaitEachGesture
            // The press itself is left to the bubble; only a short tap is taken from it.
            val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }
            if (up != null) {
                up.consume()
                onLink(link)
            }
        }
    }
}

/** 28dp grey circle with a 2dp black ring, hanging 20dp past the corner and 14dp above it: over the bubble's edge only. */
@Composable
private fun ReactionBadge(
    emoji: String,
    outgoing: Boolean,
    modifier: Modifier,
) {
    Box(
        modifier
            .layout { measurable, _ ->
                val badge = measurable.measure(Constraints())
                // Takes no space, so the bubble keeps its own size.
                layout(0, 0) { badge.placeRelative(if (outgoing) -20.dp.roundToPx() else -12.dp.roundToPx(), -14.dp.roundToPx()) }
            }.size(32.dp)
            .background(BubbleColors.Surface3, CircleShape)
            .border(2.dp, BubbleColors.Background, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, style = BubbleType.Default.copy(fontSize = 13.sp))
    }
}

/** CSS fit-content: as wide as the text on one line, capped at 76% of the available width plus the 24dp padding. */
private fun Modifier.fitContent(): Modifier =
    layout { measurable, constraints ->
        val max = (constraints.maxWidth * 0.76f + 24.dp.toPx()).toInt().coerceAtMost(constraints.maxWidth)
        val width = measurable.maxIntrinsicWidth(constraints.maxHeight).coerceAtMost(max)
        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
        layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    }

/** The scheduled bubble: a 1.5dp dashed accent border drawn inside the bounds, like a CSS border. */
private fun Modifier.dashedOutline(
    shape: Shape,
    color: Color,
): Modifier =
    padding(1.5.dp).drawBehind {
        val stroke = 1.5.dp.toPx()
        val inner = Size(size.width + stroke, size.height + stroke)
        translate(-stroke / 2, -stroke / 2) {
            drawOutline(
                shape.createOutline(inner, layoutDirection, this),
                color,
                style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(stroke * 2, stroke * 2))),
            )
        }
    }

/** A rounded bubble; the last of a run keeps a tight corner on its sender's side. */
fun bubbleShape(
    outgoing: Boolean,
    tail: Boolean,
): Shape {
    val round = 20.pt
    val tight = if (tail) 6.pt else round
    return RoundedCornerShape(
        topStart = round,
        topEnd = round,
        bottomEnd = if (outgoing) tight else round,
        bottomStart = if (outgoing) round else tight,
    )
}
