package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.smart.CodePurpose
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.UpcomingKind
import io.github.saif64.bubble.testing.DARK
import io.github.saif64.bubble.testing.LIGHT
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.Stage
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
    val stage = Stage()

    private fun snap(
        state: InboxUiState,
        tab: InboxTab = InboxTab.ForYou,
        fontScale: Float = 1f,
        settings: AppSettings = DARK,
    ) {
        stage.inbox(state, tab, fontScale, settings)
        stage.snap()
    }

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
    fun inbox_412x915() = snap(mockup)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130() = snap(mockup, fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_bangla() = snap(bangla)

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
    fun inbox_412x915_stack() = snap(stacked)

    @Test
    // A short phone, so For you is taller than the screen and has a page to scroll.
    @Config(qualifiers = "w412dp-h640dp-night-xxhdpi")
    fun swipingUpGoesThroughTheStack_thenScrollsThePage() {
        val events = mutableListOf<InboxEvent>()
        stage.inbox(stacked, events = events::add)
        stage.swipe(rafi.snippet, down = -400f)
        stage.tap("Call 01712345678")
        assertEquals(listOf<InboxEvent>(InboxEvent.Call("01712345678")), events)
        stage.swipe("Your parcel arrives today.", down = -400f)
        val bill = "Your bill is BDT 2,340, due 20 Dec"
        val before = stage.said(bill).place.top
        // The last card: the same swipe now moves the page.
        stage.swipe(bill, down = -120f, ms = 600)
        assertTrue(stage.said(bill).place.top < before)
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
    fun inbox_412x915_balances() = snap(withBalances)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightBalances() = snap(withBalances, settings = LIGHT)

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
    fun inbox_412x915_comingUp() = snap(withComingUp)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightComingUp() = snap(withComingUp, settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_comingUp() = snap(withComingUp, fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun theBellAsksForItsReminder_andTheLineOpensTheChat() {
        val events = mutableListOf<InboxEvent>()
        stage.inbox(withComingUp, events = events::add)
        stage.tap("Remind me")
        stage.tap("GP")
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
    fun inbox_412x915_questions() = snap(withQuestions)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightQuestions() = snap(withQuestions, settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_questions() = snap(withQuestions, fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun theTickTakesAQuestionOff_andTheLineOpensTheChat() {
        val events = mutableListOf<InboxEvent>()
        stage.inbox(withQuestions, events = events::add)
        stage.tap("Mark as done")
        stage.tap("Mohammad Abdullah Al Mamun Chowdhury")
        assertEquals(listOf(InboxEvent.ReplyDone(waiting.first()), InboxEvent.Open(52)), events)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_empty() = snap(InboxUiState(loading = false))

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
    fun inbox_412x915_select() = snap(selecting)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_deleteSheet() = snap(selecting.copy(deleting = setOf(10, 11)))

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_filterMenu() =
        snap(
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
        )

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_selectFiltered() = snap(selecting.copy(filter = "Codes"))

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
    fun inbox_412x915_cleanUp() = snap(withCleanUp, InboxTab.Other)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightCleanUp() = snap(withCleanUp, InboxTab.Other, settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_cleanUp() = snap(withCleanUp, InboxTab.Other, fontScale = 1.3f)

    private val cleaning = withCleanUp.copy(cleaning = true)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_cleanUpSheet() = snap(cleaning, InboxTab.Other)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightCleanUpSheet() = snap(cleaning, InboxTab.Other, settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_cleanUpSheet() = snap(cleaning, InboxTab.Other, fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_cleanedUp() =
        snap(withCleanUp.copy(cleanUp = emptyMap(), undo = true, cleaned = 1320), InboxTab.Other, fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun theCleanUpButtonFollowsTheSwitches_andIsOffAtZero() {
        val events = mutableListOf<InboxEvent>()
        stage.inbox(withCleanUp, InboxTab.Other, events = events::add)
        stage.tap("1212 old offers · 108 expired codes")
        stage.inbox(cleaning)
        assertTrue(stage.shows("Delete 1320 texts"))
        stage.tap("108 expired codes")
        stage.tap("Delete 1212 texts")
        stage.tap("1212 old offers")
        assertTrue(stage.said("Delete 0 texts").disabled)
        stage.tap("Delete 0 texts")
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
    fun inbox_412x915_lightPeople() = snap(sorted(), InboxTab.People, settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightUnknown() = snap(sorted(), InboxTab.Unknown, settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_unknown() = snap(sorted(), InboxTab.Unknown)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_unknown() = snap(sorted(), InboxTab.Unknown, fontScale = 1.3f)

    /** Scrolled, the rows fade out under the tab names instead of ending in a line. */
    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightUnknownScrolled() {
        stage.inbox(sorted(unknown = 40), InboxTab.Unknown, settings = LIGHT)
        stage.swipe("Earlier", down = -900f, ms = 1_000)
        stage.snap()
    }

    /** Save's touch target used to stretch its row. */
    @Test
    @Config(qualifiers = PHONE)
    fun aRowWithSaveIsAsTallAsAnyOther() {
        val titles = listOf("01700000001", "01700000002", "Nameless one", "Nameless two")
        val chats = titles.mapIndexed { i, title -> HomeChat(ConversationItem(100L + i, title, "Hi", "29 Nov", unread = false), "Unknown") }
        val state = mockup.copy(home = home.copy(tabs = tabsOf(chats)))
        stage.inbox(state, InboxTab.Unknown)
        val (first, second, third, fourth) = titles.map { stage.said(it).place.top }
        assertEquals(fourth - third, second - first)
    }

    private val withTicket = mockup.copy(ticket = CodeTicketState(11, 11, "16216", "482913", 4 * 60_000L + 1, copied = false))

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_codeTicket() = snap(withTicket)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_codeCopied() = snap(withTicket.copy(ticket = withTicket.ticket?.copy(copied = true, remainingMs = 40_000L)))

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_codeDeleted() = snap(mockup.copy(undo = true))

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_longCode() = snap(withTicket.copy(ticket = withTicket.ticket?.copy(code = "12345678")), fontScale = 1.3f)

    private fun ticketFor(party: String?) =
        withTicket.copy(ticket = withTicket.ticket?.copy(sender = "City Bank", purpose = CodePurpose(2_500_000, party)))

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_codePurpose() = snap(ticketFor("Daraz"))

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightCodePurpose() = snap(ticketFor("Meghna Supershop Dhanmondi Branch"), settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_codePurpose() = snap(ticketFor("মেঘনা সুপারশপ ধানমন্ডি শাখা"), fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_light() = snap(mockup, settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_lightCodeTicket() = snap(withTicket, settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_filtered() = snap(InboxUiState(filter = "People", conversations = listOf(rafi), loading = false))

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_menu() = snap(mockup.copy(menu = ChatMenu(rafi, pinned = false)), settings = LIGHT)
}
