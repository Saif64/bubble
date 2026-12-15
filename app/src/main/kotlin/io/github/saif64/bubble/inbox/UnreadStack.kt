package io.github.saif64.bubble.inbox

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.pt
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** How many cards show their edge under the top one. */
private const val PEEKS = 2

/**
 * The unread chats as a stack of big cards. A swipe up sends the top card away and the next one rises into its place;
 * a swipe down brings it back. Past either end the swipe is left to the page, so the list still scrolls.
 *
 * One number drives it all: [Animatable] position 1.4 means the second card is 40% on its way out. It is read only
 * while cards are placed and drawn, so a swipe recomposes and measures nothing.
 */
@Composable
internal fun UnreadStack(
    cards: List<UnreadCard>,
    onEvent: (InboxEvent) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val position = remember { Animatable(0f) }
    val settle = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val last by rememberUpdatedState(cards.lastIndex)
    // The chat being looked at, or -1 on top: a text that arrives then shows at once, and otherwise doesn't move the stack.
    var looking by rememberSaveable { mutableLongStateOf(-1L) }
    val ids = cards.map { it.item.threadId }

    fun goTo(
        index: Int,
        velocity: Float = 0f,
    ) {
        looking = if (index == 0) -1 else ids[index]
        scope.launch { position.animateTo(index.toFloat(), settle, velocity) }
    }
    LaunchedEffect(ids) {
        val index = ids.indexOf(looking).coerceAtLeast(0)
        if (index == 0) looking = -1
        if (position.targetValue != index.toFloat()) position.snapTo(index.toFloat())
    }
    val goToLatest by rememberUpdatedState(::goTo)
    val next = stringResource(R.string.stack_next)
    val previous = stringResource(R.string.stack_previous)
    val peeks = cards.lastIndex.coerceAtMost(PEEKS)
    Box(
        Modifier
            .padding(start = 16.pt, end = 16.pt, top = 5.pt, bottom = 5.pt + PEEK * peeks)
            // As tall as the tallest card, so the page below never moves during a swipe.
            .height(IntrinsicSize.Max)
            .semantics {
                val index = position.targetValue.roundToInt()
                customActions =
                    listOfNotNull(
                        CustomAccessibilityAction(next) {
                            goTo(index + 1)
                            true
                        }.takeIf { index < cards.lastIndex },
                        CustomAccessibilityAction(previous) {
                            goTo(index - 1)
                            true
                        }.takeIf { index > 0 },
                    )
            }.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val start = position.value
                    val travel = size.height.toFloat().coerceAtLeast(1f)
                    val tracker = VelocityTracker().apply { addPointerInputChange(down) }
                    // Taken only when there is a card to go to that way; otherwise the list gets the swipe.
                    val drag =
                        awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                            if (if (over < 0) start < last else start > 0f) change.consume()
                        } ?: return@awaitEachGesture
                    var moved = 0f

                    fun follow(by: Float) {
                        moved += by
                        val to = (start - moved / travel).coerceIn(0f, last.toFloat())
                        scope.launch { position.snapTo(to) }
                    }
                    verticalDrag(drag.id) { change ->
                        tracker.addPointerInputChange(change)
                        follow(change.positionChange().y)
                        change.consume()
                    }
                    val speed = -tracker.calculateVelocity().y / travel
                    val from = (start - moved / travel).coerceIn(0f, last.toFloat())
                    // Let go slowly, a third of the way is enough to mean it.
                    val target =
                        when {
                            speed > FLICK -> floor(from) + 1
                            speed < -FLICK -> ceil(from) - 1
                            from > start -> floor(from + 1 - ENOUGH)
                            else -> ceil(from - 1 + ENOUGH)
                        }
                    goToLatest(target.roundToInt().coerceIn(0, last), speed)
                }
            },
    ) {
        // Later children draw on top, so the first card comes last.
        cards.indices.reversed().forEach { i ->
            key(ids[i]) {
                FeaturedCard(
                    cards[i],
                    flies = i == 0,
                    onEvent,
                    Modifier
                        .fillMaxHeight()
                        // A screen reader gets the card on top, not the ones peeking out under it.
                        .semantics { if (position.targetValue.roundToInt() != i) hideFromAccessibility() }
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                // Places from the top: 0 is the top card, negative ones have left, positive ones wait.
                                val depth = i - position.value
                                if (depth <= -GONE || depth >= PEEKS + 1f) return@layout
                                placeable.placeWithLayer(0, 0) {
                                    if (depth < 0) {
                                        // Solid while it still covers the next card, then gone before it reaches the headline.
                                        translationY = depth * placeable.height
                                        alpha = ((GONE + depth) / (GONE - SOLID)).coerceIn(0f, 1f)
                                    } else {
                                        transformOrigin = TransformOrigin(0.5f, 1f)
                                        scaleX = 1f - SHRINK * depth
                                        scaleY = scaleX
                                        translationY = PEEK.toPx() * depth
                                        // The card after the last one that peeks fades in as it gets its turn.
                                        alpha = (PEEKS + 1f - depth).coerceIn(0f, 1f)
                                    }
                                }
                            }
                        }.clip(RoundedCornerShape(24.pt))
                        // Waiting cards sit in the shade of the ones above them.
                        .drawWithContent {
                            drawContent()
                            val depth = (i - position.value).coerceIn(0f, PEEKS.toFloat())
                            if (depth > 0f) drawRect(Color.Black, alpha = SHADE * depth)
                        },
                )
            }
        }
    }
}

private val PEEK = 9.dp

/** Shares of its height a leaving card has risen when it starts to fade, and when it is gone. */
private const val SOLID = 0.45f
private const val GONE = 0.85f
private const val SHRINK = 0.05f
private const val SHADE = 0.22f

/** Share of the way to the next card that counts as going there when let go slowly. */
private const val ENOUGH = 0.33f

/** Card heights per second that count as a flick. */
private const val FLICK = 1.2f
