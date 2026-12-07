package io.github.saif64.bubble.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp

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

private val BubbleText = BubbleType.Default.copy(lineHeight = 18.2.sp)

/**
 * One message bubble (spec §6). [tail] goes on the last bubble of a sender's run. [reaction] adds the badge on the
 * top outer corner and the 14dp of room above it, so it never covers the bubble before.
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
) {
    val shape = BubbleShape(outgoing, tail)
    val own = LocalOwnBubble.current.let { if (LocalPalette.current.highContrast) it.readableUnderWhite() else it }
    val fill = if (outgoing) own else BubbleColors.IncomingBubble
    Box(modifier.padding(top = if (reaction != null) 14.dp else 0.dp)) {
        Box(
            Modifier
                .fitContent()
                // Dims like CSS opacity; the layer is widened by the tail's reach so it doesn't clip the tail.
                .widenBy(TailReach)
                .graphicsLayer { alpha = if (look == BubbleLook.Dimmed) 0.75f else 1f }
                .padding(horizontal = TailReach)
                .then(if (look == BubbleLook.Scheduled) Modifier.dashedOutline(shape, fill) else Modifier.background(fill, shape))
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            val ink = if (outgoing) textOnBubble(fill) else BubbleColors.TextPrimary
            Text(text, style = BubbleText, color = if (look == BubbleLook.Scheduled) BubbleColors.TextSoft else ink)
        }
        if (reaction != null) ReactionBadge(reaction, Modifier.align(if (outgoing) Alignment.TopStart else Alignment.TopEnd))
    }
}

/** 28dp grey circle with a 2dp black ring, hanging 16dp past the corner and 14dp above it, as in the mockup. */
@Composable
private fun ReactionBadge(
    emoji: String,
    modifier: Modifier,
) {
    Box(
        modifier
            .layout { measurable, _ ->
                val badge = measurable.measure(Constraints())
                // Takes no space, so the bubble keeps its own size.
                layout(0, 0) { badge.placeRelative(-16.dp.roundToPx(), -14.dp.roundToPx()) }
            }.size(32.dp)
            .background(BubbleColors.Surface3, CircleShape)
            .border(2.dp, BubbleColors.Background, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, style = BubbleType.Default.copy(fontSize = 13.sp))
    }
}

/** How far a tail reaches past the bubble's side. */
private val TailReach = 7.dp

/** Lays the content out [reach] wider on each side while taking up only its original width. */
private fun Modifier.widenBy(reach: Dp): Modifier =
    layout { measurable, constraints ->
        val extra = reach.roundToPx()
        val placeable = measurable.measure(constraints.offset(horizontal = 2 * extra))
        layout(placeable.width - 2 * extra, placeable.height) { placeable.placeRelative(-extra, 0) }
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

/**
 * Rounded 18dp bubble. With a tail, the shape is the mockup's CSS built as a path: the bubble, plus a 20×18 nub
 * 7dp past the bottom corner, minus a 26×20 cut with a 10dp corner. A real cut (not a black box) keeps wallpapers.
 */
data class BubbleShape(
    private val outgoing: Boolean,
    private val tail: Boolean,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val radius = CornerRadius(with(density) { 18.dp.toPx() })
        if (!tail) return Outline.Rounded(RoundRect(size.toRect(), radius))
        val body = Path().apply { addRoundRect(RoundRect(size.toRect(), radius)) }
        val right = outgoing == (layoutDirection == LayoutDirection.Ltr)
        return with(density) {
            val w = size.width
            val h = size.height
            val nub =
                if (right) {
                    cornerRect(w - 13.dp.toPx(), h - 18.dp.toPx(), w + 7.dp.toPx(), h, CornerRadius(16.dp.toPx(), 14.dp.toPx()), right)
                } else {
                    cornerRect(-7.dp.toPx(), h - 18.dp.toPx(), 13.dp.toPx(), h, CornerRadius(16.dp.toPx(), 14.dp.toPx()), right)
                }
            val cut =
                if (right) {
                    cornerRect(w, h - 20.dp.toPx(), w + 26.dp.toPx(), h, CornerRadius(10.dp.toPx()), right)
                } else {
                    cornerRect(-26.dp.toPx(), h - 20.dp.toPx(), 0f, h, CornerRadius(10.dp.toPx()), right)
                }
            Outline.Generic(Path.combine(PathOperation.Difference, Path.combine(PathOperation.Union, body, nub), cut))
        }
    }

    /** A rectangle with one rounded bottom corner: bottom-left for a right tail, bottom-right for a left one. */
    private fun cornerRect(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        corner: CornerRadius,
        tailOnRight: Boolean,
    ) = Path().apply {
        addRoundRect(
            RoundRect(
                left,
                top,
                right,
                bottom,
                bottomLeftCornerRadius = if (tailOnRight) corner else CornerRadius.Zero,
                bottomRightCornerRadius = if (tailOnRight) CornerRadius.Zero else corner,
            ),
        )
    }
}
