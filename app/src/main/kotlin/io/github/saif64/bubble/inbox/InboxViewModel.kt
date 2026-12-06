package io.github.saif64.bubble.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.data.Conversation
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.design.listTime
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class InboxViewModel(
    repository: ConversationRepository,
    private val yesterday: String,
) : ViewModel() {
    val state: StateFlow<InboxUiState> =
        repository
            .conversations()
            .map { list -> InboxUiState(conversations = list.map { it.toItem() }, loading = false) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InboxUiState())

    private fun Conversation.toItem() = ConversationItem(threadId, title, snippet, listTime(date, yesterday = yesterday), unread, photoUri)
}
