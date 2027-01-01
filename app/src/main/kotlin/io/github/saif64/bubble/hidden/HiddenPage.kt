package io.github.saif64.bubble.hidden

import io.github.saif64.bubble.R
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.data.Conversation
import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.design.listTime
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.maybe
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Screens
import io.github.saif64.bubble.sms.mms.MmsService
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One line of the Hidden page: a chat, or a single message with its whole text. */
data class HiddenRow(
    val key: String,
    val title: String,
    val photoUri: String?,
    val text: String,
    val time: String,
)

data class HiddenUiState(
    val chats: List<HiddenRow> = emptyList(),
    val messages: List<HiddenRow> = emptyList(),
)

/** Everything hidden, each with a way back; what it looks like is `rust/src/app/hidden.rs`. */
internal class HiddenPage(
    screens: Screens,
) : Page(screens, Route.Hidden, Kind.Hidden) {
    private class HiddenMessage(
        val message: Message,
        val chat: Conversation?,
        val name: String,
    )

    /** What is hidden now, newest first. */
    private class Loaded(
        val chats: List<Conversation>,
        val messages: List<HiddenMessage>,
    )

    private val yesterday = activity.getString(R.string.time_yesterday)
    private val loaded =
        combine(graph.conversations.conversations(), graph.hidden.items()) { chats, marks ->
            val threads = chats.flatMap { c -> c.threadIds.map { it to c } }.toMap()
            val messages =
                graph.messages
                    .byIds(marks.messages.keys)
                    .filter(marks::hidesAlone)
                    .sortedByDescending { it.date }

            // Contacts are asked here, off the main thread.
            fun named(m: Message): HiddenMessage {
                val chat = threads[m.threadId]
                return HiddenMessage(m, chat, chat?.title ?: graph.contacts.find(m.address).name ?: m.address)
            }
            Loaded(chats.filter { it.hidden }, messages.map(::named))
        }.onStart { graph.hidden.prune(graph.messages) }
            .flowOn(graph.io)
            .stateIn(scope, SharingStarted.WhileSubscribed(), null)

    override fun start() {
        show(loaded.filterNotNull()) { it.rows().packed() }
    }

    private fun Loaded.rows() =
        HiddenUiState(
            chats.map { HiddenRow("c${it.threadId}", it.title, it.photoUri, it.snippet, listTime(it.date, yesterday = yesterday)) },
            messages.map {
                val m = it.message
                val text = m.body.ifEmpty { MmsService.PHOTO }
                HiddenRow("m${m.id}", it.name, it.chat?.photoUri, text, listTime(m.date, yesterday = yesterday))
            },
        )

    /** As `Said` in `rust/src/app/hidden.rs`. */
    override fun said(
        what: Int,
        with: Answer,
    ) {
        if (what == 0) return back()
        val key = with.text()
        val chat = loaded.value?.chats?.find { "c${it.threadId}" == key }
        if (what == 1) {
            chat?.let { open(Route.Chat(it.threadId)) }
        } else {
            // On the app's scope, so leaving the page can't stop it half done.
            chat?.let { graph.scope.launch { graph.hidden.unhide(it) } }
            val message = loaded.value?.messages?.find { "m${it.message.id}" == key }
            message?.let { graph.scope.launch { graph.hidden.unhide(it.message) } }
        }
    }
}

/** As `Hidden::read` in `rust/src/app/hidden.rs` reads it; null while it is read. */
internal fun HiddenUiState?.packed(): Record {
    fun all(rows: List<HiddenRow>) = rows.map { record(it.key, it.title, it.photoUri, it.text, it.time) }
    return record(maybe(this?.let { record(all(chats), all(messages)) }))
}
