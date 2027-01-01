package io.github.saif64.bubble.smartinbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ContactLookup
import io.github.saif64.bubble.data.FeeText
import io.github.saif64.bubble.data.MoneyTotals
import io.github.saif64.bubble.data.SettingsRepository
import io.github.saif64.bubble.data.SmartMessage
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.design.chatStamp
import io.github.saif64.bubble.design.listTime
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.smart.FeeKind
import io.github.saif64.bubble.smart.MoneyDirection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Words the lists need from resources, resolved by the screen. */
data class SmartWords(
    val today: String,
    val yesterday: String,
    val received: String,
    val paid: String,
    /** For a money text that says neither. */
    val notice: String,
    /** "December so far" for a month name. */
    val monthSoFar: (String) -> String,
    val monthName: (Long) -> String,
)

/** Screens 7 and 8, codes and money, and this year's fees, read from what the indexer filed. */
class SmartListsViewModel(
    smart: SmartRepository,
    settings: SettingsRepository,
    private val contacts: ContactLookup,
    private val words: SmartWords,
    io: CoroutineDispatcher,
) : ViewModel() {
    val settings: StateFlow<AppSettings> =
        settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, settings.latest.value ?: AppSettings())

    /** Null until read, so the page never says "none" too early. */
    val codes: StateFlow<List<CodeCard>?> =
        combine(smart.codes(), settings.settings) { list, s ->
            val now = System.currentTimeMillis()
            list.mapNotNull { card(it, s, now) }
        }.flowOn(io).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val money: StateFlow<Pair<MoneyMonth, List<MoneyRow>>> =
        combine(smart.money(), smart.thisMonth()) { list, totals -> month(totals) to list.map(::row) }
            .flowOn(io)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoneyMonth() to emptyList())

    /** Null until read, so the page never says "none" too early. */
    val fees: StateFlow<FeesYear?> =
        smart
            .feesThisYear()
            .map(::year)
            .flowOn(io)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun sender(address: String) = contacts.find(address).name ?: address

    private fun card(
        s: SmartMessage,
        settings: AppSettings,
        now: Long,
    ): CodeCard? {
        val code = s.meta.code ?: return null
        val m = s.message
        val detail =
            listOfNotNull(
                sender(m.address),
                codeKind(m.body),
                listTime(m.date, now, yesterday = words.yesterday),
            ).joinToString(" · ")
        val faded = settings.codeHours > 0 && now - m.date > settings.codeHours * HOUR_MS
        return CodeCard(m.threadId, m.id, code, detail, faded)
    }

    private fun row(s: SmartMessage): MoneyRow {
        val m = s.message
        val incoming = s.meta.direction == MoneyDirection.In.name
        val who = sender(m.address)
        val amount = signedTaka(s.meta.amountMinor, s.meta.direction)
        val now = System.currentTimeMillis()
        val time =
            if (sameDay(
                    m.date,
                    now,
                )
            ) {
                chatStamp(m.date, now, today = words.today)
            } else {
                listTime(m.date, now, yesterday = words.yesterday)
            }
        return MoneyRow(
            m.threadId,
            m.id,
            moneyKind(m.body) ?: when (s.meta.direction) {
                MoneyDirection.In.name -> words.received
                MoneyDirection.Out.name -> words.paid
                else -> words.notice
            },
            amount,
            incoming,
            who,
            "$who · $time",
        )
    }

    private fun year(texts: List<FeeText>): FeesYear {
        val all = texts.flatMap { it.fees }

        fun sum(kind: FeeKind) = all.filter { it.kind == kind }.sumOf { it.amountMinor }
        return FeesYear(
            year = LocalDate.now().year.toString(),
            total = taka(all.sumOf { it.amountMinor }),
            kinds =
                FeeKind.entries
                    .map { it to sum(it) }
                    .filter { it.second > 0 }
                    .map { (kind, minor) -> kind to taka(minor) },
            rows =
                texts.map { (m, fees) ->
                    val who = sender(m.address)
                    val amount = taka(fees.sumOf { it.amountMinor })
                    MoneyRow(m.threadId, m.id, who, amount, false, who, listTime(m.date, yesterday = words.yesterday))
                },
        )
    }

    /** This calendar month's money in and out (spec screen 8's card). */
    private fun month(totals: MoneyTotals): MoneyMonth {
        val (moneyIn, moneyOut) = totals
        val share = if (moneyIn + moneyOut == 0L) 0f else moneyIn.toFloat() / (moneyIn + moneyOut)
        return MoneyMonth(words.monthSoFar(words.monthName(System.currentTimeMillis())), taka(moneyIn), taka(moneyOut), share)
    }

    private fun sameDay(
        a: Long,
        b: Long,
    ): Boolean {
        val zone = ZoneId.systemDefault()
        return Instant.ofEpochMilli(a).atZone(zone).toLocalDate() == Instant.ofEpochMilli(b).atZone(zone).toLocalDate()
    }

    private companion object {
        const val HOUR_MS = 60 * 60 * 1000L
    }
}
