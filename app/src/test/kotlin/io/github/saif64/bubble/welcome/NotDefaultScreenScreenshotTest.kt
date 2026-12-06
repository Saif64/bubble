package io.github.saif64.bubble.welcome

import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.snap
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Locks screen 29 ("No longer default"). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NotDefaultScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun notDefault_412x915() = compose.snap { NotDefaultScreen(onMakeDefault = {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun notDefault_360x800_font130() = compose.snap(fontScale = 1.3f) { NotDefaultScreen(onMakeDefault = {}) }
}
