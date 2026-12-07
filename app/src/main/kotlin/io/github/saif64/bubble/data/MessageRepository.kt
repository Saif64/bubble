package io.github.saif64.bubble.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.provider.Telephony.Sms
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Maps Android's SMS `type` and `status` columns to what the chat shows. */
fun statusOf(
    type: Int,
    status: Int,
): MessageStatus =
    when (type) {
        Sms.MESSAGE_TYPE_INBOX -> {
            MessageStatus.Received
        }

        Sms.MESSAGE_TYPE_OUTBOX, Sms.MESSAGE_TYPE_QUEUED -> {
            MessageStatus.Pending
        }

        Sms.MESSAGE_TYPE_FAILED -> {
            MessageStatus.Failed
        }

        Sms.MESSAGE_TYPE_SENT -> {
            when {
                status == Sms.STATUS_COMPLETE -> MessageStatus.Delivered
                status >= Sms.STATUS_FAILED -> MessageStatus.Failed
                else -> MessageStatus.Sent
            }
        }

        else -> {
            MessageStatus.Received
        }
    }

/**
 * Messages read from and written to Android's message store (ADR-002): SMS, with MMS merged into threads.
 * The smart inbox and search index below work on SMS only.
 */
class MessageRepository(
    private val resolver: ContentResolver,
    private val io: CoroutineDispatcher,
    private val mms: MmsStore = MmsStore(resolver),
) {
    fun messages(threadId: Long): Flow<List<Message>> =
        resolver
            .changes(ConversationRepository.MMS_SMS)
            .map { load(threadId) }
            .flowOn(io)

    fun load(threadId: Long): List<Message> =
        merge(
            query("${Sms.THREAD_ID} = ?", arrayOf(threadId.toString())),
            mms.load("thread_id = ?", arrayOf(threadId.toString())),
        )

    private fun merge(
        sms: List<Message>,
        other: List<Message>,
    ) = if (other.isEmpty()) sms else (sms + other).sortedBy { it.date }

    /** Received messages in a thread not read yet, oldest first: what a notification shows. */
    fun unreadIncoming(threadId: Long): List<Message> =
        merge(
            query("${Sms.THREAD_ID} = ? AND ${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX} AND ${Sms.READ} = 0", arrayOf(threadId.toString())),
            mms.load("thread_id = ? AND msg_box = 1 AND read = 0", arrayOf(threadId.toString())),
        )

    /** Threads the user has sent something in (the smart inbox's "Unknown" rule), in one query. */
    fun threadsWithOutgoing(): Set<Long> {
        val ids = HashSet<Long>()
        resolver.query(Sms.CONTENT_URI, arrayOf(Sms.THREAD_ID), "${Sms.TYPE} != ${Sms.MESSAGE_TYPE_INBOX}", null, null)?.use { c ->
            while (c.moveToNext()) ids += c.getLong(0)
        }
        return ids
    }

    /** Received SMS ids with their thread, newest first: how the smart inbox files whole chats. */
    fun incomingThreads(): List<Pair<Long, Long>> {
        val rows = mutableListOf<Pair<Long, Long>>()
        resolver
            .query(
                Sms.CONTENT_URI,
                arrayOf(Sms._ID, Sms.THREAD_ID),
                "${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX}",
                null,
                "${Sms._ID} DESC",
            )?.use { c ->
                while (c.moveToNext()) rows += c.getLong(0) to c.getLong(1)
            }
        return rows
    }

    /** Every SMS id, for the search index's clean-up. */
    fun allIds(): Set<Long> {
        val ids = HashSet<Long>()
        resolver.query(Sms.CONTENT_URI, arrayOf(Sms._ID), null, null, null)?.use { c -> while (c.moveToNext()) ids += c.getLong(0) }
        return ids
    }

    /** SMS newer than [id], oldest first, for the search index. */
    fun since(id: Long): List<Message> = query("${Sms._ID} > ?", arrayOf(id.toString()))

    /** Messages by id, for search results. */
    fun byIds(ids: Collection<Long>): List<Message> =
        if (ids.isEmpty()) emptyList() else query("${Sms._ID} IN (${ids.joinToString(",")})", emptyArray())

    /** Deletes one message from Android's message store. Negative ids are MMS. */
    suspend fun delete(id: Long) =
        withContext(io) {
            if (id < 0) mms.delete(id) else resolver.delete(ContentUris.withAppendedId(Sms.CONTENT_URI, id), null, null)
        }

    /** One message by id, or null if it's gone. */
    fun find(id: Long): Message? = if (id < 0) mms.find(id) else query("${Sms._ID} = ?", arrayOf(id.toString())).firstOrNull()

    /** True when the user has ever sent something in this thread (the smart inbox's "Unknown" rule). */
    fun hasOutgoing(threadId: Long): Boolean =
        resolver
            .query(
                Sms.CONTENT_URI,
                arrayOf(Sms._ID),
                "${Sms.THREAD_ID} = ? AND ${Sms.TYPE} != ${Sms.MESSAGE_TYPE_INBOX}",
                arrayOf(threadId.toString()),
                null,
            )?.use { it.count > 0 } ?: false

    private fun query(
        selection: String,
        args: Array<String>,
    ): List<Message> {
        val result = mutableListOf<Message>()
        resolver
            .query(Sms.CONTENT_URI, PROJECTION, selection, args, "${Sms.DATE} ASC")
            ?.use { c ->
                while (c.moveToNext()) {
                    val type = c.getInt(5)
                    result +=
                        Message(
                            id = c.getLong(0),
                            threadId = c.getLong(1),
                            address = c.getString(2).orEmpty(),
                            body = c.getString(3).orEmpty(),
                            date = c.getLong(4),
                            dateSent = c.getLong(8),
                            outgoing = type != Sms.MESSAGE_TYPE_INBOX,
                            status = statusOf(type, c.getInt(6)),
                            subId = c.getInt(7),
                        )
                }
            }
        return result
    }

    suspend fun markRead(threadId: Long) =
        withContext(io) {
            val values =
                ContentValues().apply {
                    put(Sms.READ, 1)
                    put(Sms.SEEN, 1)
                }
            runCatching { mms.markRead(threadId) }
            runCatching {
                resolver.update(
                    Sms.CONTENT_URI,
                    values,
                    "${Sms.THREAD_ID} = ? AND ${Sms.READ} = 0",
                    arrayOf(threadId.toString()),
                )
            }
        }

    companion object {
        private val PROJECTION =
            arrayOf(Sms._ID, Sms.THREAD_ID, Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.TYPE, Sms.STATUS, Sms.SUBSCRIPTION_ID, Sms.DATE_SENT)
    }
}
