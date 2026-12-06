package io.github.saif64.bubble.search

import androidx.room.Room
import io.github.saif64.bubble.data.BubbleDatabase
import io.github.saif64.bubble.data.MessageFts
import io.github.saif64.bubble.smart.normalizeDigits
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The index itself: Bangla prefixes, Bangla digits and mixed text (spec §9). */
@RunWith(RobolectricTestRunner::class)
class SearchIndexTest {
    private val db =
        Room
            .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BubbleDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    private val fts = db.messageFts()

    @After fun close() = db.close()

    private fun index(vararg bodies: String) =
        runBlocking { fts.insert(bodies.mapIndexed { i, b -> MessageFts("sms", i + 1L, "x", normalizeDigits(b)) }) }

    private fun find(query: String) = runBlocking { fts.search(matchOf(query)!!) }

    @Test fun banglaWord_findsLongerForms() {
        index("আপনার টিকেটের দাম ৫০০ টাকা", "বাসায় পৌঁছেছি")
        assertEquals(listOf(1L), find("টিকেট"))
    }

    @Test fun banglaDigits_matchAsciiAndBack() {
        index("আপনার ভেরিফিকেশন কোড ৪৮২৯১৩", "Your code is 482913")
        assertEquals(listOf(2L, 1L), find("482913"))
        assertEquals(listOf(2L, 1L), find("৪৮২৯১৩"))
    }

    @Test fun everyWordMustMatch_inAnyOrder() {
        index("Bus tickets are booked for Friday", "Can you send the bKash for the tickets?", "Friday plan")
        assertEquals(listOf(1L), find("friday TICKETS"))
    }

    @Test fun conjuncts_stayOneWord() {
        index("ক্ষমা আর জ্ঞানের বই")
        assertEquals(listOf(1L), find("জ্ঞান"))
    }

    @Test fun ftsSyntax_isIgnored() {
        assertEquals("\"tickets\"*", matchOf("\"tickets*"))
        assertNull(matchOf("  ()  "))
    }
}
