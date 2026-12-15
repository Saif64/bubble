package io.github.saif64.bubble.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/**
 * What names a chat's sender however it is written, so a new thread from a hidden sender is hidden too: the last ten
 * digits of a number, the letters and digits of a name (ADR-008).
 */
fun hiddenKey(address: String): String = if (address.any(Char::isLetter)) senderKey(address) else numberKey(address)

/** A group has no single sender: its thread stands for it. */
private fun groupKey(threadId: Long) = "#$threadId"

/** Everything hidden (ADR-014). [hides] is the one check every screen and notification uses. */
data class HiddenItems(
    val senders: Set<String> = emptySet(),
    val messages: Map<Long, HiddenMessage> = emptyMap(),
) {
    val isEmpty: Boolean get() = senders.isEmpty() && messages.isEmpty()

    /** True for any message from or to [address], or in the hidden group [threadId]. */
    fun hidesChat(
        address: String,
        threadId: Long,
    ): Boolean = senders.isNotEmpty() && (hiddenKey(address) in senders || groupKey(threadId) in senders)

    fun hidesChat(chat: Conversation): Boolean = keyOf(chat) in senders

    /** True for this one message, not its chat. Android reuses ids, so the time has to match too. */
    fun hidesAlone(message: Message): Boolean = messages[message.id]?.date == message.date

    fun hides(message: Message): Boolean = hidesAlone(message) || hidesChat(message.address, message.threadId)

    companion object {
        fun keyOf(chat: Conversation): String = chat.addresses.singleOrNull()?.let(::hiddenKey) ?: groupKey(chat.threadId)
    }
}

/**
 * Hidden chats and messages: marks in Bubble's database, over messages that stay in Android's store (ADR-014).
 * [onChanged] files the changed threads again and, for a chat just hidden, takes its traces out of the system.
 */
class HiddenRepository(
    private val dao: HiddenDao,
    private val onChanged: suspend (threadIds: List<Long>, chatHidden: Boolean) -> Unit = { _, _ -> },
) {
    private val open = MutableStateFlow(false)

    /** True from a fingerprint or PIN until Bubble leaves the screen. Never stored. */
    val unlocked: StateFlow<Boolean> = open

    fun unlock() {
        open.value = true
    }

    fun lock() {
        open.value = false
    }

    fun items(): Flow<HiddenItems> = combine(dao.senders(), dao.messages(), ::itemsOf).distinctUntilChanged()

    suspend fun now(): HiddenItems = itemsOf(dao.allSenders(), dao.allMessages())

    /** [now] for code that can't suspend. Off the main thread only. */
    fun read(): HiddenItems = itemsOf(dao.readSenders(), dao.readMessages())

    private fun itemsOf(
        senders: List<HiddenSender>,
        messages: List<HiddenMessage>,
    ) = HiddenItems(senders.mapTo(HashSet()) { it.sender }, messages.associateBy { it.messageId })

    suspend fun hide(chat: Conversation) {
        dao.hide(HiddenSender(HiddenItems.keyOf(chat)))
        onChanged(chat.threadIds, true)
    }

    suspend fun unhide(chat: Conversation) {
        dao.unhide(HiddenItems.keyOf(chat))
        onChanged(chat.threadIds, false)
    }

    suspend fun hide(message: Message) {
        dao.hide(HiddenMessage(message.id, message.threadId, message.date))
        onChanged(listOf(message.threadId), false)
    }

    suspend fun unhide(message: Message) {
        dao.unhide(listOf(message.id))
        onChanged(listOf(message.threadId), false)
    }

    /**
     * Drops the marks of messages that are gone, or whose id now belongs to another message. Such a mark hides nothing,
     * so when the store can't be read they all stay: dropping them then would show what is hidden.
     */
    suspend fun prune(stored: MessageRepository) =
        withContext(Dispatchers.IO) {
            val marks = now().messages
            if (marks.isEmpty() || stored.count() == 0) return@withContext
            val there = stored.byIds(marks.keys).filter { marks[it.id]?.date == it.date }.mapTo(HashSet()) { it.id }
            val gone = marks.keys - there
            if (gone.isNotEmpty()) dao.unhide(gone.toList())
        }
}
