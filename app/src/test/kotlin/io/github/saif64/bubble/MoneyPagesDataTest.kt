package io.github.saif64.bubble

import io.github.saif64.bubble.data.BlockType
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.LocalDate
import java.time.ZoneId

/** Which texts the pages of the Money tab read, through the app's own objects. Names and amounts are made up. */
@RunWith(RobolectricTestRunner::class)
class MoneyPagesDataTest {
    private val store = FakeTelephony.install()
    private val graph = (RuntimeEnvironment.getApplication() as BubbleApp).graph
    private val now = System.currentTimeMillis()
    private val newYear =
        LocalDate
            .now()
            .withDayOfYear(1)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    /** Room must be read off the main thread, as in the app. */
    private suspend fun hide(sender: String) =
        withContext(graph.io) {
            graph.hidden.hide(graph.conversations.loadConversations().first { store.thread(sender) in it.threadIds })
        }

    private suspend fun fees() =
        graph.smart
            .feesThisYear()
            .first()
            .map { (_, fees) -> fees.sumOf { it.amountMinor } }

    @Test
    fun fees_areThisYears_countedOnce_withoutHiddenOrBlocked() =
        runBlocking {
            store.sms("DBBL", "SMS charge BDT 115.00 deducted from A/C 1234.", newYear - 1)
            store.sms("DBBL", "SMS charge BDT 230.00 deducted from A/C 1234.", newYear)
            // The same text again: the operator delivered it twice.
            store.sms("DBBL", "SMS charge BDT 230.00 deducted from A/C 1234.", newYear + 1)
            store.sms("EBL", "Excise duty BDT 150.00 debited from A/C 5678.", newYear + 2)
            store.sms("bKash", "Send Money Tk 500.00 to 01552XXX087 successful. Fee Tk 5.00. TrxID BLA0C7XW3P", newYear + 3)
            store.sms("bKash", "Cash In Tk 500.00 successful. Fee Tk 0.00. TrxID BLA0C7XW4P", newYear + 4)
            graph.search.sync()
            assertEquals(listOf(500L, 15_000L, 23_000L), fees())

            graph.blocks.block(BlockType.Number, "EBL")
            graph.search.refile(listOf(store.thread("EBL")))
            hide("bKash")
            assertEquals(listOf(23_000L), fees())
        }
}
