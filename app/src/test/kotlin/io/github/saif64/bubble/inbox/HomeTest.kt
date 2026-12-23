package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.data.SmartRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeTest {
    private fun chat(
        id: Long,
        category: String = "People",
        unread: Int = 0,
        pinnedAt: Int? = null,
        title: String = "chat $id",
        bank: Boolean = false,
    ) = HomeChat(ConversationItem(id, title, "text", "9:00", unread > 0), category, unread, pinnedAt, bank = bank)

    private fun home(vararg chats: HomeChat) = homeOf(chats.toList(), "Sunday 13 December")

    private fun Home.ids(section: HomeSection) = sections.find { it.section == section }?.rows?.map { it.item.threadId }

    @Test
    fun theNewestUnreadChatIsOnTop_pinnedOrNot_andNeverRepeatedBelow() {
        val home = home(chat(1), chat(2, unread = 2, pinnedAt = 0), chat(3, unread = 1), chat(4, pinnedAt = 1))
        assertEquals(2L, home.featured?.threadId)
        assertEquals(listOf(2L to 2, 3L to 1), home.stack.map { it.item.threadId to it.count })
        assertEquals(listOf(4L), home.pinned.map { it.item.threadId })
        assertEquals(listOf(1L, 3L), home.ids(HomeSection.People))
    }

    @Test
    fun everyChatHasItsSection_inOrder_andUnknownNumbersAreOneLine() {
        val home =
            home(
                chat(1, "Promos"),
                chat(2, "Deliveries"),
                chat(3, "Money"),
                chat(4, "Bills"),
                chat(5, "Codes"),
                chat(6, "Updates"),
                chat(7, "Unknown"),
                chat(8, SmartRepository.BLOCKED, unread = 1, pinnedAt = 0),
                chat(9),
            )
        assertEquals(
            listOf(
                HomeSection.People to listOf(9L),
                HomeSection.Banking to listOf(3L),
                HomeSection.Courier to listOf(2L),
                HomeSection.Updates to listOf(4L, 5L, 6L),
                HomeSection.Promos to listOf(1L),
                HomeSection.Spam to listOf(8L),
            ),
            home.sections.map { s -> s.section to s.rows.map { it.item.threadId } },
        )
        assertEquals(1, home.unknown)
        // Blocked texts are never announced, not even by the headline.
        assertEquals(Digest(), home.digest)
        assertEquals(emptyList<HomeRow>(), home.pinned)
    }

    @Test
    fun aBankStaysInBanking_whateverItsNewestTextIs() {
        for (category in listOf("Money", "Codes", "Promos", "Updates")) assertEquals(HomeSection.Banking, sectionOf(category, bank = true))
        assertEquals(HomeSection.Spam, sectionOf(SmartRepository.BLOCKED, bank = true))
        assertEquals(HomeSection.Promos, sectionOf("Promos", bank = false))
    }

    @Test
    fun aSectionShowsTheNewestSeven_andCountsAll() {
        val people = home(*Array(9) { chat(it.toLong()) }).sections.single()
        assertEquals((0L..6L).toList(), people.rows.map { it.item.threadId })
        assertEquals(9, people.count)
    }

    @Test
    fun markReadCoversTheWholeSection_hiddenRowsAndTheTopCardIncluded_pinsNever() {
        val home = home(*Array(9) { chat(it.toLong(), unread = 1) }, chat(20, unread = 1, pinnedAt = 0), chat(30, "Money"))
        assertEquals((0L..8L).toList(), home.sections.first { it.section == HomeSection.People }.unread)
        assertEquals(emptyList<Long>(), home.sections.first { it.section == HomeSection.Banking }.unread)
    }

    @Test
    fun anyUnreadChatButAPromoGetsACard_unlessItsCodeIsOnTheTicket() {
        assertNull(home(chat(1, "Promos", unread = 1)).featured)
        for (category in listOf("People", "Unknown", "Codes", "Money", "Deliveries", "Bills", "Updates")) {
            val home = home(chat(1, "Promos", unread = 1), chat(2, category, unread = 1))
            assertEquals(category, listOf(2L to category), home.stack.map { it.item.threadId to it.category })
        }
        assertNull(home(chat(1, "Codes", unread = 1).copy(onTicket = true)).featured)
    }

    @Test
    fun theDigestIsEmptyOnlyWhenNothingButPromosIsUnread() {
        assertEquals(Digest(), home(chat(1, "Promos", unread = 3), chat(2)).digest)
        assertEquals(
            Digest(codes = 1, payments = 1, updates = 3, texts = 3, people = 2),
            home(
                chat(1, "Codes", unread = 1),
                chat(2, "Money", unread = 1),
                chat(3, "Deliveries", unread = 1),
                chat(4, "Bills", unread = 1),
                chat(5, "Updates", unread = 1),
                chat(6, "Unknown", unread = 1),
                chat(7, unread = 2),
            ).digest,
        )
        assertEquals(Digest(texts = 2, people = 1, name = "Rafi"), home(chat(1, unread = 2, title = "Rafi")).digest)
    }

    private fun Home.tab(tab: InboxTab) = tabs.groups[tab].orEmpty().map { g -> g.title to g.rows.map { it.item.threadId } }

    @Test
    fun everySenderHasItsTab_codesWithMoney_strangersInUnknown_spamAndOffersInOther() {
        val home =
            home(
                chat(1, "Promos"),
                chat(2, "Deliveries", unread = 1),
                chat(3, "Money"),
                chat(4, "Bills", unread = 1),
                chat(5, "Codes"),
                chat(6, "Updates"),
                chat(7, "Unknown", unread = 1),
                chat(8, SmartRepository.BLOCKED, unread = 1),
                chat(9, unread = 2),
                chat(10),
                chat(11, "Promos", bank = true),
            )
        assertEquals(
            listOf(
                io.github.saif64.bubble.R.string.group_unread to listOf(9L),
                io.github.saif64.bubble.R.string.group_earlier to listOf(10L),
            ),
            home.tab(InboxTab.People),
        )
        assertEquals(listOf(io.github.saif64.bubble.R.string.group_unread to listOf(7L)), home.tab(InboxTab.Unknown))
        assertEquals(
            listOf(
                io.github.saif64.bubble.R.string.group_banks to listOf(3L, 11L),
                io.github.saif64.bubble.R.string.group_codes to listOf(5L),
            ),
            home.tab(InboxTab.Money),
        )
        assertEquals(listOf(io.github.saif64.bubble.R.string.group_unread to listOf(2L)), home.tab(InboxTab.Deliveries))
        assertEquals(
            listOf(
                io.github.saif64.bubble.R.string.group_updates to listOf(4L, 6L),
                io.github.saif64.bubble.R.string.group_offers to listOf(1L),
                io.github.saif64.bubble.R.string.filter_blocked to listOf(8L),
            ),
            home.tab(InboxTab.Other),
        )
        // Spam and offers never count as waiting.
        assertEquals(1, home.tabs.unread[InboxTab.People])
        assertEquals(1, home.tabs.unread[InboxTab.Unknown])
        assertEquals(1, home.tabs.unread[InboxTab.Other])
        assertEquals(0, home.tabs.unread[InboxTab.Money])
    }

    @Test
    fun peopleAreTheSavedOnes_everyOtherNumberIsUnknown() {
        val number = "01700000001"
        assertEquals("People", listedUnder("People", number, saved = true))
        assertEquals("Unknown", listedUnder("People", number, saved = false))
        // Saved, or its contact deleted, since its last text.
        assertEquals("People", listedUnder("Unknown", number, saved = true))
        assertEquals("Unknown", listedUnder("Unknown", number, saved = false))
        // Older SMS apps kept a picture message without a sender under this name.
        assertEquals("Unknown", listedUnder("People", "\u02BCUNKNOWN_SENDER!\u02BC", saved = false))
        // The user's own choice, the switch in Settings, a group, a short code and every other category stay.
        assertEquals("People", listedUnder("People", number, saved = false, moved = true))
        assertEquals("People", listedUnder("People", number, saved = false, separate = false))
        assertEquals("People", listedUnder("People", null, saved = true))
        assertEquals("People", listedUnder("People", "16247", saved = false))
        for (category in listOf("Deliveries", "Codes", SmartRepository.BLOCKED)) {
            assertEquals(category, listedUnder(category, number, saved = false))
        }
    }

    @Test
    fun forYouShowsEveryPinnedChat_andWidgetsOnlyWithData() {
        val empty = home(chat(1))
        assertEquals(Widgets(), empty.tabs.widgets)
        val home =
            homeOf(
                listOf(
                    chat(1, unread = 1, pinnedAt = 1),
                    chat(2, pinnedAt = 0),
                    chat(3, "Deliveries"),
                    chat(4, "Deliveries", unread = 1),
                    chat(5, "Bills"),
                    chat(6, SmartRepository.BLOCKED, pinnedAt = 2),
                ),
                "Saturday 19 December",
                scheduled = 2,
            )
        // The chat on the top card stays among the faces: the faces are the pins, all of them.
        assertEquals(listOf(2L, 1L), home.tabs.pinned.map { it.item.threadId })
        assertEquals(
            4L,
            home.tabs.widgets.delivery
                ?.item
                ?.threadId,
        )
        // A bill that's been read isn't news.
        assertNull(home.tabs.widgets.bill)
        assertEquals(2, home.tabs.widgets.scheduled)
    }

    @Test
    fun aLongTabShowsItsFirstRows_andCountsTheRest() {
        val home = home(*Array(45) { chat(it.toLong() + 1) })
        val earlier =
            home.tabs.groups
                .getValue(InboxTab.People)
                .single()
        assertEquals(TAB_GROUP_SHOWN, earlier.rows.size)
        assertEquals(45, earlier.count)
        assertEquals(HomeSection.People.filter, earlier.seeAll)
    }
}
