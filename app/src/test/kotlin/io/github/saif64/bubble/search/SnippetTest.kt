package io.github.saif64.bubble.search

import org.junit.Assert.assertEquals
import org.junit.Test

class SnippetTest {
    private fun highlighted(
        body: String,
        query: String,
    ): String {
        val (text, match) = snippet(body, query)
        return text.substring(match!!.first, match.last + 1)
    }

    @Test
    fun banglaMatchCoversTheWholeWord() = assertEquals("টিকেটের", highlighted("আপনার টিকেটের PNR 8XK2", "টিকেট"))

    @Test
    fun banglaDigitsStillMatch() = assertEquals("৪৮২৯১৩", highlighted("কোড ৪৮২৯১৩। জানাবেন না", "482913"))

    @Test
    fun anAmountMatchesHoweverItIsWritten() {
        assertEquals("1,500", highlighted("Received Tk 1,500.00 from Rafi", "1500"))
        assertEquals("1500", highlighted("Send 1500 to Rafi", "1,500"))
    }

    @Test
    fun cutNeverStartsOnAVowelSign() {
        // 22 vowel signs put the plain cut position on a mark.
        val (text, _) = snippet("ক" + "ে".repeat(30) + " টিকেট", "টিকেট")
        assertEquals('…', text.first())
        assertEquals(' ', text[1])
    }
}
