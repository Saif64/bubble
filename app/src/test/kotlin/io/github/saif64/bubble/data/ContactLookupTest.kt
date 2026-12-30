package io.github.saif64.bubble.data

import io.github.saif64.bubble.testing.FakeContacts
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Who a number belongs to, and how often Android is asked for it (v2.10). */
@RunWith(RobolectricTestRunner::class)
class ContactLookupTest {
    private val app = RuntimeEnvironment.getApplication()
    private val store = FakeTelephony.install()
    private val people = FakeContacts.install()
    private val contacts = ContactLookup(app)
    private val chats = ConversationRepository(app.contentResolver, contacts, Dispatchers.Unconfined)

    @Test
    fun namingAWholeInboxAsksContactsOnce() {
        for (i in 100..399) {
            store.sms("+8801711000$i", "Hi", i * 1_000L)
            if (i % 3 == 0) people.names["01711-000$i"] = "Friend $i"
        }
        val titles = chats.loadConversations().map { it.title }
        assertEquals(300, titles.size)
        assertEquals(100, titles.count { it.startsWith("Friend") })
        assertEquals("one question for 300 chats", 1, people.asked)
        chats.loadConversations()
        assertEquals("none for the next text", 1, people.asked)
    }

    @Test
    fun aChangedContactIsReadAgain() {
        store.sms("01711000001", "Hi", 1_000)
        assertEquals("01711000001", chats.loadConversations().single().title)
        people.names["01711000001"] = "Rafi"
        contacts.clear()
        assertEquals("Rafi", chats.loadConversations().single().title)
        people.names["01711000001"] = "Rafi Ahmed"
        // Back from Android's contact editor, before it has said that anything changed.
        contacts.refresh("01711000001")
        assertEquals("Rafi Ahmed", contacts.find("01711000001").name)
    }

    @Test
    fun oneNumberIsTheSameHoweverItIsWritten() {
        assertTrue(sameNumber("+8801712345678", "01712-345678"))
        assertTrue(sameNumber("008801712345678", "01712345678"))
        assertTrue(sameNumber("+88 01712 345678", "8801712345678"))
        assertTrue(sameNumber("029123456", "9123456"))
        assertTrue(sameNumber("16247", "16247"))
        assertFalse(sameNumber("01712345678", "01812345678"))
        assertFalse(sameNumber("+8801712345678", "+919912345678"))
        assertFalse("a short code is only itself", sameNumber("16247", "0916247"))
        assertFalse(sameNumber("", ""))
    }

    @Test
    fun aSenderNameIsNobodysNumber() {
        // On a keypad "bKash" is 25274.
        val book = PhoneBook(listOf("25274" to "Office", "01712345678" to "Rafi", "+8801712345678" to "Rafi's other SIM"))
        assertEquals(null, book.find("bKash"))
        assertEquals("Office", book.find("25274"))
        assertEquals("the same spelling first", "Rafi's other SIM", book.find("+8801712345678"))
        assertEquals("Rafi", book.find("01712345678"))
        assertEquals(null, book.find(""))
    }
}
