package io.github.saif64.bubble.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.HiddenRepository
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.design.listTime
import io.github.saif64.bubble.screen.Typed
import io.github.saif64.bubble.smart.normalizeDigits
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

/** Search everything, or one chat when [threadId] is set (the profile's Search). Runs entirely on the phone. */
class SearchViewModel(
    private val index: SearchIndex,
    private val messages: MessageRepository,
    private val conversations: ConversationRepository,
    private val hidden: HiddenRepository,
    private val threadId: Long?,
    private val yesterday: String,
    io: CoroutineDispatcher,
) : ViewModel() {
    val query = Typed()

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val state: StateFlow<SearchUiState> =
        query.words
            .map { it.text.trim() }
            .distinctUntilChanged()
            .debounce(DELAY_MS)
            .mapLatest(::search)
            .flowOn(io)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    private suspend fun search(q: String): SearchUiState {
        if (q.isEmpty()) return SearchUiState()
        val all = conversations.current()
        // Every Android thread to its chat: a merged chat (ADR-008) spans several.
        val threads = all.flatMap { c -> c.threadIds.map { it to c } }.toMap()
        val scope = threadId?.let { threads[it]?.threadIds ?: listOf(it) }
        val chats =
            if (threadId != null) {
                emptyList()
            } else {
                all
                    .filter { c -> !c.hidden }
                    .filter { c -> c.title.contains(q, ignoreCase = true) || c.addresses.any { it.contains(q) } }
                    .map {
                        SearchHit(
                            it.threadId,
                            "c${it.threadId}",
                            it.title,
                            listTime(it.date, yesterday = yesterday),
                            it.snippet,
                            photoUri = it.photoUri,
                        )
                    }
            }
        // Inside a hidden chat the lock is already open; a message hidden on its own never turns up.
        val marks = hidden.now()
        val found =
            messages
                .byIds(index.search(q))
                .filter { if (scope == null) !marks.hides(it) else it.threadId in scope && !marks.hidesAlone(it) }
                .sortedByDescending { it.date }
                .map { m ->
                    val thread = threads[m.threadId]
                    val (text, match) = snippet(m.body, q)
                    SearchHit(
                        thread?.threadId ?: m.threadId,
                        "m${m.id}",
                        thread?.title ?: m.address,
                        listTime(m.date, yesterday = yesterday),
                        text,
                        match,
                        thread?.photoUri,
                    )
                }
        return SearchUiState(chats, found, q)
    }

    private companion object {
        const val DELAY_MS = 80L
    }
}

/**
 * The part of [body] to show for a match of [query]: the first word of the query found (Bangla digits compared as
 * ASCII, "taka" also as "টাকা"), with the text before it shortened so the match stays visible on one line.
 */
fun snippet(
    body: String,
    query: String,
): Pair<String, IntRange?> {
    val flat = body.replace('\n', ' ')
    val plain = normalizeDigits(flat)
    val words = normalizeDigits(query).split(Regex("""\s+"""))
    val found = words.firstNotNullOfOrNull { findWord(plain, it) } ?: return flat to null
    val at = found.first
    var cut = if (at > LEAD) at - LEAD + 1 else 0
    // Splitting a Bangla letter from its vowel sign breaks the shaping: never cut before a mark, and
    // highlight whole words.
    while (cut in 1 until at && flat[cut].isMark()) cut++
    val text = if (cut > 0) "…" + flat.substring(cut) else flat
    var start = at - cut + if (cut > 0) 1 else 0
    var end = start + found.count()
    while (start > 0 && text[start - 1].continuesWord()) start--
    while (end < text.length && text[end].continuesWord()) end++
    return text to (start until end)
}

/** Where [text] has [word]: as typed at the start of a word, else as it sounds in Bangla, else anywhere as typed. */
private fun findWord(
    text: String,
    word: String,
): IntRange? {
    val typed = spellings(word).flatMap { Regex(Regex.escape(it), RegexOption.IGNORE_CASE).findAll(text).toList() }.map { it.range }
    return typed.find { it.first == 0 || !text[it.first - 1].continuesWord() } ?: findBySound(text, word) ?: typed.firstOrNull()
}

private fun Char.isMark() = category == CharCategory.NON_SPACING_MARK || category == CharCategory.COMBINING_SPACING_MARK

// U+200C and U+200D (zero-width non-joiner and joiner) sit inside Bangla words.
private fun Char.continuesWord() = isLetterOrDigit() || isMark() || this == '\u200C' || this == '\u200D'

private const val LEAD = 24
