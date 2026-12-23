package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyParserTest {
    // A card text that says "spent" is spending (v2.7).
    @Test fun spent_isOut() =
        assertEquals(MoneyDirection.Out, MoneyParser.parse("BDT 382.00 spent at FOODPANDA BANGLADESH. Avl Bal BDT 67.20").direction)

    // A wallet's Add Money from a bank is money in, whatever the bank's own text says (2.9.1). Made-up numbers.
    @Test fun addMoneyFromABank_isIn() {
        listOf(
            "Add Money Tk 640.00 from BRAC Bank A/C ***4821 to 01XXXXXXXXX successful. Fee Tk 0.00. Balance Tk 650.20. TrxID BFQ1A2B3C4",
            "You have received Tk 640.00 from BRAC BANK. Fee Tk 0.00. Balance Tk 650.20. TrxID BFQ1A2B3C4 at 23/12/2026 10:15",
        ).forEach { assertEquals(it, MoneyDirection.In, MoneyParser.parse(it).direction) }
    }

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

    @Test fun aBillStillToPay_hasNoDirection() {
        fun direction(text: String) = MoneyParser.parse(text).direction
        assertNull(direction("Card statement: total due BDT 45,230.00. Payment due date 30 Dec. Ignore if already paid."))
        assertNull(direction("Your bill is Tk 850. Last date 28/12/2026"))
        assertEquals(MoneyDirection.Out, direction("Bill payment Tk 850 to WASA successful. Due date was 28/12/2026"))
        assertEquals(MoneyDirection.Out, direction("Purchase BDT 1,820 at SHWAPNO. Outstanding BDT 12,000"))
    }

    @Test fun aPaymentThatFailed_hasNoDirection() {
        assertNull(MoneyParser.parse("Payment Tk 500 to Aarong failed. Balance Tk 90.00").direction)
        assertNull(MoneyParser.parse("Your purchase of BDT 500 was declined").direction)
        assertNull(MoneyParser.parse("৳500 পেমেন্ট সফল হয়নি").direction)
    }

    @Test fun moneyThatCameBack_isIn_whateverItWasFor() {
        listOf(
            "Refund of Tk 500.00 for failed payment to Daraz received. TrxID BFK7Q2XW1P",
            "BDT 1,820.00 refunded to your card for unsuccessful transaction at SHWAPNO",
            "Bill payment Tk 850 to WASA has been reversed. TrxID BFK7Q2XW1P",
        ).forEach { assertEquals(it, MoneyDirection.In, MoneyParser.parse(it).direction) }
        assertNull(MoneyParser.parse("Payment Tk 500 failed. The amount will be refunded in 3 days").direction)
    }

    @Test fun whatMightHappen_changesNothing() {
        val debit = "BDT 5,000 debited from A/C 1234 on 22/12/2026. If the transaction failed, amount will be reversed."
        assertEquals(MoneyDirection.Out, MoneyParser.parse(debit).direction)
        listOf(
            "Your electricity bill of Tk 2,340 has not been paid yet. Last date 28/12/2026.",
            "We have not received your credit card payment of BDT 45,230.00. Due date 28/12/2026.",
            "Total due BDT 45,230.00, due date 28/12/2026. The amount will be debited from your account",
            "Bill Tk 850, last date 28/12/2026. Please ignore if you have paid.",
            "আপনার ক্রেডিট কার্ডের বিল 45,230 টাকা। পরিশোধের শেষ তারিখ 28/12/2026।",
        ).forEach { assertNull(it, MoneyParser.parse(it).direction) }
    }

    @Test fun aBillPaidInBangla_isOut() {
        listOf(
            "আপনার বিদ্যুৎ বিল 2,340 টাকা পরিশোধ করা হয়েছে। শেষ তারিখ ছিল 28/12/2026।",
            "বিল 2,340 টাকা পরিশোধিত হয়েছে। শেষ তারিখ 28/12/2026।",
        ).forEach { assertEquals(it, MoneyDirection.Out, MoneyParser.parse(it).direction) }
    }

    @Test fun theAmountIsAfterTk_notTheYearOrBillNumberBeforeIt() {
        assertEquals(234_000L, MoneyParser.parse("Your bill for Nov-2026 Tk 2,340.00. Last date 28/12/2026.").amountMinor)
        assertEquals(234_000L, MoneyParser.parse("Bill no 123456 Tk 2,340.00.").amountMinor)
        assertEquals(50_000L, MoneyParser.parse("Send 500 Tk 01700000000").amountMinor)
        assertEquals(50_000L, MoneyParser.parse("500 Tk. Thanks").amountMinor)
    }

    @Test fun aCardsMinimum_isntTheAmount() =
        assertEquals(
            2_500_000L,
            MoneyParser.parse("Credit card: Minimum payment due BDT 1,250.00, total due BDT 25,000.00, due date 05/01/2027.").amountMinor,
        )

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
