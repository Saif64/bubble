package io.github.saif64.bubble

import android.os.Looper
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.data.BlockType
import io.github.saif64.bubble.inbox.InboxEvent
import io.github.saif64.bubble.inbox.InboxUiState
import io.github.saif64.bubble.inbox.InboxViewModel
import io.github.saif64.bubble.inbox.UNDO_MS
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.Duration

private const val HOUR = 60 * 60 * 1000L
private const val DAY = 24 * HOUR

/** What Clean up (v2.8) counts and deletes, through the real inbox, classifier, index and database. */
@RunWith(RobolectricTestRunner::class)
class CleanUpTest {
    private val store = FakeTelephony.install()
    private val graph = (RuntimeEnvironment.getApplication() as BubbleApp).graph
    private val now = System.currentTimeMillis()
    private val main = shadowOf(Looper.getMainLooper())

    private val inbox by lazy {
        InboxViewModel(
            graph.conversations,
            graph.threadPrefs,
            graph.messages,
            graph.settings,
            graph.smart,
            graph.search,
            graph.blocks,
            graph.hidden,
            graph.drafts.all(),
            flowOf(0),
            { it },
            "Yesterday",
            { it },
            logLine = { kind, n -> "$kind $n" },
            reminders = graph.reminders,
        ).also { vm -> vm.viewModelScope.launch { vm.state.collect {} } }
    }

    @After fun close() = inbox.viewModelScope.cancel()

    /** Room must be read off the main thread, as in the app. */
    private fun <T> io(block: suspend () -> T): T {
        var result: Result<T>? = null
        val worker = Thread { result = runCatching { runBlocking { block() } } }.apply { start() }
        while (worker.isAlive) {
            main.idle()
            worker.join(5)
        }
        return result!!.getOrThrow()
    }

    private fun awaitInbox(
        what: String,
        ready: (InboxUiState) -> Boolean,
    ) {
        val end = System.nanoTime() + 10_000_000_000
        while (!ready(inbox.state.value)) {
            check(System.nanoTime() < end) { "Never $what: ${inbox.state.value}" }
            main.idle()
            Thread.sleep(5)
        }
    }

    private fun offer(
        sender: String,
        age: Long,
    ) = store.sms(sender, "Flat 30% discount on groceries! Offer till Friday. Shop now.", now - age)

    private fun code(age: Long) = store.sms("GOOGLE", "Your verification code is 482913", now - age)

    private fun sync() = io { graph.search.sync() }

    private fun left() = io { graph.messages.allIds() }

    private val offers = SmartCategory.Promos
    private val codes = SmartCategory.Codes

    @Test
    fun onlyOldOffersAndCodesCount_withoutOnesTheUserKeptHidOrBlocked() {
        repeat(3) { offer("Shwapno", 8 * DAY + it) }
        store.sms("GP", "ধামাকা অফার! ৩০% ছাড়ে ১০ জিবি কিনুন, ডায়াল *121#", now - 9 * DAY)
        offer("Shwapno", 6 * DAY)
        code(25 * HOUR)
        code(23 * HOUR)
        // Old, but not for deleting: MMS history, a person, and a payment.
        store.mms("Daraz", "Flat 30% discount! Offer till Friday. Shop now.", now - 90 * DAY)
        store.sms("01700000001", "Bhai kal ashbo, chabi ta rekho", now - 90 * DAY)
        store.sms("bKash", "Cash In Tk 500.00 from 01XXXXXXXXX successful. TrxID BFK7Q2XW1P", now - 90 * DAY)
        val kept = offer("Aarong", 8 * DAY)
        offer("Bata", 8 * DAY)
        offer("Apex", 8 * DAY)
        sync()
        awaitInbox("counts all of them") { it.cleanUp == mapOf(offers to 7, codes to 1) }

        io { graph.reminders.set(kept, store.thread("Aarong"), now + DAY) }
        awaitInbox("leaves out the one with a reminder") { it.cleanUp[offers] == 6 }
        io { graph.hidden.hide(graph.conversations.loadConversations().first { store.thread("Bata") in it.threadIds }) }
        awaitInbox("leaves out the hidden chat") { it.cleanUp[offers] == 5 }
        io {
            graph.blocks.block(BlockType.Number, "Apex")
            graph.search.refile(listOf(store.thread("Apex")))
        }
        awaitInbox("leaves out the blocked sender") { it.cleanUp == mapOf(offers to 4, codes to 1) }
    }

    @Test
    fun undoKeepsEverything_andTheWidgetComesBack() {
        offer("Shwapno", 8 * DAY)
        code(2 * DAY)
        sync()
        awaitInbox("counts them") { it.cleanUp.size == 2 }
        val before = left()
        inbox.onEvent(InboxEvent.AskCleanUp)
        awaitInbox("opens the sheet") { it.cleaning }
        inbox.onEvent(InboxEvent.CleanUp(setOf(offers, codes)))
        awaitInbox("waits, without sheet and widget") { it.undo && it.cleaned == 2 && !it.cleaning && it.cleanUp.isEmpty() }
        inbox.onEvent(InboxEvent.UndoDelete)
        main.idleFor(Duration.ofMillis(UNDO_MS * 2))
        awaitInbox("shows the widget again") { !it.undo && it.cleanUp == mapOf(offers to 1, codes to 1) }
        assertEquals(before, left())
    }

    @Test
    fun onlyTheChosenKindGoes_andATextThatIsNoLongerAnOfferStays() {
        // More than one delete names at once, and newer texts in the same chat that stay.
        repeat(620) { offer("Shwapno", 8 * DAY + it) }
        val fresh = offer("Shwapno", HOUR)
        val moved = offer("Aarong", 8 * DAY)
        val old = code(2 * DAY)
        sync()
        awaitInbox("counts them") { it.cleanUp == mapOf(offers to 621, codes to 1) }
        inbox.onEvent(InboxEvent.CleanUp(setOf(offers)))
        awaitInbox("waits") { it.undo && it.cleaned == 621 }
        io {
            graph.smart.move(listOf("Aarong"), SmartCategory.People)
            graph.search.refile(listOf(store.thread("Aarong")))
        }
        main.idleFor(Duration.ofMillis(UNDO_MS))
        awaitInbox("is done") { !it.undo && it.cleaned == 0 && it.cleanUp == mapOf(codes to 1) }
        assertEquals(setOf(fresh, moved, old), left())
        // 500 at a time, not one by one.
        assertEquals(2, store.deletes)
        assertEquals("Promos 620", io { graph.settings.settings.first() }.deletionLog.first())
        assertEquals(listOf(fresh), io { graph.search.search("groceries") }.filter { it != moved })
    }

    @Test
    fun aKilledAppDeletesNothing() {
        offer("Shwapno", 8 * DAY)
        sync()
        awaitInbox("counts it") { it.cleanUp.isNotEmpty() }
        inbox.onEvent(InboxEvent.CleanUp(setOf(offers)))
        assertFalse(left().isEmpty())
        inbox.viewModelScope.cancel()
        main.idleFor(Duration.ofMillis(UNDO_MS * 2))
        assertEquals(1, left().size)
    }

    @Test
    fun aPersonsCode_aTicketAndABooking_areNotClutter() {
        store.sms("01700000001", "Gate er code 4821, rat 11tar por lagbe", now - 30 * DAY)
        store.sms("SHOHOZ", "Your ticket is confirmed for 28 Dec 2026, 10:30 PM. For help dial 16374", now - 9 * DAY)
        store.sms("AGODA", "Booking confirmed. Your door code is 4821", now - 9 * DAY)
        val old = code(2 * DAY)
        val offer = offer("Shwapno", 8 * DAY)
        sync()
        awaitInbox("counts only the two") { it.cleanUp == mapOf(offers to 1, codes to 1) }
        val before = left()
        inbox.onEvent(InboxEvent.CleanUp(setOf(offers, codes)))
        main.idleFor(Duration.ofMillis(UNDO_MS))
        awaitInbox("is done") { !it.undo && it.cleaned == 0 && it.cleanUp.isEmpty() }
        assertEquals(before - setOf(old, offer), left())
    }
}
