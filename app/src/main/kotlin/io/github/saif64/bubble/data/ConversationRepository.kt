package io.github.saif64.bubble.data

import android.content.ContentResolver
import android.content.ContentUris
import android.database.ContentObserver
import android.database.Cursor
import android.database.SQLException
import android.net.Uri
import android.provider.Telephony.Sms
import androidx.core.net.toUri
import io.github.saif64.bubble.PerfLog
import io.github.saif64.bubble.sms.mms.MmsService
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Emits once immediately and again after anything under [uri] changes. One text makes Android announce several
 * changes in a row; they count as one, [BURST_MS] after the last.
 */
fun ContentResolver.changes(uri: Uri): Flow<Unit> =
    callbackFlow {
        val observer =
            object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean) {
                    trySend(Unit)
                }
            }
        registerContentObserver(uri, true, observer)
        trySend(Unit)
        awaitClose { unregisterContentObserver(observer) }
    }.conflate().settled(BURST_MS)

/** The first value at once, and after it only the last of a burst, once [ms] have passed without another. */
@OptIn(FlowPreview::class)
private fun <T> Flow<T>.settled(ms: Long): Flow<T> = withIndex().debounce { (i, _) -> if (i == 0) 0 else ms }.map { it.value }

private const val BURST_MS = 100L

/** Syncing an account changes contacts one after another for a while. */
private const val CONTACTS_BURST_MS = 500L

/**
 * The first [limit] rows of a query, cut short by the store itself: without that it steps through every match to count
 * them, a whole chat of thousands for its last line. Callers still stop at [limit], for a store that refuses.
 */
internal fun ContentResolver.first(
    limit: Int,
    uri: Uri,
    projection: Array<String>,
    selection: String,
    args: Array<String>,
    order: String,
): Cursor? {
    if (limit < Int.MAX_VALUE) {
        try {
            return query(uri, projection, selection, args, "$order LIMIT $limit")
        } catch (e: IllegalArgumentException) {
            // A store that takes no limit: read it in full.
        } catch (e: SQLException) {
            // The same.
        }
    }
    return query(uri, projection, selection, args, order)
}

/** How many rows [uri] holds. Counts them one by one where the provider refuses an aggregate. */
fun ContentResolver.countRows(
    uri: Uri,
    selection: String? = null,
): Int =
    runCatching {
        query(uri, arrayOf("count(*)"), selection, null, null)?.use { if (it.moveToFirst()) it.getInt(0) else null }
    }.getOrNull()
        ?: query(uri, arrayOf("_id"), selection, null, null)?.use { it.count }
        ?: 0

/** Each conversation's first number or sender name, by thread id. */
fun threadAddresses(resolver: ContentResolver): Map<Long, String> {
    val canonical = canonicalAddresses(resolver)
    val result = HashMap<Long, String>()
    resolver.query(CONVERSATIONS, arrayOf("_id", "recipient_ids"), null, null, null)?.use { c ->
        while (c.moveToNext()) {
            val first =
                c
                    .getString(1)
                    .orEmpty()
                    .substringBefore(' ')
                    .toLongOrNull()
            canonical[first]?.let { result[c.getLong(0)] = it }
        }
    }
    return result
}

private fun canonicalAddresses(resolver: ContentResolver): Map<Long, String> {
    val map = HashMap<Long, String>()
    resolver.query(CANONICAL_ADDRESSES, arrayOf("_id", "address"), null, null, null)?.use { c ->
        while (c.moveToNext()) map[c.getLong(0)] = c.getString(1).orEmpty()
    }
    return map
}

private val CONVERSATIONS: Uri = "content://mms-sms/conversations?simple=true".toUri()
private val CANONICAL_ADDRESSES: Uri = "content://mms-sms/canonical-addresses".toUri()

/** Reads threads straight from Android's message store (ADR-002). */
class ConversationRepository(
    private val resolver: ContentResolver,
    private val contacts: ContactLookup,
    private val io: CoroutineDispatcher,
    private val mms: MmsStore = MmsStore(resolver),
    private val onDeleted: suspend (threadIds: Set<Long>) -> Unit = {},
    private val hidden: HiddenRepository? = null,
    /** Lives as long as the app: every screen then follows one list, read once. */
    scope: CoroutineScope? = null,
) {
    private val messages = MessageRepository(resolver, io, mms)

    private val chats: Flow<List<Conversation>> =
        combine(
            resolver.changes(MMS_SMS),
            contacts.version.settled(CONTACTS_BURST_MS),
            hidden?.items() ?: flowOf(HiddenItems()),
        ) { _, _, _ -> }
            .conflate()
            .map {
                try {
                    loadConversations()
                } catch (e: SecurityException) {
                    // Not the default SMS app any more: the last list stays, and nothing new can be read.
                    latest
                }
            }.distinctUntilChanged()
            .flowOn(io)
            .let { read ->
                // Kept for a while after the last screen that follows it, so going from one screen to the next reads nothing.
                if (scope == null) read else read.stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MS), null).filterNotNull()
            }

    /** Every chat, hidden ones included and marked: whoever shows them leaves those out. */
    fun conversations(): Flow<List<Conversation>> = chats

    /** The list as last loaded, so a chat or profile can show its name and picture on its first frame. */
    @Volatile
    private var latest: List<Conversation> = emptyList()

    /** Android's ids for numbers and sender names; an id always means the same address. */
    @Volatile
    private var addresses: Map<Long, String> = emptyMap()

    /** The preview of each thread whose newest message is an MMS, with that message's time: read once per message. */
    private val mmsTexts = ConcurrentHashMap<Long, Pair<Long, String>>()

    fun known(threadId: Long): Conversation? = latest.firstOrNull { threadId in it.threadIds }

    /** The chat [threadId] is shown in: itself, or the merged chat it belongs to (ADR-008). */
    fun primary(threadId: Long): Long = known(threadId)?.threadId ?: threadId

    /** The list as last loaded, or loaded now if nothing has been yet. */
    fun current(): List<Conversation> = latest.ifEmpty(::loadConversations)

    private fun addressOf(id: Long): String? {
        if (id !in addresses) addresses = canonicalAddresses(resolver)
        return addresses[id]
    }

    fun loadConversations(): List<Conversation> {
        PerfLog.mark("chats: load begins")
        contacts.readAll()
        PerfLog.mark("chats: contacts read")
        val result = mutableListOf<Conversation>()
        threads()?.use { c ->
            while (c.moveToNext()) {
                val recipients =
                    c
                        .getString(2)
                        .orEmpty()
                        .split(' ')
                        .mapNotNull { it.toLongOrNull()?.let(::addressOf) }
                if (recipients.isEmpty()) continue
                val first = contacts.find(recipients.first())
                result +=
                    Conversation(
                        threadId = c.getLong(0),
                        addresses = recipients,
                        title = titleFor(recipients),
                        snippet = c.getString(3).orEmpty(),
                        date = c.getLong(1),
                        unread = c.getInt(4) == 0,
                        failed = c.columnCount > PROJECTION.size && c.getInt(PROJECTION.size) != 0,
                        photoUri = if (recipients.size == 1) first.photoUri else null,
                    )
            }
        }
        PerfLog.mark("chats: ${result.size} threads named")
        // Android keeps no preview for a conversation whose newest message is an MMS.
        val bare = result.filter { it.snippet.isEmpty() }
        val stale = bare.filter { mmsTexts[it.threadId]?.first != it.date }
        val texts = mms.latestTexts(stale.mapTo(HashSet()) { it.threadId })
        // A photo, or an MMS still to be downloaded, has no text yet: looked up again next time.
        stale.forEach { c -> texts[c.threadId]?.takeIf { it.isNotEmpty() }?.let { mmsTexts[c.threadId] = c.date to it } }
        val unread = if (result.any { it.unread }) countUnread() else emptyMap()
        // Android flags a conversation with any failed text, however old; only the newest one matters here.
        val failed = if (result.any { it.failed }) lastFailures() else emptyMap()
        val complete =
            result.map {
                val text = mmsTexts[it.threadId]?.takeIf { (date, _) -> date == it.date }?.second
                val snippet = it.snippet.ifEmpty { text ?: MmsService.PHOTO }
                it.copy(
                    snippet = snippet.replace('\n', ' '),
                    unreadCount = unread[it.threadId] ?: 0,
                    failed = it.failed && (failed[it.threadId] ?: 0) >= it.date,
                )
            }
        val marks = hidden?.read() ?: HiddenItems()
        val shown = if (marks.messages.isEmpty()) complete else complete.mapNotNull { it.without(marks) }.sortedByDescending { it.date }
        return mergeSenderSpellings(shown).map { if (marks.hidesChat(it)) it.copy(hidden = true) else it }.also {
            latest = it
            PerfLog.mark("chats: load ends")
        }
    }

    /** This chat as if its hidden messages weren't there. Null when nothing else is left to show. */
    private fun Conversation.without(marks: HiddenItems): Conversation? {
        val count = marks.messages.values.count { it.threadId == threadId }
        if (count == 0) return this
        val newest = messages.load(listOf(threadId), count + 1)
        if (newest.isEmpty() || !marks.hidesAlone(newest.last())) return this
        val visible = newest.lastOrNull { !marks.hidesAlone(it) } ?: return null
        return copy(
            snippet = visible.body.ifEmpty { MmsService.PHOTO }.replace('\n', ' '),
            date = visible.date,
            failed = visible.status == MessageStatus.Failed,
        )
    }

    /** Unread received messages per thread, for the inbox's "2 new" and its headline. */
    private fun countUnread(): Map<Long, Int> {
        val counts = HashMap<Long, Int>()
        val unread = "${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX} AND ${Sms.READ} = 0"
        resolver.query(Sms.CONTENT_URI, arrayOf(Sms.THREAD_ID), unread, null, null)?.use { c ->
            while (c.moveToNext()) counts.merge(c.getLong(0), 1, Int::plus)
        }
        mms.heads("msg_box = 1 AND read = 0").forEach { counts.merge(it.second, 1, Int::plus) }
        return counts
    }

    /** Every thread, newest first, with Android's count of failed texts where the phone's store has one. */
    private fun threads(): Cursor? =
        runCatching { resolver.query(CONVERSATIONS, PROJECTION + "error", null, null, "date DESC") }.getOrNull()
            ?: resolver.query(CONVERSATIONS, PROJECTION, null, null, "date DESC")

    /** When each thread's last failed SMS was written. */
    private fun lastFailures(): Map<Long, Long> {
        val times = HashMap<Long, Long>()
        val failed = "${Sms.TYPE} = ${Sms.MESSAGE_TYPE_FAILED}"
        resolver.query(Sms.CONTENT_URI, arrayOf(Sms.THREAD_ID, Sms.DATE), failed, null, null)?.use { c ->
            while (c.moveToNext()) times.merge(c.getLong(0), c.getLong(1), ::maxOf)
        }
        return times
    }

    /** One chat by any of its thread ids, for opening it directly (notification, inbox tap), named as contacts are now. */
    fun conversation(threadId: Long): Conversation? {
        val chat = known(threadId) ?: return loadConversations().firstOrNull { threadId in it.threadIds }
        val first = contacts.find(chat.addresses.first())
        return chat.copy(title = titleFor(chat.addresses), photoUri = if (chat.addresses.size == 1) first.photoUri else null)
    }

    /** Deletes whole threads from Android's message store (only the default SMS app may). */
    suspend fun delete(threadIds: Collection<Long>) =
        withContext(io) {
            threadIds.forEach { id -> resolver.delete(ContentUris.withAppendedId(THREADS, id), null, null) }
            onDeleted(threadIds.toSet())
        }

    fun titleFor(recipients: List<String>): String = recipients.joinToString(", ") { contacts.find(it).name ?: it }

    companion object {
        val MMS_SMS: Uri = "content://mms-sms/".toUri()
        private const val KEEP_MS = 5_000L
        private val THREADS: Uri = "content://mms-sms/conversations".toUri()
        private val PROJECTION = arrayOf("_id", "date", "recipient_ids", "snippet", "read")
    }
}
