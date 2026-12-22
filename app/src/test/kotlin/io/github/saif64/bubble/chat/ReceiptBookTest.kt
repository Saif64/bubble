package io.github.saif64.bubble.chat

import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.data.MessageStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

class ReceiptBookTest {
    private val zone = ZoneId.of("Asia/Dhaka")
    private val now = at(22, 14)

    private fun at(
        day: Int,
        hour: Int,
    ) = LocalDateTime
        .of(2026, 12, day, hour, 0)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    private fun text(
        id: Long,
        date: Long,
        body: String,
    ) = Message(id, 1, "BRAC BANK", body, date, date, false, MessageStatus.Received, 0)

    private val texts =
        listOf(
            text(1, at(19, 13), "Dear Cardmember, BDT 1,205.00 used at FOODPANDA BANGLADESH. Balance BDT 23,645.70"),
            text(2, at(19, 22), "Dear Cardmember, BDT 334.00 used at FOODPANDA BANGLADESH. Balance BDT 23,311.70"),
            text(3, at(20, 10), "Tk 850.00 transferred from your A/C. Balance BDT 22,461.70"),
            text(4, at(21, 22), "Dear Cardmember, BDT 1,044.00 used at FOODPANDA BANGLADESH. Balance BDT 21,417.70"),
            text(5, at(21, 23), "Dear Cardmember, BDT 300.00 used at AMANA FUNVILLE LTD DHAKA. Balance BDT 21,117.70"),
            text(6, at(22, 9), "Your account has been credited with BDT 5,000.00. Balance BDT 26,117.70"),
        )

    private val items = ReceiptBook.items(texts, now, zone = zone, locale = Locale.US)

    @Test
    fun cardTexts_areSpending_withTidyNames_newestFirst() {
        assertEquals(listOf(6L, 5L, 4L, 3L, 2L, 1L), items.map { it.id })
        val foodpanda = items.single { it.id == 4L }
        assertEquals(false, foodpanda.incoming)
        assertEquals("−৳1,044", foodpanda.amount)
        assertEquals("Foodpanda", foodpanda.name)
        assertEquals("Yesterday", foodpanda.day)
        assertTrue(foodpanda.addsUp)
        assertEquals("Amana Funville", items.single { it.id == 5L }.name)
        assertEquals("Saturday", items.single { it.id == 2L }.day)
    }

    @Test
    fun theOldestText_hasNoBalanceBeforeIt_soItsWayIsUnknown() = assertNull(items.last().incoming)

    @Test
    fun theSummary_putsTheBalanceFirst_andGroupsSpendingByShop() {
        val money = ReceiptBook.summary(items, now, zone = zone)
        assertEquals(2_611_770L, money.balanceMinor)
        assertEquals(5, money.checked)
        assertTrue(money.gaps.isEmpty())
        assertEquals(33_400L + 85_000 + 104_400 + 30_000, money.monthOutMinor)
        assertEquals(500_000L, money.monthInMinor)
        assertEquals("Foodpanda", money.places.first().name)
        assertEquals(2, money.places.first().count)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), money.trail.map { it.id })
        assertNull(money.lastMonthOutMinor)
    }

    @Test
    fun aJump_isAGapUntilTheUserKnowsIt() {
        val jumped = texts + text(7, at(22, 12), "Your account has been debited with BDT 100.00. Balance BDT 20,000.00")
        val withGap = ReceiptBook.items(jumped, now, zone = zone, locale = Locale.US)
        val gap = ReceiptBook.summary(withGap, now, zone = zone).gaps.single()
        assertEquals(7L, gap.id)
        assertEquals(2_611_770L, gap.fromMinor)
        assertEquals(2_611_770L - 10_000 - 2_000_000, gap.missingMinor)
        assertTrue(ReceiptBook.summary(withGap, now, knownGaps = setOf(7L), zone = zone).gaps.isEmpty())
    }

    @Test
    fun aLowBalance_isLow() {
        val money = ReceiptBook.summary(items, now, lowMinor = 3_000_000, zone = zone)
        assertTrue(money.low)
    }
}
