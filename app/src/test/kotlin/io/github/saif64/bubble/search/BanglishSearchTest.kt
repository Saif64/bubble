package io.github.saif64.bubble.search

import androidx.room.Room
import io.github.saif64.bubble.data.BubbleDatabase
import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.data.MessageFts
import io.github.saif64.bubble.data.MessageMeta
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Searching by sound through the real index (v2.8). */
@RunWith(RobolectricTestRunner::class)
class BanglishSearchTest {
    private val app = RuntimeEnvironment.getApplication()
    private val store = FakeTelephony.install()
    private val db = Room.inMemoryDatabaseBuilder(app, BubbleDatabase::class.java).allowMainThreadQueries().build()
    private val messages = MessageRepository(app.contentResolver, Dispatchers.Unconfined)
    private var broken = false

    private suspend fun classify(batch: List<Message>): List<MessageMeta> {
        check(!broken) { "The app was killed" }
        return batch.map { MessageMeta("sms", it.id, "People", threadId = it.threadId, date = it.date) }
    }

    private val index = SearchIndex(db.messageFts(), messages, db.messageMeta(), db.indexState(), ::classify)

    @After fun close() = db.close()

    private fun found(query: String) = runBlocking { index.search(query) }

    private fun sync() = runBlocking { index.sync() }

    @Test
    fun aWordIsFoundInBothScripts_andNotInOneThatOnlyLooksAlike() {
        val bangla = store.sms("bKash", "আপনার অ্যাকাউন্টে ৫০০ টাকা জমা হয়েছে", 1_000)
        val english = store.sms("Rafi", "500 taka pathao", 2_000)
        store.sms("Ammu", "বাসায় থাকা লাগবে, তাকে বলো", 3_000)
        store.sms("Nagad", "Please attack the takeaway", 4_000)
        sync()
        assertEquals(listOf(english, bangla), found("taka"))
        assertEquals(listOf(bangla), found("টাকা"))
        // An index word is never met by what's typed: "ɓtaka" isn't English.
        assertEquals(emptyList<Long>(), found("btaka"))
    }

    @Test
    fun eachWordMatchesInItsOwnSpelling() {
        val mixed = store.sms("bKash", "bKash থেকে Tk 1,500.00 টাকা পাঠানো হয়েছে", 1_000)
        val both = store.sms("Rafi", "1500 debo, 1,50,000 pore. বিকাশ e taka dio", 2_000)
        store.sms("DBBL", "Tk 1,500.00 debited", 3_000)
        store.sms("Ammu", "টাকা লাগবে", 4_000)
        sync()
        assertEquals(listOf(both, mixed), found("bkash taka"))
        assertEquals(listOf(both), found("taka bikash"))
        assertEquals(listOf(both), found("1,500 150000"))
        assertEquals(listOf(both), found("150000 bkash 1500 taka"))
        assertEquals(listOf(both, mixed), found("  taka   ( 1500 "))
        assertEquals(emptyList<Long>(), found("taka rafi pizza"))
        // The sender's name counts as a word of the text, as before.
        assertEquals(listOf(mixed), found("bkash 1500 pathano"))
    }

    @Test
    fun anOldTextIsFoundBehindHundredsThatMatchOneWord() {
        val old = store.sms("Rafi", "বিকাশ করে 700 টাকা পাঠাও", 1_000)
        repeat(450) { store.sms("GP", "আজ $it টাকা রিচার্জে বোনাস", 2_000L + it) }
        sync()
        assertEquals(listOf(old), found("bkash taka"))
    }

    @Test
    fun aLongQueryIsStillOneSearch() {
        val id = store.sms("Rafi", "ami kal ashbo", 1_000)
        sync()
        assertEquals(listOf(id), found("ami kal ashbo ".repeat(100)))
    }

    @Test
    fun textsIndexedByOlderRulesAreIndexedAgain_andStayFoundIfThatIsCutShort() {
        val id = store.sms("bKash", "১,৫০০ টাকা পাঠানো হয়েছে", 1_000)
        val gone = store.sms("GP", "টাকা রিচার্জ", 2_000)
        runBlocking {
            // As v2.5 left them: the text alone, and a row for a text since deleted.
            val old = listOf(MessageFts("sms", id, "bKash", "1,500 টাকা পাঠানো হয়েছে"), MessageFts("sms", gone, "GP", "টাকা রিচার্জ"))
            db.messageFts().insert(old)
            messages.delete(listOf(gone))
        }
        assertEquals(listOf(gone, id), found("টাকা"))
        assertEquals(emptyList<Long>(), found("taka"))

        broken = true
        assertThrows(IllegalStateException::class.java) { sync() }
        assertEquals(listOf(id), found("1500"))

        broken = false
        sync()
        assertEquals(listOf(id), found("taka"))
        assertEquals(listOf(id), found("টাকা"))
        assertEquals(1, runBlocking { db.messageFts().rows("sms") }.size)
        assertEquals(SearchIndex.RULES, runBlocking { db.indexState().get() }?.rules)
    }
}
