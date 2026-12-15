package io.github.saif64.bubble.smartinbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmartFormatTest {
    @Test fun codes_areSpacedLikeTheMockup() {
        assertEquals("482 913", spacedCode("482913"))
        assertEquals("1234 5678", spacedCode("12345678"))
        assertEquals("5521", spacedCode("5521"))
    }

    @Test fun codeKinds_comeFromTheWords() {
        assertEquals("Login code", codeKind("Your login code is 482913"))
        assertEquals("Verification", codeKind("bKash verification code: 739204"))
        assertEquals("One-time code", codeKind("আপনার ওটিপি ৪৮২৯"))
        assertNull(codeKind("Use 5521 at Daraz"))
    }

    @Test fun moneyKinds_comeFromTheWords() {
        assertEquals("Cash In", moneyKind("Cash In Tk 2,500.00 from 01711 successful."))
        assertEquals("Send Money", moneyKind("Send Money Tk 1,000 to 01811 successful"))
        assertEquals("Card purchase", moneyKind("Your card ending 1234 was used for a purchase of BDT 1,820"))
        assertEquals("Cash In", moneyKind("ক্যাশ ইন ৳২,৫০০ সফল হয়েছে"))
        assertNull(moneyKind("Tk 500"))
    }

    @Test fun anAmountIsSignedOnlyWhenTheTextSaysWhichWay() {
        assertEquals("+৳2,500", signedTaka(250_000, "In"))
        assertEquals("−৳2,500", signedTaka(250_000, "Out"))
        assertEquals("৳2,500", signedTaka(250_000, null))
        assertEquals("", signedTaka(null, "In"))
    }
}
