package io.github.saif64.bubble.search

import io.github.saif64.bubble.R
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.maybe
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Screens
import io.github.saif64.bubble.screen.Typed
import kotlinx.coroutines.flow.combine

/** What is searched for and found; what it looks like is `rust/src/app/search.rs`. */
internal class SearchPage(
    screens: Screens,
    search: Route.Search,
) : Page(screens, search, Kind.Search) {
    private val model =
        // Opened again, it still has what was searched for.
        model(keep = true) {
            SearchViewModel(
                graph.search,
                graph.messages,
                graph.conversations,
                graph.hidden,
                search.threadId.takeIf { it >= 0 },
                activity.applicationContext.getString(R.string.time_yesterday),
                graph.io,
            )
        }

    override fun start() {
        show(combine(model.state, model.query.words, ::Pair)) { (state, query) -> state.packed(query) }
    }

    /** As `Said` in `rust/src/app/search.rs`. */
    override fun said(
        what: Int,
        with: Answer,
    ) {
        when (what) {
            0 -> back()
            1 -> with.long()?.let { open(Route.Chat(it)) }
            2 -> model.query.typed(with.text().orEmpty())
        }
    }
}

/** As `Search::read` in `rust/src/app/search.rs` reads it. */
internal fun SearchUiState.packed(query: Typed.Words): Record =
    record(searched, chats.map { it.packed() }, messages.map { it.packed() }, query.text, query.version)

private fun SearchHit.packed(): Record =
    record(threadId, key, title, time, text, maybe(match?.let { record(it.first, it.last + 1) }), photoUri)
