package io.github.saif64.bubble.inbox

import android.content.res.Resources
import io.github.saif64.bubble.R
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.data.Repeat
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.maybe
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.schedule.scheduleLabel
import io.github.saif64.bubble.schedule.scheduleWords
import io.github.saif64.bubble.smart.CodePurpose
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.UpcomingKind
import io.github.saif64.bubble.smart.mobileIn

/** What the inbox shows, as `rust/src/app/inbox/data.rs` reads it. */
internal fun InboxUiState.packed(
    res: Resources,
    /** Hiding was asked for on a phone without a lock: the sheet about that is open. */
    asking: Boolean = false,
): Record {
    val tabbed = !selecting && filter == Filters.ALL && home != null
    return record(
        loading,
        selecting,
        filter,
        res.getString(if (filter == Filters.ALL) R.string.inbox_title else Filters.label(filter)),
        filterOpen,
        if (filterOpen) filters.map { record(it.key, res.getString(Filters.label(it.key)), it.count) } else emptyList(),
        swipeRight.ordinal,
        swipeLeft.ordinal,
        selected.toList(),
        deleting.size,
        moving.isNotEmpty(),
        undo,
        cleaned,
        cleanUp[SmartCategory.Promos] ?: 0,
        cleanUp[SmartCategory.Codes] ?: 0,
        cleaning,
        filters.find { it.key == Filters.HIDDEN }?.count,
        maybe(menu?.let { record(it.item.packed(), it.pinned) }),
        maybe(
            ticket?.let {
                record(it.id, it.threadId, it.sender, it.code, it.remainingMs, it.copied, it.purpose?.let { p -> purposeText(res, p) })
            },
        ),
        maybe(parcel?.let { record(it.lines.map { line -> line.text }, it.code) }),
        maybe(
            home
                ?.tabs
                ?.widgets
                ?.bill
                ?.let { record(billLine(res, it.item.snippet), bill?.amount) },
        ),
        balances.map { record(it.threadId, it.sender, it.detail, it.amount) },
        questions.map { record(it.threadId, it.name, it.photoUri, it.question, it.time, it.date) },
        comingUp.map { it.packed(res) },
        // The tabs have their own rows.
        if (tabbed) emptyList() else conversations.map { it.packed() },
        maybe(home?.takeIf { tabbed }?.packed(res)),
        asking,
    )
}

private fun InboxUiState.billLine(
    res: Resources,
    snippet: String,
): String {
    val amount = bill?.amount
    val due = bill?.due
    return when {
        amount != null && due != null -> res.getString(R.string.bill_amount_due, amount, due)
        amount != null -> amount
        due != null -> res.getString(R.string.bill_due, due)
        else -> snippet
    }
}

private fun ConversationItem.packed(): Record = record(threadId, title, snippet, time, unread, photoUri, muted, draft, failed)

private fun HomeRow.packed(): Record = record(item.packed(), amount, incoming)

private fun Home.packed(res: Resources): Record =
    record(
        date,
        stack.map {
            val kind = it.category.takeIf { c -> c != SmartCategory.People.name }?.let { c -> res.getString(Filters.label(c)) }
            val call = if (it.category == SmartCategory.Deliveries.name) mobileIn(it.item.snippet) else null
            record(it.item.packed(), it.count, kind, call)
        },
        tabs.pinned.map { it.packed() },
        InboxTab.entries.map { tab ->
            tabs.groups[tab].orEmpty().map { group ->
                record(res.getString(group.title), group.rows.map { it.packed() }, group.count, group.seeAll, group.unread)
            }
        },
        InboxTab.entries.map { tabs.unread[it] ?: 0 },
        maybe(month?.let { record(it.label, it.moneyIn, it.moneyOut) }),
        maybe(tabs.widgets.delivery?.packed()),
        maybe(tabs.widgets.bill?.packed()),
        tabs.widgets.scheduled,
        other(R.string.group_offers),
        other(R.string.filter_blocked),
    )

private fun Home.other(title: Int) = tabs.groups[InboxTab.Other]?.find { it.title == title }?.count ?: 0

private fun ComingUpRow.packed(res: Resources): Record =
    record(
        messageIds.first(),
        threadId,
        sender,
        weekday,
        date,
        days,
        detail(res),
        remindOf != null || reminder != null,
        reminder != null,
        // The bill widget leaves out what is listed here.
        if (kind == UpcomingKind.Due) amount.orEmpty() else null,
    )

/**
 * "Due in 4 days · ৳2,340", and when its reminder rings: "… · Reminder Wed 9:00 AM". The amount is here rather than
 * beside the name, so a long name keeps its room.
 */
private fun ComingUpRow.detail(res: Resources): String {
    val words = scheduleWords(res, lowercase = true)
    val day =
        when (days) {
            0 -> words.today
            1 -> words.tomorrow
            else -> res.getQuantityString(R.plurals.coming_up_days, days, days)
        }
    val line =
        when (kind) {
            UpcomingKind.Due -> R.string.coming_up_due
            UpcomingKind.Ends -> R.string.coming_up_ends
            UpcomingKind.Trip -> R.string.coming_up_trip
        }
    val rings = reminder?.let { res.getString(R.string.coming_up_reminder, scheduleLabel(it, Repeat.None, words)) }
    return listOfNotNull(res.getString(line, day), amount, rings).joinToString(" · ")
}

/** "৳25,000 to Daraz", or the amount alone. */
internal fun purposeText(
    res: Resources,
    purpose: CodePurpose,
): String {
    val amount = taka(purpose.amountMinor)
    return purpose.party?.let { res.getString(R.string.code_purpose, amount, it) } ?: amount
}

/** What was tapped in the inbox, by its place in `Said` in `rust/src/app/inbox/mod.rs`. */
internal fun inboxEvent(
    what: Int,
    with: Answer,
    state: InboxUiState,
): InboxEvent? {
    fun thread() = with.long() ?: 0
    return when (what) {
        0 -> InboxEvent.Open(thread())
        1 -> InboxEvent.NewMessage
        2 -> InboxEvent.Search
        3 -> InboxEvent.Filter
        4 -> InboxEvent.Edit
        5 -> InboxEvent.Done
        6 -> InboxEvent.SelectAll
        7 -> InboxEvent.ToggleSelect(thread())
        8 -> InboxEvent.LongPress(thread())
        9 -> InboxEvent.Swipe(thread(), with.flag())
        10 -> InboxEvent.Read
        11 -> InboxEvent.Pin
        12 -> InboxEvent.Mute
        13 -> InboxEvent.Delete
        14 -> InboxEvent.ConfirmDelete
        15 -> InboxEvent.Dismiss
        16 -> InboxEvent.Settings
        17 -> InboxEvent.PickFilter(with.text().orEmpty())
        18 -> InboxEvent.CloseFilter
        19 -> InboxEvent.OpenPage(listOf(Route.Fees, Route.PaidServices, Route.MoneyFile)[with.int() ?: 0])
        20 -> InboxEvent.CopyCode(thread(), with.text().orEmpty())
        21 -> InboxEvent.DeleteCode(thread())
        22 -> InboxEvent.UndoDelete
        23 -> InboxEvent.AskCleanUp
        24 -> InboxEvent.CleanUp(listOf(SmartCategory.Promos, SmartCategory.Codes).filter { with.flag() }.toSet())
        25 -> question(thread(), thread(), state)?.let(InboxEvent::ReplyDone)
        26 -> thread().let { id -> state.comingUp.find { it.messageIds.first() == id } }?.let(InboxEvent::ToggleReminder)
        27 -> InboxEvent.Call(with.text().orEmpty())
        28 -> InboxEvent.AskMove(thread().takeIf { it >= 0 })
        29 -> InboxEvent.Move(MOVE_TO[with.int() ?: 0])
        30 -> InboxEvent.Menu(thread())
        31 -> InboxEvent.CloseMenu
        32 -> InboxEvent.Act(thread(), SwipeAction.entries[with.int() ?: 0])
        33 -> InboxEvent.Hide(thread())
        34 -> InboxEvent.MarkRead(with.list { long() ?: 0 })
        else -> null
    }
}

private fun question(
    thread: Long,
    date: Long,
    state: InboxUiState,
) = state.questions.find { it.threadId == thread && it.date == date }

/** The tabs a sender can be moved to, as the sheet lists them. */
internal val MOVE_TO = listOf(SmartCategory.People, SmartCategory.Money, SmartCategory.Deliveries, SmartCategory.Updates)
