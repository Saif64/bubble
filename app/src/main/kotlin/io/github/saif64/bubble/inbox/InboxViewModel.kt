package io.github.saif64.bubble.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.Conversation
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.data.SettingsRepository
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.data.ThreadPrefsRepository
import io.github.saif64.bubble.design.listTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Inbox selection: whether select mode is on, what's chosen, and what waits for the delete sheet. */
private data class Selection(
    val on: Boolean = false,
    val ids: Set<Long> = emptySet(),
    val deleting: Set<Long> = emptySet(),
)

class InboxViewModel(
    private val conversations: ConversationRepository,
    private val prefs: ThreadPrefsRepository,
    private val messages: MessageRepository,
    settings: SettingsRepository,
    private val yesterday: String,
) : ViewModel() {
    private val selection = MutableStateFlow(Selection())
    private val pinned = prefs.pinned().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val muted = prefs.muted().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val state: StateFlow<InboxUiState> =
        combine(conversations.conversations(), pinned, settings.settings, selection) { list, pins, s: AppSettings, sel ->
            val items = list.map { it.toItem() }
            InboxUiState(
                pinned = pins.mapNotNull { id -> items.find { it.threadId == id } },
                conversations = items,
                loading = false,
                selecting = sel.on,
                selected = sel.ids,
                swipeRight = s.swipeRight,
                swipeLeft = s.swipeLeft,
                deleting = sel.deleting,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InboxUiState())

    fun onEvent(event: InboxEvent) {
        when (event) {
            InboxEvent.Edit -> {
                selection.value = Selection(on = true)
            }

            InboxEvent.Done -> {
                selection.value = Selection()
            }

            is InboxEvent.LongPress -> {
                selection.value = Selection(on = true, ids = setOf(event.threadId))
            }

            is InboxEvent.ToggleSelect -> {
                selection.update {
                    it.copy(
                        ids =
                            if (event.threadId in
                                it.ids
                            ) {
                                it.ids - event.threadId
                            } else {
                                it.ids + event.threadId
                            },
                    )
                }
            }

            InboxEvent.SelectAll -> {
                selectAll()
            }

            InboxEvent.Read -> {
                finish { ids -> ids.forEach { messages.markRead(it) } }
            }

            InboxEvent.Pin -> {
                finish { ids -> setPinned(ids, !pinned.value.containsAll(ids)) }
            }

            InboxEvent.Mute -> {
                finish { ids -> setMuted(ids, !muted.value.containsAll(ids)) }
            }

            InboxEvent.Delete -> {
                selection.update { it.copy(deleting = it.ids) }
            }

            is InboxEvent.Swipe -> {
                swipe(event.threadId, if (event.right) state.value.swipeRight else state.value.swipeLeft)
            }

            InboxEvent.ConfirmDelete -> {
                confirmDelete()
            }

            InboxEvent.Dismiss -> {
                selection.update { it.copy(deleting = emptySet()) }
            }

            else -> {
                // Opening chats, search, filter, New message and Settings are navigation, handled by the screen's host.
            }
        }
    }

    private fun selectAll() {
        val all =
            state.value.conversations
                .map { it.threadId }
                .toSet()
        selection.update { it.copy(ids = if (it.ids == all) emptySet() else all) }
    }

    private fun swipe(
        threadId: Long,
        action: SwipeAction,
    ) {
        val ids = setOf(threadId)
        viewModelScope.launch {
            when (action) {
                SwipeAction.Pin -> {
                    setPinned(ids, threadId !in pinned.value)
                }

                SwipeAction.Read -> {
                    messages.markRead(threadId)
                }

                SwipeAction.Mute -> {
                    setMuted(ids, threadId !in muted.value)
                }

                SwipeAction.Delete -> {
                    selection.update { it.copy(deleting = ids) }
                }

                SwipeAction.Off -> {}
            }
        }
    }

    /** Runs a select-mode action on the chosen chats, then leaves select mode. */
    private fun finish(action: suspend (Set<Long>) -> Unit) {
        val ids = selection.value.ids
        selection.value = Selection()
        if (ids.isNotEmpty()) viewModelScope.launch { action(ids) }
    }

    private fun confirmDelete() {
        val ids = selection.value.deleting
        selection.value = Selection()
        viewModelScope.launch { conversations.delete(ids) }
    }

    private suspend fun setPinned(
        ids: Set<Long>,
        on: Boolean,
    ) = ids.forEach { prefs.setPinned(it, on) }

    private suspend fun setMuted(
        ids: Set<Long>,
        on: Boolean,
    ) = ids.forEach { prefs.setMuted(it, on) }

    private fun Conversation.toItem() = ConversationItem(threadId, title, snippet, listTime(date, yesterday = yesterday), unread, photoUri)
}
