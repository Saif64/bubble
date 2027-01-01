package io.github.saif64.bubble.data

import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Opening a chat reads its newest page and no more (v2.10). */
@RunWith(RobolectricTestRunner::class)
class MessagesReadTest {
    private val store = FakeTelephony.install()
    private val messages = MessageRepository(RuntimeEnvironment.getApplication().contentResolver, Dispatchers.IO)
    private val thread =
        (1L..500L).map { store.sms("bKash", "text $it", it * 1_000) }.let {
            store.mms("bKash", "a photo's words", 501_000)
            store.thread("bKash")
        }

    private fun newest() = messages.load(listOf(thread), 200).map { it.body }

    @Test
    fun thePhoneIsAskedForOnePage_notTheWholeChat() {
        store.orders.clear()
        val page = newest()
        assertEquals(200, page.size)
        assertEquals("text 302" to "a photo's words", page.first() to page.last())
        assertEquals(2, store.orders.count { it.endsWith("LIMIT 200") })
    }

    @Test
    fun aStoreThatTakesNoLimitStillShowsTheChat() {
        store.refusesLimit = true
        val page = newest()
        assertEquals("text 302" to "a photo's words", page.first() to page.last())
    }

    @Test
    fun whoTheChatIsWithIsLookedUpOnce() {
        newest()
        store.reads.clear()
        repeat(3) { newest() }
        assertTrue(store.reads.none { it == "threads" || it == "canonical" })
        // A new conversation's id is looked up when it comes.
        store.mms("Pathao", "Your ride", 502_000)
        assertEquals("Pathao", messages.load(store.thread("Pathao")).single().address)
    }
}
