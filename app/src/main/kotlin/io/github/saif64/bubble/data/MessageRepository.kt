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
 * Messages read from and written to Android's message store (ADR-002): SMS and MMS together. MMS ids are
 * negative throughout, in the search index and smart inbox too.
 */
class MessageRepository(
    private val resolver: ContentResolver,
    private val io: CoroutineDispatcher,
    private val mms: MmsStore = MmsStore(resolver),
) {
    /** The messages of a chat, which can span several Android threads (ADR-008). */
    fun messages(threadIds: List<Long>): Flow<List<Message>> =
        resolver
            .changes(ConversationRepository.MMS_SMS)
            .map { load(threadIds) }
            .flowOn(io)

    fun load(threadId: Long): List<Message> = load(listOf(threadId))

    fun load(threadIds: List<Long>): List<Message> {
        val ids = threadIds.joinToString(",")
        return merge(query("${Sms.THREAD_ID} IN ($ids)", emptyArray()), mms.load("thread_id IN ($ids)"))
    }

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

    /** Unread received messages per thread, for the inbox's "2 new" and its headline. */
    fun unreadCounts(): Flow<Map<Long, Int>> =
        resolver
            .changes(ConversationRepository.MMS_SMS)
            .map { countUnread() }
            .flowOn(io)

    private fun countUnread(): Map<Long, Int> {
        val counts = HashMap<Long, Int>()
        val unread = "${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX} AND ${Sms.READ} = 0"
        resolver.query(Sms.CONTENT_URI, arrayOf(Sms.THREAD_ID), unread, null, null)?.use { c ->
            while (c.moveToNext()) counts.merge(c.getLong(0), 1, Int::plus)
        }
        mms.heads("msg_box = 1 AND read = 0").forEach { counts.merge(it.second, 1, Int::plus) }
        return counts
    }

    /** Threads the user has sent something in (the smart inbox's "Unknown" rule). */
    fun threadsWithOutgoing(): Set<Long> {
        val ids = HashSet<Long>()
        resolver.query(Sms.CONTENT_URI, arrayOf(Sms.THREAD_ID), "${Sms.TYPE} != ${Sms.MESSAGE_TYPE_INBOX}", null, null)?.use { c ->
            while (c.moveToNext()) ids += c.getLong(0)
        }
        mms.heads("msg_box != 1").forEach { ids += it.second }
        return ids
    }

    /** Received message ids with their thread, newest first: how the smart inbox files whole chats. */
    fun incomingThreads(): List<Pair<Long, Long>> {
        val rows = mutableListOf<Triple<Long, Long, Long>>()
        resolver
            .query(
                Sms.CONTENT_URI,
                arrayOf(Sms._ID, Sms.THREAD_ID, Sms.DATE),
                "${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX}",
                null,
                null,
            )?.use { c ->
                while (c.moveToNext()) rows += Triple(c.getLong(0), c.getLong(1), c.getLong(2))
            }
        rows += mms.heads("msg_box = 1")
        return rows.sortedByDescending { it.third }.map { it.first to it.second }
    }

    /** Every message id, for the search index's clean-up. */
    fun allIds(): Set<Long> {
        val ids = HashSet<Long>()
        resolver.query(Sms.CONTENT_URI, arrayOf(Sms._ID), null, null, null)?.use { c -> while (c.moveToNext()) ids += c.getLong(0) }
        mms.heads().forEach { ids += it.first }
        return ids
    }

    /** SMS newer than [id] and MMS newer than [mmsId] (a provider id), for the search index. */
    fun since(
        id: Long,
        mmsId: Long = 0,
    ): List<Message> = query("${Sms._ID} > ?", arrayOf(id.toString())) + mms.load("_id > ?", arrayOf(mmsId.toString()))

    /** Messages by id, for search results and the smart lists. */
    fun byIds(ids: Collection<Long>): List<Message> {
        val (sms, other) = ids.partition { it > 0 }
        val found = if (sms.isEmpty()) emptyList() else query("${Sms._ID} IN (${sms.joinToString(",")})", emptyArray())
        return if (other.isEmpty()) found else merge(found, mms.load("_id IN (${other.joinToString(",") { (-it).toString() }})"))
    }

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
