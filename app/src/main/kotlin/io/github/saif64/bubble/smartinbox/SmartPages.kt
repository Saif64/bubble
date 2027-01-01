package io.github.saif64.bubble.smartinbox

import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import io.github.saif64.bubble.R
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.inbox.InboxEvent
import io.github.saif64.bubble.inboxModel
import io.github.saif64.bubble.notify.copyText
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.schedule.pickDate
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Screens
import io.github.saif64.bubble.smart.MoneyFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the pages of codes and money have in common; what they look like is `rust/src/app/smart.rs`. */
internal abstract class SmartPage(
    screens: Screens,
    route: Route,
    kind: Kind,
) : Page(screens, route, kind) {
    /** As `Said` in `rust/src/app/smart.rs`. */
    override fun said(
        what: Int,
        with: Answer,
    ) {
        when (what) {
            0 -> back()

            // The filter button goes back to the inbox with its menu open.
            1 -> back().also { activity.inboxModel(graph).onEvent(InboxEvent.Filter) }

            2 -> with.long()?.let { open(Route.Chat(graph.conversations.primary(it))) }

            else -> on(what, with)
        }
    }

    /** What only this page has. */
    protected open fun on(
        what: Int,
        with: Answer,
    ) = Unit

    protected fun lists(): SmartListsViewModel {
        val res = activity.applicationContext.resources
        val month = { at: Long ->
            Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMMM", Locale.getDefault()))
        }
        val words =
            SmartWords(
                today = res.getString(R.string.time_today),
                yesterday = res.getString(R.string.time_yesterday),
                received = res.getString(R.string.money_received),
                paid = res.getString(R.string.money_paid),
                notice = res.getString(R.string.money_notice),
                monthSoFar = { res.getString(R.string.money_month, it) },
                monthName = month,
            )
        return model(keep = true) { SmartListsViewModel(graph.smart, graph.settings, graph.contacts, words, graph.io) }
    }
}

/** Every code. Copy puts one on the clipboard as ASCII digits, marked sensitive. */
internal class CodesPage(
    screens: Screens,
) : SmartPage(screens, Route.Codes, Kind.Codes) {
    private val lists = lists()

    override fun start() {
        show(combine(lists.codes.filterNotNull(), lists.settings, ::Pair)) { (cards, settings) -> codesRecord(cards, settings.codeHours) }
    }

    override fun on(
        what: Int,
        with: Answer,
    ) {
        if (what != COPY) return
        val card = with.long().let { id -> lists.codes.value?.find { it.id == id } } ?: return
        copyText(activity, activity.getString(R.string.notify_code_label), card.code, sensitive = true)
    }
}

internal class MoneyPage(
    screens: Screens,
) : SmartPage(screens, Route.Money, Kind.Money) {
    private val lists = lists()

    override fun start() {
        show(lists.money) { (month, rows) -> moneyRecord(month, rows) }
    }
}

/** What banks and wallets took this year, from the card at the end of Money (v2.8). */
internal class FeesPage(
    screens: Screens,
) : SmartPage(screens, Route.Fees, Kind.Fees) {
    private val lists = lists()

    override fun start() {
        show(lists.fees) { it.packed() }
    }
}

/** The services that charge, from the same card (v2.8). Stop only fills in a message: the user sends it. */
internal class PaidServicesPage(
    screens: Screens,
) : SmartPage(screens, Route.PaidServices, Kind.PaidServices) {
    private val model =
        model {
            PaidServicesViewModel(
                graph.messages,
                graph.hidden,
                graph.blocks,
                graph.contacts,
                activity.getString(R.string.time_yesterday),
                graph.io,
                graph::paidServices,
            )
        }

    override fun start() {
        show(model.rows) { it.packed() }
    }

    override fun on(
        what: Int,
        with: Answer,
    ) {
        if (what != STOP) return
        val stop = with.long().let { id -> model.rows.value?.find { it.id == id } }?.stop ?: return
        open(Route.NewMessage(listOf(stop.number), stop.text))
    }
}

/** Which money texts go into the file (v2.8): a [quick] choice, or any two days. */
internal data class FileDays(
    val from: LocalDate,
    val to: LocalDate,
    /** The quick choice that was tapped: in January this month and this year are the same days. */
    val quick: Int = 0,
)

/** [count] is how many texts that is, null until they are read. */
internal fun FileDays.packed(
    count: Int?,
    today: LocalDate = LocalDate.now(),
    locale: Locale = Locale.getDefault(),
): Record {
    val day = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    val same =
        MoneyFile
            .quickRanges(today)
            .withIndex()
            .filter { it.value == from to to }
            .map { it.index }
    return record(if (quick in same) quick else same.firstOrNull(), from.format(day), to.format(day), count)
}

/** The money texts as a file, from the same card (v2.8). Android's own picker decides where it goes. */
internal class MoneyFilePage(
    screens: Screens,
) : SmartPage(screens, Route.MoneyFile, Kind.MoneyFile) {
    private val model = model { MoneyFileViewModel(graph.smart, graph.contacts, activity.applicationContext.contentResolver, graph.io) }
    private val days = MutableStateFlow(kept?.let(::daysOf) ?: quick(0))

    // Made before the picker is opened, and there again even if Android closes Bubble behind it.
    private val file =
        launcher("file", ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            val app = activity.applicationContext
            val (from, to) = days.value
            if (uri != null) {
                model.save(uri, from, to) { saved ->
                    Toast.makeText(app, if (saved) R.string.file_saved else R.string.file_not_saved, Toast.LENGTH_LONG).show()
                }
            }
        }

    override fun start() {
        show(combine(model.days, days, ::Pair)) { (read, chosen) ->
            chosen.packed(read?.count { it in chosen.from..chosen.to }, locale = activity.resources.configuration.locales[0])
        }
    }

    override fun on(
        what: Int,
        with: Answer,
    ) {
        val (from, to) = days.value
        when (what) {
            QUICK -> days.value = quick(with.int() ?: 0)
            FROM -> pickDate(activity, from, last = to) { days.value = days.value.copy(from = minOf(it, to)) }
            TO -> pickDate(activity, to, first = from) { days.value = days.value.copy(to = maxOf(it, from)) }
            SAVE -> file.launch(MoneyFile.name(from, to))
        }
    }

    override fun save() =
        days.value.run {
            Bundle().also {
                it.putLong(KEY_FROM, from.toEpochDay())
                it.putLong(KEY_TO, to.toEpochDay())
                it.putInt(KEY_QUICK, quick)
            }
        }

    private fun daysOf(kept: Bundle) =
        FileDays(LocalDate.ofEpochDay(kept.getLong(KEY_FROM)), LocalDate.ofEpochDay(kept.getLong(KEY_TO)), kept.getInt(KEY_QUICK))

    private fun quick(which: Int) = MoneyFile.quickRanges(LocalDate.now())[which].let { (from, to) -> FileDays(from, to, which) }

    private companion object {
        const val KEY_FROM = "from"
        const val KEY_TO = "to"
        const val KEY_QUICK = "quick"
    }
}

private const val COPY = 3
private const val STOP = 4
private const val QUICK = 5
private const val FROM = 6
private const val TO = 7
private const val SAVE = 8
