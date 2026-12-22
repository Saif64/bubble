package io.github.saif64.bubble.search

import io.github.saif64.bubble.data.IndexState
import io.github.saif64.bubble.data.IndexStateDao
import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.data.MessageFts
import io.github.saif64.bubble.data.MessageFtsDao
import io.github.saif64.bubble.data.MessageMeta
import io.github.saif64.bubble.data.MessageMetaDao
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.normalizeDigits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

/**
 * Keeps the FTS index and the smart inbox in step with Android's message store (spec §8, ADR-011). Only messages
 * newer than the last sync are read; ids are compared in full only when the message count shows a deletion.
 * [classify] files each batch (received texts only).
 */
class SearchIndex(
    private val fts: MessageFtsDao,
    private val messages: MessageRepository,
    private val meta: MessageMetaDao,
    private val state: IndexStateDao,
    private val classify: suspend (List<Message>) -> List<MessageMeta>,
) {
    // The receiver, a "Move to" and the running sync can all file at once.
    private val lock = Mutex()
    private val current = MutableStateFlow(false)

    /** True once every text is filed by today's rules: nothing may be deleted by category before that. */
    val upToDate: StateFlow<Boolean> = current

    suspend fun sync() =
        lock.withLock {
            val known = state.get()
            if (known == null || known.rules != RULES) {
                compare(refile = known?.rules != RULES)
            } else {
                // Counted first: a text arriving in between is read again next time rather than missed.
                val count = messages.count()
                val new = messages.since(known.lastSms, known.lastMms)
                new.chunked(CHUNK).forEach { add(it) }
                if (count == known.count + new.size) {
                    if (new.isNotEmpty()) state.put(known.after(new, count))
                } else {
                    compare(refile = false)
                }
            }
            current.value = true
        }

    /** Files these chats again: after "Move to …", a block or unblock, or a first reply to an unknown number. */
    suspend fun refile(threadIds: Collection<Long>) = lock.withLock { file(messages.load(threadIds.toList())) }

    /** Files one text that has just arrived while the index isn't running, so the inbox opens sorted. */
    suspend fun fileNow(filed: MessageMeta) = lock.withLock { meta.upsert(filed) }

    private suspend fun add(batch: List<Message>) {
        file(batch)
        fts.insert(batch.map { MessageFts(SMS, it.id, it.address, normalizeDigits(it.body)) })
        // Answering an unknown number makes it one of the people (spec §10).
        val answered = batch.filter { it.outgoing }.map { it.threadId }.distinct()
        answered.filter { meta.holds(it, SmartCategory.Unknown.name) }.forEach { file(messages.load(it)) }
    }

    private suspend fun file(batch: List<Message>) {
        val filed = classify(batch)
        if (filed.isEmpty()) return
        // A reaction kept on this phone lives in the same row.
        val reactions = meta.allReactions().associate { it.providerId to it.reaction }
        meta.upsertAll(filed.map { it.copy(reaction = reactions[it.providerId]) })
    }

    /** Compares every id with the store. With [refile], files every text again. */
    private suspend fun compare(refile: Boolean) {
        val indexed = fts.ids(SMS).toHashSet()
        val stored = messages.allIds()
        val count = messages.count()
        (indexed - stored).chunked(CHUNK).forEach {
            fts.delete(SMS, it)
            meta.delete(it)
        }
        (if (refile) stored else stored - indexed).chunked(CHUNK).forEach { ids ->
            val batch = messages.byIds(ids)
            file(batch)
            val missing = batch.filter { it.id !in indexed }
            if (missing.isNotEmpty()) fts.insert(missing.map { MessageFts(SMS, it.id, it.address, normalizeDigits(it.body)) })
        }
        state.put(
            IndexState(
                // SMS and MMS number their rows separately; MMS ids are negative here.
                lastSms = stored.maxOrNull()?.coerceAtLeast(0) ?: 0,
                lastMms = -(stored.minOrNull()?.coerceAtMost(0) ?: 0),
                count = count,
                rules = RULES,
            ),
        )
    }

    private fun IndexState.after(
        new: List<Message>,
        count: Int,
    ) = copy(
        lastSms = maxOf(lastSms, new.maxOf { it.id }),
        lastMms = maxOf(lastMms, -new.minOf { it.id }),
        count = count,
    )

    /**
     * Ids of messages matching every word of [query]. Each word matches as a prefix ("টিকেট" finds "টিকেটের"), and an
     * amount however it is grouped. One search per spelling: how FTS reads OR differs between SQLite builds.
     */
    suspend fun search(query: String): List<Long> {
        val words = normalizeDigits(query).split(Regex("""\s+""")).map(::spellings)
        return (0 until words.maxOf { it.size })
            .mapNotNull { i -> matchOf(words.joinToString(" ") { it.getOrElse(i) { _ -> it.first() } }) }
            .flatMap { fts.search(it) }
            .distinct()
    }

    companion object {
        /** Raise this when the classifier's rules change: every text is then filed again, once. */
        const val RULES = 2
        private const val SMS = "sms"
        private const val CHUNK = 500
    }
}

private val amount = Regex("""৳?([1-9][0-9,]{3,})(\.[0-9]*)?""")

/**
 * [word] and, when it is an amount, the other ways a text may write it: "150000" is also "1,50,000" and "150,000".
 * Digits must already be ASCII. A number starting with 0 is a phone's or an ID, and stays as typed.
 */
fun spellings(word: String): List<String> {
    val (whole, rest) = amount.matchEntire(word)?.destructured ?: return listOf(word)
    val digits = whole.replace(",", "")
    // Past ten digits it is a number to call or a reference.
    if (digits.length !in 4..10) return listOf(word)
    val lakh = taka(digits.toLong() * 100).removePrefix("৳")
    // Always these four in this order: with two amounts in a query, both are tried in the same grouping.
    return listOf(word, digits + rest, lakh + rest, "%,d".format(Locale.ENGLISH, digits.toLong()) + rest)
}

/** An FTS MATCH expression: each word quoted, as a prefix; FTS syntax in the input is dropped. Null when empty. */
fun matchOf(query: String): String? {
    val words = normalizeDigits(query).split(Regex("""\s+""")).map { it.replace(Regex("""["*^():]"""), "") }.filter { it.isNotBlank() }
    return words.takeIf { it.isNotEmpty() }?.joinToString(" ") { "\"$it\"*" }
}
