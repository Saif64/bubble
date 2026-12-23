package io.github.saif64.bubble.inbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ThemeMode
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.smart.CodePurpose
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.UpcomingKind
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.onShownNodeWithText
import io.github.saif64.bubble.testing.snap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InboxScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val rafi = ConversationItem(2, "Rafi", "Can you send the bKash for the tickets? ৳1,200 for both", "8:47", unread = true)
    private val bkash = ConversationItem(10, "bKash", "Cash In Tk 2,500.00 successful. Balance Tk 14,210.40.", "9:12", unread = true)
    private val amex = ConversationItem(12, "CITY_AMEX", "Card 4412 charged BDT 1,820.00 at Shwapno", "Yesterday", unread = false)

    private fun banking(row: HomeRow) = SectionRows(HomeSection.Banking, listOf(row), count = 1)

    private val home =
        Home(
            date = "Sunday 13 December",
            digest = Digest(payments = 1, texts = 2, people = 1, name = "Rafi"),
            stack = listOf(UnreadCard(rafi, 2, "People")),
            pinned =
                listOf(
                    HomeRow(ConversationItem(1, "Ammu", "Did you eat breakfast? Call me when you are free", "7:58", unread = false)),
                    HomeRow(bkash, "+৳2,500", incoming = true),
                    HomeRow(ConversationItem(3, "Nusrat", "Sent you the photos from Cox's Bazar", "Yesterday", unread = false)),
                ),
            sections =
                listOf(
                    SectionRows(
                        HomeSection.People,
                        listOf(
                            HomeRow(ConversationItem(4, "Tanvir", "I will be at the station by 7", "Mon", unread = true)),
                            HomeRow(
                                ConversationItem(5, "Mitu", "Party is at 8, do not be late this time", "Sat", unread = false, muted = true),
                            ),
                        ),
                        count = 9,
                        unread = listOf(2, 4),
                    ),
                    banking(HomeRow(amex, "−৳1,820")),
                    SectionRows(
                        HomeSection.Courier,
                        listOf(HomeRow(ConversationItem(13, "REDX", "Your parcel is out for delivery", "8:30", unread = false))),
                        count = 1,
                    ),
                    SectionRows(
                        HomeSection.Promos,
                        listOf(HomeRow(ConversationItem(14, "Shwapno", "Win a gift voucher! Offer till 15 Dec", "Fri", unread = false))),
                        count = 12,
                    ),
                ),
            unknown = 1,
            month = MonthLine("December so far", "৳7,500", "৳6,320"),
            tabs =
                tabsOf(
                    listOf(
                        HomeChat(rafi, unreadCount = 2),
                        HomeChat(bkash, "Money", unreadCount = 1, pinnedAt = 1, amount = "+৳2,500", incoming = true, bank = true),
                        HomeChat(
                            ConversationItem(1, "Ammu", "Did you eat breakfast? Call me when you are free", "7:58", unread = false),
                            pinnedAt = 0,
                        ),
                        HomeChat(
                            ConversationItem(3, "Nusrat", "Sent you the photos from Cox's Bazar", "Yesterday", unread = false),
                            pinnedAt = 2,
                        ),
                        HomeChat(ConversationItem(4, "Tanvir", "I will be at the station by 7", "Mon", unread = true), unreadCount = 1),
                        HomeChat(amex, "Money", amount = "−৳1,820", bank = true),
                        HomeChat(
                            ConversationItem(13, "REDX", "Your parcel is out for delivery", "8:30", unread = false),
                            "Deliveries",
                            courier = true,
                        ),
                        HomeChat(ConversationItem(14, "Shwapno", "Win a gift voucher! Offer till 15 Dec", "Fri", unread = false), "Promos"),
                    ),
                    scheduled = 2,
                ),
        )

    private val mockup = InboxUiState(home = home, conversations = listOf(rafi, bkash, amex), loading = false)

    private val bangla =
        mockup.copy(
            home =
                home.copy(
                    digest = Digest(texts = 1, people = 1, name = "আম্মু"),
                    stack =
                        listOf(
                            UnreadCard(
                                ConversationItem(
                                    20,
                                    "আম্মু",
                                    "বাসায় পৌঁছে গেছি, চিন্তা করো না। রাতে কথা হবে ইনশাআল্লাহ।",
                                    "9:40",
                                    unread = true,
                                ),
                                1,
                                "People",
                            ),
                        ),
                    sections =
                        listOf(
                            banking(
                                HomeRow(
                                    ConversationItem(
                                        21,
                                        "bKash",
                                        "আপনার bKash অ্যাকাউন্টে ৳২,৫০০ ক্যাশ ইন সফল হয়েছে।",
                                        "9:12",
                                        unread = false,
                                    ),
                                    "+৳2,500",
                                    incoming = true,
                                ),
                            ),
                        ),
                ),
        )

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915() = compose.snap { InboxScreen(mockup, {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130() = compose.snap(fontScale = 1.3f) { InboxScreen(mockup, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_bangla() = compose.snap { InboxScreen(bangla, {}) }

    private val stacked =
        mockup.copy(
            home =
                home.copy(
                    stack =
                        listOf(
                            UnreadCard(rafi, 2, "People"),
                            UnreadCard(
                                ConversationItem(30, "REDX", "Your parcel arrives today. Rider: 01712345678", "8:30", unread = true),
                                1,
                                "Deliveries",
                            ),
                            UnreadCard(
                                ConversationItem(31, "DESCO", "Your bill is BDT 2,340, due 20 Dec", "8:02", unread = true),
                                1,
                                "Bills",
                            ),
                        ),
                ),
        )

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_stack() = compose.snap { InboxScreen(stacked, {}) }

    @Test
    // A short phone, so For you is taller than the screen and has a page to scroll.
    @Config(qualifiers = "w412dp-h640dp-night-xxhdpi")
    fun swipingUpGoesThroughTheStack_thenScrollsThePage() {
        val events = mutableListOf<InboxEvent>()
        compose.setContent { BubbleTheme { InboxScreen(stacked, events::add) } }
        val rider = compose.onNodeWithText("Call 01712345678")
        compose.onShownNodeWithText(rafi.snippet).performTouchInput { swipeUp() }
        compose.waitForIdle()
        rider.assertIsDisplayed().performClick()
        assertEquals(listOf<InboxEvent>(InboxEvent.Call("01712345678")), events)
        val bill = compose.onNodeWithText("Your bill is BDT 2,340, due 20 Dec")
        compose.onNodeWithText("REDX").performTouchInput { swipeUp(startY = bottom, endY = top - 400f) }
        compose.waitForIdle()
        val before = bill.assertIsDisplayed().getBoundsInRoot().top
        // The last card: the same swipe now moves the page.
        bill.performTouchInput { swipeUp(startY = bottom, endY = bottom - 120f, durationMillis = 600) }
        compose.waitForIdle()
        assertTrue(bill.getBoundsInRoot().top < before)
    }

    /** v2.5.1: each account's last balance at the top of For you. Names, numbers and amounts are made up. */
    private val withBalances =
        mockup.copy(
            balances =
                listOf(
                    BalanceRow(2, "bKash", "8:47", "৳12,450.50"),
                    BalanceRow(5, "DBBL", "••7890 · 8:12", "৳1,05,000"),
                    BalanceRow(6, "BRAC BANK", "••1234 · Yesterday", "৳48,320"),
                    BalanceRow(7, "Nagad", "Mon", "৳860"),
                ),
        )

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_balances() = compose.snap { InboxScreen(withBalances, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightBalances() = compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { InboxScreen(withBalances, {}) }

    // A time already past always reads "today 9:00 AM", whatever day the test runs.
    private val nine =
        LocalDateTime
            .of(2026, 1, 1, 9, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    /** v2.6: the days ahead that texts name, with a long and a Bangla name. */
    private val ahead =
        listOf(
            ComingUpRow(listOf(41), 41, "Shohoz", UpcomingKind.Trip, "Wed", "23", 1, remindOf = LocalDate.EPOCH),
            ComingUpRow(listOf(42), 42, "GP", UpcomingKind.Ends, "Fri", "25", 3, remindOf = LocalDate.EPOCH),
            ComingUpRow(
                listOf(43),
                43,
                "Dhaka Electric Supply Company Limited",
                UpcomingKind.Due,
                "Mon",
                "28",
                6,
                "৳1,02,340",
                reminder = nine,
            ),
            ComingUpRow(
                listOf(44),
                44,
                "তিতাস গ্যাস ট্রান্সমিশন অ্যান্ড ডিস্ট্রিবিউশন",
                UpcomingKind.Due,
                "Wed",
                "30",
                8,
                "৳1,080",
                remindOf = LocalDate.EPOCH,
            ),
        )
    private val withComingUp = mockup.copy(home = home.copy(stack = emptyList()), comingUp = ahead)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_comingUp() = compose.snap { InboxScreen(withComingUp, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightComingUp() = compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { InboxScreen(withComingUp, {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_comingUp() = compose.snap(fontScale = 1.3f) { InboxScreen(withComingUp, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun theBellAsksForItsReminder_andTheLineOpensTheChat() {
        val events = mutableListOf<InboxEvent>()
        compose.setContent { BubbleTheme { InboxScreen(withComingUp, events::add) } }
        compose.onAllNodesWithContentDescription("Remind me").onFirst().performClick()
        compose.onNodeWithText("GP").performClick()
        assertEquals(listOf(InboxEvent.ToggleReminder(ahead.first()), InboxEvent.Open(42)), events)
    }

    /** v2.8: questions read and not answered, with a long English and a long Bangla name. */
    private val waiting =
        listOf(
            QuestionRow(51, "Rafi", null, "Are we still on for tonight? 🍕", "8:47", 3),
            QuestionRow(
                52,
                "Mohammad Abdullah Al Mamun Chowdhury",
                null,
                "Can you send the bKash for the tickets? ৳1,200 for both",
                "Yest.",
                2,
            ),
            QuestionRow(
                53,
                "মোহাম্মদ আব্দুল্লাহ আল মামুন চৌধুরী",
                null,
                "কাল বিকেলে অফিসের পরে আসতে পারবে কি না জানাও, আমরা অপেক্ষা করব",
                "Sun",
                1,
            ),
        )
    private val withQuestions = mockup.copy(home = home.copy(stack = emptyList()), questions = waiting, comingUp = ahead.take(1))

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_questions() = compose.snap { InboxScreen(withQuestions, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightQuestions() = compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { InboxScreen(withQuestions, {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_questions() = compose.snap(fontScale = 1.3f) { InboxScreen(withQuestions, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun theTickTakesAQuestionOff_andTheLineOpensTheChat() {
        val events = mutableListOf<InboxEvent>()
        compose.setContent { BubbleTheme { InboxScreen(withQuestions, events::add) } }
        compose.onAllNodesWithContentDescription("Mark as done").onFirst().performClick()
        compose.onNodeWithText("Mohammad Abdullah Al Mamun Chowdhury").performClick()
        assertEquals(listOf(InboxEvent.ReplyDone(waiting.first()), InboxEvent.Open(52)), events)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_empty() = compose.snap { InboxScreen(InboxUiState(loading = false), {}) }

    private val selecting =
        mockup.copy(
            home = null,
            conversations =
                listOf(
                    ConversationItem(10, "bKash", "Cash In Tk 2,500.00 successful.", "9:12", unread = false),
                    ConversationItem(2, "Rafi", "Are we still on for tonight? 🍕", "8:47", unread = false),
                    ConversationItem(11, "16216", "Your verification code is 482913.", "8:30", unread = false),
                    ConversationItem(3, "Nusrat", "Sent you the photos", "Yest.", unread = false),
                ),
            selecting = true,
            selected = setOf(10, 11),
        )

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_select() = compose.snap { InboxScreen(selecting, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_deleteSheet() = compose.snap { InboxScreen(selecting.copy(deleting = setOf(10, 11)), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_filterMenu() =
        compose.snap {
            InboxScreen(
                mockup.copy(
                    filterOpen = true,
                    filters =
                        listOf(
                            FilterEntry(Filters.ALL, 48),
                            FilterEntry("People", 21),
                            FilterEntry("Codes", 6),
                            FilterEntry("Money", 9),
                            FilterEntry("Promos", 12),
                            FilterEntry("Unknown", 4),
                            FilterEntry("Blocked", 3),
                        ),
                ),
                {},
            )
        }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_selectFiltered() = compose.snap { InboxScreen(selecting.copy(filter = "Codes"), {}) }

    /** v2.8: old offers and expired codes, with a long and a Bangla name. Names and numbers are made up. */
    private val withCleanUp =
        mockup.copy(
            home =
                home.copy(
                    tabs =
                        tabsOf(
                            listOf(
                                HomeChat(
                                    ConversationItem(50, "Dhaka Electric Supply Company Limited", "Planned outage", "Mon", unread = false),
                                    "Updates",
                                ),
                                HomeChat(
                                    ConversationItem(
                                        51,
                                        "তিতাস গ্যাস ট্রান্সমিশন অ্যান্ড ডিস্ট্রিবিউশন",
                                        "ডিসেম্বর মাসের বিল প্রস্তুত হয়েছে",
                                        "Sun",
                                        unread = false,
                                    ),
                                    "Bills",
                                ),
                                HomeChat(ConversationItem(14, "Shwapno", "Win a gift voucher!", "Fri", unread = false), "Promos"),
                            ),
                            scheduled = 0,
                        ),
                ),
            cleanUp = mapOf(SmartCategory.Codes to 108, SmartCategory.Promos to 1212),
        )

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_cleanUp() = compose.snap { InboxScreen(withCleanUp, {}, openTab = InboxTab.Other) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightCleanUp() =
        compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { InboxScreen(withCleanUp, {}, openTab = InboxTab.Other) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_cleanUp() = compose.snap(fontScale = 1.3f) { InboxScreen(withCleanUp, {}, openTab = InboxTab.Other) }

    private val cleaning = withCleanUp.copy(cleaning = true)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_cleanUpSheet() = compose.snap { InboxScreen(cleaning, {}, openTab = InboxTab.Other) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightCleanUpSheet() =
        compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { InboxScreen(cleaning, {}, openTab = InboxTab.Other) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_cleanUpSheet() = compose.snap(fontScale = 1.3f) { InboxScreen(cleaning, {}, openTab = InboxTab.Other) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_cleanedUp() =
        compose.snap(fontScale = 1.3f) {
            InboxScreen(withCleanUp.copy(cleanUp = emptyMap(), undo = true, cleaned = 1320), {}, openTab = InboxTab.Other)
        }

    @Test
    @Config(qualifiers = PHONE)
    fun theCleanUpButtonFollowsTheSwitches_andIsOffAtZero() {
        val events = mutableListOf<InboxEvent>()
        var state by mutableStateOf(withCleanUp)
        compose.setContent { BubbleTheme { InboxScreen(state, events::add, openTab = InboxTab.Other) } }
        compose.onNodeWithText("1212 old offers · 108 expired codes").performClick()
        state = cleaning
        compose.onNodeWithText("Delete 1320 texts").assertIsDisplayed()
        compose.onNodeWithContentDescription("108 expired codes").performClick()
        compose.onNodeWithText("Delete 1212 texts").performClick()
        compose.onNodeWithContentDescription("1212 old offers").performClick()
        compose.onNodeWithText("Delete 0 texts").assertIsNotEnabled().performClick()
        assertEquals(listOf(InboxEvent.AskCleanUp, InboxEvent.CleanUp(setOf(SmartCategory.Promos))), events)
    }

    /** v2.9: saved people in People, every other number in Unknown. Names and numbers are made up. */
    private fun sorted(unknown: Int = 3): InboxUiState {
        val texts =
            listOf(
                "Bhai, ami apnar parcel niye niche achi",
                "প্রিয় গ্রাহক, আজ আপনার জন্য বিশেষ সেবা",
                "Eid style starts here! Enjoy 10 percent less this week",
            )
        val numbers =
            List(unknown) { i ->
                HomeChat(
                    ConversationItem(100L + i, "+88017000000${10 + i}", texts[i % 3], if (i == 0) "10:20" else "29 Nov", unread = i == 0),
                    "Unknown",
                    unreadCount = if (i == 0) 1 else 0,
                )
            }
        val people =
            listOf("Ammu" to "oi", "Khalamoni" to "Call me when you are free", "Nusrat" to "Picture message", "Tanvir" to "Ok see you at 8")
                .mapIndexed { i, (name, text) -> HomeChat(ConversationItem(200L + i, name, text, "${15 - i} Dec", unread = false)) }
        return mockup.copy(home = home.copy(tabs = tabsOf(listOf(HomeChat(rafi, unreadCount = 2)) + numbers + people)))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightPeople() =
        compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { InboxScreen(sorted(), {}, openTab = InboxTab.People) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightUnknown() =
        compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { InboxScreen(sorted(), {}, openTab = InboxTab.Unknown) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_unknown() = compose.snap { InboxScreen(sorted(), {}, openTab = InboxTab.Unknown) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_unknown() = compose.snap(fontScale = 1.3f) { InboxScreen(sorted(), {}, openTab = InboxTab.Unknown) }

    /** Scrolled, the rows fade out under the tab names instead of ending in a line. */
    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightUnknownScrolled() {
        compose.setContent {
            BubbleTheme(AppSettings(theme = ThemeMode.Light)) { InboxScreen(sorted(unknown = 40), {}, openTab = InboxTab.Unknown) }
        }
        compose.onShownNodeWithText("Earlier").performTouchInput { swipeUp(startY = 0f, endY = -900f, durationMillis = 1_000) }
        compose.onRoot().captureRoboImage()
    }

    /** Save's touch target used to stretch its row. */
    @Test
    @Config(qualifiers = PHONE)
    fun aRowWithSaveIsAsTallAsAnyOther() {
        val titles = listOf("01700000001", "01700000002", "Nameless one", "Nameless two")
        val chats = titles.mapIndexed { i, title -> HomeChat(ConversationItem(100L + i, title, "Hi", "29 Nov", unread = false), "Unknown") }
        val state = mockup.copy(home = home.copy(tabs = tabsOf(chats)))
        compose.setContent { BubbleTheme { InboxScreen(state, {}, openTab = InboxTab.Unknown) } }
        val (first, second, third, fourth) =
            titles.map {
                compose
                    .onNodeWithText(it)
                    .getBoundsInRoot()
                    .top.value
            }
        assertEquals(fourth - third, second - first, 0.5f)
    }

    private val withTicket = mockup.copy(ticket = CodeTicketState(11, 11, "16216", "482913", 4 * 60_000L + 1, copied = false))

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_codeTicket() = compose.snap { InboxScreen(withTicket, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_codeCopied() =
        compose.snap { InboxScreen(withTicket.copy(ticket = withTicket.ticket?.copy(copied = true, remainingMs = 40_000L)), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_codeDeleted() = compose.snap { InboxScreen(mockup.copy(undo = true), {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_longCode() =
        compose.snap(fontScale = 1.3f) { InboxScreen(withTicket.copy(ticket = withTicket.ticket?.copy(code = "12345678")), {}) }

    private fun ticketFor(party: String?) =
        withTicket.copy(ticket = withTicket.ticket?.copy(sender = "City Bank", purpose = CodePurpose(2_500_000, party)))

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_codePurpose() = compose.snap { InboxScreen(ticketFor("Daraz"), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightCodePurpose() =
        compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { InboxScreen(ticketFor("Meghna Supershop Dhanmondi Branch"), {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_codePurpose() = compose.snap(fontScale = 1.3f) { InboxScreen(ticketFor("মেঘনা সুপারশপ ধানমন্ডি শাখা"), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_light() = compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { InboxScreen(mockup, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightCodeTicket() = compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { InboxScreen(withTicket, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_filtered() =
        compose.snap { InboxScreen(InboxUiState(filter = "People", conversations = listOf(rafi), loading = false), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_menu() =
        compose.snap(settings = AppSettings(theme = ThemeMode.Light)) {
            InboxScreen(mockup.copy(menu = ChatMenu(rafi, pinned = false)), {})
        }
}
