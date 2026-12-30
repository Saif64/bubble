package io.github.saif64.bubble.chat

import android.content.ContentResolver
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.data.Conversation
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.Draft
import io.github.saif64.bubble.data.DraftDao
import io.github.saif64.bubble.data.HiddenRepository
import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.data.MessageMetaRepository
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.data.ScheduleStatus
import io.github.saif64.bubble.data.ScheduledMessage
import io.github.saif64.bubble.data.SettingsRepository
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.schedule.Reminders
import io.github.saif64.bubble.schedule.ScheduleWords
import io.github.saif64.bubble.schedule.Scheduler
import io.github.saif64.bubble.schedule.SendLater
import io.github.saif64.bubble.schedule.scheduleLabel
import io.github.saif64.bubble.smart.CodeExtractor
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.SmartClassifier
import io.github.saif64.bubble.smart.normalizeDigits
import io.github.saif64.bubble.sms.Sim
import io.github.saif64.bubble.sms.Sims
import io.github.saif64.bubble.sms.SmsSender
import io.github.saif64.bubble.sms.mms.MmsPart
import io.github.saif64.bubble.sms.mms.MmsService
import io.github.saif64.bubble.sms.mms.contactPart
import io.github.saif64.bubble.sms.mms.imagePart
import io.github.saif64.bubble.sms.smsParts
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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
    private val settings: SettingsRepository,
    private val meta: MessageMetaRepository,
    private val scheduler: Scheduler,
    private val drafts: DraftDao,
    private val reminders: Reminders,
    private val hidden: HiddenRepository,
    private val words: ScheduleWords,
    private val mms: MmsService,
    private val resolver: ContentResolver,
    private val io: CoroutineDispatcher,
    codeIn: suspend (String) -> SentCode?,
    private val today: String,
    private val yesterday: String,
    private val receiptWords: ReceiptWords = ReceiptWords(),
) : ViewModel() {
    /** The composer's text. Kept here so a draft survives rotation. */
    val draft = TextFieldState()

    /** Asks before a text with a code that has just come goes out. */
    val codes = CodeGuard(viewModelScope, codeIn)

    private val known = conversations.known(threadId)
    private val conversation = MutableStateFlow(known)

    /** Every Android thread this chat shows: one, or several spellings of one sender (ADR-008). */
    val threadIds: StateFlow<List<Long>> =
        conversation
            .map { it?.threadIds ?: listOf(threadId) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, known?.threadIds ?: listOf(threadId))

    private val attachment = MutableStateFlow<Attachment?>(null)

    /** The phone's SIMs and the one it sends from by default; null until they are read. */
    private val phone = MutableStateFlow<Phone?>(null)
    private val chosenSubId = MutableStateFlow<Int?>(null)
    private val infoFor = MutableStateFlow<Long?>(null)
    private val menu = MutableStateFlow<MessageMenu?>(null)
    private val deleting = MutableStateFlow<Long?>(null)
    private val prefs = settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, settings.latest.value ?: AppSettings())

    /** The draft as stored, so leaving a chat writes only what changed. */
    private var savedDraft = ""

    init {
        viewModelScope.launch {
            val saved = drafts.get(threadId) ?: return@launch
            savedDraft = saved
            if (draft.text.isEmpty()) draft.setTextAndPlaceCursorAtEnd(saved)
        }
        viewModelScope.launch(io) { conversation.value = conversations.conversation(threadId) }
        viewModelScope.launch(io) { phone.value = Phone(sims.active(), sims.defaultSubId()) }
    }

    /** Keeps what is typed when the chat leaves the screen: one write then, none while typing. */
    fun saveDraft() {
        val text = draft.text.toString()
        if (text == savedDraft) return
        savedDraft = text
        // Started at once and not cancelled with the screen, so closing the app can't lose it.
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            withContext(NonCancellable) {
                if (text.isBlank()) drafts.delete(threadId) else drafts.upsert(Draft(threadId, text))
            }
        }
    }

    private fun defaultSubId() = phone.value?.default ?: sims.defaultSubId()

    private val simSettings = combine(phone.filterNotNull(), chosenSubId, infoFor, ::Settings)

    /** Each text is read for its amount and links once, however often the rows are made again. */
    private val reader = TextReader()

    /** How many of the newest messages are loaded; scrolling to the oldest of them asks for more. */
    private val window = MutableStateFlow(PAGE)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val threadMessages = combine(threadIds, window, ::Pair).flatMapLatest { (ids, n) -> messages.messages(ids, n) }

    // Rows are rebuilt only when the thread or a setting changes, off the main thread; typing doesn't touch them. They
    // wait for the SIMs, so opening a chat makes them once.
    private val thread =
        combine(
            threadMessages,
            simSettings,
            meta.localReactions(),
            scheduler.waiting(),
            combine(reminders.ids(), hidden.items(), prefs, ::Triple),
        ) { list, s, local, queued, (reminded, marks, options) ->
            // Messages hidden one by one are on the Hidden page only. A hidden chat's own are all here, behind the lock.
            val shown = list.filterNot(marks::hidesAlone)
            val waiting =
                queued.filter { it.threadId == threadId }.map {
                    ChatRow.Scheduled(it.id, it.body, scheduleLabel(it.sendAt, it.repeat, words), it.status == ScheduleStatus.Failed)
                }
            val now = System.currentTimeMillis()
            val receipts = if (isMoneySender(shown)) receipts(shown, now) else null
            ThreadRows(
                chatRows(shown, s.phone.sims, s.infoFor, now, today, yesterday, local = local, reminded = reminded, read = reader) +
                    waiting,
                simFor(s.phone.sims, list, s.chosen ?: options.sendFrom.takeIf { it >= 0 }, s.phone.default),
                receipts,
                list.size,
                receipts?.let {
                    ReceiptBook.summary(it, now, options.lowBalanceMinor, options.lowBalanceAlert, options.knownGaps)
                },
            )
        }.flowOn(io)

    private val composing = combine(snapshotFlow { draft.text.toString() }, attachment, ::Pair)

    val state: StateFlow<ChatUiState> =
        combine(conversation, thread, composing, menu, deleting) { c, t, (text, attached), open, delete ->
            val address = c?.addresses?.singleOrNull()
            ChatUiState(
                title = c?.title.orEmpty(),
                photoUri = c?.photoUri,
                callNumber = callNumberOf(c),
                rows = t.rows,
                messageCount = t.count,
                sim = t.sim,
                receipts = t.receipts,
                money = t.money,
                parts = smsParts(text).takeIf { it.parts > 1 && attached == null },
                canSend = address != null && (text.isNotBlank() || attached != null),
                menu = open,
                deleting = delete,
                group = c != null && c.addresses.size > 1,
                attachment = attached,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            // The header is there on the first frame, so the picture flying in lands on it.
            ChatUiState(title = known?.title.orEmpty(), photoUri = known?.photoUri, callNumber = callNumberOf(known)),
        )

    private fun callNumberOf(c: Conversation?) =
        c?.addresses?.singleOrNull()?.takeIf { a -> a.any(Char::isDigit) && a.none(Char::isLetter) }

    fun attach(item: Attachment) {
        attachment.value = item
    }

    /** Called while the chat is on screen: when it opens and whenever a new text arrives in it. */
    fun markRead() {
        viewModelScope.launch { threadIds.value.forEach { messages.markRead(it) } }
    }

    fun onEvent(event: ChatEvent) {
        when (event) {
            ChatEvent.Send -> {
                codes.check(draft.text.toString()) { send() }
            }

            ChatEvent.Older -> {
                // One page at a time: nothing more to load until the last one filled up.
                if (state.value.messageCount >= window.value) window.value += PAGE
            }

            ChatEvent.SwitchSim -> {
                switchSim()
            }

            is ChatEvent.Retry -> {
                // Negative ids are MMS: a failed send, or a download to try again.
                viewModelScope.launch(io) { if (event.id < 0) mms.retry(event.id) else sender.retry(event.id, prefs.value.deliveryReports) }
            }

            ChatEvent.RemoveAttachment -> {
                attachment.value = null
            }

            is ChatEvent.ToggleInfo -> {
                infoFor.update { if (it == event.id) null else event.id }
            }

            is ChatEvent.LongPress -> {
                openMenu(event.id)
            }

            ChatEvent.MoreReactions -> {
                menu.update { it?.copy(moreReactions = !it.moreReactions) }
            }

            is ChatEvent.React -> {
                react(event.emoji)
            }

            ChatEvent.Info -> {
                menu.value?.let { infoFor.value = it.id }.also { menu.value = null }
            }

            ChatEvent.Hide -> {
                val id = menu.value?.id.also { menu.value = null } ?: return
                viewModelScope.launch(io) { messages.find(id)?.let { hidden.hide(it) } }
            }

            ChatEvent.AskDelete -> {
                deleting.value = menu.value?.id.also { menu.value = null }
            }

            ChatEvent.ConfirmDelete -> {
                deleting.value?.let { id -> viewModelScope.launch { messages.delete(listOf(id)) } }.also {
                    deleting.value =
                        null
                }
            }

            ChatEvent.Dismiss -> {
                menu.value = null
                deleting.value = null
            }

            is ChatEvent.KnowGap -> {
                viewModelScope.launch { settings.update { it.copy(knownGaps = it.knownGaps + event.id) } }
            }

            is ChatEvent.LowBalance -> {
                viewModelScope.launch { settings.update { it.copy(lowBalanceMinor = event.minor) } }
            }

            is ChatEvent.LowAlert -> {
                viewModelScope.launch { settings.update { it.copy(lowBalanceAlert = event.on) } }
            }

            else -> {
                // The route handles the rest (navigation, pickers, sheets).
            }
        }
    }

    private fun send() {
        val body = draft.text.toString().trim()
        val recipient = conversation.value?.addresses?.singleOrNull() ?: return
        val attached = attachment.value
        if (body.isEmpty() && attached == null) return
        draft.clearText()
        attachment.value = null
        // Nothing was stored, so give the draft back rather than lose it.
        val giveBack = {
            draft.setTextAndPlaceCursorAtEnd(body)
            attachment.value = attached
        }
        if (attached == null) {
            send(body) { giveBack() }
        } else {
            sendMms(recipient, body, attached, giveBack)
        }
    }

    /** Anything with an attachment goes as MMS. */
    private fun sendMms(
        recipient: String,
        body: String,
        attached: Attachment,
        onNotStored: () -> Unit,
    ) {
        val subId = state.value.sim?.subId ?: defaultSubId()
        viewModelScope.launch {
            val sent =
                withContext(io) {
                    val uri = attached.uri.toUri()
                    val part = if (attached.isImage) imagePart(resolver, uri, mms.sizeLimit(subId)) else contactPart(resolver, uri)
                    // An attachment that couldn't be read mustn't send the text alone.
                    part?.let { mms.send(recipient, listOfNotNull(it, body.takeIf(String::isNotEmpty)?.let(MmsPart::text)), subId) }
                }
            if (sent == null) onNotStored()
        }
    }

    private fun send(
        body: String,
        onNotStored: () -> Unit = {},
    ) {
        val address = conversation.value?.addresses?.singleOrNull() ?: return
        val subId = state.value.sim?.subId ?: defaultSubId()
        viewModelScope.launch {
            if (withContext(io) { sender.send(address, body, subId, prefs.value.deliveryReports) } == null) onNotStored()
        }
    }

    /** Schedules the draft for [sendAt] (Send later), or reschedules the text being edited. */
    fun schedule(later: SendLater) {
        val sendAt = later.sendAt ?: return
        val editing = later.editing
        viewModelScope.launch {
            if (editing != null) {
                scheduler.get(editing)?.let { scheduler.update(it.copy(sendAt = sendAt, repeat = later.repeat)) }
                return@launch
            }
            val address = conversation.value?.addresses?.singleOrNull() ?: return@launch
            val body = draft.text.toString().trim()
            if (body.isEmpty()) return@launch
            draft.clearText()
            scheduler.schedule(
                ScheduledMessage(
                    recipients = address,
                    body = body,
                    subId = state.value.sim?.subId ?: defaultSubId(),
                    sendAt = sendAt,
                    repeat = later.repeat,
                    threadId = threadId,
                ),
            )
        }
    }

    /** The scheduled text's current time and repeat, to open the sheet on. */
    suspend fun scheduled(id: Long) = scheduler.get(id)

    fun sendScheduledNow(id: Long) {
        viewModelScope.launch { scheduler.sendNow(id) }
    }

    fun cancelScheduled(id: Long) {
        viewModelScope.launch { scheduler.get(id)?.let { scheduler.cancel(it) } }
    }

    /** Screen 2's menu, with Copy code / Copy amount when the smart parser finds one in the message. */
    private fun openMenu(id: Long) {
        val row =
            state.value.rows
                .filterIsInstance<ChatRow.Bubble>()
                .find { it.id == id } ?: return
        val smart =
            runCatching {
                SmartClassifier.classify(
                    conversation.value
                        ?.addresses
                        ?.firstOrNull()
                        .orEmpty(),
                    row.text,
                    false,
                    true,
                )
            }.getOrNull()
        menu.value =
            MessageMenu(
                id,
                row.text,
                row.outgoing,
                code = smart?.code ?: CodeExtractor.meterToken(normalizeDigits(row.text)),
                amount = smart?.amountMinor?.let(::plainAmount),
                reminded = row.reminded,
            )
    }

    fun remind(
        messageId: Long,
        at: Long,
    ) {
        viewModelScope.launch { messages.threadOf(messageId)?.let { reminders.set(messageId, it, at) } }
    }

    fun cancelReminder(messageId: Long) {
        viewModelScope.launch { reminders.cancel(messageId) }
    }

    /** Sends the reaction as iOS-style text by default, or keeps it on this phone (Settings → Reactions). */
    private fun react(emoji: String) {
        val target = menu.value ?: return
        menu.value = null
        if (prefs.value.reactionsAsText) {
            val text = reactionText(emoji, target.text)
            codes.check(text) { send(text) }
        } else {
            viewModelScope.launch { meta.setReaction(target.id, emoji) }
        }
    }

    private fun switchSim() {
        val list = phone.value?.sims.orEmpty()
        val current = state.value.sim ?: return
        chosenSubId.value = list[(list.indexOf(current) + 1) % list.size].subId
    }

    /**
     * Money senders (bKash, banks) open as receipts, and so do bill senders (card statements, utilities; v2.7). The
     * newest filed text decides, as in the inbox; a few back, so a text that has just arrived and isn't filed yet
     * doesn't flip the screen.
     */
    private suspend fun isMoneySender(list: List<Message>): Boolean {
        if (!prefs.value.smartMoney) return false
        val newestFiled =
            list
                .asReversed()
                .asSequence()
                .filter { !it.outgoing }
                .take(5)
                .toList()
                .firstNotNullOfOrNull { m -> meta.category(m.id)?.let { if (it == SmartRepository.HIDDEN) kindOf(m) else it } }
        return newestFiled == SmartCategory.Money.name || newestFiled == SmartCategory.Bills.name
    }

    /** A hidden chat's texts are filed as hidden, so what they are has to be read again. */
    private fun kindOf(m: Message) =
        runCatching {
            SmartClassifier
                .classify(m.address, m.body, isKnownContact = false, hasOutgoing = true)
                .category.name
        }.getOrNull()

    /**
     * The received texts as receipts, newest first, with directions the balances show (v2.7); null when there are none
     * to show, or when a bill sender's texts carry no amount.
     */
    private fun receipts(
        list: List<Message>,
        now: Long,
    ): List<ReceiptItem>? =
        ReceiptBook
            .items(list.filter { !it.outgoing }, now, receiptWords.copy(today = today, yesterday = yesterday))
            .takeIf { items -> items.any { it.amount.isNotEmpty() } }

    private data class ThreadRows(
        val rows: List<ChatRow>,
        val sim: Sim?,
        val receipts: List<ReceiptItem>?,
        val count: Int,
        val money: MoneySummary?,
    )

    private data class Phone(
        val sims: List<Sim>,
        val default: Int,
    )

    private data class Settings(
        val phone: Phone,
        val chosen: Int?,
        val infoFor: Long?,
    )
}

private const val PAGE = 200

/** An amount to paste into a payment app: "2500" or "2500.50", ASCII digits, no symbol or grouping. */
fun plainAmount(minor: Long): String =
    if (minor % 100 ==
        0L
    ) {
        (minor / 100).toString()
    } else {
        "${minor / 100}.${(minor % 100).toString().padStart(2, '0')}"
    }
