package io.github.saif64.bubble.data

import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ConversationRepositoryTest {
    private val app = RuntimeEnvironment.getApplication()
    private val store = FakeTelephony.install()
    private val chats = ConversationRepository(app.contentResolver, ContactLookup(app), Dispatchers.Unconfined)
    private val messages = MessageRepository(app.contentResolver, Dispatchers.Unconfined)

    @Test
    fun unreadTextsAreCountedPerChat_mergedSpellingsTogether() {
        store.sms("CITY_AMEX", "one", 1_000, read = false)
        store.sms("City Amex", "two", 2_000, read = false)
        store.sms("01700000001", "hi", 3_000)
        assertEquals(mapOf("City Amex" to 2, "01700000001" to 0), chats.loadConversations().associate { it.title to it.unreadCount })
    }

    @Test
    fun aChatReadWhileNobodyWatched_showsReadBeforeTheFullReload() =
        runBlocking {
            store.sms("Rafi", "one", 1_000, read = false)
            store.sms("Rafi", "two", 2_000, read = false)
            assertTrue(chats.loadConversations().single().unread)
            // Mark read on the notification while the inbox is closed, and a text to someone new it hasn't seen.
            messages.markRead(store.thread("Rafi"))
            store.sms("01700000002", "hello", 3_000, sent = true)

            // The first list back is the earlier one less what was read: the new chat only comes with the reload.
            val first = chats.conversations().first()
            assertEquals(listOf("Rafi"), first.map { it.title })
            assertFalse(first.single().unread)
            assertEquals(0, first.single().unreadCount)
        }

    @Test
    fun nothingLoadedYet_theFirstListIsTheFullLoad() =
        runBlocking {
            store.sms("Rafi", "one", 1_000, read = false)
            store.sms("01700000002", "hello", 3_000, sent = true)
            assertEquals(2, chats.conversations().first().size)
        }

    @Test
    fun anMmsPreviewIsReadOnce_untilANewerOneArrives() {
        store.mms("Rafi", "first", 1_000)
        assertEquals("first", chats.loadConversations().single().snippet)
        store.reads.clear()
        assertEquals("first", chats.loadConversations().single().snippet)
        assertFalse("part" in store.reads)
        store.mms("Rafi", "second", 5_000)
        assertEquals("second", chats.loadConversations().single().snippet)
    }

    @Test
    fun aChatLoadsItsNewestMessages_oldestFirst_smsAndMmsTogether() {
        for (i in 1..5) store.sms("Rafi", "sms $i", i * 10_000L)
        for (i in 1..5) store.mms("Rafi", "mms $i", i * 10_000L + 5_000)
        val thread = listOf(store.thread("Rafi"))
        assertEquals(listOf("mms 4", "sms 5", "mms 5"), messages.load(thread, 3).map { it.body })
        assertEquals(10, messages.load(thread).size)
    }

    @Test
    fun messagesOfTheSameMomentKeepTheirOrder() {
        for (i in 1..3) store.sms("Rafi", "$i", 1_000)
        assertEquals(listOf("1", "2", "3"), messages.load(store.thread("Rafi")).map { it.body })
    }
}
