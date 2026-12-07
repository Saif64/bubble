package io.github.saif64.bubble.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.Conversation
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.data.SettingsRepository
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.data.ThreadPrefsRepository
import io.github.saif64.bubble.design.listTime
import io.github.saif64.bubble.smart.SmartCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Inbox selection (select mode, what's chosen, what waits for the delete sheet) and the smart inbox filter. */
private data class Selection(
    val on: Boolean = false,
    val ids: Set<Long> = emptySet(),
    val deleting: Set<Long> = emptySet(),
    val filter: String = Filters.ALL,
    val filterOpen: Boolean = false,
    val cleanup: PendingCleanup? = null,
)

/** Old codes or promos waiting for the one-time yes before the first cleanup of their kind. */
private data class PendingCleanup(
    val kind: SmartCategory,
    val ids: List<Long>,
    val window: String,
)

class InboxViewModel(
    private val conversations: ConversationRepository,
    private val prefs: ThreadPrefsRepository,
    private val messages: MessageRepository,
    private val settings: SettingsRepository,
    private val smart: SmartRepository,
    scheduled: Flow<Int>,
    private val yesterday: String,
    private val hours: (Int) -> String,
    private val days: (Int) -> String,
    private val logLine: (SmartCategory, Int) -> String,
) : ViewModel() {
    private val selection = MutableStateFlow(Selection())
    private val pinned = prefs.pinned().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val muted = prefs.muted().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // The slow sources keep their last value while the inbox is off screen. Coming back shows it at once and
    // reloads behind it, instead of holding back the filter menu and every other tap until the reload ends.
    private val threads = conversations.conversations().keepLast()
    private val categories = smart.threadCategories().keepLast()

    private fun <T : Any> Flow<T>.keepLast(): Flow<T> = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null).filterNotNull()

    val state: StateFlow<InboxUiState> =
        combine(
            threads,
            pinned,
            settings.settings,
            selection,
            combine(categories, scheduled, ::Pair),
        ) { list, pins, s: AppSettings, sel, (cats, waiting) ->
            val items = list.map { it.toItem() }

            fun inAll(id: Long) = cats[id].let { it != SmartRepository.BLOCKED && !(s.promosOutOfInbox && it == SmartCategory.Promos.name) }

            fun shown(id: Long) = if (sel.filter == Filters.ALL) inAll(id) else (cats[id] ?: SmartCategory.People.name) == sel.filter
            InboxUiState(
                pinned = pins.mapNotNull { id -> items.find { it.threadId == id } },
                conversations = items.filter { shown(it.threadId) },
                loading = false,
                selecting = sel.on,
                selected = sel.ids,
                swipeRight = s.swipeRight,
                swipeLeft = s.swipeLeft,
                deleting = sel.deleting,
                filter = sel.filter,
                filterOpen = sel.filterOpen,
                filters = filters(items.map { it.threadId }, cats, s, ::inAll) + FilterEntry(Filters.SCHEDULED, waiting),
                cleanup = sel.cleanup?.let { Cleanup(it.kind.name, it.ids.size, it.window) },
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
                selection.update { it.copy(deleting = emptySet(), cleanup = null) }
            }

            InboxEvent.Filter -> {
                selection.update { it.copy(filterOpen = true) }
            }

            InboxEvent.CloseFilter -> {
                selection.update { it.copy(filterOpen = false) }
            }

            is InboxEvent.PickFilter -> {
                selection.update { it.copy(filter = event.key, filterOpen = false) }
            }

            InboxEvent.ConfirmCleanup -> {
                confirmCleanup()
            }

            InboxEvent.MoveToPeople -> {
                finish { ids ->
                    smart.moveToPeople(conversations.loadConversations().filter { it.threadId in ids }.flatMap { it.addresses })
                }
            }

            else -> {
                // Opening chats, search, filter, New message and Settings are navigation, handled by the screen's host.
            }
        }
    }

    init {
        viewModelScope.launch { cleanUp() }
    }

    /**
     * Auto-deletion (spec §12): removes codes and promos past their window. The first time for each kind it asks
     * with the delete sheet instead, and stays paused until the user says yes.
     */
    private suspend fun cleanUp() {
        val s = settings.settings.first()
        val expired = smart.expired(s, System.currentTimeMillis())
        for ((kind, ids) in expired) {
            val agreed = if (kind == SmartCategory.Codes) s.codeCleanupAgreed else s.promoCleanupAgreed
            if (agreed) {
                delete(kind, ids)
            } else {
                val window = if (kind == SmartCategory.Codes) hours(s.codeHours) else days(s.promoDays)
                selection.update { it.copy(cleanup = PendingCleanup(kind, ids, window)) }
                return
            }
        }
    }

    private fun confirmCleanup() {
        val pending = selection.value.cleanup ?: return
        selection.update { it.copy(cleanup = null) }
        viewModelScope.launch {
            settings.update {
                if (pending.kind ==
                    SmartCategory.Codes
                ) {
                    it.copy(codeCleanupAgreed = true)
                } else {
                    it.copy(promoCleanupAgreed = true)
                }
            }
            delete(pending.kind, pending.ids)
            cleanUp()
        }
    }

    private suspend fun delete(
        kind: SmartCategory,
        ids: List<Long>,
    ) {
        smart.delete(ids)
        settings.update { it.copy(deletionLog = listOf(logLine(kind, ids.size)) + it.deletionLog) }
    }

    /** The filter menu's lines with counts; categories switched off in Settings aren't listed. */
    private fun filters(
        ids: List<Long>,
        cats: Map<Long, String>,
        s: AppSettings,
        inAll: (Long) -> Boolean,
    ): List<FilterEntry> {
        fun count(key: String) = ids.count { (cats[it] ?: SmartCategory.People.name) == key }
        return buildList {
            add(FilterEntry(Filters.ALL, ids.count(inAll)))
            add(FilterEntry(SmartCategory.People.name, count(SmartCategory.People.name)))
            if (s.smartCodes) add(FilterEntry(SmartCategory.Codes.name, count(SmartCategory.Codes.name)))
            if (s.smartMoney) add(FilterEntry(SmartCategory.Money.name, count(SmartCategory.Money.name)))
            if (s.smartPromos) add(FilterEntry(SmartCategory.Promos.name, count(SmartCategory.Promos.name)))
            if (s.smartUnknown) add(FilterEntry(SmartCategory.Unknown.name, count(SmartCategory.Unknown.name)))
            add(FilterEntry(SmartRepository.BLOCKED, count(SmartRepository.BLOCKED)))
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
