package io.github.saif64.bubble.profile

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ThemeMode
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.design.textOnBubble
import io.github.saif64.bubble.smart.MoneyDirection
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

    private fun paid(
        direction: MoneyDirection,
        amount: String,
        date: String,
    ) = MoneyLine(1, direction, amount, date)

    /** What went between you this year, with the longest amounts a row has to hold. */
    val money =
        mockup.copy(
            money =
                MoneyBetween(
                    sent = "৳12,45,300.50",
                    received = "৳1,02,340",
                    lines =
                        listOf(
                            MoneyLine(2, null, "৳1,02,340", "20 Dec"),
                            paid(MoneyDirection.Out, "৳1,200", "14 Dec"),
                            MoneyLine(2, null, "৳1,200", "12 Dec", paid = "14 Dec"),
                            paid(MoneyDirection.In, "৳1,02,340", "28 Nov"),
                            paid(MoneyDirection.Out, "৳12,44,100.50", "3 Nov"),
                        ),
                ),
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
    fun profile_412x915_money() =
        compose.snap { ProfileScreen(ProfileFixtures.money.copy(title = "Mohammad Abdullah Al Mamun Chowdhury"), TextFieldState(), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun profile_412x915_lightMoney() =
        compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { ProfileScreen(ProfileFixtures.money, TextFieldState(), {}) }

    // Tall, so the whole section shows at this text size.
    @Test
    @Config(qualifiers = "w360dp-h1300dp-night-xxhdpi")
    fun profile_360x1300_font130_money() =
        compose.snap(fontScale = 1.3f) {
            ProfileScreen(ProfileFixtures.money.copy(title = "মোহাম্মদ আব্দুল্লাহ আল মামুন চৌধুরী"), TextFieldState(), {})
        }

    @Test
    @Config(qualifiers = PHONE)
    fun aMoneyLineOpensItsTextsChat() {
        val events = mutableListOf<ProfileEvent>()
        compose.setContent { BubbleTheme { ProfileScreen(ProfileFixtures.money, TextFieldState(), events::add) } }
        compose.onNodeWithText("12 Dec · Paid 14 Dec").performScrollTo().performClick()
        assertEquals(listOf(ProfileEvent.OpenChat(2)), events)
    }

    /** Both used to be there and do nothing: they work on one sender's contact and sound. */
    @Test
    @Config(qualifiers = PHONE)
    fun aGroupHasNoEditAndNoSound() {
        val group = ProfileFixtures.mockup.copy(title = "Rafi, Nadia", address = null, callNumber = null, maskedNumber = null)
        compose.setContent { BubbleTheme { ProfileScreen(group, TextFieldState(), {}) } }
        compose.onNodeWithText("Bubble colour").assertExists()
        compose.onNodeWithText("Edit").assertDoesNotExist()
        compose.onNodeWithText("Notification sound").assertDoesNotExist()
    }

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
