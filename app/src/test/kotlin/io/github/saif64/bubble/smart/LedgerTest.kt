package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerTest {
    @Test fun aBalanceThatDropsByTheAmount_isSpending() = assertEquals(MoneyDirection.Out, Ledger.direction(44_920, 38_200, null, 6_720))

    @Test fun aBalanceThatRisesByTheAmount_isMoneyIn() = assertEquals(MoneyDirection.In, Ledger.direction(10_000, 5_000, null, 15_000))

    @Test fun aNamedFee_isTakenToo() = assertEquals(MoneyDirection.Out, Ledger.direction(10_000, 5_000, 1_850, 3_150))

    @Test fun aBalanceThatFitsNeither_saysNothing() = assertNull(Ledger.direction(10_000, 5_000, null, 9_000))

    // The receipts in the owner's screenshot: card texts with no word for which way the money went.
    private val card =
        listOf(
            LedgerEntry(120_500, null, null, 2_364_570),
            LedgerEntry(33_400, null, null, 2_331_170),
            LedgerEntry(85_000, MoneyDirection.Out, null, 2_246_170),
            LedgerEntry(66_850, null, null, 2_179_320),
        )

    @Test
    fun cardTexts_readAsSpending_fromTheBalanceBeforeThem() {
        val reading = Ledger.read(card)
        assertEquals(listOf(null, MoneyDirection.Out, MoneyDirection.Out, MoneyDirection.Out), reading.directions)
        assertEquals(3, reading.checked)
        assertTrue(reading.gaps.isEmpty())
    }

    @Test
    fun aJumpNoTextExplains_isAGap() {
        val reading = Ledger.read(card + LedgerEntry(150_000, MoneyDirection.Out, null, 1_900_000))
        val gap = reading.gaps.single()
        assertEquals(4, gap.index)
        assertEquals(2_179_320L, gap.fromMinor)
        assertEquals(129_320L, gap.missingMinor)
    }

    @Test
    fun aSmallUnnamedFee_isNoGap() {
        val reading = Ledger.read(listOf(LedgerEntry(null, null, null, 100_000), LedgerEntry(50_000, MoneyDirection.Out, null, 49_000)))
        assertTrue(reading.gaps.isEmpty())
        assertEquals(1, reading.checked)
    }

    @Test
    fun anotherAccount_startsItsOwnRun() {
        val reading =
            Ledger.read(listOf(LedgerEntry(null, null, null, 100_000, "1234"), LedgerEntry(5_000, null, null, 30_000, "5678")))
        assertNull(reading.directions[1])
        assertTrue(reading.gaps.isEmpty())
    }

    @Test
    fun aTextWithoutABalance_carriesTheRunOn() {
        val reading =
            Ledger.read(
                listOf(
                    LedgerEntry(null, null, null, 100_000),
                    LedgerEntry(20_000, MoneyDirection.Out, null, null),
                    LedgerEntry(10_000, null, null, 70_000),
                ),
            )
        assertEquals(MoneyDirection.Out, reading.directions[2])
        assertEquals(1, reading.checked)
    }
}
