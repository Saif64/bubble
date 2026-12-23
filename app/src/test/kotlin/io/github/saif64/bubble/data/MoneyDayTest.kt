package io.github.saif64.bubble.data

import io.github.saif64.bubble.smart.MoneyDirection.In
import io.github.saif64.bubble.smart.MoneyDirection.Out
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Money today keeps every bank text of the day and counts both halves of the user's own transfers alike (2.9.1). */
class MoneyDayTest {
    private val minute = 60_000L

    private fun text(
        id: Long,
        from: String,
        at: Long,
        amount: Long? = null,
        direction: io.github.saif64.bubble.smart.MoneyDirection? = null,
    ) = MoneyItem(id, id + 100, from, "text $id", at * minute, amount, direction, from)

    @Test fun twoBanks_bothShow_newestFirst() {
        val day = MoneyDay.of(listOf(text(1, "bKash", 10, 120_000, In)), text(2, "CITYBANK", 30, 45_000, Out))
        assertEquals(listOf(2L, 1L), day.items.map { it.providerId })
        assertEquals(120_000, day.moneyIn)
        assertEquals(45_000, day.moneyOut)
    }

    @Test fun ownTransfer_leavesBothHalvesOutOfTheTotals_whicheverCameFirst() {
        // Out of a bank and into a wallet within ten minutes: the user's own money moving. Before 2.9.1 only the earlier
        // half was left out, so money in read ৳0 while the out half still counted.
        val bankFirst = MoneyDay.of(listOf(text(1, "CITYBANK", 10, 64_000, Out)), text(2, "bKash", 12, 64_000, In))
        val walletFirst = MoneyDay.of(listOf(text(2, "bKash", 12, 64_000, In)), text(1, "CITYBANK", 10, 64_000, Out))
        for (day in listOf(bankFirst, walletFirst)) {
            assertEquals(2, day.items.size)
            assertTrue(day.items.all { it.ownTransfer })
            assertEquals(0, day.moneyIn)
            assertEquals(0, day.moneyOut)
        }
    }

    @Test fun moneyInAndOut_fromOneDay_areBothCounted() {
        val day =
            MoneyDay.of(
                listOf(text(1, "bKash", 10, 250_000, In), text(2, "bKash", 40, 30_000, Out)),
                text(3, "CITYBANK", 90, 18_000, Out),
            )
        assertEquals(250_000, day.moneyIn)
        assertEquals(48_000, day.moneyOut)
        assertFalse(day.items.any { it.ownTransfer })
    }

    @Test fun severalTexts_fromOneBank_eachGetARow() {
        val day =
            MoneyDay.of(
                listOf(text(1, "bKash", 10, 10_000, Out), text(2, "bKash", 11, 10_000, Out)),
                text(3, "bKash", 12, 10_000, Out),
            )
        assertEquals(listOf(3L, 2L, 1L), day.items.map { it.providerId })
        assertEquals(30_000, day.moneyOut)
    }

    @Test fun twoTextsAtOnce_giveTheSameDay_inEitherOrder() {
        val a = text(1, "bKash", 20, 50_000, In)
        val b = text(2, "CITYBANK", 20, 7_000, Out)
        // Each receiver may or may not find the other already filed; the last card posted has both either way.
        assertEquals(MoneyDay.of(listOf(a), b), MoneyDay.of(listOf(b), a))
        assertEquals(MoneyDay.of(listOf(a, b), b), MoneyDay.of(listOf(b), a))
        assertEquals(2, MoneyDay.of(listOf(a), b).items.size)
    }

    @Test fun aTextWithNoAmount_stillGetsItsRow() {
        val day = MoneyDay.of(listOf(text(1, "EBL", 10)), text(2, "bKash", 20, 9_000, In))
        assertEquals(listOf(2L, 1L), day.items.map { it.providerId })
        assertEquals(9_000, day.moneyIn)
        assertEquals(0, day.moneyOut)
    }
}
