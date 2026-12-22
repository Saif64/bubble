package io.github.saif64.bubble

import android.net.Uri
import io.github.saif64.bubble.data.BlockType
import io.github.saif64.bubble.smart.ChargePeriod
import io.github.saif64.bubble.smartinbox.MoneyFileViewModel
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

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

    private suspend fun services() = graph.paidServices().map { it.service.name ?: it.message.address }

    @Test
    fun paidServices_oneLineEach_theNewestTextWins() =
        runBlocking {
            store.sms("21213", "News Alert service has been activated. Tk 2.78/day. To stop send STOP NA to 21213", now - 9_000)
            store.sms("21213", "News Alert service has been renewed for Tk 2.78.", now - 8_000)
            store.sms("1234", "Music Plus service has been renewed. Tk 5/day. To stop send STOP MP to 1234", now - 7_000)
            store.sms("GP", "Caller Tune service has been activated. Tk 30/month. To stop send STOP CT to 4000", now - 6_000)
            store.sms("01711000000", "Cricket service has been activated. Tk 2/day", now - 5_000)
            store.sms("9999", "Old News service has been activated. Tk 2/day", now - TimeUnit.DAYS.toMillis(91))
            assertEquals(listOf("Caller Tune", "Music Plus", "News Alert"), services())
            // The renewal didn't say how often, or how to stop.
            val news = graph.paidServices().last()
            assertEquals(now - 8_000, news.message.date)
            assertEquals(ChargePeriod.Day to "STOP NA", news.service.period to news.service.stopText)

            // One stopped by name, one by the number that stops it, without a name.
            store.sms("1234", "Music Plus has been deactivated successfully.", now - 4_000)
            store.sms("4000", "Your service has been stopped.", now - 3_000)
            assertEquals(listOf("News Alert"), services())
            // And started again.
            store.sms("1234", "Music Plus service has been activated. Tk 5/day.", now - 2_000)
            assertEquals(listOf("Music Plus", "News Alert"), services())
        }

    @Test
    fun paidServices_leaveOutHiddenAndBlocked() =
        runBlocking {
            store.sms("21213", "News Alert service has been activated. Tk 2.78/day", now - 3_000)
            store.sms("1234", "Music Plus service has been activated. Tk 5/day", now - 2_000)
            store.sms("GP", "Caller Tune service has been activated. Tk 30/month", now - 1_000)
            graph.blocks.block(BlockType.Number, "1234")
            hide("GP")
            assertEquals(listOf("News Alert"), services())
        }

    @Test
    fun theFile_hasTheChosenDaysWhole_andSaysWhenItCantBeWritten() =
        runBlocking {
            val zone = ZoneId.systemDefault()
            val first = LocalDate.of(2026, 3, 1)
            val start = first.atStartOfDay(zone).toInstant().toEpochMilli()
            val end =
                first
                    .plusDays(2)
                    .atStartOfDay(zone)
                    .toInstant()
                    .toEpochMilli()

            fun cashIn(
                taka: Int,
                date: Long,
            ) = store.sms("bKash", "Cash In Tk $taka.00 from 01712XXX512 successful. Fee Tk 0.00. TrxID BLA0C7XW3P", date)
            cashIn(1, start - 1)
            cashIn(2, start)
            cashIn(3, end - 1)
            cashIn(4, end)
            // No amount or no direction: nothing to add up.
            store.sms("bKash", "Your bKash account PIN was changed. Balance Tk 10.00", start + 1)
            graph.search.sync()

            val resolver = RuntimeEnvironment.getApplication().contentResolver
            val vm = MoneyFileViewModel(graph.smart, graph.contacts, resolver, graph.io)
            val file = File.createTempFile("money", ".csv").apply { writeText("x".repeat(5_000)) }
            assertEquals(true, vm.write(Uri.fromFile(file), first, first.plusDays(1)))
            val lines = file.readText().trimEnd().split("\r\n")
            assertEquals(listOf("2.00", "3.00"), lines.drop(1).map { it.split(",")[4] })
            assertEquals("2026-03-01,00:00,bKash,Cash In,2.00,,0.00,,01712XXX512,BLA0C7XW3P", lines[1])
            assertEquals(false, vm.write(Uri.fromFile(File(file, "no/such/place.csv")), first, first))
        }
}
