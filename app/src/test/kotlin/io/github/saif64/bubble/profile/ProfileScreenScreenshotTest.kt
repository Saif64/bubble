package io.github.saif64.bubble.profile

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.textOnBubble
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.snap
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screen 1 as mocked: Rafi, pinned, a blue bubble and the "Pop" sound. */
object ProfileFixtures {
    val mockup =
        ProfileUiState(
            title = "Rafi",
            detail = "Mobile · GP",
            maskedNumber = "+880 1••• ••• 456",
            callNumber = "01711000456",
            address = "01711000456",
            pinned = true,
            bubbleColor = Color(0xFF0A84FF),
            sound = "Pop",
        )
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProfileScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun profile_412x915() = compose.snap { ProfileScreen(ProfileFixtures.mockup, TextFieldState(), {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun profile_360x800_font130() = compose.snap(fontScale = 1.3f) { ProfileScreen(ProfileFixtures.mockup, TextFieldState(), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun profile_412x915_blockSheet() =
        compose.snap { ProfileScreen(ProfileFixtures.mockup.copy(sheet = ProfileSheet.Block), TextFieldState("+880 1"), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun profile_412x915_deleteSheet() =
        compose.snap {
            ProfileScreen(ProfileFixtures.mockup.copy(sheet = ProfileSheet.Delete), TextFieldState(), {})
        }

    @Test fun bubbleText_staysWhiteOnTheApprovedGreen_andFlipsWhenUnreadable() {
        assertEquals(Color.White, textOnBubble(BubbleColors.Green))
        assertEquals(Color.White, textOnBubble(Color(0xFF0A60D0)))
        assertEquals(Color.Black, textOnBubble(Color(0xFFFFD60A)))
    }
}
