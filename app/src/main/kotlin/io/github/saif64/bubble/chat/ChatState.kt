package io.github.saif64.bubble.chat

import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.smart.TextLink
import io.github.saif64.bubble.sms.Sim
import io.github.saif64.bubble.sms.SmsParts

data class ChatUiState(
    val title: String = "",
    val photoUri: String? = null,
    /** Null for senders that can't be called back, like "bKash" or a group. */
    val callNumber: String? = null,
    val rows: List<ChatRow> = emptyList(),
    /** How many messages [rows] were made from: long chats load a page at a time. */
    val messageCount: Int = 0,
    /** The SIM this thread sends from; null on single-SIM phones, where no pill shows. */
    val sim: Sim? = null,
    /** Set once the draft needs more than one SMS. */
    val parts: SmsParts? = null,
    val canSend: Boolean = false,
    /** The long-press menu (screen 2), open on one message. */
    val menu: MessageMenu? = null,
    /** A message waiting for the delete confirmation (screen 27). */
    val deleting: Long? = null,
    /** A group chat made elsewhere: readable, but replying waits for v1.1. */
    val group: Boolean = false,
    /** A photo or contact waiting in the composer. */
    val attachment: Attachment? = null,
    /** Set for a money sender: the chat opens on these, with the SMS one tab away. */
    val receipts: List<ReceiptItem>? = null,
    /** What [receipts] add up to: the balance, the month, the places (v2.7). */
    val money: MoneySummary? = null,
)

sealed interface ChatEvent {
    data object Back : ChatEvent

    /** "I know this one" on a balance jump: the text with id [id] stops being flagged (v2.7). */
    data class KnowGap(
        val id: Long,
    ) : ChatEvent

    /** The balance under which a money text's notification says it is low. */
    data class LowBalance(
        val minor: Long,
    ) : ChatEvent

    data class LowAlert(
        val on: Boolean,
    ) : ChatEvent

    data object Call : ChatEvent

    data object Profile : ChatEvent

    data object Attach : ChatEvent

    data object Voice : ChatEvent

    data object Send : ChatEvent

    data object SwitchSim : ChatEvent

    /** Scrolled near the oldest message loaded. */
    data object Older : ChatEvent

    data class Retry(
        val id: Long,
    ) : ChatEvent

    data class ToggleInfo(
        val id: Long,
    ) : ChatEvent

    data class LongPress(
        val id: Long,
    ) : ChatEvent

    data class React(
        val emoji: String,
    ) : ChatEvent

    data object MoreReactions : ChatEvent

    data object Copy : ChatEvent

    data object CopyCode : ChatEvent

    data object CopyAmount : ChatEvent

    data object Forward : ChatEvent

    data object Info : ChatEvent

    /** "Hide" in the long-press menu: the message goes behind the phone's lock. */
    data object Hide : ChatEvent

    data object AskDelete : ChatEvent

    data object ConfirmDelete : ChatEvent

    /** Closes the menu or the delete sheet. */
    data object Dismiss : ChatEvent

    /** Long-press on send: the Send later sheet. */
    data object SendLater : ChatEvent

    /** Tap on a photo or file in a message. */
    data class OpenAttachment(
        val attachment: Attachment,
    ) : ChatEvent

    /** The × on a photo waiting in the composer. */
    data object RemoveAttachment : ChatEvent

    /** The "Copy ৳…" chip under a received amount. */
    data class CopyText(
        val text: String,
    ) : ChatEvent

    /** Tap on a web address, email or number inside a message. */
    data class OpenLink(
        val link: TextLink,
    ) : ChatEvent

    /** "Select text" in the long-press menu: the message on a sheet, to copy a part of it. */
    data object SelectText : ChatEvent

    /** "Remind me" in the long-press menu, or "Cancel reminder" when one is set. */
    data object Remind : ChatEvent

    /** Tap on a scheduled (dashed) bubble. */
    data class EditScheduled(
        val id: Long,
    ) : ChatEvent
}

/** The long-press menu's message. [code] and [amount] add "Copy code" / "Copy amount" when the smart parser found one. */
data class MessageMenu(
    val id: Long,
    val text: String,
    val outgoing: Boolean,
    val code: String? = null,
    val amount: String? = null,
    val reminded: Boolean = false,
    /** The bar shows the extra reactions instead of the six tapbacks. */
    val moreReactions: Boolean = false,
)
