package io.github.saif64.bubble.search

import io.github.saif64.bubble.data.MessageFts
import io.github.saif64.bubble.data.MessageFtsDao
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.smart.normalizeDigits

/**
 * Keeps the FTS index in step with Android's message store (spec §8): new rows are added by id, and rows whose
 * messages are gone are removed. Text is stored with Bangla digits made ASCII; nothing else leaves the provider.
 */
class SearchIndex(
    private val fts: MessageFtsDao,
    private val messages: MessageRepository,
) {
    suspend fun sync() {
        val indexed = fts.ids(SMS).toSet()
        val current = messages.allIds()
        (indexed - current).chunked(CHUNK).forEach { fts.delete(SMS, it) }
        val last = fts.lastId(SMS) ?: 0
        messages.since(last).chunked(CHUNK).forEach { batch ->
            fts.insert(batch.map { MessageFts(SMS, it.id, it.address, normalizeDigits(it.body)) })
        }
    }

    /** Ids of SMS matching every word of [query], newest first. Each word matches as a prefix ("টিকেট" finds "টিকেটের"). */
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
