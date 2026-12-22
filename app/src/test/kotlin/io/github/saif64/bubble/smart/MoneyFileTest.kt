package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** The CSV other apps read. Names, numbers and amounts are made up. */
class MoneyFileTest {
    private val dhaka = ZoneId.of("Asia/Dhaka")

    private fun row(
        from: String = "bKash",
        party: String? = null,
        incoming: Boolean = true,
        amountMinor: Long = 250_000,
    ) = MoneyFileRow(
        date = ZonedDateTime.of(2026, 12, 22, 0, 5, 0, 0, dhaka).toInstant().toEpochMilli(),
        from = from,
        what = "Cash In",
        amountMinor = amountMinor,
        incoming = incoming,
        feeMinor = 0,
        balanceMinor = 1_421_040,
        party = party,
        trxId = "BFK7Q2XW1P",
    )

    private fun lines(vararg rows: MoneyFileRow) = MoneyFile.csv(rows.toList(), dhaka).split("\r\n")

    @Test
    fun plainNumbers_inTheirColumns_withMarkAndLineEnds() {
        val csv = MoneyFile.csv(listOf(row(party = "01712XXX512"), row(incoming = false, amountMinor = 10_000_005)), dhaka)
        assertEquals(
            "\uFEFFDate,Time,From,What,In,Out,Fee,Balance,With,TrxID\r\n" +
                "2026-12-22,00:05,bKash,Cash In,2500.00,,0.00,14210.40,01712XXX512,BFK7Q2XW1P\r\n" +
                "2026-12-22,00:05,bKash,Cash In,,100000.05,0.00,14210.40,,BFK7Q2XW1P\r\n",
            csv,
        )
        assertEquals(listOf(0xEF, 0xBB, 0xBF), csv.toByteArray().take(3).map { it.toInt() and 0xFF })
    }

    @Test
    fun commasQuotesAndNewLines_areQuoted_andBanglaIsKept() {
        assertEquals("2026-12-22,00:05,\"Rahim, \"\"Bhai\"\"\",Cash In", lines(row("Rahim, \"Bhai\""))[1].substringBefore(",2500.00"))
        assertEquals("2026-12-22,00:05,\"a\nb\",Cash In", lines(row("a\nb"))[1].substringBefore(",2500.00"))
        assertEquals("2026-12-22,00:05,সোনালী ব্যাংক,Cash In", lines(row("সোনালী ব্যাংক"))[1].substringBefore(",2500.00"))
    }

    @Test
    fun noCellRunsAsAFormula() {
        listOf("=1+1", "+8801711000000", "-2", "@SUM(A1)", "\tx").forEach {
            assertEquals("2026-12-22,00:05,'$it,Cash In", lines(row(it))[1].substringBefore(",2500.00"))
        }
        assertEquals(
            "\"'=HYPERLINK(\"\"http://x\"\",\"\"y\"\")\"",
            lines(row(party = "=HYPERLINK(\"http://x\",\"y\")"))[1].substringAfter("14210.40,").substringBefore(",BFK"),
        )
        assertEquals("2026-12-22,00:05,\"'\rx\",Cash In", lines(row("\rx"))[1].substringBefore(",2500.00"))
    }

    @Test
    fun quickRanges_areWholeMonthsAndYears() {
        fun ranges(today: String) = MoneyFile.quickRanges(LocalDate.parse(today)).map { (from, to) -> "$from $to" }
        assertEquals(
            listOf("2026-03-01 2026-03-31", "2026-02-01 2026-02-28", "2026-01-01 2026-03-31", "2025-01-01 2025-12-31"),
            ranges("2026-03-31"),
        )
        assertEquals("2026-12-01 2026-12-31", ranges("2027-01-01")[1])
        assertEquals("bubble-money-2026-01-01-to-2026-12-22.csv", MoneyFile.name(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 22)))
    }
}
