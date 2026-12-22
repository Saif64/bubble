package io.github.saif64.bubble.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which Bangla words a word typed in English letters finds. */
class SoundsTest {
    private fun finds(
        typed: String,
        bangla: String,
    ) = findBySound(bangla, typed) != null

    private fun assertFinds(vararg pairs: Pair<String, String>) =
        pairs.forEach { (typed, bangla) ->
            assertTrue("$typed (${latinSound(typed)}) finds $bangla (${banglaSound(bangla)})", finds(typed, bangla))
        }

    @Test
    fun everydayWords() =
        assertFinds(
            "taka" to "টাকা",
            "Taka" to "টাকা",
            "bhalo" to "ভালো",
            "valo" to "ভালো",
            "vhalo" to "ভাল",
            "kothay" to "কোথায়",
            "kothai" to "কোথায়",
            "koto" to "কত",
            "kemon" to "কেমন",
            "jabo" to "যাব",
            "zabo" to "যাব",
            "pathao" to "পাঠাও",
            "dhaka" to "ঢাকা",
            "ami" to "আমি",
            "asbo" to "আসব",
            "ashbo" to "আসব",
            "korbo" to "করব",
            "onek" to "অনেক",
            "kokhon" to "কখন",
            "bhai" to "ভাই",
            "vai" to "ভাই",
            "teen" to "তিন",
            "bari" to "বাড়ি",
            "somoy" to "সময়",
            "shomoy" to "সময়ে",
            "hoyeche" to "হয়েছে",
            "acho" to "আছো",
            "krishi" to "কৃষি",
        )

    @Test
    fun walletsAsTheyWriteTheirNames() =
        assertFinds("bkash" to "বিকাশ", "bikash" to "বিকাশ", "bKash" to "বিকাশে", "nagad" to "নগদ", "nogod" to "নগদ")

    @Test
    fun lettersWrittenButNotHeard() =
        assertFinds(
            "jonno" to "জন্য",
            "dhonnobad" to "ধন্যবাদ",
            "bishwas" to "বিশ্বাস",
            "bissas" to "বিশ্বাস",
            "juddho" to "যুদ্ধ",
            "rokkha" to "রক্ষা",
            "gyan" to "জ্ঞান",
            "bank" to "ব্যাংক",
            "bank" to "ব্যাঙ্ক",
            "bangla" to "বাংলা",
            "akaunt" to "অ্যাকাউন্ট",
        )

    @Test
    fun theWOfPawa_inEverySpelling() =
        assertFinds(
            "pawa" to "পাওয়া",
            "paoa" to "পাওয়া",
            "paowa" to "পাওয়া",
            "dua" to "দোয়া",
            "doa" to "দোয়া",
            "noakhali" to "নোয়াখালী",
            "wallet" to "ওয়ালেট",
            "january" to "জানুয়ারি",
        )

    /** The dot as its own character, and "ো" as its two halves. */
    @Test
    fun bothSpellingsOfADottedLetterAndOfO() =
        assertFinds("kothay" to "কোথা\u09AF\u09BC", "kothay" to "কোথা\u09DF", "kothay" to "ক\u09C7\u09BEথা\u09DF", "bari" to "বা\u09DCি")

    @Test
    fun aLongerWordIsFoundByItsBeginning_aShortOneOnlyWhole() {
        assertFinds("taka" to "টাকার", "bkash" to "বিকাশের", "ki" to "কি", "na" to "না")
        assertFalse(finds("ki", "কিন্তু"))
        assertFalse(finds("koto", "কতদিন"))
    }

    @Test
    fun wordsThatOnlyLookAlike() {
        for (other in listOf("থাকা", "তাকে", "ঢাকা", "থাকার", "ডাকা")) assertFalse("taka finds $other", finds("taka", other))
        // A word is met at its beginning, never inside.
        assertFalse(finds("taka", "একটাকা"))
        assertFalse(finds("kat", "কাঠ"))
        assertFalse(finds("gor", "ঘর"))
        assertFalse(finds("offer", "ফেরত"))
        assertFalse(finds("the", "থেকে"))
    }

    @Test
    fun onlyWordsInEnglishLettersHaveASound() {
        for (typed in listOf("", "1500", "tk500", "৳", "টাকা", "cash-in", "o", "to")) assertNull(typed, soundPhrase(typed))
        assertEquals("\"ɓtaka*\"", soundPhrase("taka?"))
        assertEquals("\"ɓkt\"", soundPhrase("koto"))
    }

    @Test
    fun anEnglishWordThatStartsWithCa_hasNoSound() {
        for (typed in listOf("call", "card", "Car", "cash")) assertNull(typed, soundPhrase(typed))
        assertFinds("chalu" to "চালু", "char" to "চার", "cuti" to "ছুটি", "cobi" to "ছবি")
    }

    @Test
    fun aTextKeepsEachOfItsBanglaWordsOnce() {
        assertEquals(" ɓtaka ɓpaθan", soundsIn("bKash: ৳500 টাকা, 500 টাকা পাঠান।"))
        assertEquals("", soundsIn("Cash In Tk 500.00 successful. ৳500"))
    }
}
