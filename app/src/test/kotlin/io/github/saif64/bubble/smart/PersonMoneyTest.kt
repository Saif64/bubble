package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Texts in the shapes Bangladeshi wallets and people write. Names, numbers and amounts are made up. */
class PersonMoneyTest {
    private val rafi = "+8801712345678"

    /** Each text comes a minute after the one before it. */
    private fun texts(vararg bodies: String) = bodies.mapIndexed { i, body -> MoneyText(body, i * 60_000L, 7) }

    private fun paid(vararg bodies: String) = PersonMoney.read(rafi, texts(*bodies), emptyList()).map { it.direction to it.amountMinor }

    private fun asked(body: String): Long? = PersonMoney.read(rafi, emptyList(), texts(body)).singleOrNull()?.amountMinor

    private fun sent(
        taka: Int,
        at: Long,
    ) = MoneyText("Send Money Tk $taka.00 to 01712345678 successful. Fee Tk 5.00. TrxID BLA0C7XW3P", at, 1)

    @Test
    fun paymentsWithThisNumber_howeverItIsWritten() {
        val out = MoneyDirection.Out to 120_000L
        assertEquals(
            listOf(out, out, out, out),
            paid(
                "Send Money Tk 1,200.00 to 01712345678 successful. Ref 1. Fee Tk 5.00. Balance Tk 11,710.40. TrxID BLA0C7XW3P",
                "Send Money Tk 1,200.00 to 01712-345678 successful. TrxID BLA0C7XW3P",
                "Tk 1,200.00 sent to 8801712345678. TrxID BLA0C7XW3P",
                "Send Money ৳১,২০০ to ০১৭১২৩৪৫৬৭৮ successful",
            ),
        )
        assertEquals(
            listOf(MoneyDirection.In to 50_000L),
            paid("You have received Tk 500.00 from 01712345678. Ref lunch. Fee Tk 0.00. Balance Tk 1,210.40. TrxID BLC4J9K2QX"),
        )
        // Nagad writes one thing a line.
        assertEquals(
            listOf(out, MoneyDirection.In to 50_000L),
            paid(
                "Money Received.\nAmount: Tk 500.00\nSender: 01712345678\nRef: N/A\nTxnID: 73KD9QX2\nBalance: Tk 820.50",
                "Send Money Successful.\nAmount: Tk 1,200.00\nReceiver: 01712345678\nTxnID: 73KD9QX3\nBalance: Tk 820.50",
            ),
        )
    }

    @Test
    fun paymentsThatArentWithThisNumber_orDidntHappen() =
        assertEquals(
            emptyList<Any>(),
            paid(
                "Send Money Tk 1,200.00 to 01812345678 successful",
                "Send Money Tk 1,200.00 to 01712XXX678 successful",
                "Send Money Tk 1,200.00 to 01712***678 successful",
                "Payment Tk 1,200.00 at RAFI STORE successful. Call 01712345678",
                "Send Money to 01712345678 successful",
                "Money Received.\nAmount: Tk 500.00\nSender: 01712XXX678\nTxnID: 73KD9QX2",
                "Send Money Tk 1,200.00 to 01712345678 failed. Insufficient balance.",
                "Send Money Tk 1,200.00 to 01712345678 is not completed",
                "Send Money Tk 1,200.00 to 01712345678 has been reversed",
                "Refund of Tk 1,200.00 from 01712345678 received",
                "You have received a money request of Tk 1,200.00 from 01712345678",
                "Tk 1,200.00 will be sent to 01712345678 on 5 Jan",
                "You have not received Tk 1,200.00 from 01712345678",
            ),
        )

    @Test
    fun aRequest_inEnglish_banglish_andBangla() {
        listOf(
            "bhai 1200 taka lagbe",
            "৳1,200 pathao",
            "১২০০ টাকা দাও",
            "১,২০০ টাকা লাগবে কালকে",
            "Can you send the bKash for the tickets? ৳1,200 for both",
            "I need 1200tk please",
            "1200 taka ta dao to",
            "bKash e 1200 টাকা পাঠাও, 01812345678",
            "Tk 1200/- dite parba?",
        ).forEach { assertEquals(it, 120_000L, asked(it)) }
    }

    @Test
    fun textsThatAskForNothing() {
        listOf(
            // It has moved already.
            "1200 taka pathiyechi",
            "1200 taka pathaisi, dekho please",
            "I sent you 1200 taka, please check",
            "1200 taka peyechi, r lagbe na",
            "1200 টাকা পাঠিয়েছি, দেখো দরকার হলে",
            "১২০০ টাকা পেয়েছি। আর দরকার নেই",
            "১২০০ টাকা পেয়েছি, লাগবে আরও".replace("\u09AF\u09BC", "\u09DF"),
            // Not needed, or theirs to send.
            "1200 taka lagbe na",
            "No need for 1200 taka",
            "Don't send 1200 taka",
            "I'll send 1200 taka tomorrow",
            "I will send you 1200 taka",
            "Do you need 1200 taka?",
            "১২০০ টাকা দিতে পারব না",
            "1200 taka pathabo, number dao",
            "Tumi 1200 taka paba, bkash number dao",
            "I owe you 1200 taka, send your bKash number",
            "তুমি ১২০০ টাকা পাবে, নম্বর দাও",
            // Pathao the ride, and no amount or no request.
            "Pathao e 250 taka nilo",
            "Taka lagbe",
            "1200 lagbe",
            "Bhara 1200 taka chilo",
        ).forEach { assertNull(it, asked(it)) }
    }

    @Test
    fun amountsThatArentSure() {
        listOf(
            "Tk 5 lakh lagbe",
            "Amar taka 5 tarikh er age lagbe",
            "500-600 taka lagbe",
            "Rafi ke 500 taka dao, r amake 700 taka",
            "01712345678 taka pathao",
        ).forEach { assertNull(it, asked(it)) }
    }

    @Test
    fun aRequest_isPaidOnce_byTheFirstExactAmountAfterIt() {
        val asked =
            listOf(
                MoneyText("1200 taka lagbe", 10, 7),
                MoneyText("500 taka lagbe", 20, 7),
                MoneyText("1200 taka dao", 30, 7),
            )
        val lines = PersonMoney.read(rafi, listOf(sent(500, 5), sent(1300, 40), sent(1200, 50)), asked)
        assertEquals(listOf(30L to null, 20L to null, 10L to 50L), lines.filter { it.direction == null }.map { it.date to it.paidOn })
        assertEquals(listOf(50L, 40L, 30L, 20L, 10L, 5L), lines.map { it.date })

        val both = PersonMoney.read(rafi, listOf(sent(1200, 50), sent(1200, 60)), asked)
        assertEquals(listOf(30L to 60L, 10L to 50L), both.filter { it.paidOn != null }.map { it.date to it.paidOn })
    }

    @Test
    fun moneyReceivedDoesntPayARequest() {
        val received = MoneyText("You have received Tk 1,200.00 from 01712345678. TrxID BLC4J9K2QX", 50, 1)
        assertNull(PersonMoney.read(rafi, listOf(received), listOf(MoneyText("1200 taka lagbe", 10, 7))).last().paidOn)
    }

    @Test
    fun onlyARealNumberIsAPerson() {
        assertEquals("1712345678", PersonMoney.key("01712-345678"))
        assertNull(PersonMoney.key("16247"))
        assertNull(PersonMoney.key("SHWAPNO"))
        assertNull(PersonMoney.key("01712XXX678"))
    }

    @Test
    fun whatTheWriterDid_orWillDo_asksForNothing() {
        listOf(
            "500 taka send korlam",
            "500 taka bkash korechi",
            "500 taka ferot dibo, send korbo kal",
            "৫০০ টাকা বিকাশ করেছি, লাগবে বলছিলা",
            "Please call me, 500 taka bill esheche",
            "I need to pay 500 taka",
            "Tomar ki 500 taka lagbe",
            "500 taka dite parbe na bollo",
            "500 taka pay korsi, r lagbe na",
            "tomar taka lagbe? 500 taka ache",
        ).forEach { assertEquals(it, null, asked(it)) }
        listOf(
            "Please send 500 taka",
            "plz send 500 taka",
            "send me 500 taka",
            "Send 500 taka",
            "Bhai 500 taka bkash koro",
            "Can you lend 500 taka",
            "Tumi ki 500 taka dite parbe",
            "Tomar help lagbe, 500 taka pathao",
            "500 taka lagbe, bill pay korbo",
            "৫০০ টাকা দিতে পারবা",
            "আমাকে ৫০০ টাকা দিতে পারবে",
            "বাজার করেছি, আরও ৫০০ টাকা লাগবে",
        ).forEach { assertEquals(it, 50_000L, asked(it)) }
    }

    @Test
    fun aPaymentSentBack_isTakenOff_andTheRequestIsOpenAgain() {
        val back = MoneyText("Send Money Tk 500.00 to 01712345678 has been reversed. TrxID BLA0C7XW3Q", 30, 1)
        val lines = PersonMoney.read(rafi, listOf(sent(500, 20), sent(700, 25), back), listOf(MoneyText("500 taka lagbe", 10, 7)))
        assertEquals(listOf(MoneyDirection.Out to 70_000L, null to 50_000L), lines.map { it.direction to it.amountMinor })
        assertEquals(null, lines.last().paidOn)
    }

    @Test
    fun thePayersOwnNote_undoesNothing() =
        assertEquals(
            listOf(MoneyDirection.Out to 50_000L),
            paid("Send Money Tk 500.00 to 01712345678 successful. Ref refund. Fee Tk 5.00. TrxID BLA0C7XW3P"),
        )
}
