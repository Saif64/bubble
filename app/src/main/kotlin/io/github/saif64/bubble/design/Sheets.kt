package io.github.saif64.bubble.design

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import kotlinx.coroutines.launch

private val SheetTitle = BubbleType.Default.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)
private val ActionText = BubbleType.Default.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

/** A sheet following the finger down, and the share of it still showing. */
private class SheetDrag {
    val offset = Animatable(0f)
    var height = 0
    val shown: Float get() = if (height == 0) 1f else 1f - (offset.value / height).coerceIn(0f, 1f)
}

/**
 * Lets a sheet be dragged down: let go past a quarter of its height, or on a flick, it slides away and closes;
 * otherwise it springs back. Only the drawing moves, so a drag costs no layout.
 */
@Composable
private fun Modifier.dragDown(
    drag: SheetDrag,
    onDismiss: () -> Unit,
): Modifier {
    val scope = rememberCoroutineScope()
    val flick = with(LocalDensity.current) { FLICK.toPx() }
    val moved = rememberDraggableState { by -> scope.launch { drag.offset.snapTo((drag.offset.value + by).coerceAtLeast(0f)) } }
    return onSizeChanged { drag.height = it.height }
        .graphicsLayer { translationY = drag.offset.value }
        .draggable(
            moved,
            Orientation.Vertical,
            onDragStopped = { velocity ->
                val away = velocity > flick || (velocity > -flick && drag.offset.value > drag.height / 4f)
                if (away && drag.offset.value > 0f) {
                    drag.offset.animateTo(drag.height.toFloat(), spring(Spring.DampingRatioNoBouncy), velocity)
                    onDismiss()
                } else {
                    drag.offset.animateTo(0f, spring(Spring.DampingRatioLowBouncy), velocity)
                }
            },
        )
}

/** How fast, per second, counts as throwing a sheet away. */
private val FLICK = 600.dp

/** The dimmed layer behind a sheet (the mockups' `.shade`); a tap outside dismisses. */
@Composable
fun BoxScope.Shade(
    onDismiss: () -> Unit,
    alpha: Float = 0.55f,
    /** How much of the sheet shows, 0 to 1: the shade lifts as it is dragged away. */
    shown: () -> Float = { 1f },
) {
    val entrance = rememberEntrance()
    Box(
        Modifier
            .matchParentSize()
            .graphicsLayer { this.alpha = entrance.value.coerceIn(0f, 1f) * shown() }
            .background(Color.Black.copy(alpha = alpha))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
    )
}

/**
 * A bottom sheet from the mockups (`.sheet`): grab handle, 24dp top corners, drawn over the screen inside a
 * [BoxScope] so it appears in screenshots exactly as designed. Back, a tap outside or a drag down dismisses it.
 */
@Composable
fun BoxScope.BottomSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    bottomPadding: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val drag = remember { SheetDrag() }
    Shade(onDismiss, shown = { drag.shown })
    val entrance = rememberEntrance()
    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .slideUpIn(entrance)
            .dragDown(drag, onDismiss)
            .fillMaxWidth()
            .background(BubbleColors.Surface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(top = 8.dp, bottom = bottomPadding),
    ) {
        Box(
            Modifier
                .padding(bottom = 10.dp)
                .size(36.dp, 5.dp)
                .background(BubbleColors.Muted, RoundedCornerShape(3.dp))
                .align(Alignment.CenterHorizontally),
        )
        if (title != null) {
            Text(
                title,
                style = SheetTitle,
                color = BubbleColors.TextPrimary,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp),
            )
        }
        content()
    }
}

/**
 * Screen 27: the one sheet every delete uses. Says what goes and that it can't be undone; the destructive action
 * is red, Cancel is its own card.
 */
@Composable
fun BoxScope.ConfirmSheet(
    message: String,
    action: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    cancel: String = stringResource(R.string.action_cancel),
) {
    BackHandler(onBack = onDismiss)
    val drag = remember { SheetDrag() }
    Shade(onDismiss, shown = { drag.shown })
    val entrance = rememberEntrance()
    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .slideUpIn(entrance)
            .dragDown(drag, onDismiss)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = 10.dp, end = 10.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val shape = RoundedCornerShape(16.dp)
        Column(Modifier.fillMaxWidth().background(BubbleColors.Surface2, shape)) {
            Text(
                message,
                style = BubbleType.Default.copy(fontSize = 13.sp, textAlign = TextAlign.Center),
                color = BubbleColors.TextSecondary,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
            )
            HorizontalDivider(thickness = Dp.Hairline, color = BubbleColors.Surface3)
            Text(
                action,
                style = ActionText,
                color = BubbleColors.Destructive,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onConfirm).padding(14.dp),
            )
        }
        Text(
            cancel,
            style = ActionText,
            color = BubbleColors.Accent,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(BubbleColors.Surface2, shape)
                    .clickable(role = Role.Button, onClick = onDismiss)
                    .padding(14.dp),
        )
    }
}
