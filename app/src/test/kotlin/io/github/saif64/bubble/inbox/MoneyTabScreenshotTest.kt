package io.github.saif64.bubble.inbox

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ThemeMode
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.onShownNodeWithText
import io.github.saif64.bubble.testing.snap
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The end of the Money tab (v2.8): the card that opens its pages. Names and amounts are made up. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MoneyTabScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val chats =
        listOf(
            HomeChat(
                ConversationItem(1, "Dhaka Mercantile Cooperative Bank Limited", "BDT 1,02,340.00 debited", "9:12", unread = false),
                "Money",
                amount = "−৳1,02,340",
                bank = true,
            ),
            HomeChat(
                ConversationItem(2, "সোনালী দিন সমবায় ব্যাংক লিমিটেড", "৳২,৫০০ জমা হয়েছে", "Mon", unread = false),
                "Money",
                amount = "+৳2,500",
                incoming = true,
                bank = true,
            ),
        )
    private val money =
        InboxUiState(
            home =
                Home(
                    date = "Tuesday 22 December",
                    digest = Digest(),
                    month = MonthLine("December so far", "৳2,500", "৳1,02,340"),
                    tabs = tabsOf(chats),
                ),
            loading = false,
        )

    @Test
    @Config(qualifiers = PHONE)
    fun moneyTab_412x915() = compose.snap { InboxScreen(money, {}, openTab = InboxTab.Money) }

    @Test
    @Config(qualifiers = PHONE)
    fun moneyTab_412x915_light() =
        compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { InboxScreen(money, {}, openTab = InboxTab.Money) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun moneyTab_360x800_font130() = compose.snap(fontScale = 1.3f) { InboxScreen(money, {}, openTab = InboxTab.Money) }

    @Test
    @Config(qualifiers = PHONE)
    fun eachRowOpensItsPage() {
        val events = mutableListOf<InboxEvent>()
        compose.setContent { BubbleTheme { InboxScreen(money, events::add, openTab = InboxTab.Money) } }
        listOf("Fees this year", "Paid services", "Save as a file").forEach { compose.onShownNodeWithText(it).performClick() }
        assertEquals(listOf(Route.Fees, Route.PaidServices, Route.MoneyFile).map(InboxEvent::OpenPage), events)
    }
}
