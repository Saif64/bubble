package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CodeExtractorTest {
    private fun extract(
        body: String,
        sender: String = "01700000000",
    ) = CodeExtractor.extract(sender, normalizeDigits(body))

    @Test fun codeAfterKeyword() = assertEquals("123456", extract("Your code is 123456"))

    @Test fun codeBeforeKeyword() = assertEquals("4821", extract("4821 is your OTP"))

    @Test fun banglaDigitsCopyAsAscii() = assertEquals("739201", extract("আপনার কোড ৭৩৯২০১"))

    @Test fun colonRightBeforeCode() = assertEquals("88213", extract("OTP:88213"))

    @Test fun aMeterToken_isReadWhole_andIsntACode() {
        val digits = "38174405229671508834"
        val spaced = "Meter 0123, Token: 3817 4405 2296 7150 8834. PIN not needed"
        assertEquals(digits, CodeExtractor.meterToken(spaced))
        assertEquals(digits, CodeExtractor.meterToken("Your prepaid token is 3817-4405-2296-7150-8834"))
        assertEquals("$digits\n$digits", CodeExtractor.meterToken("Tokens: $digits, $digits"))
        assertNull(extract(spaced, sender = "DESCO"))
        assertNull(CodeExtractor.meterToken("Reference $digits"))
    }

    @Test fun theYearOfADate_isntACode() =
        assertNull(extract("Ticket confirmed. Journey Date: 24-Dec-2026, Seat B2", sender = "Shohoz"))

    @Test fun aNameThatStartsLikeAMonth_keepsItsCode() {
        assertEquals("482913", extract("Dear Marium, 482913 is your OTP. Do not share it.", sender = "Daraz"))
        assertEquals("4829", extract("Dear Jannat, 4829 is your verification code."))
        assertEquals("482913", extract("Valid till 22 Dec 482913 is your OTP"))
    }

    @Test fun aBookingOrACardNumber_isntACode() {
        assertNull(extract("Ticket confirmed. PNR: 482913, Journey Date: 24-Dec-2026 10:30 PM", sender = "Shohoz"))
        assertNull(extract("Card ending 1234: total due BDT 45,230.00. Never share your PIN.", sender = "CITY BANK"))
        assertEquals("482913", extract("482913 is the OTP for your card ending with 1234", sender = "CITY BANK"))
    }

    @Test fun hyphenatedGroups() = assertEquals("123456", extract("Your code: 123-456"))

    @Test fun picksTheTokenNearestTheKeyword() = assertEquals("5678", extract("Order 1234 confirmed. Delivery code 5678"))

    @Test fun tooFarFromKeyword() = assertNull(extract("Your code is in the app. " + "x".repeat(41) + " 123456"))

    @Test fun tooFar_butKnownSenderWithCodeWording() =
        assertEquals("902714", extract("OTP for payment of BDT 1,500.00 to Daraz Bangladesh Ltd is 902714", sender = "DBBL"))

    @Test fun knownSender_withoutCodeWording() = assertNull(extract("Purchase on card ending 1234", sender = "BRAC BANK"))

    @Test fun threeDigits_isNotACode() = assertNull(extract("Your code is 123"))

    @Test fun nineDigits_isNotACode() = assertNull(extract("Your code is 123456789"))

    @Test fun amount_isNotACode() = assertNull(extract("PIN reset fee Tk 5000"))

    @Test fun amountWithTakaAfter_isNotACode() = assertNull(extract("কোড ফি ৫০০০ টাকা"))

    @Test fun time_isNotACode() = assertNull(extract("PIN valid until 1030:45"))

    @Test fun date_isNotACode() = assertNull(extract("Code valid until 31/12/2026"))

    @Test fun decimal_isNotACode() = assertNull(extract("OTP charge 1234.50"))

    @Test fun maskedAccount_isNotACode() = assertNull(extract("PIN changed for A/C XXXX1234"))

    @Test fun hotline_isNotACode() = assertNull(extract("Forgot PIN? Call 16247"))

    @Test fun transactionId_isNotACode() = assertNull(extract("OTP payment TrxID 74839201"))

    @Test fun ussd_isNotACode() = assertNull(extract("Check your PIN: dial *2470#"))

    @Test fun promoCode_isNotACode() = assertNull(extract("Use promo code 1212 at checkout"))

    @Test fun wordsContainingPin_areNotKeywords() = assertNull(extract("Shipping 4521 items"))
}
