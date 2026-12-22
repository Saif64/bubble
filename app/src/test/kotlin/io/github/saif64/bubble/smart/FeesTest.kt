package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Test

/** Fee texts in the shapes Bangladeshi banks and wallets use. Names, numbers and amounts are made up. */
class FeesTest {
    private fun read(body: String) = Fees.read(body).map { it.kind to it.amountMinor }

    private fun one(
        kind: FeeKind,
        minor: Long,
    ) = listOf(kind to minor)

    @Test
    fun aDebitForAFee_isThatFee() {
        assertEquals(
            one(FeeKind.Card, 57_500),
            read("Your A/C 1234***7890 is debited BDT 575.00 for Annual Card Fee on 12-DEC-26. Avl Bal BDT 10,000.00"),
        )
        assertEquals(one(FeeKind.Card, 57_500), read("BDT 575.00 (incl. 15% VAT) debited for Debit Card Annual Fee."))
        assertEquals(one(FeeKind.Card, 50_000), read("Late payment fee BDT 500.00 has been charged to your card ending 4412."))
        assertEquals(one(FeeKind.Sms, 23_000), read("SMS Banking charge BDT 230.00 has been deducted from A/C ***1234. Balance BDT 5,000"))
        assertEquals(one(FeeKind.Excise, 15_000), read("Excise duty BDT 150.00 debited from A/C No. 1234. If not done by you, call 16234."))
        assertEquals(
            one(FeeKind.Account, 34_500),
            read("Dear Customer, BDT 345.00 has been debited from your A/C as half-yearly account maintenance charge."),
        )
        assertEquals(one(FeeKind.Transfer, 1_000), read("BDT 10.00 debited as NPSB transfer fee. Available balance BDT 900.00"))
    }

    @Test
    fun theReasonMayStandInItsOwnSentence_andThePeriodBeforeTheAmount() {
        assertEquals(one(FeeKind.Sms, 5_750), read("BDT 57.50 has been debited from A/C 1234. Reason: SMS alert fee. Balance BDT 900."))
        assertEquals(one(FeeKind.Sms, 11_500), read("SMS charge for Jan-Jun 2026 BDT 115.00 deducted."))
        assertEquals(one(FeeKind.Card, 57_500), read("Annual Card Fee 2026 BDT 575.00 debited from A/C 1234."))
    }

    @Test
    fun bangla_inEitherSpelling_andMixed() {
        val texts =
            mapOf(
                "আপনার হিসাব থেকে এসএমএস চার্জ বাবদ ২৩০ টাকা কাটা হয়েছে। বর্তমান ব্যালেন্স ৳৫,০০০" to one(FeeKind.Sms, 23_000),
                "আবগারি শুল্ক বাবদ ১৫০ টাকা কর্তন করা হয়েছে।" to one(FeeKind.Excise, 15_000),
                "৫৭৫ টাকা কার্ডের বার্ষিক ফি হিসেবে কেটে নেওয়া হয়েছে।" to one(FeeKind.Card, 57_500),
                "আপনার A/C থেকে SMS চার্জ ৳২৩০ ডেবিট হয়েছে।" to one(FeeKind.Sms, 23_000),
                "সেন্ড মানি ৳৫০০.০০ সফল হয়েছে। ফি ৳৫.০০। ব্যালেন্স ৳১,২০০.০০" to one(FeeKind.Transfer, 500),
            )
        texts.forEach { (text, fees) ->
            assertEquals(text, fees, read(text))
            assertEquals(text, fees, read(text.replace("\u09AF\u09BC", "\u09DF").replace("\u09A1\u09BC", "\u09DC")))
        }
    }

    @Test
    fun aPaymentsOwnFee_countsOnce() {
        assertEquals(
            one(FeeKind.Transfer, 500),
            read("Send Money Tk 500.00 to 01552XXX087 successful. Ref 1. Fee Tk 5.00. Balance Tk 1,710.40. TrxID BLA0C7XW3P"),
        )
        assertEquals(
            one(FeeKind.Transfer, 1_490),
            read("Cash Out Tk 1,000.00 to Agent 01819000204\nFee: Tk 14.90\nTxnID: 71X2AB9K\nBalance: Tk 210.00"),
        )
        // Named and taken in the same text: still one fee.
        assertEquals(
            one(FeeKind.Transfer, 1_000),
            read("BDT 5,000 transferred to A/C 1234 successful. Transfer charge BDT 10.00 deducted."),
        )
        // The money that will reach someone else says nothing about the fee.
        assertEquals(
            one(FeeKind.Transfer, 1_000),
            read("BDT 5,000 transferred to A/C 1234. Charge BDT 10.00. The beneficiary will be credited in 2 hours."),
        )
    }

    @Test
    fun twoFeesInOneText_areTwo_andNeitherTakesTheOthersAmount() {
        assertEquals(
            listOf(FeeKind.Excise to 15_000L, FeeKind.Sms to 23_000L),
            read("Excise duty BDT 150.00 and SMS charge BDT 230.00 have been deducted. Balance BDT 9,620.00"),
        )
        assertEquals(one(FeeKind.Sms, 23_000), read("BDT 230.00 debited for SMS charge against deposit of BDT 50,000.00"))
    }

    @Test
    fun aFeeToCome_isNotTaken() {
        listOf(
            "SMS Banking charge BDT 230.00 will be debited from your A/C on 31 Dec 2026.",
            "Annual Card Fee BDT 575.00 effective from 1 Jan 2027 is to be charged.",
            "If the balance is over BDT 1,00,000, excise duty BDT 150.00 is deducted.",
            "Payment received BDT 500.00. New service charge BDT 10.00 applicable from 1 January.",
            "এসএমএস চার্জ বাবদ ২৩০ টাকা কাটা হবে।",
        ).forEach { assertEquals(it, emptyList<Any>(), read(it)) }
    }

    @Test
    fun aFeeNotTaken_orGivenBack_isNone() {
        listOf(
            "Annual Card Fee BDT 575.00 debited on 1 Dec has been waived.",
            "BDT 230.00 debited as SMS charge. The amount has been refunded to your A/C.",
            "SMS charge BDT 230.00 could not be deducted due to low balance.",
            "SMS charge BDT 230.00 has not been deducted.",
            "Send Money Tk 500.00 failed. Fee Tk 5.00.",
            "Cash In Tk 2,500.00 from 01712XXX512 successful. Fee Tk 0.00. Balance Tk 14,210.40.",
            "Excise duty BDT 0.00 debited.",
            "এসএমএস চার্জ ২৩০ টাকা কাটা হয়নি।",
        ).forEach { assertEquals(it, emptyList<Any>(), read(it)) }
    }

    @Test
    fun otherAmounts_areNotFees() {
        listOf(
            // A deposit beside a fee without an amount, and a debit that includes one.
            "BDT 50,000.00 deposited to your A/C and SMS charge deducted.",
            "BDT 5,010.00 debited including transfer fee.",
            "BDT 50,000.00 credited. SMS charge has been deducted.",
            // Somebody else's fee, and a purchase.
            "Tuition fee BDT 5,000.00 debited from your A/C.",
            "Payment Tk 5,000.00 successful. School fee Tk 4,500, book Tk 500.",
            "Your card 4412 has been charged BDT 1,820.00 at SHWAPNO.",
            "Bill payment Tk 850.00 for bill no 230115 successful.",
            "Coffee BDT 350.00 debited.",
        ).forEach { assertEquals(it, emptyList<Any>(), read(it)) }
    }

    @Test
    fun anotherOfficesCard_isNotTheBanksFee() {
        assertEquals(emptyList<Fee>(), read("BDT 575.00 debited for Smart Card Fee."))
        assertEquals(emptyList<Fee>(), read("BDT 3,500.00 debited for Flat service charge."))
        assertEquals(emptyList<Fee>(), read("BDT 2,500.00 debited from A/C ***1234 for Driving License Renewal Fee"))
        assertEquals(emptyList<Fee>(), read("BDT 345.00 debited from A/C ***1234 for NID card renewal fee"))
        assertEquals(one(FeeKind.Card, 57_500), read("BDT 575.00 debited for Card Fee."))
    }
}
