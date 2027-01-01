package io.github.saif64.bubble.chat

import android.content.res.Resources
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.data.Repeat
import io.github.saif64.bubble.inbox.purposeText
import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.maybe
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.schedule.SendLater
import io.github.saif64.bubble.schedule.packed
import io.github.saif64.bubble.schedule.quickTimes
import io.github.saif64.bubble.schedule.scheduleLabel
import io.github.saif64.bubble.schedule.scheduleWords
import io.github.saif64.bubble.screen.Typed
import io.github.saif64.bubble.settings.Paper
import io.github.saif64.bubble.smart.maskParty
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// What a chat shows, as `rust/src/app/chat/data.rs` and `money.rs` read it. It goes in four parts, so that typing a
// letter doesn't send the messages again.

/** What a chat shows that its ViewModel doesn't know. */
internal data class ChatLook(
    val replies: List<String> = emptyList(),
    /** The colour the user gave this person's chat. */
    val own: Int? = null,
    val paper: Paper = Paper(),
)

/** What is open over a chat. */
internal data class ChatOver(
    val menu: MessageMenu? = null,
    val deleting: Boolean = false,
    /** Hiding was asked for on a phone without a lock. */
    val asking: Boolean = false,
    val code: SentCode? = null,
    /** A message waits for the time to be reminded of it. */
    val reminding: Boolean = false,
    val later: SendLater? = null,
)

/** The bars and the message being written. */
internal fun ChatUiState.head(
    threadId: Long,
    draft: Typed.Words,
    look: ChatLook = ChatLook(),
): Record =
    record(
        0,
        threadId,
        title,
        photoUri,
        callNumber != null,
        group,
        maybe(sim?.let { record(it.slot, it.label) }),
        canSend,
        maybe(parts?.packed()),
        maybe(attachment?.packed()),
        look.replies,
        look.own,
        look.paper.packed(),
        draft.text,
        draft.version,
    )

internal fun io.github.saif64.bubble.sms.SmsParts.packed(): Record = record(used, capacity, parts)

internal fun Attachment.packed(): Record = record(uri, isImage)

internal fun rowsPart(rows: List<ChatRow>): Record = record(1, rows.map { it.packed() })

private fun ChatRow.packed(): Record =
    when (this) {
        // The id only tells the rows apart.
        is ChatRow.Stamp -> record(0, key.hashCode(), text, first)

        is ChatRow.Bubble -> packed()

        is ChatRow.Delivered -> record(2, id, simSlot)

        is ChatRow.Failed -> record(3, id)

        is ChatRow.Scheduled -> record(4, id, text, time, failed)

        is ChatRow.Info -> record(5, id, outgoing, entries.map { record(it.field.ordinal, it.value) })
    }

private fun ChatRow.Bubble.packed(): Record {
    val doing =
        when (status) {
            MessageStatus.Pending -> 1
            MessageStatus.Failed -> 2
            else -> 0
        }
    return record(
        1,
        id,
        text,
        outgoing,
        tail,
        gap,
        doing,
        reaction,
        attachments.map {
            record(
                it.uri,
                if (it.isImage) {
                    0
                } else if (it.type.contains("vcard", ignoreCase = true)) {
                    1
                } else {
                    2
                },
            )
        },
        downloadable,
        maybe(amount?.let { record(it.range.first, it.range.last + 1, it.minor) }),
        links.map { record(it.range.first, it.range.last + 1, it.target) },
        reminded,
    )
}

/** Null [receipts] for a sender whose texts aren't about money. */
internal fun moneyPart(
    receipts: List<ReceiptItem>?,
    money: MoneySummary?,
): Record = record(2, maybe(receipts?.let { all -> record(all.map { it.packed() }, maybe(money?.packed())) }))

private fun ReceiptItem.packed(): Record =
    record(
        id,
        title,
        time,
        amount,
        incoming,
        fee,
        balance,
        trxId,
        maskParty(party),
        text,
        amountMinor,
        name,
        place,
        day,
        clock,
        account,
        due,
        if (date > 0) moment(date).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)) else time,
    )

private fun moment(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())

private const val DAY_MS = 24 * 60 * 60 * 1000L

/** The stretches of the balance trail to choose from, in days. */
private val STRETCHES = listOf(7, 30, 90)

private fun MoneySummary.packed(): Record {
    val newest = trail.lastOrNull()?.date ?: 0L
    val day = DateTimeFormatter.ofPattern("d MMM")
    val stretches =
        STRETCHES.map { days ->
            val from = trail.indexOfFirst { it.date >= newest - days * DAY_MS }.coerceAtLeast(0)
            record(from, trail.getOrNull(from)?.let { moment(it.date).format(day) }.orEmpty(), moment(newest).format(day))
        }
    return record(
        balanceMinor,
        trail.map { record(it.id, it.minor) },
        checked,
        gaps.map { record(it.id, it.day, it.fromMinor, it.toMinor, it.missingMinor) },
        lowMinor,
        lowAlert,
        monthOutMinor,
        monthInMinor,
        monthFeesMinor,
        lastMonthOutMinor,
        places.map { record(it.name, it.count, it.totalMinor, it.lastMonthMinor) },
        stretches,
    )
}

internal fun ChatOver.packed(res: Resources): Record =
    record(
        3,
        maybe(menu?.packed()),
        deleting,
        asking,
        code?.question(res),
        maybe(if (reminding) times(res) else null),
        maybe(later?.packed(res)),
    )

private fun MessageMenu.packed(): Record =
    record(
        id,
        text,
        outgoing,
        code != null,
        amount != null,
        reminded,
        if (moreReactions) MoreReactions else Tapbacks.keys.toList(),
    )

/** Asks about sending on a code that has just come. */
internal fun SentCode.question(res: Resources): String =
    when {
        sender == null -> res.getString(R.string.code_sending_hidden)
        purpose == null -> res.getString(R.string.code_sending, sender)
        else -> res.getString(R.string.code_sending_for, sender, purposeText(res, purpose))
    }

/** When to bring a message back: tonight, tomorrow morning or evening. */
private fun times(res: Resources): List<Record> {
    val words = scheduleWords(res)
    return quickTimes().map { record(it, scheduleLabel(it, Repeat.None, words)) }
}
