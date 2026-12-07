package io.github.saif64.bubble.inbox

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** A swipe action's colours, icon and label, as in screen 16's preview. */
data class SwipeLook(
    val fill: Color,
    val ink: Color,
    val icon: Int,
    val label: Int,
)

@Composable
@ReadOnlyComposable
fun SwipeAction.look(): SwipeLook? =
    when (this) {
        SwipeAction.Pin -> SwipeLook(BubbleColors.Accent, BubbleColors.OnAccent, BubbleIcons.Pin, R.string.select_pin)
        SwipeAction.Read -> SwipeLook(BubbleColors.Blue, Color.White, BubbleIcons.Delivered, R.string.select_read)
        SwipeAction.Mute -> SwipeLook(BubbleColors.Indigo, Color.White, BubbleIcons.Mute, R.string.select_mute)
        SwipeAction.Delete -> SwipeLook(BubbleColors.Destructive, Color.White, BubbleIcons.Trash, R.string.select_delete)
        SwipeAction.Off -> null
    }

/** The 64dp coloured block a swipe reveals: icon over a bold label. */
@Composable
fun SwipeBlock(
    look: SwipeLook,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.background(look.fill),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(look.icon), null, tint = look.ink, modifier = Modifier.size(18.dp))
        Text(
            stringResource(look.label),
            style = BubbleType.Default.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
            color = look.ink,
            maxLines = 1,
        )
    }
}

/**
 * An inbox row that swipes: right for [right], left for [left] (Settings → Swipe actions). Past 64dp the action
 * runs and the row springs back. Screen readers get both actions as custom actions.
 */
@Composable
fun SwipeRow(
    enabled: Boolean,
    right: SwipeAction,
    left: SwipeAction,
    onSwipe: (right: Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val trigger = with(density) { 64.dp.toPx() }
    val rightLook = right.look()
    val leftLook = left.look()
    val labels = listOfNotNull(rightLook?.let { stringResource(it.label) to true }, leftLook?.let { stringResource(it.label) to false })
    Box(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .semantics {
                if (enabled) {
                    customActions =
                        labels.map { (label, toRight) ->
                            CustomAccessibilityAction(label) {
                                onSwipe(toRight)
                                true
                            }
                        }
                }
            },
    ) {
        val x = offset.value
        val revealed = with(density) { abs(x).toDp() }
        if (x > 0 && rightLook != null) SwipeBlock(rightLook, Modifier.align(Alignment.CenterStart).fillMaxHeight().width(revealed))
        if (x < 0 && leftLook != null) SwipeBlock(leftLook, Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(revealed))
        Box(
            Modifier
                .offset { IntOffset(x.roundToInt(), 0) }
                .pointerInput(enabled, right, left) {
                    if (!enabled) return@pointerInput
                    val limit = size.width * 0.5f
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val end = offset.value
                            if (end > trigger && rightLook != null) onSwipe(true)
                            if (end < -trigger && leftLook != null) onSwipe(false)
                            scope.launch { offset.animateTo(0f) }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f) } },
                    ) { _, amount ->
                        val next =
                            (offset.value + amount).coerceIn(
                                if (leftLook ==
                                    null
                                ) {
                                    0f
                                } else {
                                    -limit
                                },
                                if (rightLook == null) 0f else limit,
                            )
                        scope.launch { offset.snapTo(next) }
                    }
                },
        ) { content() }
    }
}
