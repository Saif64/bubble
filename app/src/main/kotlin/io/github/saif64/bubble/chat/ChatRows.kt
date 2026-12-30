package io.github.saif64.bubble.chat

import androidx.compose.runtime.Immutable
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.design.chatStamp
import io.github.saif64.bubble.smart.MoneyParser
import io.github.saif64.bubble.smart.TextLink
import io.github.saif64.bubble.smart.linksIn
import io.github.saif64.bubble.smart.normalizeDigits
import io.github.saif64.bubble.sms.Sim
import io.github.saif64.bubble.sms.smsParts
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * One line of the chat thread, already decided (runs, tails, status lines) so the screen only draws. Immutable, so a
 * line that comes out the same isn't drawn again when another one changes.
 */
@Immutable
sealed interface ChatRow {
    val key: String

    /** Centred date line. The first one in a thread names the kind: "SMS · Today 8:47 PM". */
    data class Stamp(
        val text: String,
        val first: Boolean,
        override val key: String,
    ) : ChatRow

    /** [gap] adds the space before a new run; [tail] marks the last bubble of a run. */
    data class Bubble(
        val id: Long,
        val text: String,
        val outgoing: Boolean,
        val tail: Boolean,
        val gap: Boolean,
        val status: MessageStatus,
        val reaction: String? = null,
        val attachments: List<Attachment> = emptyList(),
        /** An MMS still to be downloaded. */
        val downloadable: Boolean = false,
        /** The amount a received text asks about or reports, to highlight and copy. */
        val amount: AmountSpan? = null,
        val links: List<TextLink> = emptyList(),
        /** "Remind me" is set on it. */
        val reminded: Boolean = false,
    ) : ChatRow {
        override val key = "m$id"
    }

    /** "Delivered" (with the SIM on dual-SIM phones) under the latest delivered message. */
    data class Delivered(
        val id: Long,
        val simSlot: Int?,
    ) : ChatRow {
        override val key = "d$id"
    }

    /** "Not delivered · Tap to try again" under a failed message. */
    data class Failed(
        val id: Long,
    ) : ChatRow {
        override val key = "f$id"
    }

    /** A dashed bubble waiting to send, and its "Sends … · Edit" line (screen 4). */
    data class Scheduled(
        val id: Long,
        val text: String,
        val time: String,
        val failed: Boolean = false,
    ) : ChatRow {
        override val key = "s$id"
    }

    /** The card a left swipe reveals: sent or received, delivered, SIM and SMS parts (screen 4). */
    data class Info(
        val id: Long,
        val outgoing: Boolean,
        val entries: List<InfoEntry>,
    ) : ChatRow {
        override val key = "i$id"
    }
}

data class AmountSpan(
    val range: IntRange,
    val minor: Long,
)

/** What a text's own words hold for its bubble. */
data class TextRead(
    val amount: AmountSpan?,
    val links: List<TextLink>,
)

private fun readText(m: Message) =
    TextRead(
        if (m.outgoing) null else MoneyParser.mainAmount(normalizeDigits(m.body))?.let { (range, minor) -> AmountSpan(range, minor) },
        linksIn(m.body),
    )

/** Reads each text once: finding the amounts and links of a few hundred takes far longer than drawing them. */
class TextReader : (Message) -> TextRead {
    private val done = ConcurrentHashMap<Pair<Boolean, String>, TextRead>()

    override fun invoke(m: Message) = done.getOrPut(m.outgoing to m.body) { readText(m) }
}

enum class InfoField { Sent, Received, Delivered, From, To, Parts }

data class InfoEntry(
    val field: InfoField,
    val value: String,
)

/** A new date line starts when messages are more than an hour apart. */
private const val STAMP_GAP_MS = 60 * 60 * 1000L

/**
 * Turns a thread (oldest first) into rows. A run is consecutive messages in one direction; it also ends where a
 * status line or the info card sits under a message, and a failed message is always a run of its own.
 * Reaction texts ("Loved “…”", either way) become badges on the message they quote; [local] adds reactions kept
 * on this phone, by message id. [read] finds the amount and the links in a text.
 */
fun chatRows(
    thread: List<Message>,
    sims: List<Sim>,
    infoFor: Long?,
    now: Long,
    today: String,
    yesterday: String,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
    local: Map<Long, String> = emptyMap(),
    reminded: Set<Long> = emptySet(),
    read: (Message) -> TextRead = ::readText,
): List<ChatRow> {
    val reactions = HashMap(local)
    val messages = mutableListOf<Message>()
    thread.forEach { m ->
        val reaction = reactionOf(m.body)
        val target = reaction?.let { r -> messages.lastOrNull { quotes(r.quoted, it.body) } }
        if (reaction != null && target != null) reactions[target.id] = reaction.emoji else messages += m
    }
    val latestDelivered = messages.lastOrNull { it.outgoing && it.status == MessageStatus.Delivered }?.id

    fun hasLineUnder(m: Message) = m.status == MessageStatus.Failed || m.id == latestDelivered || m.id == infoFor

    fun stamp(millis: Long) = chatStamp(millis, now, zone, locale, today, yesterday)
    val rows = mutableListOf<ChatRow>()
    messages.forEachIndexed { i, m ->
        val prev = messages.getOrNull(i - 1)
        val next = messages.getOrNull(i + 1)
        val newStamp = prev == null || m.date - prev.date > STAMP_GAP_MS
        if (newStamp) rows += ChatRow.Stamp(stamp(m.date), first = prev == null, key = "t${m.id}")
        val startsRun =
            prev == null || newStamp || prev.outgoing != m.outgoing || hasLineUnder(prev) || m.status == MessageStatus.Failed
        val endsRun =
            next == null || next.date - m.date > STAMP_GAP_MS || next.outgoing != m.outgoing || hasLineUnder(m) ||
                next.status == MessageStatus.Failed
        val found = read(m)
        rows +=
            ChatRow.Bubble(
                m.id,
                m.body,
                m.outgoing,
                tail = endsRun,
                gap = startsRun && !newStamp,
                status = m.status,
                reaction = reactions[m.id],
                attachments = m.attachments,
                downloadable = m.downloadable,
                amount = found.amount,
                links = found.links,
                reminded = m.id in reminded,
            )
        when {
            m.status == MessageStatus.Failed -> rows += ChatRow.Failed(m.id)
            m.id == latestDelivered -> rows += ChatRow.Delivered(m.id, sims.takeIf { it.size > 1 }?.find { it.subId == m.subId }?.slot)
        }
        if (m.id == infoFor) rows += ChatRow.Info(m.id, m.outgoing, infoEntries(m, sims) { stamp(it).removePrefix("$today ") })
    }
    return rows
}

private fun infoEntries(
    m: Message,
    sims: List<Sim>,
    time: (Long) -> String,
): List<InfoEntry> {
    val sim = sims.find { it.subId == m.subId }?.label
    return buildList {
        add(InfoEntry(if (m.outgoing) InfoField.Sent else InfoField.Received, time(m.date)))
        if (m.outgoing && m.status == MessageStatus.Delivered && m.dateSent > 0) add(InfoEntry(InfoField.Delivered, time(m.dateSent)))
        if (sim != null) add(InfoEntry(if (m.outgoing) InfoField.From else InfoField.To, sim))
        if (m.id > 0) add(InfoEntry(InfoField.Parts, smsParts(m.body).parts.toString()))
    }
}

/**
 * The SIM to send from on a dual-SIM phone, or null with one SIM. Bubble remembers the last SIM used in each
 * thread by reading it from the thread itself: the newest outgoing message sent from a SIM that is still active.
 */
fun simFor(
    sims: List<Sim>,
    messages: List<Message>,
    chosenSubId: Int?,
    defaultSubId: Int,
): Sim? {
    if (sims.size < 2) return null
    val lastUsed = messages.lastOrNull { m -> m.outgoing && sims.any { it.subId == m.subId } }?.subId
    val subId = chosenSubId ?: lastUsed ?: defaultSubId
    return sims.find { it.subId == subId } ?: sims.first()
}
