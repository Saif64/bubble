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
)

class InboxViewModel(
    private val conversations: ConversationRepository,
    private val prefs: ThreadPrefsRepository,
    private val messages: MessageRepository,
    private val settings: SettingsRepository,
    private val smart: SmartRepository,
    scheduled: Flow<Int>,
    private val yesterday: String,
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
        ) { list, pins, s: AppSettings, sel, (threadCats, waiting) ->
            val items = list.map { it.toItem() }
            // A merged chat (ADR-008) takes the category of its newest thread that has one.
            val cats = list.mapNotNull { c -> c.threadIds.firstNotNullOfOrNull(threadCats::get)?.let { c.threadId to it } }.toMap()

            fun inAll(id: Long) = cats[id].let { it != SmartRepository.BLOCKED && !(s.promosOutOfInbox && it == SmartCategory.Promos.name) }

            val pinnedChats = pins.mapNotNull { id -> list.find { id in it.threadIds } }.distinct()

            fun shown(id: Long) = if (sel.filter == Filters.ALL) inAll(id) else (cats[id] ?: SmartCategory.People.name) == sel.filter
            InboxUiState(
                pinned = pinnedChats.map { it.toItem() },
                // As on iOS, a pinned chat lives only in the grid above; select mode hides the grid and lists it again.
                conversations = items.filter { shown(it.threadId) && (sel.on || pinnedChats.none { p -> p.threadId == it.threadId }) },
                loading = false,
                selecting = sel.on,
                selected = sel.ids,
                swipeRight = s.swipeRight,
                swipeLeft = s.swipeLeft,
                deleting = sel.deleting,
                filter = sel.filter,
                filterOpen = sel.filterOpen,
                filters = filters(items.map { it.threadId }, cats, s, ::inAll) + FilterEntry(Filters.SCHEDULED, waiting),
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
                finish { ids -> everyThread(ids).forEach { messages.markRead(it) } }
            }

            InboxEvent.Pin -> {
                finish { ids -> setPinned(everyThread(ids), !pinnedChats().containsAll(ids)) }
            }

            InboxEvent.Mute -> {
                finish { ids -> setMuted(everyThread(ids), !muted.value.containsAll(everyThread(ids))) }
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

            InboxEvent.Filter -> {
                selection.update { it.copy(filterOpen = true) }
            }

            InboxEvent.CloseFilter -> {
                selection.update { it.copy(filterOpen = false) }
            }

            is InboxEvent.PickFilter -> {
                selection.update { it.copy(filter = event.key, filterOpen = false) }
            }

            InboxEvent.MoveToPeople -> {
                finish { ids ->
                    val chats = conversations.loadConversations().filter { it.threadId in ids }
                    smart.moveToPeople(chats.flatMap { it.addresses + it.aliases })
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

    /** Auto-deletion (spec §12): removes codes and promos past the windows the user turned on in Smart inbox settings. */
    private suspend fun cleanUp() {
        val expired = smart.expired(settings.settings.first(), System.currentTimeMillis())
        for ((kind, ids) in expired) delete(kind, ids)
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
                    setPinned(everyThread(ids), threadId !in pinnedChats())
                }

                SwipeAction.Read -> {
                    everyThread(ids).forEach { messages.markRead(it) }
                }

                SwipeAction.Mute -> {
                    setMuted(everyThread(ids), !muted.value.containsAll(everyThread(ids)))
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
        viewModelScope.launch { conversations.delete(everyThread(ids)) }
    }

    /** The chats shown pinned, by their [Conversation.threadId]. */
    private fun pinnedChats() = state.value.pinned.mapTo(HashSet()) { it.threadId }

    /** Every Android thread behind these chats: a merged chat (ADR-008) acts on all of its spellings. */
    private fun everyThread(ids: Collection<Long>): Set<Long> =
        ids.flatMapTo(HashSet()) { conversations.known(it)?.threadIds ?: listOf(it) }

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
