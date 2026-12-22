package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Texts in the shapes Bangladeshi banks and wallets use. Names, numbers and amounts are made up. */
class CodePurposeTest {
    private fun assertPurpose(
        taka: Int,
        party: String?,
        vararg bodies: String,
    ) = bodies.forEach { assertEquals(it, CodePurpose(taka * 100L, party), CodePurposes.read("CITY BANK", it)) }

    private fun assertSilent(vararg bodies: String) = bodies.forEach { assertNull(it, CodePurposes.read("CITY BANK", it)) }

    @Test
    fun aCodeForAShop_givesTheAmountAndTheShop() {
        assertPurpose(
            25_000,
            "Daraz",
            "482913 is your OTP for BDT 25,000.00 at DARAZ",
            "482913 is your OTP for BDT 25,000.00 at DARAZ. Do not share it with anyone. If not you, call 16234.",
            "Dear Customer, OTP 482913 for your Visa card transaction of BDT 25,000 at DARAZ. Valid for 3 min.",
            "YOUR OTP FOR BDT 25,000 AT DARAZ IS 482913",
            "Never share your OTP 482913 for purchase of Tk. 25,000/- with card 4512***7788 at Daraz, toll free 16234.",
            "482913 is the OTP for BDT 25,000 at DARAZ, if not requested by you call 16234",
            "Your OTP is 482913 to pay Tk 25,000 to merchant Daraz.",
        )
        assertPurpose(
            1_250,
            "Foodpanda",
            "OTP for payment of Tk 1,250 to Foodpanda is 482913",
            "OTP for payment to Foodpanda of Tk 1,250 is 482913. Charge Tk 15.",
            "Foodpanda-তে ১,২৫০ টাকা পেমেন্টের ওটিপি ৪৮২৯১৩। কারো সাথে শেয়ার করবেন না।",
        )
        assertPurpose(900, "Mina Bazar Uttara", "Your OTP is 482913 for Tk 900 payment to Mina Bazar Uttara on 22-12-2026.")
    }

    @Test
    fun aCodeForAPerson_masksTheNumber() =
        assertPurpose(
            500,
            "017••••678",
            "Your verification code for Send Money Tk 500 to 01712345678 is 482913",
            "Your verification code for Send Money to 01712345678 Tk 500 is 482913",
            "০১৭১২৩৪৫৬৭৮ নম্বরে ৫০০ টাকা সেন্ড মানির জন্য আপনার ওটিপি ৪৮২৯১৩",
            "আপনার ৫০০ টাকা 01712345678 নম্বরে সেন্ড মানির কোড 482913",
        )

    @Test
    fun withoutAName_theAmountStandsAlone() =
        assertPurpose(
            5_000,
            null,
            "আপনার ৫,০০০ টাকা পেমেন্টের ওটিপি ৪৮২৯১৩",
            "আপনার OTP 482913, পেমেন্ট ৳5,000",
            "Your OTP for Cash Out Tk 5,000, charge Tk 92.50, is 482913",
            "482913 is your OTP for Add Money of Tk 5,000 to your bKash account.",
            "OTP 482913 for BDT 5,000 transaction at 10:30 PM on 22-12-2026.",
            "Your OTP is 482913 for BDT 5,000 at 22-12-2026 10:30",
        )

    @Test
    fun anAmountTheCodeIsNotFor_saysNothing() =
        assertSilent(
            "Your login code is 482913. Your balance is Tk 25,000.",
            "482913 is your OTP to set your card limit for BDT 50,000.",
            "OTP 482913. Transaction limit BDT 50,000 per day.",
            "Your OTP is 482913. A fee of Tk 15 applies. VAT Tk 2.",
            "482913 is your OTP for Tk 15 fee",
            "An OTP is needed for transactions of Tk 5,000 or more. Your code is 482913.",
            "আপনার ওটিপি ৪৮২৯১৩। ক্যাশ আউট চার্জ ১৮ টাকা।",
            "আপনার ওটিপি ৪৮২৯১৩। ব্যালেন্স ৫,০০০ টাকা।",
            "482913 is your verification code.",
        )

    @Test
    fun conditionsRefundsAndPaymentsAlreadyMade_sayNothing() {
        val done = "আপনার ৫,০০০ টাকা পেমেন্ট হয়নি। নতুন ওটিপি ৪৮২৯১৩"
        assertSilent(
            "If payment of Tk 500 to Foodpanda failed, use code 482913.",
            "Payment of Tk 500 to Foodpanda was declined. Your new OTP is 482913.",
            "Payment of Tk 500 to Foodpanda successful. Your login OTP is 482913.",
            "Your last payment of Tk 500 was at DARAZ. Your OTP is 482913.",
            "Do not use this OTP 482913 for payment of Tk 500 to Foodpanda",
            "482913 is your OTP for refund of payment Tk 1,250 from Foodpanda.",
            "Give the rider code 4829 to receive your parcel. Payment Tk 1,250.",
            "Use code 482913 for Tk 500 cashback on payment at DARAZ!",
            done,
            done.replace("\u09AF\u09BC", "\u09DF"),
            "যদি ৫,০০০ টাকা পেমেন্ট না করে থাকেন, কোড ৪৮২৯১৩ কাউকে বলবেন না",
        )
    }

    @Test
    fun twoAmounts_sayNothing() =
        assertSilent(
            "OTP 482913 for payment of Tk 500 to Foodpanda. Your payment of Tk 700 to Daraz.",
            "482913 is your OTP for Tk 500 to Tk 1,000 payment",
        )

    @Test
    fun theCodeIsFound_howeverItIsTyped() {
        listOf("482913", "482 913", "৪৮২৯১৩", "code: 482-913", "it's 482913.", "OTP482913!", "4 8 2 9 1 3", "482913, use it now").forEach {
            assertTrue(it, holdsCode(it, "482913"))
        }
    }

    @Test
    fun aLongerNumber_isNotTheCode() {
        listOf("1482913", "4829130", "01711482913", "01711-482913", "482913.50", "482,913,000", "48291", "call me at 5", "").forEach {
            assertFalse(it, holdsCode(it, "482913"))
        }
        assertFalse(holdsCode("Meet on 22-12-2026", "2026"))
    }

    @Test
    fun theNameEndsBeforeTheAccount_andNotAfterMd() {
        assertPurpose(5_000, "Karim Ahmed", "Your OTP is 482913 for fund transfer of BDT 5,000 to KARIM AHMED A/C 1234567890123")
        assertPurpose(5_000, "Md. Karim Ahmed", "Your OTP is 482913 for fund transfer of BDT 5,000 to Md. Karim Ahmed A/C 1234567890123")
    }
}
