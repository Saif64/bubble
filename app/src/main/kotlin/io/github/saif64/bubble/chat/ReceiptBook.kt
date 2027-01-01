package io.github.saif64.bubble.chat

import io.github.saif64.bubble.data.DEFAULT_LOW_BALANCE
import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.design.chatStamp
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.smart.Balances
import io.github.saif64.bubble.smart.ComingUp
import io.github.saif64.bubble.smart.Ledger
import io.github.saif64.bubble.smart.LedgerEntry
import io.github.saif64.bubble.smart.Merchants
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.ReceiptParser
import io.github.saif64.bubble.smart.UpcomingKind
import io.github.saif64.bubble.smart.normalizeDigits
import io.github.saif64.bubble.smartinbox.moneyKind
import io.github.saif64.bubble.smartinbox.signedTaka
import kotlinx.coroutines.flow.filter
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** A balance on the trail: when the text came, what it said. */
data class BalancePoint(
    /** The text that said it. */
    val id: Long,
    val date: Long,
    val minor: Long,
)

/** A balance that didn't follow from the one before (v2.7): a text may be missing. [id] is the text after the jump. */
data class BalanceGap(
    val id: Long,
    val day: String,
    val fromMinor: Long,
    val toMinor: Long,
    /** What left with no text; negative when it came in with none. */
    val missingMinor: Long,
)

/** Where a sender's money went this month: one shop, or one kind of payment. */
data class Place(
    val name: String,
    val count: Int,
    val totalMinor: Long,
    /** By the same day last month; null when the texts don't go back that far. */
    val lastMonthMinor: Long?,
)

/** What a money sender's receipts add up to (v2.7). Worked out off the main thread, from texts already on the phone. */
data class MoneySummary(
    val balanceMinor: Long? = null,
    /** Balances oldest first. */
    val trail: List<BalancePoint> = emptyList(),
    /** How many balances followed exactly from the one before. */
    val checked: Int = 0,
    /** Jumps the user hasn't said they know about, newest first. */
    val gaps: List<BalanceGap> = emptyList(),
    val lowMinor: Long = DEFAULT_LOW_BALANCE,
    val lowAlert: Boolean = true,
    val monthOutMinor: Long = 0,
    val monthInMinor: Long = 0,
    val monthFeesMinor: Long = 0,
    /** Spent by this day last month; null when the texts don't go back that far. */
    val lastMonthOutMinor: Long? = null,
    /** Biggest first. */
    val places: List<Place> = emptyList(),
) {
    val low: Boolean get() = balanceMinor != null && balanceMinor < lowMinor
}

/** The words receipts are labelled with; English defaults for tests. */
data class ReceiptWords(
    val today: String = "Today",
    val yesterday: String = "Yesterday",
    val other: String = "Other",
    val billDue: String = "Bill due",
    val payBy: String = "Pay by %1\$s",
)

/** Builds a money sender's receipts and their summary from its received texts (v2.7). */
object ReceiptBook {
    /** [list] is the received texts oldest first; the receipts come back newest first. */
    fun items(
        list: List<Message>,
        now: Long,
        words: ReceiptWords = ReceiptWords(),
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): List<ReceiptItem> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val parsed =
            list.map { m ->
                val text = normalizeDigits(m.body)
                Triple(m, text, ReceiptParser.parse(text))
            }
        val reading =
            Ledger.read(
                parsed.map { (_, text, r) ->
                    LedgerEntry(r.amountMinor, r.direction, r.feeMinor, r.balanceMinor, Balances.accountOf(text))
                },
            )
        val gaps = reading.gaps.associateBy { it.index }
        val clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
        return parsed
            .mapIndexed { i, (m, text, r) ->
                val direction = reading.directions[i]
                val due =
                    if (direction == null) {
                        runCatching { ComingUp.read(m.address, m.body, today) }.getOrNull()?.takeIf { it.kind == UpcomingKind.Due }
                    } else {
                        null
                    }
                val kind = if (due != null) words.billDue else moneyKind(m.body).orEmpty()
                val name = r.party?.let(Merchants::tidy).orEmpty()
                val day = dayOf(m.date, today, zone, locale, words)
                ReceiptItem(
                    id = m.id,
                    title = kind,
                    time = chatStamp(m.date, now, zone, locale, today = words.today, yesterday = words.yesterday),
                    amount = signedTaka(r.amountMinor, direction?.name),
                    incoming = direction?.let { it == MoneyDirection.In },
                    fee = r.feeMinor?.let(::taka).orEmpty(),
                    balance = r.balanceMinor?.let(::taka).orEmpty(),
                    trxId = r.trxId.orEmpty(),
                    party = r.party.orEmpty(),
                    text = m.body,
                    amountMinor = r.amountMinor,
                    balanceMinor = r.balanceMinor,
                    feeMinor = r.feeMinor,
                    date = m.date,
                    name = name,
                    place = placeOf(name, kind, words),
                    day = day,
                    clock =
                        Instant
                            .ofEpochMilli(m.date)
                            .atZone(zone)
                            .format(clock),
                    account = Balances.accountOf(text)?.let(Balances::masked).orEmpty(),
                    due = due?.let { words.payBy.format(it.day.format(DateTimeFormatter.ofPattern("d MMM", locale))) }.orEmpty(),
                    gap = gaps[i]?.let { g -> BalanceGap(m.id, day, g.fromMinor, g.toMinor, g.missingMinor) },
                    addsUp = reading.verified[i],
                )
            }.asReversed()
    }

    /** [items] newest first, as [items] gives them. */
    fun summary(
        items: List<ReceiptItem>,
        now: Long,
        lowMinor: Long = DEFAULT_LOW_BALANCE,
        lowAlert: Boolean = true,
        knownGaps: Set<Long> = emptySet(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): MoneySummary {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val month = YearMonth.from(today)
        val lastMonth = month.minusMonths(1)

        fun monthOf(r: ReceiptItem) = YearMonth.from(Instant.ofEpochMilli(r.date).atZone(zone).toLocalDate())

        fun dayOfMonth(r: ReceiptItem) = Instant.ofEpochMilli(r.date).atZone(zone).dayOfMonth
        val dated = items.filter { it.date > 0 && it.amountMinor != null }
        val thisMonth = dated.filter { monthOf(it) == month }
        // Last month up to today's date in it, so the 22nd is compared with the 22nd.
        val oldest = items.lastOrNull { it.date > 0 }?.date
        val reachesBack =
            oldest != null && oldest <=
                lastMonth
                    .atDay(1)
                    .atStartOfDay(zone)
                    .toInstant()
                    .toEpochMilli()
        val lastSoFar = dated.filter { monthOf(it) == lastMonth && dayOfMonth(it) <= today.dayOfMonth }
        val out = { r: ReceiptItem -> r.incoming == false }
        val places =
            thisMonth
                .filter(out)
                .groupBy { it.place }
                .map { (name, list) ->
                    Place(
                        name,
                        list.size,
                        list.sumOf { it.amountMinor ?: 0 },
                        if (reachesBack) lastSoFar.filter { out(it) && it.place == name }.sumOf { it.amountMinor ?: 0 } else null,
                    )
                }.sortedByDescending { it.totalMinor }
        val trail =
            items
                .filter { it.date > 0 && it.balanceMinor != null }
                .map {
                    BalancePoint(
                        it.id,
                        it.date,
                        it.balanceMinor!!,
                    )
                }.asReversed()
        return MoneySummary(
            balanceMinor = items.firstOrNull { it.balanceMinor != null }?.balanceMinor,
            trail = trail,
            checked = items.count { it.addsUp },
            gaps = items.mapNotNull { it.gap }.filter { it.id !in knownGaps },
            lowMinor = lowMinor,
            lowAlert = lowAlert,
            monthOutMinor = thisMonth.filter(out).sumOf { it.amountMinor ?: 0 },
            monthInMinor = thisMonth.filter { it.incoming == true }.sumOf { it.amountMinor ?: 0 },
            monthFeesMinor = thisMonth.sumOf { it.feeMinor ?: 0 },
            lastMonthOutMinor = if (reachesBack) lastSoFar.filter(out).sumOf { it.amountMinor ?: 0 } else null,
            places = places,
        )
    }

    /** Spending is grouped by shop when the text names one, else by what kind of payment it was. */
    private fun placeOf(
        name: String,
        kind: String,
        words: ReceiptWords,
    ) = name.takeIf { n -> n.any(Char::isLetter) && '•' !in n } ?: kind.ifEmpty { words.other }

    /** "Today", "Yesterday", "Sunday" this week, "4 December" before, with the year when it isn't this one. */
    private fun dayOf(
        millis: Long,
        today: LocalDate,
        zone: ZoneId,
        locale: Locale,
        words: ReceiptWords,
    ): String {
        val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(date, today)
        return when {
            days <= 0 -> words.today
            days == 1L -> words.yesterday
            days < 7 -> date.format(DateTimeFormatter.ofPattern("EEEE", locale))
            date.year == today.year -> date.format(DateTimeFormatter.ofPattern("d MMMM", locale))
            else -> date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale))
        }
    }
}

/** One money text as a receipt, already formatted. Empty fields are left out. */
data class ReceiptItem(
    val id: Long,
    /** "Cash In"; empty when the text doesn't say. */
    val title: String,
    val time: String,
    /** Signed; empty when no amount could be read, so the text is shown instead. */
    val amount: String,
    /** Null when neither the text nor its balance says which way the money went. */
    val incoming: Boolean?,
    val fee: String = "",
    val balance: String = "",
    val trxId: String = "",
    val party: String = "",
    val text: String,
    val amountMinor: Long? = null,
    val balanceMinor: Long? = null,
    val feeMinor: Long? = null,
    val date: Long = 0,
    /** The shop or number as people say it: "Foodpanda", "017••••512". */
    val name: String = "",
    /** What "Where it went" groups it under: the shop, or the kind of payment. */
    val place: String = "",
    /** The day it is listed under: "Yesterday", "Sunday", "4 December". */
    val day: String = "",
    val clock: String = "",
    /** "••4412" when the text names an account or card. */
    val account: String = "",
    /** "Pay by 5 Jan" for a bill still to pay. */
    val due: String = "",
    /** Set when this text's balance doesn't follow from the one before. */
    val gap: BalanceGap? = null,
    /** This text's balance followed from the one before. */
    val addsUp: Boolean = false,
)
