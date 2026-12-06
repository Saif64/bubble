package io.github.saif64.bubble.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.data.Conversation
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.ThreadPrefsRepository
import io.github.saif64.bubble.design.listTime
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class InboxViewModel(
    repository: ConversationRepository,
    prefs: ThreadPrefsRepository,
    private val yesterday: String,
) : ViewModel() {
    val state: StateFlow<InboxUiState> =
        combine(repository.conversations(), prefs.pinned()) { list, pinned ->
            val items = list.map { it.toItem() }
            InboxUiState(
                pinned = pinned.mapNotNull { id -> items.find { it.threadId == id } },
                conversations = items,
                loading = false,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InboxUiState())

    private fun Conversation.toItem() = ConversationItem(threadId, title, snippet, listTime(date, yesterday = yesterday), unread, photoUri)
}
