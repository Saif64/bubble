package io.github.saif64.bubble.welcome

import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.testing.DARK
import io.github.saif64.bubble.testing.Stage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Locks screen 11 to the approved mockup (ADR-004). Goldens: `app/src/test/screenshots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WelcomeScreenScreenshotTest {
    @get:Rule
    val stage = Stage()

    private fun capture(
        fontScale: Float = 1f,
        blocked: Boolean = false,
        settings: AppSettings = DARK,
    ) = stage.snap(Kind.Welcome, record(blocked), fontScale = fontScale, settings = settings)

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

    // Before the user chooses a theme, Bubble follows the phone.
    @Test
    @Config(qualifiers = "w412dp-h915dp-notnight-xxhdpi")
    fun welcome_412x915_lightSystem() = capture(settings = AppSettings())

    @Test
    @Config(qualifiers = "w412dp-h915dp-night-xxhdpi")
    fun welcome_412x915_blocked() = capture(blocked = true)

    @Test
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun welcome_360x800_font130_blocked() = capture(fontScale = 1.3f, blocked = true)
}
