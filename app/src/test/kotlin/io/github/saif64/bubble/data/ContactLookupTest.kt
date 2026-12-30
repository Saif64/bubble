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
}
