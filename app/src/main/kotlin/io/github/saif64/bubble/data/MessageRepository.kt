package io.github.saif64.bubble.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.provider.Telephony.Sms
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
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

/** Enough texts to find every account's last balance, few enough to read in a blink. */
private const val BALANCE_TEXTS = 300

/** How many texts one delete names. */
private const val DELETE_CHUNK = 500

/** Every word `ComingUp` looks for contains one of these; "মে%াদ" is মেয়াদ with either spelling of য়. */
private val DATED_WORDS =
    listOf("due", "last date", "pay", "deadline", "expir", "valid", "journey", "travel date", "depart", "তারিখ", "মে%াদ", "যাত্রা")

/** The same for `PaidServices`: নবায়ন has a য় too, and "ক্রি" is in সক্রিয় and নিষ্ক্রিয়. */
private val SERVICE_WORDS =
    listOf("activated", "subscribed", "renewed", "started", "charged", "stopped", "cancel", "discontinued", "terminated") +
        listOf("চালু", "ক্রি", "নবা%ন", "রিনিউ", "সাবস্ক্রাইব", "চার্জ", "কাটা", "বন্ধ", "বাতিল")

/**
 * Messages read from and written to Android's message store (ADR-002): SMS and MMS together. MMS ids are
 * negative throughout, in the search index and smart inbox too.
 */
class MessageRepository(
    private val resolver: ContentResolver,
    private val io: CoroutineDispatcher,
    private val mms: MmsStore = MmsStore(resolver),
    /** Told which thread was read, on whatever screen that was. */
    private val onRead: (threadId: Long) -> Unit = {},
    /** Told which threads lost messages, right after they are gone. */
    private val onDeleted: suspend (threadIds: Set<Long>) -> Unit = {},
) {
    /** The newest [limit] messages of a chat, oldest first. A chat can span several Android threads (ADR-008). */
    fun messages(
        threadIds: List<Long>,
        limit: Int,
    ): Flow<List<Message>> =
        resolver
            .changes(ConversationRepository.MMS_SMS)
            .map { load(threadIds, limit) }
            // Any chat's change wakes this one; only its own redraws it.
            .distinctUntilChanged()
            .flowOn(io)

    fun load(threadId: Long): List<Message> = load(listOf(threadId))

    fun load(
        threadIds: List<Long>,
        limit: Int = Int.MAX_VALUE,
    ): List<Message> {
        val ids = threadIds.joinToString(",")
        return merge(
            query("${Sms.THREAD_ID} IN ($ids)", emptyArray(), limit),
            mms.load("thread_id IN ($ids)", limit = limit),
        ).takeLast(limit)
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

    /** Threads the user has sent something in (the smart inbox's "Unknown" rule). */
    fun threadsWithOutgoing(): Set<Long> {
        val ids = HashSet<Long>()
        resolver.query(Sms.CONTENT_URI, arrayOf(Sms.THREAD_ID), "${Sms.TYPE} != ${Sms.MESSAGE_TYPE_INBOX}", null, null)?.use { c ->
            while (c.moveToNext()) ids += c.getLong(0)
        }
        mms.heads("msg_box != 1").forEach { ids += it.second }
        return ids
    }

    /**
     * The newest received texts that may state a balance, oldest first: the balances card and widget read these
     * rather than whole chats (v2.5.1). SQLite's LIKE ignores the case of English letters.
     */
    fun balanceTexts(limit: Int = BALANCE_TEXTS): List<Message> =
        query(
            "${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX} AND (${Sms.BODY} LIKE '%bal%' OR ${Sms.BODY} LIKE '%ব্যালেন্স%' OR " +
                "${Sms.BODY} LIKE '%ব্যালান্স%')",
            emptyArray(),
            limit,
        )

    /**
     * The newest received text of [threadId] before [before] that may state a balance, or null: what a balance is
     * compared with when a text doesn't say which way its money went (v2.7).
     */
    fun balanceBefore(
        threadId: Long,
        before: Long,
    ): Message? =
        query(
            "${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX} AND ${Sms.THREAD_ID} = ? AND ${Sms.DATE} < ? AND (${Sms.BODY} LIKE '%bal%' OR " +
                "${Sms.BODY} LIKE '%ব্যালেন্স%' OR ${Sms.BODY} LIKE '%ব্যালান্স%')",
            arrayOf(threadId.toString(), before.toString()),
            1,
        ).firstOrNull()

    /** Received texts since [since], oldest first. */
    fun receivedSince(since: Long): List<Message> =
        query("${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX} AND ${Sms.DATE} >= ?", arrayOf(since.toString()))

    /** Received texts since [since] that may name a day ahead, oldest first: Coming up reads these (v2.6). */
    fun datedTexts(since: Long): List<Message> = received(since, DATED_WORDS)

    /** Received texts since [since] that may be about a paid service, oldest first (v2.8). */
    fun serviceTexts(since: Long): List<Message> = received(since, SERVICE_WORDS)

    private fun received(
        since: Long,
        words: List<String>,
    ): List<Message> =
        query(
            "${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX} AND ${Sms.DATE} >= ? AND (" +
                words.joinToString(" OR ") { "${Sms.BODY} LIKE '%$it%'" } + ")",
            arrayOf(since.toString()),
        )

    /**
     * Received texts since [since] that name the number ending in [digits], its last ten, oldest first: what a person
     * was paid is read from these (v2.8). In either script, and with or without the dash of "01712-345678".
     */
    fun textsNaming(
        digits: String,
        since: Long,
    ): List<Message> {
        val number = "%" + digits.take(4) + "%" + digits.drop(4) + "%"
        val bangla = number.map { if (it == '%') it else '০' + it.digitToInt() }.joinToString("")
        return query(
            "${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX} AND ${Sms.DATE} >= ? AND (${Sms.BODY} LIKE ? OR ${Sms.BODY} LIKE ?)",
            arrayOf(since.toString(), number, bangla),
        )
    }

    /** What came in on a chat since [since], oldest first. */
    fun receivedSince(
        threadIds: List<Long>,
        since: Long,
    ): List<Message> {
        val ids = threadIds.joinToString(",")
        return merge(
            query("${Sms.THREAD_ID} IN ($ids) AND ${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX} AND ${Sms.DATE} >= ?", arrayOf(since.toString())),
            // The MMS tables keep seconds.
            mms.load("thread_id IN ($ids) AND msg_box = 1 AND date >= ?", arrayOf((since / 1000).toString())),
        )
    }

    /** How many messages there are: a cheap sign that some were deleted. */
    fun count(): Int = resolver.countRows(Sms.CONTENT_URI) + mms.count()

    /** [count] now and whenever it changes: texts came or were deleted, whichever chat they are in. */
    fun counts(): Flow<Int> =
        resolver
            .changes(ConversationRepository.MMS_SMS)
            .map {
                try {
                    count()
                } catch (e: SecurityException) {
                    // Not the default SMS app any more.
                    0
                }
            }.distinctUntilChanged()
            .flowOn(io)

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

    /** Deletes messages from Android's message store. Negative ids are MMS. */
    suspend fun delete(ids: Collection<Long>) =
        withContext(io) {
            val found = byIds(ids)
            var (sms, other) = ids.partition { it > 0 }
            if (sms.size > 1) {
                deleteByChat(found.filter { it.id > 0 })
                // A store may keep some back, such as the texts of a SIM that is gone: those go one by one.
                sms = byIds(sms).map { it.id }
            }
            sms.forEach { resolver.delete(ContentUris.withAppendedId(Sms.CONTENT_URI, it), null, null) }
            other.forEach(mms::delete)
            onDeleted(found.mapTo(HashSet()) { it.threadId })
        }

    /** At the chat's own address Android brings its line in the chat list up to date, once for each call. */
    private fun deleteByChat(sms: List<Message>) =
        sms.groupBy({ it.threadId }, { it.id }).forEach { (thread, ids) ->
            val chat = ContentUris.withAppendedId(Sms.Conversations.CONTENT_URI, thread)
            ids.chunked(DELETE_CHUNK).forEach { resolver.delete(chat, "${Sms._ID} IN (${it.joinToString(",")})", null) }
        }

    /** One message by id, or null if it's gone. */
    fun find(id: Long): Message? = if (id < 0) mms.find(id) else query("${Sms._ID} = ?", arrayOf(id.toString())).firstOrNull()

    suspend fun threadOf(id: Long): Long? = withContext(io) { find(id)?.threadId }

    /** True when the user has ever sent something in this thread (the smart inbox's "Unknown" rule). */
    fun hasOutgoing(threadId: Long): Boolean = sentSms(threadId) || mms.heads("thread_id = $threadId AND msg_box != 1").isNotEmpty()

    private fun sentSms(threadId: Long): Boolean =
        resolver
            .first(
                1,
                Sms.CONTENT_URI,
                arrayOf(Sms._ID),
                "${Sms.THREAD_ID} = ? AND ${Sms.TYPE} != ${Sms.MESSAGE_TYPE_INBOX}",
                arrayOf(threadId.toString()),
                Sms._ID,
            )?.use { it.count > 0 } ?: false

    private fun query(
        selection: String,
        args: Array<String>,
        limit: Int = Int.MAX_VALUE,
    ): List<Message> {
        val result = mutableListOf<Message>()
        resolver
            .first(limit, Sms.CONTENT_URI, PROJECTION, selection, args, "${Sms.DATE} DESC, ${Sms._ID} DESC")
            ?.use { c ->
                while (result.size < limit && c.moveToNext()) {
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
        result.reverse()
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
            onRead(threadId)
        }

    companion object {
        private val PROJECTION =
            arrayOf(Sms._ID, Sms.THREAD_ID, Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.TYPE, Sms.STATUS, Sms.SUBSCRIPTION_ID, Sms.DATE_SENT)
    }
}
