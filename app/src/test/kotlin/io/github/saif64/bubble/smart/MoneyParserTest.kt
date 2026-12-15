package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyParserTest {
    @Test fun lakhGrouping() = assertEquals(10_000_000L, MoneyParser.toMinor("1,00,000.00"))

    @Test fun internationalGrouping() = assertEquals(10_000_000L, MoneyParser.toMinor("100,000.00"))

    @Test fun wholeTaka() = assertEquals(50_000L, MoneyParser.toMinor("500"))

    @Test fun onePlaceIsTensOfPoisha() = assertEquals(50_050L, MoneyParser.toMinor("500.5"))

    @Test fun poishaOnly() = assertEquals(75L, MoneyParser.toMinor("0.75"))

    @Test fun trailingZerosPastPoishaAreFine() = assertEquals(1_230L, MoneyParser.toMinor("12.300"))

    @Test fun fractionsOfPoisha_areNotGuessed() = assertNull(MoneyParser.toMinor("12.345"))

    @Test fun overflow_isNull() = assertNull(MoneyParser.toMinor("99999999999999999999"))

    @Test fun takaSign_noSpace() = assertEquals(25_000L, MoneyParser.parse("Received ৳250 from 01XXXXXXXXX").amountMinor)

    @Test fun tkWithDotAndColon() = assertEquals(120_050L, MoneyParser.parse("Paid Tk.: 1,200.50 to DESCO").amountMinor)

    @Test fun takaSuffix() = assertEquals(50_000L, MoneyParser.parse("500 টাকা পেয়েছেন").amountMinor)

    @Test fun skipsFeeAndBalance() = assertEquals(30_000L, MoneyParser.parse("Fee Tk 5.00. Balance Tk 90.00. Amount Tk 300.00").amountMinor)

    @Test fun onlyFeeAndBalance_hasNoAmount() = assertNull(MoneyParser.parse("Fee Tk 5.00. Balance Tk 90.00").amountMinor)

    @Test fun tkInsideAWord_isNotCurrency() = assertNull(MoneyParser.parse("Visit Stk 500 now").amountMinor)

    @Test fun paymentReceived_isIn() =
        assertEquals(
            MoneyDirection.In,
            MoneyParser.parse("Payment received Tk 500 from 01XXXXXXXXX").direction,
        )

    @Test fun payment_isOut() = assertEquals(MoneyDirection.Out, MoneyParser.parse("Payment Tk 500 to Aarong successful").direction)

    @Test fun banglaDebit_isOut() =
        assertEquals(
            MoneyDirection.Out,
            MoneyParser.parse("আপনার অ্যাকাউন্ট থেকে ৫০০ টাকা ডেবিট হয়েছে").direction,
        )

    @Test fun noVerb_hasNoDirection() = assertNull(MoneyParser.parse("Tk 500").direction)

    @Test fun transactionMarkers() {
        assertTrue(MoneyParser.isTransaction("TrxID BFK7Q2XW1P"))
        assertTrue(MoneyParser.isTransaction("ব্যালেন্স ৳1,250.00"))
        assertFalse(MoneyParser.isTransaction("Get 10% cashback"))
    }

    @Test fun mainAmount_marksTheAmountThatMoved_notTheFee() {
        val text = "Fee Tk 5.00. Can you send ৳1,200 for both"
        val (range, minor) = MoneyParser.mainAmount(text)!!
        assertEquals("৳1,200", text.substring(range))
        assertEquals(120_000L, minor)
        assertNull(MoneyParser.mainAmount("See you at 8"))
    }
}
