package io.github.saif64.bubble.smartinbox

import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.maybe
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.smart.ChargePeriod
import io.github.saif64.bubble.smart.FeeKind

/** One card of Codes. [faded] once it's older than the deletion window. */
data class CodeCard(
    val threadId: Long,
    val id: Long,
    val code: String,
    /** "16216 · Login code · 8:30 AM". */
    val detail: String,
    val faded: Boolean = false,
)

/** One money text: "Cash In", "+৳2,500", "bKash · Today 9:12". */
data class MoneyRow(
    val threadId: Long,
    val id: Long,
    val title: String,
    val amount: String,
    val incoming: Boolean,
    val sender: String,
    val detail: String,
)

/** Money's month card: "December so far", money in and out, and the share that came in. */
data class MoneyMonth(
    val label: String = "",
    val moneyIn: String = "৳0",
    val moneyOut: String = "৳0",
    val inShare: Float = 0f,
)

/** The fees of one calendar year (v2.8), already formatted for display. */
data class FeesYear(
    val year: String,
    val total: String,
    /** Each kind with its sum; kinds without a fee aren't listed. */
    val kinds: List<Pair<FeeKind, String>>,
    /** The texts the fees were read from, newest first. */
    val rows: List<MoneyRow>,
)

/** What to send, and where, to stop a service. */
data class StopText(
    val number: String,
    val text: String,
)

/** One service that charges (v2.8), already formatted for display. */
data class PaidServiceRow(
    val threadId: Long,
    val id: Long,
    val sender: String,
    /** The service, or the sender when the text names none. */
    val name: String,
    val cost: String?,
    val period: ChargePeriod?,
    /** When its newest text came. */
    val date: String,
    /** Null when the text gives no safe way to stop it by SMS. */
    val stop: StopText?,
)

// How they are sent, as the pages of `rust/src/app/smart.rs` read them.

/** [hours] is after how many hours codes delete themselves, 0 for never. */
internal fun codesRecord(
    cards: List<CodeCard>,
    hours: Int,
): Record = record(cards.map { record(it.threadId, it.id, spacedCode(it.code), it.detail, it.faded) }, hours)

internal fun moneyRecord(
    month: MoneyMonth,
    rows: List<MoneyRow>,
): Record = record(month.label, month.moneyIn, month.moneyOut, (month.inShare * 1000).toInt(), rows.map { it.packed() })

private fun MoneyRow.packed() = record(threadId, id, title, amount, incoming, sender, detail)

internal fun FeesYear?.packed(): Record =
    record(maybe(this?.let { record(year, total, kinds.map { (kind, sum) -> record(kind.ordinal, sum) }, rows.map { it.packed() }) }))

internal fun List<PaidServiceRow>?.packed(): Record =
    record(
        maybe(
            this?.let { all ->
                record(all.map { record(it.threadId, it.id, it.sender, it.name, it.cost, it.period?.ordinal, it.date, it.stop != null) })
            },
        ),
    )
