package io.github.saif64.bubble.chat

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.data.Conversation
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.sms.Sim
import io.github.saif64.bubble.sms.Sims
import io.github.saif64.bubble.sms.SmsSender
import io.github.saif64.bubble.sms.smsParts
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChatViewModel(
    private val threadId: Long,
    conversations: ConversationRepository,
    private val messages: MessageRepository,
    private val sender: SmsSender,
    private val sims: Sims,
    private val io: CoroutineDispatcher,
    private val today: String,
    private val yesterday: String,
) : ViewModel() {
    /** The composer's text. Kept here so a draft survives rotation. */
    val draft = TextFieldState()

    private val conversation = MutableStateFlow<Conversation?>(null)
    private val activeSims = MutableStateFlow<List<Sim>>(emptyList())
    private val defaultSubId = MutableStateFlow(-1)
    private val chosenSubId = MutableStateFlow<Int?>(null)
    private val infoFor = MutableStateFlow<Long?>(null)

    init {
        viewModelScope.launch {
            withContext(io) {
                conversation.value = conversations.conversation(threadId)
                activeSims.value = sims.active()
                defaultSubId.value = sims.defaultSubId()
            }
        }
    }

    private val settings = combine(activeSims, defaultSubId, chosenSubId, infoFor, ::Settings)

    // Rows are rebuilt only when the thread or a setting changes, off the main thread; typing doesn't touch them.
    private val thread =
        combine(messages.messages(threadId), settings) { list, s ->
            ThreadRows(
                chatRows(list, s.sims, s.infoFor, System.currentTimeMillis(), today, yesterday),
                simFor(s.sims, list, s.chosen, s.default),
            )
        }.flowOn(io)

    val state: StateFlow<ChatUiState> =
        combine(conversation, thread, snapshotFlow { draft.text.toString() }) { c, t, text ->
            val address = c?.addresses?.singleOrNull()
            ChatUiState(
                title = c?.title.orEmpty(),
                photoUri = c?.photoUri,
                callNumber = address?.takeIf { a -> a.any(Char::isDigit) && a.none(Char::isLetter) },
                rows = t.rows,
                sim = t.sim,
                parts = smsParts(text).takeIf { it.parts > 1 },
                canSend = address != null && text.isNotBlank(),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChatUiState())

    /** Called while the chat is on screen: when it opens and whenever a new text arrives in it. */
    fun markRead() {
        viewModelScope.launch { messages.markRead(threadId) }
    }

    fun onEvent(event: ChatEvent) {
        when (event) {
            ChatEvent.Send -> send()

            ChatEvent.SwitchSim -> switchSim()

            is ChatEvent.Retry -> viewModelScope.launch(io) { sender.retry(event.id) }

            is ChatEvent.ToggleInfo -> infoFor.update { if (it == event.id) null else event.id }

            // shortcut: Profile opens in slice 5 and the + sheet (Attach) in slice 12b; until then these taps do nothing.
            else -> Unit
        }
    }

    private fun send() {
        val address = conversation.value?.addresses?.singleOrNull() ?: return
        val body = draft.text.toString().trim()
        if (body.isEmpty()) return
        val subId = state.value.sim?.subId ?: defaultSubId.value
        draft.clearText()
        viewModelScope.launch {
            // Nothing was stored, so give the text back rather than lose it.
            if (withContext(io) { sender.send(address, body, subId) } == null) draft.setTextAndPlaceCursorAtEnd(body)
        }
    }

    private fun switchSim() {
        val list = activeSims.value
        val current = state.value.sim ?: return
        chosenSubId.value = list[(list.indexOf(current) + 1) % list.size].subId
    }

    private data class ThreadRows(
        val rows: List<ChatRow>,
        val sim: Sim?,
    )

    private data class Settings(
        val sims: List<Sim>,
        val default: Int,
        val chosen: Int?,
        val infoFor: Long?,
    )
}
