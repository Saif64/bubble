package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiptParserTest {
    private fun parse(text: String) = ReceiptParser.parse(text)

    @Test
    fun bkashCashIn() {
        assertEquals(
            Receipt(250_000, MoneyDirection.In, 0, 1_421_040, "BLC4J9K2QX", "01712XXX512"),
            parse(
                "Cash In Tk 2,500.00 from 01712XXX512 successful. Fee Tk 0.00. " +
                    "Balance Tk 14,210.40. TrxID BLC4J9K2QX at 13/12/2026 09:12",
            ),
        )
    }

    @Test
    fun bkashSendMoneyWithAFee() {
        assertEquals(
            Receipt(300_000, MoneyDirection.Out, 500, 1_171_040, "BLA0C7XW3P", "01552XXX087"),
            parse("Send Money Tk 3,000.00 to 01552XXX087 successful. Ref 1. Fee Tk 5.00. Balance Tk 11,710.40. TrxID BLA0C7XW3P"),
        )
    }

    @Test
    fun nagadCashOutOnLines() {
        assertEquals(
            Receipt(100_000, MoneyDirection.Out, 1_490, 21_000, "71X2AB9K", "01819000204"),
            parse("Cash Out Tk 1,000.00 to Agent 01819000204\nFee: Tk 14.90\nTxnID: 71X2AB9K\nBalance: Tk 210.00"),
        )
    }

    @Test
    fun bankCardPurchaseNamesTheMerchant() {
        assertEquals(
            Receipt(182_000, MoneyDirection.Out, null, 4_500_000, null, "SHWAPNO"),
            parse("Card ending 4412 purchase of BDT 1,820.00 at SHWAPNO on 12/12. Avl Bal BDT 45,000.00"),
        )
    }

    @Test
    fun banglaCashInWithBanglaDigits() {
        assertEquals(
            Receipt(250_000, MoneyDirection.In, null, 814_050, "BFK7Q2XW1P", null),
            parse("আপনার অ্যাকাউন্টে ৳২,৫০০ ক্যাশ ইন সফল হয়েছে। ব্যালেন্স ৳৮,১৪০.৫০ ট্রানজেকশন আইডি BFK7Q2XW1P"),
        )
    }

    @Test
    fun aTextWithoutMoneyFieldsSaysSo() {
        assertEquals(Receipt(null, null, null, null, null, null), parse("Dial *247# to check your account"))
    }

    @Test
    fun aRateOrAHotline_isNotAFee() {
        assertEquals(null, parse("Cash Out Tk 1,000.00 successful. Now Cash Out charge 1.49% at your Priyo agent").feeMinor)
        assertEquals(null, parse("Cash In Tk 500.00 successful, free of charge. 16247 for help").feeMinor)
        assertEquals(500L, parse("Send Money Tk 500.00 successful. Fee: Tk. 5.00. Cash Out charge 1.49%").feeMinor)
    }

    @Test
    fun numbersAreMaskedAndNamesKept() {
        assertEquals("017••••512", maskParty("01712XXX512"))
        assertEquals("SHWAPNO", maskParty("SHWAPNO"))
    }

    @Test
    fun aBareNumberAfterFee_isNotAFee() {
        assertEquals(null, parse("Payment Tk 3,500.00 to 01712345678 successful. Ref service charge 3500").feeMinor)
        assertEquals(null, parse("Annual Card Fee 2026 will be taken soon").feeMinor)
        assertEquals(500L, parse("Send Money Tk 500.00 successful. Fee 5.00").feeMinor)
        assertEquals(500L, parse("Send Money Tk 500.00 successful. Charge 5 Tk.").feeMinor)
        assertEquals(500L, parse("সেন্ড মানি ৫০০ টাকা সফল। চার্জ ৫ টাকা").feeMinor)
    }
}
