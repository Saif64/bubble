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

/** Reads threads straight from Android's message store (ADR-002). */
class ConversationRepository(
    private val resolver: ContentResolver,
    private val contacts: ContactLookup,
    private val io: CoroutineDispatcher,
) {
    fun conversations(): Flow<List<Conversation>> =
        resolver
            .changes(MMS_SMS)
            .map { loadConversations() }
            .flowOn(io)

    fun loadConversations(): List<Conversation> {
        val addresses = canonicalAddresses()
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
                        snippet = c.getString(3).orEmpty().ifEmpty { MmsService.PHOTO },
                        date = c.getLong(1),
                        unread = c.getInt(4) == 0,
                        photoUri = if (recipients.size == 1) first.photoUri else null,
                    )
            }
        }
        return result
    }

    /** One thread by id, for opening a chat directly (notification, inbox tap). */
    fun conversation(threadId: Long): Conversation? = loadConversations().firstOrNull { it.threadId == threadId }

    /** Deletes whole threads from Android's message store (only the default SMS app may). */
    suspend fun delete(threadIds: Collection<Long>) =
        withContext(io) {
            threadIds.forEach { id -> resolver.delete(ContentUris.withAppendedId(THREADS, id), null, null) }
        }

    fun titleFor(recipients: List<String>): String = recipients.joinToString(", ") { contacts.find(it).name ?: it }

    private fun canonicalAddresses(): Map<Long, String> {
        val map = HashMap<Long, String>()
        resolver.query(CANONICAL_ADDRESSES, arrayOf("_id", "address"), null, null, null)?.use { c ->
            while (c.moveToNext()) map[c.getLong(0)] = c.getString(1).orEmpty()
        }
        return map
    }

    companion object {
        val MMS_SMS: Uri = "content://mms-sms/".toUri()
        private val CONVERSATIONS: Uri = "content://mms-sms/conversations?simple=true".toUri()
        private val CANONICAL_ADDRESSES: Uri = "content://mms-sms/canonical-addresses".toUri()
        private val THREADS: Uri = "content://mms-sms/conversations".toUri()
        private val PROJECTION = arrayOf("_id", "date", "recipient_ids", "snippet", "read")
    }
}
