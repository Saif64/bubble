package io.github.saif64.bubble.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SenderMergeTest {
    private fun chat(
        id: Long,
        vararg addresses: String,
        date: Long = 0,
        unread: Boolean = false,
    ) = Conversation(id, addresses.toList(), addresses.joinToString(), "text $id", date, unread)

    @Test
    fun spellingsOfOneSender_becomeOneChat() {
        val merged =
            mergeSenderSpellings(
                listOf(
                    chat(626, "CITY AMEX", date = 5),
                    chat(4, "CITY_AMEX", date = 4, unread = true),
                    chat(3, "bKash", date = 3),
                    chat(41, "CITYAMEX.", date = 2),
                ),
            )
        assertEquals(listOf(4L, 3L), merged.map { it.threadId })
        val amex = merged.first()
        assertEquals("CITY AMEX", amex.title)
        assertEquals("text 626", amex.snippet)
        assertEquals(5L, amex.date)
        assertEquals(true, amex.unread)
        assertEquals(listOf(626L, 4L, 41L), amex.threadIds)
        assertEquals(listOf("CITY_AMEX", "CITYAMEX."), amex.aliases)
    }

    @Test
    fun numbersAndGroups_neverMerge() {
        val list =
            listOf(
                chat(1, "+8801711000000", date = 3),
                chat(2, "01711000000", date = 2),
                chat(3, "GP", "Robi", date = 1),
                chat(4, "GP Robi", date = 0),
            )
        assertEquals(list, mergeSenderSpellings(list))
    }

    @Test
    fun senderKey_ignoresCaseSpacesAndPunctuation() {
        assertEquals("CITYAMEX", senderKey("City Amex."))
        assertEquals("DOMINOS", senderKey("DOMINO'S"))
    }
}
