package io.github.saif64.bubble.search

import androidx.room.Room
import io.github.saif64.bubble.data.BubbleDatabase
import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.data.MessageMeta
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.data.ThreadCategory
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The incremental index (ADR-011): what each sync reads, files and forgets. */
@RunWith(RobolectricTestRunner::class)
class IndexSyncTest {
    private val app = RuntimeEnvironment.getApplication()
    private val store = FakeTelephony.install()
    private val db = Room.inMemoryDatabaseBuilder(app, BubbleDatabase::class.java).allowMainThreadQueries().build()

    // As in the app: a delete updates the index before anything else can arrive.
    private val messages = MessageRepository(app.contentResolver, Dispatchers.Unconfined, onDeleted = { index.sync() })
    private val filed = mutableListOf<Long>()

    /** Files by the first word, unless the user has answered the thread. */
    private suspend fun classify(batch: List<Message>) =
        batch.filter { !it.outgoing }.map {
            filed += it.id
            val word = it.body.substringBefore(' ')
            val category = if (word == "Unknown" && messages.hasOutgoing(it.threadId)) "People" else word
            MessageMeta("sms", it.id, category, threadId = it.threadId, date = it.date)
        }

    private val index: SearchIndex = SearchIndex(db.messageFts(), messages, db.messageMeta(), db.indexState(), ::classify)

    @After fun close() = db.close()

    private fun categories() =
        runBlocking {
            db
                .messageMeta()
                .newestCategories()
                .first()
                .associate { it.threadId to it.category }
        }

    private fun found(query: String) = runBlocking { index.search(query) }

    @Test
    fun theFirstSyncReadsEverything_andTheNextOnlyWhatIsNew() =
        runBlocking {
            val sms = store.sms("bKash", "Money in", 1_000)
            val mms = store.mms("Rafi", "People hello", 2_000)
            index.sync()
            assertEquals(setOf(sms, mms), filed.toSet())
            filed.clear()
            val next = store.sms("bKash", "Codes 1234", 3_000)
            index.sync()
            assertEquals(listOf(next), filed)
            assertEquals("Codes", categories()[store.thread("bKash")])
            filed.clear()
            index.sync()
            assertEquals(emptyList<Long>(), filed)
        }

    @Test
    fun aSyncWithNothingNew_readsNoMessageContent() =
        runBlocking {
            store.mms("Rafi", "People hello", 2_000)
            index.sync()
            store.reads.clear()
            index.sync()
            assertFalse("part" in store.reads)
            // Two counts and two "anything newer?" queries.
            assertEquals(4, store.reads.size)
        }

    @Test
    fun aDeletedMessageLeavesTheIndex_evenWhenTheNextOneTakesItsId() =
        runBlocking {
            store.sms("Rafi", "People first", 1_000)
            val gone = store.sms("Rafi", "Money second", 2_000)
            index.sync()
            messages.delete(listOf(gone))
            assertEquals(gone, store.sms("Ammu", "People third", 3_000))
            store.sms("Ammu", "People fourth", 4_000)
            index.sync()
            assertEquals(emptyList<Long>(), found("second"))
            assertEquals(1, found("third").size)
            assertEquals(1, found("fourth").size)
            assertEquals("People", categories()[store.thread("Rafi")])
        }

    @Test
    fun answeringAnUnknownNumber_filesItUnderPeople() =
        runBlocking {
            store.sms("01700000001", "Unknown hi", 1_000)
            index.sync()
            assertEquals("Unknown", categories()[store.thread("01700000001")])
            store.sms("01700000001", "Yes", 2_000, sent = true)
            index.sync()
            assertEquals("People", categories()[store.thread("01700000001")])
        }

    @Test
    fun olderRules_fileEverythingAgainOnce_keepingReactions() =
        runBlocking {
            val id = store.sms("Rafi", "People hello", 1_000)
            index.sync()
            db.messageMeta().upsert(db.messageMeta().get("sms", id)!!.copy(reaction = "❤️", category = "Promos"))
            db.indexState().put(db.indexState().get()!!.copy(rules = 0))
            filed.clear()
            index.sync()
            assertEquals(listOf(id), filed)
            val meta = db.messageMeta().get("sms", id)!!
            assertEquals("People" to "❤️", meta.category to meta.reaction)
            assertEquals(1, found("hello").size)
        }

    @Test
    fun itIsUpToDateOnlyAfterASync() =
        runBlocking {
            assertFalse(index.upToDate.value)
            index.sync()
            assertTrue(index.upToDate.value)
        }

    @Test
    fun anAmountIsFoundHoweverItIsWritten() {
        store.sms("bKash", "Money of Tk 1,500.00", 1_000)
        store.sms("Rafi", "People 1500 taka", 2_000)
        store.sms("DBBL", "Money BDT 1,50,000", 3_000)
        runBlocking { index.sync() }
        assertEquals(2, found("1500").size)
        assertEquals(2, found("1,500").size)
        assertEquals(1, found("150000").size)
        assertEquals(1, found("tk 1500").size)
        store.sms("EBL", "Money BDT 1,500.00 debited. Balance BDT 150,000.00", 4_000)
        runBlocking { index.sync() }
        assertEquals(1, found("1500 150000").size)
        assertEquals(0, found("").size)
        // A phone number is never regrouped.
        assertEquals(listOf("01712345678"), spellings("01712345678"))
    }

    @Test
    fun theUsersOwnMoneyMoving_isNeitherEarnedNorSpent() =
        runBlocking {
            fun money(
                id: Long,
                from: String,
                direction: String,
                minute: Long,
            ) = MessageMeta("sms", id, "Money", amountMinor = 500, direction = direction, counterparty = from, date = minute * 60_000)
            val meta = db.messageMeta()
            meta.upsertAll(listOf(money(1, "CITY BANK", "Out", 60), money(2, "bKash", "In", 62)))
            assertTrue(meta.moneySince(0).first().isEmpty())
            // The same amount an hour later, or twice from one sender, is real.
            meta.upsertAll(listOf(money(3, "bKash", "In", 180), money(4, "bKash", "Out", 181)))
            assertEquals(mapOf("In" to 500L, "Out" to 500L), meta.moneySince(0).first().associate { it.direction to it.total })
        }

    @Test
    fun theHomeQueries_takeTheNewestPerChat() =
        runBlocking {
            val meta = db.messageMeta()
            meta.upsertAll(
                listOf(
                    MessageMeta("sms", 1, "Money", amountMinor = 100, direction = "In", threadId = 7, date = 10),
                    MessageMeta("sms", 2, "Money", amountMinor = 250, direction = "Out", threadId = 7, date = 30),
                    MessageMeta("sms", 3, "Codes", code = "1234", threadId = 7, date = 20),
                    MessageMeta("sms", 4, "Money", amountMinor = 400, direction = "In", threadId = 8, date = 40),
                    MessageMeta("sms", -5, "Codes", code = "9999", threadId = 9, date = 50),
                    // A reaction on a sent message has no category, so it belongs to no list.
                    MessageMeta("sms", 6, reaction = "👍"),
                ),
            )
            assertEquals(
                setOf(ThreadCategory(7, "Money", 30), ThreadCategory(8, "Money", 40), ThreadCategory(9, "Codes", 50)),
                meta.newestCategories().first().toSet(),
            )
            assertEquals(mapOf(7L to 250L, 8L to 400L), meta.newestPayments().first().associate { it.threadId to it.amountMinor })
            assertEquals(mapOf("In" to 400L, "Out" to 250L), meta.moneySince(20).first().associate { it.direction to it.total })
            assertEquals(listOf(3L), meta.newestCodes().first().map { it.providerId })
            // Money today counts what came before the newest text, which it adds itself (ADR-016).
            assertEquals(mapOf("Out" to 250L), meta.moneyBetween(20, 40).associate { it.direction to it.total })
            // Mark read on Money today reaches every chat with a bank text since then.
            assertEquals(setOf(7L, 8L), meta.moneyThreadsSince(20).toSet())
        }
}
