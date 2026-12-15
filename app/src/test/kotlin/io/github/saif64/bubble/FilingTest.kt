package io.github.saif64.bubble

import io.github.saif64.bubble.data.BlockType
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.sms.IncomingSms
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Where the app files a chat, through the real classifier, index and database. */
@RunWith(RobolectricTestRunner::class)
class FilingTest {
    private val store = FakeTelephony.install()
    private val graph = (RuntimeEnvironment.getApplication() as BubbleApp).graph

    private suspend fun category(address: String) = graph.smart.threadCategories().first()[store.thread(address)]

    @Test fun moveToPeople_refilesPastTexts_andIsRemembered() =
        runBlocking {
            store.sms("26969", "You have won a free 1GB pack!", 1_000)
            store.sms("Shwapno", "Shop above Tk 1000 and win a gift voucher! Offer till 15 Dec.", 1_000)
            graph.search.sync()
            assertEquals("Promos", category("26969"))
            graph.smart.move(listOf("26969"), SmartCategory.People)
            graph.search.refile(listOf(store.thread("26969")))
            assertEquals("People", category("26969"))
            assertEquals("Promos", category("Shwapno"))
            assertEquals(mapOf("26969" to "People"), graph.smart.overrides())
            // And the next one too.
            store.sms("26969", "You have won another free pack!", 2_000)
            graph.search.sync()
            assertEquals("People", category("26969"))
        }

    @Test fun blockingMovesTheChatToSpam_andUnblockingBringsItBack_withoutANewText() =
        runBlocking {
            store.sms("01700000001", "Bhai, ami station e achi.", 1_000)
            store.sms("01700000001", "ok", 2_000, sent = true)
            graph.search.sync()
            assertEquals("People", category("01700000001"))
            graph.blocks.block(BlockType.Number, "+8801700000001")
            graph.search.refile(listOf(store.thread("01700000001")))
            assertEquals(SmartRepository.BLOCKED, category("01700000001"))
            graph.blocks.unblockNumber("01700000001")
            graph.search.refile(listOf(store.thread("01700000001")))
            assertEquals("People", category("01700000001"))
        }

    @Test fun aTextReceivedInTheBackground_isFiledAtOnce_andFoundOnceTheAppOpens() =
        runBlocking {
            graph.search.sync()
            val id = store.sms("bKash", "Cash In Tk 500.00 from 01XXXXXXXXX successful. TrxID BFK7Q2XW1P", 1_000)
            graph.onSmsReceived(IncomingSms("bKash", "Cash In Tk 500.00 successful.", 1_000, 1_000, 1), saved = true, id = id)
            assertEquals("Money", category("bKash"))
            assertEquals(emptyList<Long>(), graph.search.search("cash"))
            graph.search.sync()
            assertEquals(listOf(id), graph.search.search("cash"))
        }

    @Test fun deletingTheNewestText_neverHidesTheNextOneFromSearch() =
        runBlocking {
            val first = store.sms("GOOGLE", "Your code is 482913", 1_000)
            graph.search.sync()
            graph.messages.delete(listOf(first))
            // Android hands the freed id to the next text.
            assertEquals(first, store.sms("Rafi", "See you at the station", 2_000))
            graph.search.sync()
            assertEquals(listOf(first), graph.search.search("station"))
            assertEquals(emptyList<Long>(), graph.search.search("482913"))
        }
}
