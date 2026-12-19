package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Balance texts in the shapes Bangladeshi banks and wallets use. Names, numbers and amounts are made up. */
class BalancesTest {
    private val hour = 3_600_000L
    private val now = 1_800_000_000_000L

    private fun text(
        sender: String,
        body: String,
        hoursAgo: Long,
        thread: Long = 1,
    ) = BalanceText(sender, body, now - hoursAgo * hour, thread)

    @Test
    fun bkash_theNewestTextWins() {
        val lines =
            Balances.read(
                listOf(
                    text("bKash", "Cash In Tk 500.00 from 01711000000 successful. Fee Tk 0.00. Balance Tk 1,234.56. TrxID AB12CD34EF", 5),
                    text("bKash", "Send Money Tk 200.00 to 01811000000 successful. Fee Tk 5.00. Balance Tk 1,029.56. TrxID GH56IJ78KL", 1),
                ),
            )
        assertEquals(1, lines.size)
        assertEquals(102_956L, lines[0].amountMinor)
        assertNull(lines[0].account)
        assertEquals(now - hour, lines[0].date)
    }

    @Test
    fun bank_keepsOnlyTheLastFourDigits() {
        val line =
            Balances
                .read(
                    listOf(
                        text(
                            "DBBL",
                            "Dear Customer, your A/C 1234***7890 has been debited by BDT 500.00 on 19-12-26. Avl Bal BDT 10,000.00",
                            2,
                        ),
                    ),
                ).single()
        assertEquals("7890", line.account)
        assertEquals(1_000_000L, line.amountMinor)
        assertEquals("••7890", Balances.masked(line.account!!))
    }

    @Test
    fun twoAccountsAtOneBank_areTwoLines() {
        val lines =
            Balances.read(
                listOf(
                    text("BRAC BANK", "A/C No: XXXX1234 credited BDT 2,000.00. Available balance BDT 52,000.00", 3),
                    text("BRAC BANK", "A/C No: XXXX5678 debited BDT 100.00. Available balance BDT 900.00", 4),
                    text("BRAC BANK", "A/C No: XXXX1234 debited BDT 1,000.00. Available balance BDT 51,000.00", 1),
                ),
            )
        assertEquals(listOf("1234" to 5_100_000L, "5678" to 90_000L), lines.map { it.account to it.amountMinor })
    }

    @Test
    fun card_endingWith() {
        val line =
            Balances
                .read(
                    listOf(
                        text(
                            "CityBank",
                            "Your card ending with 4321 was used for BDT 1,500.00 at SHWAPNO. Current balance is BDT 8,500.00",
                            1,
                        ),
                    ),
                ).single()
        assertEquals("4321", line.account)
        assertEquals(850_000L, line.amountMinor)
    }

    @Test
    fun nagad_inBangla() {
        val line =
            Balances.read(listOf(text("NAGAD", "ক্যাশ ইন ৳৫০০.০০ সফল হয়েছে। বর্তমান ব্যালেন্স ৳১,২০৫.৫০", 1))).single()
        assertEquals(120_550L, line.amountMinor)
    }

    @Test
    fun textsWithoutABalance_areSkipped() {
        val lines =
            Balances.read(
                listOf(
                    text("bKash", "Your bKash verification code is 123456. Do not share it.", 1),
                    text("DBBL", "Maintain a minimum balance of Tk 500 to enjoy free SMS alerts.", 1),
                    text("DBBL", "Your balance is low. Deposit now.", 1),
                ),
            )
        assertTrue(lines.isEmpty())
    }

    @Test
    fun peopleAndShops_areNotBalances() {
        val lines =
            Balances.read(
                listOf(
                    text("+8801711000000", "My balance is Tk 300, send me 200 please", 1),
                    text("Daraz", "Your Daraz wallet balance is Tk 150.", 1),
                ),
            )
        assertTrue(lines.isEmpty())
    }
}
