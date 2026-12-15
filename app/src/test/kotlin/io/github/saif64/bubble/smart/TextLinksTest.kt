package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextLinksTest {
    private fun links(text: String) = linksIn(text).map { text.substring(it.range) to it.target }

    @Test
    fun webAddresses_withAndWithoutAScheme() {
        assertEquals(
            listOf("https://bka.sh/app?x=1" to "https://bka.sh/app?x=1", "www.daraz.com.bd/sale" to "https://www.daraz.com.bd/sale"),
            links("Get it: https://bka.sh/app?x=1, or (www.daraz.com.bd/sale)."),
        )
        assertEquals(listOf("redx.com.bd" to "https://redx.com.bd"), links("Track at redx.com.bd."))
    }

    @Test
    fun numbersAndEmails() {
        assertEquals(
            listOf("01712345678" to "01712345678", "+8801812-345678" to "+8801812345678", "help@city.com.bd" to "help@city.com.bd"),
            links("Rider 01712345678 or +8801812-345678, mail help@city.com.bd"),
        )
        assertEquals(listOf("০১৭১২৩৪৫৬৭৮" to "01712345678"), links("রাইডার ০১৭১২৩৪৫৬৭৮"))
    }

    @Test
    fun amountsCodesUssdAndIdsAreNotLinks() {
        listOf(
            "Dial *121*3011# now",
            "Tk 1,250.50 on 06/12/2026 10:15",
            "Your code is 482913",
            "TrxID BFK7Q2XW1P",
            "A/C 01XXXXXXXXX",
            "See you at 5.Come early",
        ).forEach { assertEquals(it, emptyList<Pair<String, String>>(), links(it)) }
    }

    @Test
    fun theRidersMobile() {
        assertEquals("01712345678", mobileIn("Hotline 09610007339. Rider: 01712345678."))
        assertNull(mobileIn("Hotline 09610007339"))
    }
}
