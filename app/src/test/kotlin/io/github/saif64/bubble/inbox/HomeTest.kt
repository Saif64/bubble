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
    fun theNewestUnreadPersonIsFeatured_andNeverRepeatedBelow() {
        val home = home(chat(1), chat(2, unread = 2), chat(3, unread = 1))
        assertEquals(2L, home.featured?.threadId)
        assertEquals(2, home.featuredNew)
        assertEquals(listOf(1L, 3L), home.people.map { it.threadId })
        assertEquals(3, home.peopleCount)
    }

    @Test
    fun pinnedPeopleComeFirstInPinOrder_andOnlyFourFit() {
        val home = home(chat(1), chat(2), chat(3, pinnedAt = 1), chat(4), chat(5, pinnedAt = 0), chat(6))
        assertNull(home.featured)
        assertEquals(listOf(5L, 3L, 1L, 2L), home.people.map { it.threadId })
    }

    @Test
    fun codesAndMoneyAreServices_promosAndUnknownsFold_blockedVanish() {
        val home =
            home(
                chat(1, category = "Codes"),
                chat(2, category = "Money"),
                chat(3, category = "Promos"),
                chat(4, category = "Unknown"),
                chat(5, category = SmartRepository.BLOCKED, unread = 1),
            )
        assertEquals(listOf(1L, 2L), home.services.map { it.item.threadId })
        assertEquals(1, home.promos)
        assertEquals(1, home.unknown)
        assertEquals(0, home.peopleCount)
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
}
