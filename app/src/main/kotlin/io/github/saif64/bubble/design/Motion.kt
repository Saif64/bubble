package io.github.saif64.bubble.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role

/**
 * The one motion for screen changes and everything that flies between screens (ADR-007): no bounce, settled in
 * about 400 ms. Slides, cross-fades and shared bounds all use it, so they move as one.
 */
fun <T> screenMotion(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = SCREEN_STIFFNESS, visibilityThreshold = visibilityThreshold)

private const val SCREEN_STIFFNESS = 300f

/**
 * While a back swipe drives a screen change, everything moves in step with the finger: a spring would run ahead of
 * it. As long as [screenMotion] takes to settle.
 */
fun <T> swipeMotion(): FiniteAnimationSpec<T> = tween(SWIPE_MS, easing = LinearEasing)

const val SWIPE_MS = 400

/** 0 to 1 as a sheet, menu or viewer appears: a quick spring with a little give, the way ColorOS opens things. */
@Composable
fun rememberEntrance(): State<Float> {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 420f)) }
    return progress.asState()
}

/** A squash while [source] is pressed, on the expressive fast spring (ADR-009). */
@Composable
fun Modifier.pressSquash(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) PRESSED_SCALE else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "squash")
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

private const val PRESSED_SCALE = 0.95f

/**
 * [clickable] that also squashes. [surface] draws the control: it sits inside the squash, so it moves too, and
 * outside the click, so its clip keeps the ripple in shape.
 */
@Composable
fun Modifier.squashClickable(
    surface: Modifier,
    onClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    return pressSquash(source)
        .then(surface)
        .clickable(source, LocalIndication.current, role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
}

/** Rises from below its own height. */
fun Modifier.slideUpIn(progress: State<Float>): Modifier = graphicsLayer { translationY = (1f - progress.value) * size.height }

/** Grows out of [origin] while fading in. */
fun Modifier.popIn(
    progress: State<Float>,
    origin: TransformOrigin = TransformOrigin.Center,
): Modifier =
    graphicsLayer {
        transformOrigin = origin
        scaleX = 0.8f + 0.2f * progress.value
        scaleY = scaleX
        alpha = progress.value.coerceIn(0f, 1f)
    }
