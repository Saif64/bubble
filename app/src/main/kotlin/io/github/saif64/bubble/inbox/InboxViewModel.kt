package io.github.saif64.bubble.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.BlockRepository
import io.github.saif64.bubble.data.BlockRule
import io.github.saif64.bubble.data.Conversation
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.Draft
import io.github.saif64.bubble.data.HiddenRepository
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.data.MoneyTotals
import io.github.saif64.bubble.data.SettingsRepository
import io.github.saif64.bubble.data.SmartMessage
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.data.ThreadPayment
import io.github.saif64.bubble.data.ThreadPrefsRepository
import io.github.saif64.bubble.data.UpcomingText
import io.github.saif64.bubble.data.isBlocked
import io.github.saif64.bubble.design.listTime
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.schedule.Reminders
import io.github.saif64.bubble.search.SearchIndex
import io.github.saif64.bubble.smart.Balance
import io.github.saif64.bubble.smart.Balances
import io.github.saif64.bubble.smart.CodePurposes
import io.github.saif64.bubble.smart.ComingUp
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.Notices
import io.github.saif64.bubble.smart.Parcel
import io.github.saif64.bubble.smart.Questions
import io.github.saif64.bubble.smart.Senders
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.SmartClassifier
import io.github.saif64.bubble.smartinbox.signedTaka
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TICK_MS = 5_000L

/** Needs a reply looks this far back. */
private const val REPLY_DAYS = 7L

private val sectionKeys = HomeSection.entries.mapTo(HashSet()) { it.filter }

/** Inbox selection (select mode, what's chosen, what waits for the delete sheet) and the smart inbox filter. */
private data class Selection(
    val on: Boolean = false,
    val ids: Set<Long> = emptySet(),
    val deleting: Set<Long> = emptySet(),
    val filter: String = Filters.ALL,
    val filterOpen: Boolean = false,
    /** The chat whose menu is open. */
    val menu: Long? = null,
    /** The chats "Move to …" is choosing a category for. */
    val moving: Set<Long> = emptySet(),
    /** The Clean up sheet is open. */
    val cleaning: Boolean = false,
)

class InboxViewModel(
    private val conversations: ConversationRepository,
    private val prefs: ThreadPrefsRepository,
    private val messages: MessageRepository,
    private val settings: SettingsRepository,
    private val smart: SmartRepository,
    private val index: SearchIndex,
    private val blocks: BlockRepository,
    private val hidden: HiddenRepository,
    drafts: Flow<List<Draft>>,
    scheduled: Flow<Int>,
    private val contacts: (String) -> String,
    private val yesterday: String,
    private val monthSoFar: (String) -> String,
    private val logLine: (SmartCategory, Int) -> String,
    private val reminders: Reminders,
    /** Each account's last balance (v2.5.1); none when the texts can't be read. */
    private val balances: suspend () -> List<Balance> = { emptyList() },
    /** What the texts say is coming up, soonest first (v2.6). */
    private val comingUp: suspend () -> List<UpcomingText> = { emptyList() },
) : ViewModel() {
    /** Everything the inbox shows is put together off the main thread: 600 rows are too many to make between two frames. */
    private val background = viewModelScope + Dispatchers.Default

    private val selection = MutableStateFlow(Selection())
    private val pinned = prefs.pinned().keepLast()
    private val muted = prefs.muted().stateIn(background, SharingStarted.Eagerly, emptyList())

    // The slow sources keep their last value while the inbox is off screen. Coming back shows it at once and
    // reloads behind it, instead of holding back the filter menu and every other tap until the reload ends.
    private val threads = conversations.conversations().keepLast()
    private val categories = smart.threadCategories().keepLast()

    private val codes = smart.newestCodes().keepLast()
    private val payments = smart.latestPayments().keepLast()
    private val month = smart.thisMonth().keepLast()
    private val copied = MutableStateFlow(emptySet<Long>())
    private val pendingDelete = PendingDelete(viewModelScope) { if (it.cleanUp) deleteOld(it.ids) else messages.delete(it.ids) }

    private fun <T : Any> Flow<T>.keepLast(): Flow<T> = stateIn(background, SharingStarted.WhileSubscribed(5_000), null).filterNotNull()

    // Ticks every few seconds, and only while a ticket shows: enough for a bar that drains over five minutes.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val ticket: StateFlow<Fresh> =
        combine(codes, settings.settings, copied, pendingDelete.waiting) { list, s, done, waiting ->
            Tickets(if (s.smartCodes) list else emptyList(), done, waiting?.ids.orEmpty())
        }.transformLatest { t ->
            do {
                val now = System.currentTimeMillis()
                val state = freshCode(t.codes, now, t.hidden)?.toTicket(now, t.copied)
                val count = t.codes.count { it.message.id > 0 && it.message.id !in t.hidden && now - it.message.date < FRESH_CODE_MS }
                emit(Fresh(state, count))
                if (state != null) delay(state.remainingMs.coerceIn(1, TICK_MS))
            } while (state != null)
        }.stateIn(background, SharingStarted.WhileSubscribed(5_000), Fresh(null, 0))

    private val money = combine(payments, month, ::Pair)
    private val perChat =
        combine(muted, drafts, ticket.map { it.ticket?.threadId }.distinctUntilChanged(), smart.movedSenders()) { m, d, t, moved ->
            PerChat(m.toSet(), d.associate { it.threadId to it.body }, t, moved)
        }
    private val hiddenMessages = hidden.items().map { it.messages.size }.distinctUntilChanged()
    private val smartData =
        combine(categories, scheduled, money, perChat, hiddenMessages) { c, n, (p, m), chats, h -> SmartData(c, n, p, m, chats, h) }

    /** Every chat sorted and formatted. Made again when a text or a setting changes, and not for a tap on the screen. */
    private val sorted: Flow<Sorted> =
        combine(threads, pinned, settings.settings, smartData) { all, pins, s, data ->
            val began = android.os.SystemClock.uptimeMillis()
            val (locked, list) = all.partition { it.hidden }
            val hiddenCount = locked.size + data.hiddenMessages
            val cats = list.associate { it.threadId to it.category(data.categories, data.chats.moved, s.smartUnknown) }

            fun inAll(id: Long) = cats[id].let { it != SmartRepository.BLOCKED && !(s.promosOutOfInbox && it == SmartCategory.Promos.name) }

            val pinnedIds = pins.mapNotNull { id -> list.find { id in it.threadIds }?.threadId }.distinct()
            Sorted(
                chats = list,
                cats = cats,
                pinnedIds = pinnedIds,
                perChat = data.chats,
                inAll = list.filter { inAll(it.threadId) }.mapTo(HashSet()) { it.threadId },
                home = if (list.isEmpty()) null else home(list, pinnedIds, cats, data),
                filters =
                    filters(list, cats, s, ::inAll) + FilterEntry(Filters.SCHEDULED, data.scheduled) +
                        listOfNotNull(FilterEntry(Filters.HIDDEN, hiddenCount).takeIf { hiddenCount > 0 }),
                swipeRight = s.swipeRight,
                swipeLeft = s.swipeLeft,
            ).also { io.github.saif64.bubble.PerfLog.mark("inbox: ${list.size} chats sorted in ${android.os.SystemClock.uptimeMillis() - began} ms") }
        }.distinctUntilChanged()

    private val inbox: Flow<InboxUiState> =
        combine(sorted, selection) { all, sel ->
            val home = sel.filter == Filters.ALL && !sel.on
            InboxUiState(
                home = all.home.takeIf { home },
                conversations = if (home) emptyList() else all.listed(sel.filter),
                pinnedIds = all.pinnedIds.toSet(),
                menu =
                    sel.menu?.takeIf { home }?.let { id ->
                        all.chats.find { it.threadId == id }?.let { ChatMenu(it.toItem(all.perChat), id in all.pinnedIds) }
                    },
                loading = false,
                selecting = sel.on,
                selected = sel.ids,
                swipeRight = all.swipeRight,
                swipeLeft = all.swipeLeft,
                deleting = sel.deleting,
                moving = sel.moving,
                cleaning = sel.cleaning,
                filter = sel.filter,
                filterOpen = sel.filterOpen,
                filters = all.filters,
            )
        }.shareIn(background, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** The chats [filter] keeps, the pinned ones first. */
    private fun Sorted.listed(filter: String): List<ConversationItem> {
        fun shown(c: Conversation) =
            when (filter) {
                Filters.ALL -> c.threadId in inAll
                Filters.UNREAD -> c.unread && cats[c.threadId] != SmartRepository.BLOCKED
                in sectionKeys -> sectionOf(cats.getValue(c.threadId), c.isBank(perChat))?.filter == filter
                else -> cats[c.threadId] == filter
            }
        return chats
            .filter(::shown)
            .sortedBy { pinnedIds.indexOf(it.threadId).let { i -> if (i < 0) Int.MAX_VALUE else i } }
            .map { it.toItem(perChat) }
    }

    /**
     * What the For you and Deliveries widgets read out of the texts themselves (v2.4): the newest parcel's story and
     * code, and the bill's amount and due date. Read again only when that chat's newest text changes.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val details: StateFlow<Details> =
        inbox
            .map { s ->
                val tabs = s.home?.tabs
                val widgets = tabs?.widgets
                // A new text from a bank or wallet changes its row in Money, and so reads the balances again.
                val money =
                    tabs
                        ?.groups
                        ?.get(InboxTab.Money)
                        .orEmpty()
                        .flatMap { g -> g.rows.map { it.item.threadId to it.item.snippet } }
                DetailsKey(
                    widgets?.delivery?.item?.let { it.threadId to it.snippet },
                    widgets?.bill?.item?.let { it.threadId to it.snippet },
                    money,
                )
            }.distinctUntilChanged()
            .mapLatest { key ->
                Details(
                    parcel = key.parcel?.let { (id, _) -> parcelOf(id) },
                    bill = key.bill?.let { (id, _) -> billOf(id) },
                    balances =
                        try {
                            balances().map(::rowOf)
                        } catch (e: SecurityException) {
                            // Not the default SMS app: nothing to read.
                            emptyList()
                        },
                )
            }.flowOn(Dispatchers.IO)
            // The inbox draws at once; the widgets' lines fill in when read, rather than holding up the first frame. The
            // last ones stay while the inbox is off screen, so the cards don't come and go on the way back.
            .stateIn(background, SharingStarted.WhileSubscribed(5_000), Details())

    // Read again when a text comes or goes in any chat, when something is hidden or blocked, and when a payment may
    // have settled a bill. The last list stays while the inbox is off screen, so nothing jumps on the way back.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val upcoming: StateFlow<List<ComingUpRow>> =
        combine(messages.counts(), hidden.items(), blocks.rules(), payments) { _, _, _, _ -> }
            .mapLatest {
                // A line opens the merged chat, which is known once the chats are.
                threads.first()
                try {
                    comingUp()
                } catch (e: SecurityException) {
                    // Not the default SMS app: nothing to read.
                    emptyList()
                }
            }.combine(reminders.times()) { list, times -> list.map { rowOf(it, times) } }
            .flowOn(Dispatchers.IO)
            .stateIn(background, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** What Clean up can delete (v2.8), by kind. Nothing while a clean up waits for its Undo: its widget is gone then. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val old: StateFlow<Map<SmartCategory, List<Long>>> =
        combine(
            smart.filed(),
            // Texts still filed by older rules could be counted as something they aren't.
            index.upToDate,
            reminders.ids(),
            pendingDelete.waiting.map { it?.cleanUp == true }.distinctUntilChanged(),
        ) { _, upToDate, _, waiting -> upToDate && !waiting }
            .mapLatest { if (it) io.github.saif64.bubble.PerfLog.time("old codes and offers") { readOld() } else emptyMap() }
            .flowOn(Dispatchers.IO)
            .stateIn(background, SharingStarted.WhileSubscribed(5_000), emptyMap())

    // Read again when a chat gets a text or is read, muted, filed or blocked, and when a question is ticked off.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val questions: StateFlow<List<QuestionRow>> =
        combine(
            threads,
            categories,
            muted,
            blocks.rules(),
            settings.settings.map { it.repliesDone },
        ) { all, cats, quiet, rules, done -> Triple(all.filter { it.mayWait(cats, quiet) }, rules, done) }
            .distinctUntilChanged()
            .mapLatest { (chats, rules, done) ->
                try {
                    io.github.saif64.bubble.PerfLog.time("questions of ${chats.size} chats") { questionsIn(chats, rules, done) }
                } catch (e: SecurityException) {
                    // Not the default SMS app: nothing to read.
                    emptyList()
                }
            }.flowOn(Dispatchers.IO)
            .stateIn(background, SharingStarted.WhileSubscribed(5_000), emptyList())

    val state: StateFlow<InboxUiState> =
        combine(inbox, ticket, combine(pendingDelete.waiting, old, ::Pair), details, upcoming) { s, fresh, (waiting, old), read, ahead ->
            s.copy(
                // The same object unless a code is fresh: what hasn't changed isn't drawn again.
                home = s.home?.let { if (fresh.count <= it.digest.codes) it else it.copy(digest = it.digest.copy(codes = fresh.count)) },
                ticket = fresh.ticket,
                undo = waiting?.going == false,
                cleaned = waiting?.ids?.size?.takeIf { waiting.cleanUp } ?: 0,
                cleanUp = old.mapValues { it.value.size },
                parcel = read.parcel,
                bill = read.bill,
                balances = read.balances,
                comingUp = ahead,
            )
        }.combine(questions) { s, waiting -> s.copy(questions = waiting) }
            .stateIn(background, SharingStarted.WhileSubscribed(5_000), InboxUiState())

    /**
     * One person's chat, read and not muted, with something new this week: its newest text may be waiting for an answer.
     * A number the user has answered counts, saved or not.
     */
    private fun Conversation.mayWait(
        cats: Map<Long, String>,
        quiet: List<Long>,
    ) = !hidden &&
        !unread &&
        addresses.singleOrNull()?.let(Senders::isNumber) == true &&
        (filed(cats) == SmartCategory.People.name || (saved && filed(cats) == SmartCategory.Unknown.name)) &&
        !quiet.containsAll(threadIds) &&
        date > System.currentTimeMillis() - TimeUnit.DAYS.toMillis(REPLY_DAYS)

    /**
     * The newest few of [chats] whose last message is a question to the user. The messages are read here, not taken from
     * the chat list: that one doesn't say who wrote its line, and Android may have shortened it.
     */
    private suspend fun questionsIn(
        chats: List<Conversation>,
        rules: List<BlockRule>,
        done: List<String>,
    ): List<QuestionRow> {
        val marks = hidden.now()
        return chats
            .asSequence()
            .mapNotNull { chat ->
                val behind = marks.messages.values.count { it.threadId in chat.threadIds }
                val text = messages.load(chat.threadIds, limit = 1 + behind).lastOrNull { !marks.hidesAlone(it) } ?: return@mapNotNull null
                if (text.outgoing || isBlocked(rules, text.address, text.body) || !Questions.asks(text.body)) return@mapNotNull null
                QuestionRow(
                    threadId = chat.threadId,
                    name = chat.title,
                    photoUri = chat.photoUri,
                    question = text.body.replace('\n', ' '),
                    time = listTime(text.date, yesterday = yesterday),
                    date = text.date,
                )
            }.filter { it.key !in done }
            .take(QUESTIONS_SHOWN)
            .toList()
    }

    /** The courier's last few texts in this chat, read on the phone. */
    private fun parcelOf(threadId: Long): Parcel? {
        val ids = conversations.known(threadId)?.threadIds ?: listOf(threadId)
        val texts = messages.load(ids, limit = 8).filter { !it.outgoing }.map { Triple(it.address, it.body, it.date) }
        return Notices.parcel(texts, System.currentTimeMillis())
    }

    /** The bill's amount and due date, as its newest text gives them; null when the text gives neither. */
    private fun billOf(threadId: Long): BillLine? {
        val ids = conversations.known(threadId)?.threadIds ?: listOf(threadId)
        val text = messages.load(ids, limit = 4).lastOrNull { !it.outgoing } ?: return null
        val bill = Notices.bill(text.body, LocalDate.now())
        if (bill.amountMinor == null && bill.due == null) return null
        return BillLine(
            amount = bill.amountMinor?.let(::taka),
            due = bill.due?.let { DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()).format(it) },
        )
    }

    private fun rowOf(b: Balance) =
        BalanceRow(
            threadId = b.threadId,
            sender = b.sender,
            detail = listOfNotNull(b.account?.let(Balances::masked), listTime(b.date, yesterday = yesterday)).joinToString(" · "),
            amount = taka(b.amountMinor),
        )

    private fun rowOf(
        line: UpcomingText,
        reminders: Map<Long, Long>,
    ) = ComingUpRow(
        messageIds = line.ids,
        threadId = conversations.primary(line.message.threadId),
        sender = contacts(line.message.address),
        kind = line.what.kind,
        weekday = DateTimeFormatter.ofPattern("EEE", Locale.getDefault()).format(line.what.day),
        date = DateTimeFormatter.ofPattern("d", Locale.getDefault()).format(line.what.day),
        days = ChronoUnit.DAYS.between(LocalDate.now(), line.what.day).toInt(),
        amount = line.what.amountMinor?.let(::taka),
        remindOf = line.what.day.takeIf { ComingUp.remindAt(it, System.currentTimeMillis()) != null },
        reminder = line.ids.firstNotNullOfOrNull(reminders::get),
    )

    private data class DetailsKey(
        val parcel: Pair<Long, String>?,
        val bill: Pair<Long, String>?,
        val money: List<Pair<Long, String>>,
    )

    private data class Details(
        val parcel: Parcel? = null,
        val bill: BillLine? = null,
        val balances: List<BalanceRow> = emptyList(),
    )

    private fun home(
        list: List<Conversation>,
        pinnedIds: List<Long>,
        cats: Map<Long, String>,
        data: SmartData,
    ): Home {
        val (moneyIn, moneyOut) = data.month
        val today = LocalDate.now()
        return homeOf(
            chats =
                list.map { c ->
                    val payment = c.threadIds.firstNotNullOfOrNull(data.payments::get)
                    HomeChat(
                        item = c.toItem(data.chats),
                        category = cats.getValue(c.threadId),
                        unreadCount = c.unreadCount,
                        pinnedAt = pinnedIds.indexOf(c.threadId).takeIf { it >= 0 },
                        amount = signedTaka(payment?.amountMinor, payment?.direction),
                        incoming = payment?.direction == MoneyDirection.In.name,
                        bank = c.isBank(data.chats),
                        onTicket = data.chats.ticket in c.threadIds,
                        courier = c.isCourier(data.chats),
                    )
                },
            date = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()).format(today),
            month =
                if (moneyIn + moneyOut > 0) {
                    MonthLine(monthSoFar(today.month.getDisplayName(TextStyle.FULL, Locale.getDefault())), taka(moneyIn), taka(moneyOut))
                } else {
                    null
                },
            scheduled = data.scheduled,
        )
    }

    fun onEvent(event: InboxEvent) {
        when (event) {
            InboxEvent.Edit -> {
                // Within a filter only its chats are listed, so "All" there means those (every step here keeps the filter).
                selection.update { Selection(on = true, filter = it.filter) }
            }

            InboxEvent.Done -> {
                selection.update { Selection(filter = it.filter) }
            }

            is InboxEvent.LongPress -> {
                selection.update { Selection(on = true, ids = setOf(event.threadId), filter = it.filter) }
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
                selection.update { it.copy(deleting = emptySet(), moving = emptySet(), cleaning = false) }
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

            is InboxEvent.CopyCode -> {
                copied.update { it + event.id }
            }

            is InboxEvent.DeleteCode -> {
                pendingDelete.start(Waiting(listOf(event.id)))
            }

            InboxEvent.AskCleanUp -> {
                selection.update { it.copy(cleaning = true) }
            }

            is InboxEvent.CleanUp -> {
                selection.update { it.copy(cleaning = false) }
                val ids =
                    old.value
                        .filterKeys(event.kinds::contains)
                        .values
                        .flatten()
                if (ids.isNotEmpty()) pendingDelete.start(Waiting(ids, cleanUp = true))
            }

            InboxEvent.UndoDelete -> {
                pendingDelete.undo()
            }

            is InboxEvent.Menu -> {
                selection.update { it.copy(menu = event.threadId) }
            }

            InboxEvent.CloseMenu -> {
                selection.update { it.copy(menu = null) }
            }

            is InboxEvent.Act -> {
                selection.update { it.copy(menu = null) }
                swipe(event.threadId, event.action)
            }

            is InboxEvent.Hide -> {
                selection.update { it.copy(menu = null) }
                viewModelScope.launch { conversations.known(event.threadId)?.let { hidden.hide(it) } }
            }

            is InboxEvent.ReplyDone -> {
                viewModelScope.launch { settings.update { it.copy(repliesDone = listOf(event.row.key) + it.repliesDone) } }
            }

            is InboxEvent.ToggleReminder -> {
                viewModelScope.launch { toggleReminder(event.row) }
            }

            is InboxEvent.MarkRead -> {
                viewModelScope.launch { everyThread(event.threadIds).forEach { messages.markRead(it) } }
            }

            is InboxEvent.AskMove -> {
                selection.update { it.copy(menu = null, moving = event.threadId?.let(::setOf) ?: it.ids) }
            }

            is InboxEvent.Move -> {
                val ids = selection.value.moving
                selection.update { Selection(filter = it.filter) }
                viewModelScope.launch(Dispatchers.IO) { move(ids, event.category) }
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
        // Texts still filed by older rules could be deleted as something they aren't.
        index.upToDate.first { it }
        val expired = smart.expired(settings.settings.first(), System.currentTimeMillis())
        for ((kind, ids) in expired) delete(kind, ids)
    }

    /** Codes older than a day and offers older than a week, without those a reminder still waits on. */
    private suspend fun readOld(): Map<SmartCategory, List<Long>> {
        val kept = reminders.ids().first()
        return try {
            smart
                .expired(AppSettings(codeHours = 24, promoDays = 7), System.currentTimeMillis()) { kind, m ->
                    SmartClassifier.isClutter(kind, m.address, m.body)
                }.mapValues { (_, ids) -> ids - kept }
                .filterValues { it.isNotEmpty() }
        } catch (e: SecurityException) {
            // Not the default SMS app: nothing to read.
            emptyMap()
        }
    }

    /** Read again first: since [ids] were listed, one may have been moved, hidden or given a reminder. */
    private suspend fun deleteOld(ids: List<Long>) {
        val chosen = ids.toSet()
        for ((kind, old) in readOld()) old.filter(chosen::contains).let { if (it.isNotEmpty()) delete(kind, it) }
    }

    private suspend fun toggleReminder(row: ComingUpRow) {
        if (row.reminder != null) {
            row.messageIds.forEach { reminders.cancel(it) }
        } else {
            // Worked out now: the time shown when the list was read may have passed.
            val at = row.remindOf?.let { ComingUp.remindAt(it, System.currentTimeMillis()) } ?: return
            val id = row.messageIds.first()
            // A reminder keeps the text's own Android thread, not the merged chat's.
            messages.threadOf(id)?.let { reminders.set(id, it, at) }
        }
    }

    private suspend fun delete(
        kind: SmartCategory,
        ids: List<Long>,
    ) {
        messages.delete(ids)
        settings.update { it.copy(deletionLog = listOf(logLine(kind, ids.size)) + it.deletionLog) }
    }

    /** Files these senders under [category] from now on, their earlier texts too. A blocked one is unblocked first. */
    private suspend fun move(
        ids: Set<Long>,
        category: SmartCategory,
    ) {
        val senders = ids.mapNotNull(conversations::known).flatMap { it.addresses + it.aliases }
        senders.forEach { blocks.unblockNumber(it) }
        smart.move(senders, category)
        index.refile(everyThread(ids))
    }

    /** The filter menu's lines with counts; categories switched off in Settings aren't listed. */
    private fun filters(
        chats: List<Conversation>,
        cats: Map<Long, String>,
        s: AppSettings,
        inAll: (Long) -> Boolean,
    ): List<FilterEntry> {
        val counts = cats.values.groupingBy { it }.eachCount()

        fun count(key: String) = counts[key] ?: 0

        fun MutableList<FilterEntry>.add(category: SmartCategory) = add(FilterEntry(category.name, count(category.name)))
        return buildList {
            add(FilterEntry(Filters.ALL, chats.count { inAll(it.threadId) }))
            add(FilterEntry(Filters.UNREAD, chats.count { it.unread && cats[it.threadId] != SmartRepository.BLOCKED }))
            add(SmartCategory.People)
            if (s.smartCodes) add(SmartCategory.Codes)
            if (s.smartMoney) add(SmartCategory.Money)
            add(SmartCategory.Deliveries)
            add(SmartCategory.Bills)
            add(SmartCategory.Updates)
            if (s.smartPromos) add(SmartCategory.Promos)
            if (s.smartUnknown) add(SmartCategory.Unknown)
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
        selection.update { Selection(filter = it.filter) }
        if (ids.isNotEmpty()) viewModelScope.launch { action(ids) }
    }

    private fun confirmDelete() {
        val ids = selection.value.deleting
        selection.update { Selection(filter = it.filter) }
        viewModelScope.launch { conversations.delete(everyThread(ids)) }
    }

    /** The pinned chats, by their [Conversation.threadId]. */
    private fun pinnedChats() = state.value.pinnedIds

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

    /** The inbox without what the user is doing in it. */
    private data class Sorted(
        val chats: List<Conversation>,
        val cats: Map<Long, String>,
        val pinnedIds: List<Long>,
        val perChat: PerChat,
        /** The chats under All: not the blocked ones, and not offers while Settings keeps them out. */
        val inAll: Set<Long>,
        /** Null when there are no chats. */
        val home: Home?,
        val filters: List<FilterEntry>,
        val swipeRight: SwipeAction,
        val swipeLeft: SwipeAction,
    )

    private data class SmartData(
        val categories: Map<Long, String>,
        val scheduled: Int,
        val payments: Map<Long, ThreadPayment>,
        val month: MoneyTotals,
        val chats: PerChat,
        val hiddenMessages: Int,
    )

    /** What Bubble itself keeps per Android thread. */
    private data class PerChat(
        val muted: Set<Long>,
        val drafts: Map<Long, String>,
        /** The thread whose code is on the ticket. */
        val ticket: Long?,
        /** Senders the user filed with "Move to …". */
        val moved: Set<String>,
    )

    /** The ticket to show, and how many codes are fresh. */
    private data class Fresh(
        val ticket: CodeTicketState?,
        val count: Int,
    )

    private data class Tickets(
        val codes: List<SmartMessage>,
        val copied: Set<Long>,
        val hidden: List<Long>,
    )

    private fun SmartMessage.toTicket(
        now: Long,
        done: Set<Long>,
    ) = CodeTicketState(
        id = message.id,
        threadId = message.threadId,
        sender = contacts(message.address),
        code = meta.code.orEmpty(),
        remainingMs = (message.date + FRESH_CODE_MS - now).coerceAtMost(FRESH_CODE_MS),
        copied = message.id in done,
        purpose = CodePurposes.read(message.address, message.body),
    )

    /** A chat is muted when every Android thread behind it is (ADR-008), as the mute action reads it. */
    private fun Conversation.toItem(chats: PerChat) =
        ConversationItem(
            threadId,
            title,
            snippet,
            listTime(date, yesterday = yesterday),
            unread,
            photoUri,
            muted = threadIds.all { it in chats.muted },
            draft = chats.drafts[threadId],
            failed = failed,
        )

    private fun Conversation.isCourier(chats: PerChat) =
        addresses.singleOrNull()?.let { Senders.isCourier(it) && it !in chats.moved } ?: false

    private fun Conversation.isBank(chats: PerChat) = addresses.singleOrNull()?.let { Senders.isMoney(it) && it !in chats.moved } ?: false

    /** A merged chat (ADR-008) takes the category of its newest thread that has one; people when nothing filed it. */
    private fun Conversation.filed(cats: Map<Long, String>): String = threadIds.firstNotNullOfOrNull(cats::get) ?: SmartCategory.People.name

    /** Saved as a contact, whose name is then the title; a group counts too. */
    private val Conversation.saved get() = title != addresses.firstOrNull()

    private fun Conversation.category(
        cats: Map<Long, String>,
        moved: Set<String>,
        separate: Boolean,
    ) = listedUnder(filed(cats), addresses.singleOrNull(), saved, addresses.any(moved::contains), separate)
}
