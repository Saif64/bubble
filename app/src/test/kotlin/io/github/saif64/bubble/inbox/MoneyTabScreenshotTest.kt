package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.Route
import io.github.saif64.bubble.testing.LIGHT
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.Stage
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
    val stage = Stage()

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
    fun moneyTab_412x915() {
        stage.inbox(money, InboxTab.Money)
        stage.snap()
    }

    @Test
    @Config(qualifiers = PHONE)
    fun moneyTab_412x915_light() {
        stage.inbox(money, InboxTab.Money, settings = LIGHT)
        stage.snap()
    }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun moneyTab_360x800_font130() {
        stage.inbox(money, InboxTab.Money, fontScale = 1.3f)
        stage.snap()
    }

    @Test
    @Config(qualifiers = PHONE)
    fun eachRowOpensItsPage() {
        val events = mutableListOf<InboxEvent>()
        stage.inbox(money, InboxTab.Money, events = events::add)
        listOf("Fees this year", "Paid services", "Save as a file").forEach(stage::tap)
        assertEquals(listOf(Route.Fees, Route.PaidServices, Route.MoneyFile).map(InboxEvent::OpenPage), events)
    }
}
