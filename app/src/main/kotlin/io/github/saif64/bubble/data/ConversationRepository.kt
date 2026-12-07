package io.github.saif64.bubble.data

import android.content.ContentResolver
import android.content.ContentUris
import android.database.ContentObserver
import android.net.Uri
import androidx.core.net.toUri
import io.github.saif64.bubble.sms.mms.MmsService
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Emits once immediately and again whenever anything under [uri] changes. */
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
    }.conflate()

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
) {
    fun conversations(): Flow<List<Conversation>> =
        combine(resolver.changes(MMS_SMS), contacts.version) { _, _ -> }
            .conflate()
            .map { loadConversations() }
            .flowOn(io)

    /** The list as last loaded, so a chat or profile can show its name and picture on its first frame. */
    @Volatile
    private var latest: List<Conversation> = emptyList()

    fun known(threadId: Long): Conversation? = latest.firstOrNull { threadId in it.threadIds }

    /** The chat [threadId] is shown in: itself, or the merged chat it belongs to (ADR-008). */
    fun primary(threadId: Long): Long = known(threadId)?.threadId ?: threadId

    fun loadConversations(): List<Conversation> {
        val addresses = canonicalAddresses(resolver)
        val result = mutableListOf<Conversation>()
        resolver.query(CONVERSATIONS, PROJECTION, null, null, "date DESC")?.use { c ->
            while (c.moveToNext()) {
                val recipients =
                    c
                        .getString(2)
                        .orEmpty()
                        .split(' ')
                        .mapNotNull { it.toLongOrNull()?.let(addresses::get) }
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
                        photoUri = if (recipients.size == 1) first.photoUri else null,
                    )
            }
        }
        // Android keeps no preview for a conversation whose newest message is an MMS.
        val texts = mms.latestTexts(result.filter { it.snippet.isEmpty() }.mapTo(HashSet()) { it.threadId })
        val withSnippets =
            result.map {
                val snippet = it.snippet.ifEmpty { texts[it.threadId].orEmpty().ifEmpty { MmsService.PHOTO } }
                it.copy(snippet = snippet.replace('\n', ' '))
            }
        return mergeSenderSpellings(withSnippets).also { latest = it }
    }

    /** One thread by id, for opening a chat directly (notification, inbox tap). */
    fun conversation(threadId: Long): Conversation? = loadConversations().firstOrNull { threadId in it.threadIds }

    /** Deletes whole threads from Android's message store (only the default SMS app may). */
    suspend fun delete(threadIds: Collection<Long>) =
        withContext(io) {
            threadIds.forEach { id -> resolver.delete(ContentUris.withAppendedId(THREADS, id), null, null) }
        }

    fun titleFor(recipients: List<String>): String = recipients.joinToString(", ") { contacts.find(it).name ?: it }

    companion object {
        val MMS_SMS: Uri = "content://mms-sms/".toUri()
        private val THREADS: Uri = "content://mms-sms/conversations".toUri()
        private val PROJECTION = arrayOf("_id", "date", "recipient_ids", "snippet", "read")
    }
}
