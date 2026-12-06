package io.github.saif64.bubble.smart

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SendersTest {
    @Test fun moneySenders_matchWithAnySpacingOrCase() {
        assertTrue(Senders.isMoney("BRAC BANK"))
        assertTrue(Senders.isMoney("Brac-Bank"))
        assertTrue(Senders.isMoney("DBBL"))
        assertTrue(Senders.isMoney("bKash"))
        assertTrue(Senders.isMoney("NAGAD"))
        assertTrue(Senders.isMoney("16216"))
        assertFalse(Senders.isMoney("Robi"))
    }

    @Test fun otpServices() {
        assertTrue(Senders.isOtpService("Google"))
        assertFalse(Senders.isOtpService("GP"))
    }

    @Test fun knownCoversMoneyAndOtpSenders() {
        assertTrue(Senders.isKnown("bKash"))
        assertTrue(Senders.isKnown("Pathao"))
        assertFalse(Senders.isKnown("Shwapno"))
    }

    @Test fun alphanumericSenders() {
        assertTrue(Senders.isAlphanumeric("GP"))
        assertFalse(Senders.isAlphanumeric("+8801700000000"))
    }

    @Test fun shortCodes() {
        assertTrue(Senders.isShortCode("26969"))
        assertFalse(Senders.isShortCode("01700000000"))
        assertFalse(Senders.isShortCode("+8801700000000"))
        assertFalse(Senders.isShortCode(""))
    }
}
