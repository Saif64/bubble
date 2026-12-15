package io.github.saif64.bubble.welcome

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.saif64.bubble.design.BubbleTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Locks screen 11 to the approved mockup (ADR-004). Goldens: `app/src/test/screenshots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WelcomeScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(
        fontScale: Float = 1f,
        blocked: Boolean = false,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent { BubbleTheme { WelcomeScreen(onSetDefault = {}, blocked = blocked) } }
        compose.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun welcome_360x800() = capture()

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun welcome_360x800_font130() = capture(fontScale = 1.3f)

    @Test
    @Config(qualifiers = "w412dp-h915dp-night-xxhdpi")
    fun welcome_412x915() = capture()

    @Test
    @Config(qualifiers = "w412dp-h915dp-night-xxhdpi")
    fun welcome_412x915_font130() = capture(fontScale = 1.3f)

    // Bubble must stay black when the phone is in light mode: this golden must equal welcome_412x915.
    @Test
    @Config(qualifiers = "w412dp-h915dp-notnight-xxhdpi")
    fun welcome_412x915_lightSystem() = capture()

    @Test
    @Config(qualifiers = "w412dp-h915dp-night-xxhdpi")
    fun welcome_412x915_blocked() = capture(blocked = true)

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun welcome_360x800_font130_blocked() = capture(fontScale = 1.3f, blocked = true)
}
