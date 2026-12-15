package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.data.SmartRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeTest {
    private fun chat(
        id: Long,
        title: String = "chat $id",
        category: String = "People",
        unread: Int = 0,
        pinnedAt: Int? = null,
    ) = HomeChat(ConversationItem(id, title, "text", "9:00", unread > 0), category, unread, pinnedAt)

    private fun home(
        vararg chats: HomeChat,
        promosOut: Boolean = true,
    ) = homeOf(chats.toList(), promosOut, "Sunday 13 December")

    @Test
    fun theNewestUnreadPersonIsFeatured_pinnedOrNot_andNeverRepeatedBelow() {
        val home = home(chat(1), chat(2, unread = 2, pinnedAt = 0), chat(3, unread = 1), chat(4, pinnedAt = 1))
        assertEquals(2L, home.featured?.threadId)
        assertEquals(2, home.stack.first().count)
        assertEquals(listOf(4L), home.pinned.map { it.item.threadId })
        assertEquals(listOf(1L, 3L), home.people.map { it.item.threadId })
        assertEquals(4, home.peopleCount)
    }

    @Test
    fun anyChatCanBePinned_inPinOrder_andLeavesItsSection() {
        val home =
            home(
                chat(1, category = "Money", pinnedAt = 2),
                chat(2, category = "Promos", pinnedAt = 0),
                chat(3, pinnedAt = 1),
                chat(4, category = "Money"),
                chat(5, category = "Promos"),
            )
        assertEquals(listOf(2L, 3L, 1L), home.pinned.map { it.item.threadId })
        assertEquals(listOf(4L), home.services.map { it.item.threadId })
        assertEquals(emptyList<Long>(), home.people.map { it.item.threadId })
        assertEquals(1, home.promos)
    }

    @Test
    fun peopleShowTheNewestFive_andCountEveryone() {
        val home = home(*Array(8) { chat(it.toLong()) }, chat(9, pinnedAt = 0))
        assertEquals(listOf(0L, 1L, 2L, 3L, 4L), home.people.map { it.item.threadId })
        assertEquals(9, home.peopleCount)
    }

    @Test
    fun markReadCoversEachSectionsUnreadChats_hiddenOnesIncluded_pinsNever() {
        val home =
            home(
                chat(1, unread = 1),
                *Array(6) { chat(10L + it, unread = 1) },
                chat(2, unread = 1, pinnedAt = 0),
                chat(3, category = "Codes", unread = 1),
                chat(4, category = "Money"),
            )
        assertEquals(listOf(1L, 10L, 11L, 12L, 13L, 14L, 15L), home.peopleUnread)
        assertEquals(listOf(3L), home.servicesUnread)
    }

    @Test
    fun codesAndMoneyAreServices_promosAndUnknownsFold_blockedVanish() {
        val home =
            home(
                chat(1, category = "Codes"),
                chat(2, category = "Money"),
                chat(3, category = "Promos"),
                chat(4, category = "Unknown"),
                chat(5, category = SmartRepository.BLOCKED, unread = 1, pinnedAt = 0),
            )
        assertEquals(listOf(1L, 2L), home.services.map { it.item.threadId })
        assertEquals(1, home.promos)
        assertEquals(1, home.unknown)
        assertEquals(emptyList<HomeRow>(), home.pinned)
        assertNull(home.featured)
        assertEquals(Digest(), home.digest)
    }

    @Test
    fun promosAreServicesWhenTheyStayInTheInbox() {
        val home = home(chat(3, category = "Promos"), promosOut = false)
        assertEquals(listOf(3L), home.services.map { it.item.threadId })
        assertEquals(0, home.promos)
    }

    @Test
    fun theDigestCountsUnreadPaymentsAndTexts_namingASingleSender() {
        assertEquals(
            Digest(payments = 1, texts = 2, people = 1, name = "Rafi"),
            home(chat(1, "Rafi", unread = 2), chat(2, category = "Money", unread = 1)).digest,
        )
        assertEquals(
            Digest(texts = 3, people = 2),
            home(chat(1, "Rafi", unread = 2), chat(2, "Ammu", unread = 1)).digest,
        )
    }

    @Test
    fun anyUnreadChatButAPromoIsFeatured_unlessItsCodeIsOnTheTicket() {
        assertNull(home(chat(1, category = "Promos", unread = 1)).featured)
        for (category in listOf("People", "Unknown", "Codes", "Money", "Deliveries", "Bills", "Updates")) {
            val home = home(chat(1, category = "Promos", unread = 1), chat(2, category = category, unread = 1))
            assertEquals(category, 2L to category, home.featured?.threadId to home.stack.first().category)
        }
        assertNull(home(chat(1, category = "Codes", unread = 1).copy(onTicket = true)).featured)
    }

    @Test
    fun theDigestIsEmptyOnlyWhenNothingButPromosIsUnread() {
        assertEquals(Digest(), home(chat(1, category = "Promos", unread = 3), chat(2)).digest)
        assertEquals(
            Digest(codes = 1, payments = 1, updates = 3, texts = 1, people = 1, name = "chat 6"),
            home(
                chat(1, category = "Codes", unread = 1),
                chat(2, category = "Money", unread = 1),
                chat(3, category = "Deliveries", unread = 1),
                chat(4, category = "Bills", unread = 1),
                chat(5, category = "Updates", unread = 1),
                chat(6, category = "Unknown", unread = 1),
            ).digest,
        )
    }

    @Test
    fun servicesShowTheNewestFive_andCountAll() {
        val home = home(*Array(7) { chat(it.toLong(), category = "Updates") })
        assertEquals(listOf(0L, 1L, 2L, 3L, 4L), home.services.map { it.item.threadId })
        assertEquals(7, home.servicesCount)
    }
}
