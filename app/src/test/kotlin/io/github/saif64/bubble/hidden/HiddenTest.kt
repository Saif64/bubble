package io.github.saif64.bubble.hidden

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.os.Looper
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.data.Conversation
import io.github.saif64.bubble.data.HiddenItems
import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.notify.Notifier
import io.github.saif64.bubble.sms.IncomingSms
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** What hiding takes away, what it never may, and what brings it back (ADR-014), through the app's own objects. */
@RunWith(RobolectricTestRunner::class)
class HiddenTest {
    private val app = RuntimeEnvironment.getApplication() as BubbleApp
    private var store = FakeTelephony.install()
    private val graph = app.graph

    @Before fun grant() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    /** Room must be read off the main thread, as in the app. */
    private fun <T> io(block: suspend () -> T): T {
        var result: Result<T>? = null
        val worker = Thread { result = runCatching { runBlocking { block() } } }.apply { start() }
        while (worker.isAlive) {
            shadowOf(Looper.getMainLooper()).idle()
            worker.join(5)
        }
        return result!!.getOrThrow()
    }

    private suspend fun chat(address: String): Conversation =
        graph.conversations.loadConversations().first { store.thread(address) in it.threadIds }

    private suspend fun shown() = graph.conversations.loadConversations().filterNot { it.hidden }

    private fun message(id: Long): Message = graph.messages.find(id)!!

    private suspend fun receive(
        address: String,
        body: String,
        date: Long,
        saved: Boolean = true,
    ) {
        val id = if (saved) store.sms(address, body, date, read = false) else null
        graph.onSmsReceived(IncomingSms(address, body, date, date, 1), saved, store.thread(address), id)
    }

    private fun posted(
        address: String,
        tag: String = Notifier.TAG_THREAD,
    ): Notification? = shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(tag, store.thread(address).toInt())

    private fun Notification.words() = extras.keySet().joinToString { "${extras.get(it)}" } + tickerText

    @Test
    fun aHiddenChat_leavesTheListsTheCodesAndTheTotals_andComesBackWhole() =
        io {
            store.sms("My Bank", "Your OTP is 482913. Never share it.", System.currentTimeMillis())
            store.sms("Rafi", "hello", 1_000)
            graph.search.sync()
            assertEquals(
                1,
                graph.smart
                    .codes()
                    .first()
                    .size,
            )
            graph.hidden.hide(chat("My Bank"))
            assertEquals(listOf("Rafi"), shown().map { it.title })
            assertEquals(
                0,
                graph.smart
                    .codes()
                    .first()
                    .size,
            )
            assertTrue(chat("My Bank").hidden)
            graph.hidden.unhide(chat("My Bank"))
            assertEquals(setOf("My Bank", "Rafi"), shown().mapTo(HashSet()) { it.title })
            assertEquals(
                1,
                graph.smart
                    .codes()
                    .first()
                    .size,
            )
        }

    @Test
    fun aHiddenSender_staysHiddenInAnotherSpellingOrNumberFormat() =
        io {
            store.sms("CITY_AMEX", "one", 1_000)
            store.sms("01711000456", "hi", 1_000)
            graph.hidden.hide(chat("CITY_AMEX"))
            graph.hidden.hide(chat("01711000456"))
            store.sms("City Amex.", "two", 2_000)
            store.sms("+8801711000456", "hello", 2_000)
            assertEquals(emptyList<String>(), shown().map { it.title })
            store.sms("01811000456", "someone else", 3_000)
            assertEquals(listOf("01811000456"), shown().map { it.title })
        }

    @Test
    fun hidingTheNewestMessage_showsTheOneBeforeIt_andHidingThemAllHidesTheRow() =
        io {
            val first = store.sms("Rafi", "first", 1_000)
            val second = store.sms("Rafi", "second", 2_000)
            graph.hidden.hide(message(second))
            assertEquals("first" to 1_000L, shown().single().let { it.snippet to it.date })
            assertFalse(shown().single().hidden)
            graph.hidden.hide(message(first))
            assertEquals(0, shown().size)
            graph.hidden.unhide(message(second))
            assertEquals("second", shown().single().snippet)
        }

    @Test
    fun aNewTextWithAHiddenOnesId_isNeverHidden() =
        io {
            val secret = store.sms("Rafi", "secret", 1_000)
            graph.hidden.hide(message(secret))
            // Deleted by another app, so Bubble's mark is still there when Android hands the id on.
            app.contentResolver.delete(android.net.Uri.parse("content://sms/$secret"), null, null)
            assertEquals(secret, store.sms("My Bank", "Your OTP is 482913", 2_000))
            assertFalse(graph.hidden.now().hides(message(secret)))
            assertEquals(listOf("My Bank"), shown().map { it.title })
            graph.hidden.prune(graph.messages)
            assertEquals(HiddenItems(), graph.hidden.now())
        }

    @Test
    fun marksSurviveAStoreThatCantBeRead() =
        io {
            graph.hidden.hide(message(store.sms("Rafi", "secret", 1_000)))
            store = FakeTelephony.install()
            graph.hidden.prune(graph.messages)
            assertEquals(
                1,
                graph.hidden
                    .now()
                    .messages.size,
            )
        }

    @Test
    fun aTextInAHiddenChat_isAnnouncedWithoutASingleDetail() =
        io {
            store.sms("My Bank", "hello", 1_000)
            receive("My Bank", "Your OTP is 482913", 2_000)
            assertTrue("482913" in posted("My Bank")!!.words())
            graph.hidden.hide(chat("My Bank"))
            assertNull(posted("My Bank"))
            receive("My Bank", "Your OTP is 571206", 3_000)
            val n = posted("My Bank")!!
            assertEquals("New message", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertFalse("My Bank" in n.words())
            assertFalse("571206" in n.words())
            assertNull(n.actions)
            assertNull(n.shortcutId)
            // Every text of one channel, so the channel says nothing about what came.
            assertEquals(Notifier.MESSAGES, n.channelId)
        }

    @Test
    fun aMutedHiddenChat_isSilent() =
        io {
            store.sms("Rafi", "hello", 1_000)
            graph.hidden.hide(chat("Rafi"))
            graph.threadPrefs.setMuted(store.thread("Rafi"), true)
            receive("Rafi", "again", 2_000)
            assertNull(posted("Rafi"))
        }

    @Test
    fun aTextThatCouldntBeSaved_isShownInFull_evenFromAHiddenChat() =
        io {
            store.sms("My Bank", "hello", 1_000)
            graph.hidden.hide(chat("My Bank"))
            receive("My Bank", "Your OTP is 571206", 2_000, saved = false)
            val all = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
            assertTrue("571206" in all.single().words())
        }

    @Test
    fun remindersAndFailures_dontTellOnAHiddenMessage() =
        io {
            val id = store.sms("Rafi", "secret plan", 1_000, sent = true)
            graph.hidden.hide(message(id))
            graph.notifier.onReminder(message(id))
            graph.notifier.onSendFailed(message(id))
            val all = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
            assertEquals(setOf("Reminder", "A message wasn't sent"), all.mapTo(HashSet()) { it.extras.getString(Notification.EXTRA_TITLE) })
            all.forEach { assertFalse("secret" in it.words() || "Rafi" in it.words()) }
        }

    @Test
    fun leavingTheScreenLocksAgain() {
        graph.hidden.unlock()
        assertTrue(graph.hidden.unlocked.value)
        graph.hidden.lock()
        assertFalse(graph.hidden.unlocked.value)
    }
}
