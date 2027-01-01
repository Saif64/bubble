package io.github.saif64.bubble.profile

import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Typed
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.testing.DARK
import io.github.saif64.bubble.testing.LIGHT
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
            bubbleColor = 0xFF0A84FF.toInt(),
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
    val stage = Stage()

    private fun open(
        state: ProfileUiState,
        block: String = "",
        fontScale: Float = 1f,
        settings: AppSettings = DARK,
        heard: (Int, Answer) -> Unit = { _, _ -> },
    ) = stage.open(Kind.Profile, state.packed(1, Typed.Words(block, 1)), fontScale = fontScale, settings = settings, heard = heard)

    private fun snap(
        state: ProfileUiState,
        block: String = "",
        fontScale: Float = 1f,
        settings: AppSettings = DARK,
    ) {
        open(state, block, fontScale, settings)
        stage.snap()
    }

    @Test
    @Config(qualifiers = PHONE)
    fun profile_412x915() = snap(ProfileFixtures.mockup)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun profile_360x800_font130() = snap(ProfileFixtures.mockup, fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun profile_412x915_money() = snap(ProfileFixtures.money.copy(title = "Mohammad Abdullah Al Mamun Chowdhury"))

    @Test
    @Config(qualifiers = PHONE)
    fun profile_412x915_lightMoney() = snap(ProfileFixtures.money, settings = LIGHT)

    // Tall, so the whole section shows at this text size.
    @Test
    @Config(qualifiers = "w360dp-h1300dp-night-xxhdpi")
    fun profile_360x1300_font130_money() = snap(ProfileFixtures.money.copy(title = "মোহাম্মদ আব্দুল্লাহ আল মামুন চৌধুরী"), fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun aMoneyLineOpensItsTextsChat() {
        val opened = mutableListOf<Pair<Int, Long?>>()
        open(ProfileFixtures.money) { what, with -> opened += what to with.long() }
        stage.swipe("Bubble colour", down = -900f)
        stage.tap("12 Dec · Paid 14 Dec")
        assertEquals(listOf<Pair<Int, Long?>>(OPEN_CHAT to 2), opened)
    }

    /** Both used to be there and do nothing: they work on one sender's contact and sound. */
    @Test
    @Config(qualifiers = PHONE)
    fun aGroupHasNoEditAndNoSound() {
        open(ProfileFixtures.mockup.copy(title = "Rafi, Nadia", address = null, callNumber = null, maskedNumber = null))
        assertTrue(stage.shows("Bubble colour"))
        assertFalse(stage.shows("Edit"))
        assertFalse(stage.shows("Notification sound"))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun profile_412x915_blockSheet() = snap(ProfileFixtures.mockup.copy(sheet = ProfileSheet.Block), block = "+880 1")

    @Test
    @Config(qualifiers = PHONE)
    fun profile_412x915_deleteSheet() = snap(ProfileFixtures.mockup.copy(sheet = ProfileSheet.Delete))

    private companion object {
        /** As in `Said` in `rust/src/app/profile.rs`. */
        const val OPEN_CHAT = 5
    }
}
