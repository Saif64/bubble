package io.github.saif64.bubble.design

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale

/** Set around the app's screens; null in previews and screenshot tests, where the hero modifiers do nothing. */
val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalHeroVisibility = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Whether a back swipe is driving the screens right now (read when a flight starts). */
val LocalBackSwipe = staticCompositionLocalOf { { false } }

/** The same picture on two screens flies from one to the other, as a Flutter `Hero` does. */
@Composable
fun Modifier.hero(key: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val visibility = LocalHeroVisibility.current ?: return this
    return with(shared) { this@hero.sharedElement(rememberSharedContentState(key), visibility, boundsTransform = screenBounds()) }
}

/** A control that grows into the screen it opens: the two share their bounds and cross-fade inside them. */
@Composable
fun Modifier.heroContainer(key: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val visibility = LocalHeroVisibility.current ?: return this
    return with(shared) { this@heroContainer.sharedBounds(rememberSharedContentState(key), visibility, boundsTransform = screenBounds()) }
}

/** A name that flies with its picture: the two texts cross-fade while scaled to the moving bounds. */
@Composable
fun Modifier.heroText(key: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val visibility = LocalHeroVisibility.current ?: return this
    return with(shared) {
        this@heroText.sharedBounds(
            rememberSharedContentState(key),
            visibility,
            boundsTransform = screenBounds(),
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillHeight),
        )
    }
}

/** Flights move on the screen's own clock, so a picture lands as its screen settles, or with the finger in a back swipe. */
@Composable
private fun screenBounds(): BoundsTransform {
    val swiping = LocalBackSwipe.current
    return remember(swiping) { BoundsTransform { _, _ -> if (swiping()) swipeMotion() else screenMotion(Rect.VisibilityThreshold) } }
}

fun avatarHeroKey(threadId: Long) = "avatar/$threadId"

fun nameHeroKey(threadId: Long) = "name/$threadId"
