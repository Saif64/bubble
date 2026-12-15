package io.github.saif64.bubble.data

/** One thread in Android's message store (ADR-002). `addresses` has one entry for 1:1 chats, more for groups. */
data class Conversation(
    val threadId: Long,
    val addresses: List<String>,
    val title: String,
    val snippet: String,
    val date: Long,
    val unread: Boolean,
    val photoUri: String? = null,
    /** Received texts not read yet. */
    val unreadCount: Int = 0,
    /** Its newest text didn't go out. */
    val failed: Boolean = false,
    /** Every Android thread shown as this chat, newest first (ADR-008); [threadId] is the oldest. */
    val threadIds: List<Long> = listOf(threadId),
    /** The sender's other spellings, like "CITYAMEX." beside "CITY_AMEX". */
    val aliases: List<String> = emptyList(),
    /** Hidden by the user (ADR-014): only behind the fingerprint. */
    val hidden: Boolean = false,
)

enum class MessageStatus { Received, Pending, Sent, Delivered, Failed }

data class Message(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    /** Incoming: when the sender's network sent it. Outgoing: when the delivery report arrived (0 if none). */
    val dateSent: Long,
    val outgoing: Boolean,
    val status: MessageStatus,
    val subId: Int,
    /** MMS photos, contact cards and other files. MMS messages have negative ids, so they never clash with SMS. */
    val attachments: List<Attachment> = emptyList(),
    /** An MMS announced but not downloaded yet. */
    val downloadable: Boolean = false,
)

data class Attachment(
    val uri: String,
    val type: String,
) {
    val isImage get() = type.startsWith("image/")
}
