package io.github.saif64.bubble.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp

/**
 * The page behind the inbox (v2.4, "fake glass"): the theme's background with two soft lights. The lights are radial
 * gradients, already as soft as a blur, drawn into their own layer once; scrolling, paging and animations never redraw
 * them, and nothing is blurred live.
 */
@Composable
fun GlassBackdrop(modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val background = palette.background
    val one = palette.glow1
    val two = palette.glow2
    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer()
            .drawWithCache {
                val r1 = size.width * 0.95f
                val r2 = size.width * 0.85f
                val c1 = Offset(-size.width * 0.05f, size.height * 0.16f)
                val c2 = Offset(size.width * 1.02f, size.height * 0.62f)
                val b1 = Brush.radialGradient(listOf(one, one.copy(alpha = one.alpha * 0.45f), Color.Transparent), c1, r1)
                val b2 = Brush.radialGradient(listOf(two, two.copy(alpha = two.alpha * 0.45f), Color.Transparent), c2, r2)
                onDrawBehind {
                    drawRect(background)
                    if (one.alpha > 0f) drawCircle(b1, r1, c1)
                    if (two.alpha > 0f) drawCircle(b2, r2, c2)
                }
            },
    )
}

/** A frosted tile: the see-through tint with its light edge, clipped to [shape]. */
@Composable
fun Modifier.glass(
    shape: Shape,
    edge: Dp = Dp.Hairline,
): Modifier = clip(shape).background(BubbleColors.Glass, shape).border(edge, BubbleColors.GlassEdge, shape)
