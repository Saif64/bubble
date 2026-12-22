package io.github.saif64.bubble

import android.os.Looper
import io.github.saif64.bubble.data.BlockType
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Which texts make the Coming up list, through the app's own objects. */
@RunWith(RobolectricTestRunner::class)
class ComingUpListTest {
    private val app = RuntimeEnvironment.getApplication() as BubbleApp
    private val store = FakeTelephony.install()
    private val graph = app.graph
    private val now = System.currentTimeMillis()

    private fun inDays(days: Long) =
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH).format(LocalDate.now().plusDays(days))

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

    private fun listed() = io { graph.comingUp().map { it.message.body.substringBefore(' ') } }

    @Test
    fun soonestFirst_onceEach_withoutPaidHiddenOrBlocked() {
        store.sms("DESCO", "First bill Tk 2,340.00, last date ${inDays(6)}", now - 5_000)
        store.sms("DESCO", "Again bill Tk 2,340.00, last date ${inDays(6)}", now - 4_000)
        store.sms("GP", "Pack: your 10GB will expire on ${inDays(3)}", now - 3_000)
        store.sms("WASA", "Water bill Tk 850, due ${inDays(4)}", now - 2_000)
        store.sms("Titas", "Gas bill Tk 1,080, due ${inDays(5)}", now - 1_000)
        assertEquals(listOf("Pack:", "Water", "Gas", "Again"), listed())

        store.sms("bKash", "Bill payment Tk 850.00 to WASA successful. TrxID BFK7Q2XW1P", now)
        io { graph.search.sync() }
        assertEquals(listOf("Pack:", "Gas", "Again"), listed())

        io { graph.blocks.block(BlockType.Number, "Titas") }
        io { graph.hidden.hide(graph.conversations.loadConversations().first { store.thread("GP") in it.threadIds }) }
        assertEquals(listOf("Again"), listed())
    }

    @Test
    fun aNoticeWithoutTheAmount_joinsItsBill_andGoesWhenTheBillIsPaid() {
        store.sms("DESCO", "Bill is Tk 2,340.00. Last date ${inDays(6)}", now - 5_000)
        store.sms("DESCO", "Reminder: the last date to pay your bill is ${inDays(6)}", now - 4_000)
        store.sms("DESCO", "Other meter, bill Tk 900.00. Last date ${inDays(6)}", now - 3_000)
        val lines = io { graph.comingUp() }
        assertEquals(listOf(90_000L, 234_000L), lines.mapNotNull { it.what.amountMinor }.sorted())
        assertEquals(3, lines.sumOf { it.ids.size })

        store.sms("bKash", "Bill payment Tk 2,340.00 to DESCO successful. TrxID BFK7Q2XW1P", now)
        store.sms("bKash", "Bill payment Tk 900.00 to DESCO successful. TrxID BFK7Q2XW2P", now)
        io { graph.search.sync() }
        assertEquals(emptyList<String>(), listed())
    }
}
