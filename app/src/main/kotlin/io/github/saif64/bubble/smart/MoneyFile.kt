package io.github.saif64.bubble.smart

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One money text as a line of the file. */
data class MoneyFileRow(
    val date: Long,
    val from: String,
    /** "Cash In", when the text says. */
    val what: String?,
    val amountMinor: Long,
    val incoming: Boolean,
    val feeMinor: Long?,
    val balanceMinor: Long?,
    val party: String?,
    val trxId: String?,
)

/** The money texts as a spreadsheet (v2.8): a CSV that Excel, Sheets and LibreOffice open. */
object MoneyFile {
    private val header = listOf("Date", "Time", "From", "What", "In", "Out", "Fee", "Balance", "With", "TrxID")

    // Without it Excel reads Bangla as Windows-1252.
    private const val BYTE_ORDER_MARK = "\uFEFF"

    // Excel runs a cell that starts with one of these, and anyone can text a "name" that does.
    private const val STARTS_A_FORMULA = "=+-@\t\r"

    /** This month and last, this year and last: the first and last day of each, up to [today]. */
    fun quickRanges(today: LocalDate): List<Pair<LocalDate, LocalDate>> {
        val month = today.withDayOfMonth(1)
        val year = today.withDayOfYear(1)
        return listOf(
            month to today,
            month.minusMonths(1) to month.minusDays(1),
            year to today,
            year.minusYears(1) to year.minusDays(1),
        )
    }

    fun name(
        from: LocalDate,
        to: LocalDate,
    ) = "bubble-money-$from-to-$to.csv"

    /** The file's text (RFC 4180): [rows] in their order, with dates and times as they were in [zone]. */
    fun csv(
        rows: List<MoneyFileRow>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String =
        (listOf(header) + rows.map { cells(it, zone) })
            .joinToString("", prefix = BYTE_ORDER_MARK) { line -> line.joinToString(",", postfix = "\r\n", transform = ::cell) }

    private fun cells(
        row: MoneyFileRow,
        zone: ZoneId,
    ): List<String> {
        val at = Instant.ofEpochMilli(row.date).atZone(zone)
        return listOf(
            at.toLocalDate().toString(),
            at.format(clock),
            row.from,
            row.what.orEmpty(),
            if (row.incoming) plain(row.amountMinor) else "",
            if (row.incoming) "" else plain(row.amountMinor),
            plain(row.feeMinor),
            plain(row.balanceMinor),
            row.party.orEmpty(),
            row.trxId.orEmpty(),
        )
    }

    private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    /** 250000 → "2500.00": no comma and no sign, so a spreadsheet can add it up. */
    private fun plain(minor: Long?): String = minor?.let { "${it / 100}.${(it % 100).toString().padStart(2, '0')}" }.orEmpty()

    private fun cell(text: String): String {
        val safe = if (text.isNotEmpty() && text[0] in STARTS_A_FORMULA) "'$text" else text
        return if (safe.any { it in "\",\r\n" }) "\"${safe.replace("\"", "\"\"")}\"" else safe
    }
}
