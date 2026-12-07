package io.github.saif64.bubble.search

import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.data.MessageFts
import io.github.saif64.bubble.data.MessageFtsDao
import io.github.saif64.bubble.data.MessageMeta
import io.github.saif64.bubble.data.MessageMetaDao
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.smart.normalizeDigits

/**
 * Keeps the FTS index and the smart inbox in step with Android's message store (spec §8): new rows are added by
 * id, and rows whose messages are gone are removed. [classify] files each new batch (received texts only).
 */
class SearchIndex(
    private val fts: MessageFtsDao,
    private val messages: MessageRepository,
    private val meta: MessageMetaDao,
    private val classify: suspend (List<Message>) -> List<MessageMeta>,
) {
    suspend fun sync() {
        val indexed = fts.ids(SMS).toSet()
        val current = messages.allIds()
        (indexed - current).chunked(CHUNK).forEach {
            fts.delete(SMS, it)
            meta.delete(it)
        }
        // SMS and MMS number their rows separately; MMS ids are stored negative.
        val last = indexed.maxOfOrNull { it }?.coerceAtLeast(0) ?: 0
        val lastMms = -(indexed.minOfOrNull { it }?.coerceAtMost(0) ?: 0)
        messages.since(last, lastMms).chunked(CHUNK).forEach { batch ->
            meta.upsertAll(classify(batch))
            fts.insert(batch.map { MessageFts(SMS, it.id, it.address, normalizeDigits(it.body)) })
        }
    }

    /** Ids of messages matching every word of [query], newest first. Each word matches as a prefix ("টিকেট" finds "টিকেটের"). */
    suspend fun search(query: String): List<Long> {
        val match = matchOf(query) ?: return emptyList()
        return fts.search(match)
    }

    private companion object {
        const val SMS = "sms"
        const val CHUNK = 500
    }
}

/** An FTS MATCH expression: each word quoted, as a prefix; FTS syntax in the input is dropped. Null when empty. */
fun matchOf(query: String): String? {
    val words = normalizeDigits(query).split(Regex("""\s+""")).map { it.replace(Regex("""["*^():]"""), "") }.filter { it.isNotBlank() }
    return words.takeIf { it.isNotEmpty() }?.joinToString(" ") { "\"$it\"*" }
}
