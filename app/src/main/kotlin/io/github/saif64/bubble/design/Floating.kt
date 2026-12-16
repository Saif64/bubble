package io.github.saif64.bubble.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/** The raised surface every floating control sits on (spec §6): fill, 0.5dp light edge, CSS shadow, inner top highlight. */
fun Modifier.floatingSurface(shape: Shape): Modifier =
    composed {
        // On white the black-theme shadow reads as a smudge, so the light theme uses a soft one.
        val shadow = if (LocalPalette.current.light) 0.14f else 0.75f
        this
            .dropShadow(shape, Shadow(radius = 18.dp, color = Color.Black, offset = DpOffset(0.dp, 6.dp), alpha = shadow))
            .background(BubbleColors.Surface, shape)
            .innerShadow(shape, Shadow(radius = 0.dp, color = Color.White, offset = DpOffset(0.dp, 1.dp), alpha = 0.06f))
            // A CSS 0.5px border draws as one device pixel.
            .border(BorderStroke(Dp.Hairline, BubbleColors.Border), shape)
            .clip(shape)
    }

@Composable
fun FloatingCircleButton(
    icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    iconSize: Dp = 18.dp,
    tint: Color = BubbleColors.Accent,
) {
    Box(
        modifier =
            modifier
                .minimumInteractiveComponentSize()
                .size(size)
                .floatingSurface(CircleShape)
                .clickable(role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = contentDescription, tint = tint, modifier = Modifier.size(iconSize))
    }
}

@Composable
fun FloatingPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 38.dp,
    contentPadding: Dp = 14.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(height / 2)
    Row(
        modifier =
            modifier
                .minimumInteractiveComponentSize()
                .height(height)
                .floatingSurface(shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/**
 * The 16 Dec 2026 boards' flat button: a solid fill, no shadow, an optional 1pt outline, and a shape that may keep
 * one corner tight like a speech bubble.
 */
@Composable
fun BoardButton(
    icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    fill: Color,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.pt,
    iconSize: Dp = 20.pt,
    shape: Shape = CircleShape,
    outline: Color? = null,
) {
    Box(
        modifier =
            modifier
                .minimumInteractiveComponentSize()
                .size(size)
                .clip(shape)
                .background(fill, shape)
                .then(if (outline != null) Modifier.border(1.pt, outline, shape) else Modifier)
                .clickable(role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = contentDescription, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** A corner shape in board px: top-start, top-end, bottom-end, bottom-start, as CSS writes border-radius. */
fun boardShape(
    topStart: Int,
    topEnd: Int,
    bottomEnd: Int,
    bottomStart: Int,
): Shape = RoundedCornerShape(topStart.pt, topEnd.pt, bottomEnd.pt, bottomStart.pt)
