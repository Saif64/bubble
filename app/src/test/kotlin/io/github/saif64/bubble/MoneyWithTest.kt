package io.github.saif64.bubble

import android.os.Looper
import io.github.saif64.bubble.data.BlockType
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate
import java.time.ZoneId

/** Which texts "This year" on a profile is read from, through the app's own objects. */
@RunWith(RobolectricTestRunner::class)
class MoneyWithTest {
    private val app = RuntimeEnvironment.getApplication() as BubbleApp
    private val store = FakeTelephony.install()
    private val graph = app.graph

    private val newYear =
        LocalDate
            .now()
            .withDayOfYear(1)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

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

    private fun with(address: String) =
        io {
            graph.search.sync()
            val chat = graph.conversations.loadConversations().first { store.thread(address) in it.threadIds }
            graph.moneyWith(chat).map { it.direction to it.amountMinor / 100 }
        }

    private fun wallet(
        body: String,
        at: Long,
        sender: String = "bKash",
    ) = store.sms(sender, "$body TrxID BLA0C7XW3P", newYear + at)

    private val out = MoneyDirection.Out

    @Test
    fun thisYearsPaymentsAndRequests_inEveryWayTheNumberIsWritten() {
        wallet("Send Money Tk 90.00 to 01712345678 successful.", -5_000)
        wallet("Send Money Tk 100.00 to 01712345678 successful.", 1_000)
        wallet("Send Money Tk 200.00 to 01712-345678 successful.", 2_000)
        wallet("Send Money ৳৩০০ to ০১৭১২৩৪৫৬৭৮ successful.", 3_000, "Nagad")
        wallet("Send Money Tk 400.00 to 01812345678 successful.", 4_000)
        store.sms("+8801712345678", "500 taka lagbe", newYear + 5_000)
        store.mms("+8801712345678", "600 taka dorkar", newYear + 6_000)
        // Somebody else's story about this number isn't a bank's text.
        store.sms("01912345678", "Send Money Tk 700.00 to 01712345678 successful", newYear + 7_000)
        // A business and a short code have no such section.
        assertEquals(listOf(null to 600L, null to 500L, out to 300L, out to 200L, out to 100L), with("+8801712345678"))
        assertEquals(emptyList<Any>(), with("bKash"))
    }

    @Test
    fun hiddenAndBlockedTextsAreLeftOut() {
        wallet("Send Money Tk 100.00 to 01712345678 successful.", 1_000)
        wallet("Send Money Tk 200.00 to 01712345678 successful.", 2_000, "Nagad")
        store.sms("01712345678", "300 taka lagbe", newYear + 3_000)
        val secret = store.sms("01712345678", "400 taka lagbe", newYear + 4_000)
        store.sms("01712345678", "500 taka lagbe lotarir jonno", newYear + 5_000)
        assertEquals(listOf(null to 500L, null to 400L, null to 300L, out to 200L, out to 100L), with("01712345678"))

        io {
            graph.blocks.block(BlockType.Word, "lotari")
            graph.hidden.hide(graph.messages.find(secret)!!)
            graph.hidden.hide(graph.conversations.loadConversations().first { it.title == "Nagad" })
        }
        assertEquals(listOf(null to 300L, out to 100L), with("01712345678"))
    }
}
