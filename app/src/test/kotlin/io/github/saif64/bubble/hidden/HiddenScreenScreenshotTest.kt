package io.github.saif64.bubble.hidden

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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HiddenScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val state =
        HiddenUiState(
            chats = listOf(HiddenRow("c1", "Rafi", null, "Call me when you land", "9:12 AM")),
            messages =
                listOf(
                    HiddenRow("m1", "Nadia", null, "The blue box is under the stairs, behind the old radio. Don't tell Tanvir yet.", "Mon"),
                    HiddenRow("m2", "আম্মু", null, "পৌঁছে গেছি, ধন্যবাদ!", "4 Dec"),
                ),
        )

    private fun show(
        state: HiddenUiState,
        fontScale: Float = 1f,
    ) = compose.snap(fontScale) { HiddenScreen(state, {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun hidden_412x915() = show(state)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun hidden_360x800_font130() = show(state, fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun hidden_412x915_empty() = show(HiddenUiState())

    @Test
    @Config(qualifiers = PHONE)
    fun locked_412x915() = compose.snap { UnlockScreen(secure = true, {}, {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun locked_360x800_font130_noScreenLock() = compose.snap(fontScale = 1.3f) { UnlockScreen(secure = false, {}, {}) }
}
