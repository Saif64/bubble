package io.github.saif64.bubble

import android.app.Application
import android.provider.Telephony
import io.github.saif64.bubble.chat.SentCode
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.BlockRepository
import io.github.saif64.bubble.data.BubbleDatabase
import io.github.saif64.bubble.data.ContactLookup
import io.github.saif64.bubble.data.Conversation
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.HiddenRepository
import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.data.MessageMeta
import io.github.saif64.bubble.data.MessageMetaRepository
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.data.MmsStore
import io.github.saif64.bubble.data.MoneyDay
import io.github.saif64.bubble.data.MoneyItem
import io.github.saif64.bubble.data.PaidServiceText
import io.github.saif64.bubble.data.ScheduledMessage
import io.github.saif64.bubble.data.SettingsRepository
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.data.ThreadPrefsRepository
import io.github.saif64.bubble.data.UpcomingText
import io.github.saif64.bubble.data.changes
import io.github.saif64.bubble.data.deliveredOnce
import io.github.saif64.bubble.data.isBlocked
import io.github.saif64.bubble.data.oneLineEach
import io.github.saif64.bubble.data.stillCharging
import io.github.saif64.bubble.inbox.InboxTab
import io.github.saif64.bubble.notify.Notifier
import io.github.saif64.bubble.schedule.Reminders
import io.github.saif64.bubble.schedule.Scheduler
import io.github.saif64.bubble.search.SearchIndex
import io.github.saif64.bubble.smart.Balance
import io.github.saif64.bubble.smart.BalanceText
import io.github.saif64.bubble.smart.Balances
import io.github.saif64.bubble.smart.CodeExtractor
import io.github.saif64.bubble.smart.CodePurposes
import io.github.saif64.bubble.smart.ComingUp
import io.github.saif64.bubble.smart.Ledger
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.MoneyParser
import io.github.saif64.bubble.smart.MoneyText
import io.github.saif64.bubble.smart.PaidServices
import io.github.saif64.bubble.smart.PersonLine
import io.github.saif64.bubble.smart.PersonMoney
import io.github.saif64.bubble.smart.ReceiptParser
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.SmartClassifier
import io.github.saif64.bubble.smart.SmartResult
import io.github.saif64.bubble.smart.holdsCode
import io.github.saif64.bubble.smart.normalizeDigits
import io.github.saif64.bubble.sms.IncomingSms
import io.github.saif64.bubble.sms.Sims
import io.github.saif64.bubble.sms.SmsSender
import io.github.saif64.bubble.sms.mms.MmsService
import io.github.saif64.bubble.widget.BalanceWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

class BubbleApp : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }

    override fun onCreate() {
        super.onCreate()
        graph.notifier.createChannels()
    }
}

/** Hand-wired dependencies (ADR-001). Created once per process. */
class AppGraph(
    private val app: Application,
) {
    val io = Dispatchers.IO

    /** Lives as long as the process; receivers use it with goAsync() for work that mustn't block. */
    val scope = CoroutineScope(SupervisorJob() + io)
    val contacts = ContactLookup(app)
    private val db = BubbleDatabase.open(app)

    /** Hidden chats and messages, and whether they are unlocked (ADR-014). */
    val hidden: HiddenRepository = HiddenRepository(db.hidden(), ::onHiddenChanged)
    val conversations: ConversationRepository =
        ConversationRepository(app.contentResolver, contacts, io, onDeleted = ::onDeleted, hidden = hidden, scope = scope)
    val messages: MessageRepository = MessageRepository(app.contentResolver, io, onRead = { notifier.cancel(it) }, onDeleted = ::onDeleted)
    val sender = SmsSender(app)
    val sims = Sims(app)
    val mms = MmsService(app, MmsStore(app.contentResolver), onReceived = { sms, thread -> onSmsReceived(sms, true, thread) })
    val notifier = Notifier(app, contacts, messages, isHidden = { hidden.now().hides(it) })
    val threadPrefs = ThreadPrefsRepository(db.threadPrefs())
    val blocks = BlockRepository(db.blockRules())
    val meta = MessageMetaRepository(db.messageMeta())
    val settings = SettingsRepository(app, scope)
    val drafts = db.drafts()
    val scheduler =
        Scheduler(app, db.scheduled(), sender, io, deliveryReports = {
            settings.settings
                .first()
                .deliveryReports
        })
    val reminders = Reminders(app, db.reminders(), messages, notifier)
    val search = SearchIndex(db.messageFts(), messages, db.messageMeta(), db.indexState(), ::classify)
    val smart = SmartRepository(db.messageMeta(), db.categoryOverrides(), messages, settings, io)

    /** Bumped when a new wallpaper photo is saved, so open screens reload it. */
    val wallpaperVersion = MutableStateFlow(0)

    private val context: Application = app

    /**
     * Files received texts for the smart inbox (spec §10): blocked ones under Spam & blocked, then the user's "Move
     * to …", then the classifier. A classifier failure files the text under People. The index and the notification
     * both use it, so a text is never sorted one way and announced another.
     */
    private suspend fun classify(batch: List<Message>): List<MessageMeta> {
        val received = batch.filter { !it.outgoing }
        if (received.isEmpty()) return emptyList()
        val rules = blocks.all()
        val threads = received.mapTo(HashSet()) { it.threadId }
        // One text needs one lookup; the first index of a whole store needs them all at once.
        val talkedTo = if (threads.size > 1) messages.threadsWithOutgoing() else threads.filter(messages::hasOutgoing).toSet()
        val moved = smart.overrides()
        val marks = hidden.now()
        return received.map { m ->
            val own = moved[m.address]
            val bare = MessageMeta("sms", m.id, counterparty = m.address, threadId = m.threadId, date = m.date)
            if (isBlocked(rules, m.address, m.body)) {
                bare.copy(category = SmartRepository.BLOCKED)
            } else if (marks.hides(m)) {
                bare.copy(category = SmartRepository.HIDDEN)
            } else {
                val r =
                    runCatching {
                        SmartClassifier.classify(
                            m.address,
                            m.body,
                            contacts.find(m.address).name != null,
                            m.threadId in talkedTo,
                        )
                    }.getOrDefault(SmartResult(SmartCategory.People))
                // The user's "Move to …" wins, but a moved bank's codes are still codes.
                val category = own.takeUnless { it != SmartCategory.People.name && r.category == SmartCategory.Codes } ?: r.category.name
                val money = if (category == SmartCategory.Money.name) MoneyParser.parse(normalizeDigits(m.body)) else null
                val direction = money?.direction ?: money?.amountMinor?.let { balanceDirection(m, it) }
                bare.copy(
                    category = category,
                    code = r.code.takeIf { category == SmartCategory.Codes.name },
                    amountMinor = money?.amountMinor,
                    direction = direction?.name,
                )
            }
        }
    }

    /**
     * Which way a text's money went when its words don't say (v2.7): a card text with an amount and a balance but no
     * "debited" is spending when the balance before it, less the amount, is the new one. Another account's balance
     * says nothing about this one.
     */
    private fun balanceDirection(
        m: Message,
        amount: Long,
    ): MoneyDirection? {
        val text = normalizeDigits(m.body)
        val receipt = ReceiptParser.parse(text)
        val after = receipt.balanceMinor ?: return null
        val earlier = runCatching { messages.balanceBefore(m.threadId, m.date) }.getOrNull() ?: return null
        val earlierText = normalizeDigits(earlier.body)
        val before = ReceiptParser.parse(earlierText).balanceMinor ?: return null
        val account = Balances.accountOf(text)
        val earlierAccount = Balances.accountOf(earlierText)
        if (account != null && earlierAccount != null && account != earlierAccount) return null
        return Ledger.direction(before, amount, receipt.feeMinor, after)
    }

    /** Whether the index is following the store, so the receiver needn't file a text itself. */
    @Volatile private var indexing = false

    /**
     * Brings the search index up to date now and after every change to the message store (spec §8), for as long as
     * Bubble is on screen: nothing needs the index while it isn't, so nothing runs then (ADR-011).
     */
    @OptIn(FlowPreview::class)
    suspend fun keepIndexed() =
        withContext(io) {
            indexing = true
            try {
                // The first sync waits for the inbox to be on screen and still: it would only slow the opening down.
                val changes = app.contentResolver.changes(ConversationRepository.MMS_SMS).withIndex()
                changes.debounce { (i, _) -> if (i == 0) FIRST_INDEX_DELAY_MS else INDEX_DELAY_MS }.collect {
                    // Leaving the app lets a sync finish: stopping a long first one would only start it over next time.
                    withContext(NonCancellable) { PerfLog.time("index sync") { syncIndex() } }
                }
            } finally {
                indexing = false
            }
        }

    /**
     * Takes the notifications of deleted texts away. Android gives the next text the id of a deleted newest one, so
     * the index must also forget it before that text comes, on screen or not.
     */
    private suspend fun onDeleted(threadIds: Set<Long>) {
        threadIds.forEach(notifier::cancel)
        withContext(NonCancellable) {
            syncIndex()
            hidden.prune(messages)
            runCatching { BalanceWidget.refresh(context, this@AppGraph) }
        }
    }

    /**
     * Each bank account's and wallet's last balance, from the newest text that states it (v2.5.1). Hidden chats are
     * left out, so their balances never show on the home screen.
     */
    suspend fun balances(): List<Balance> =
        withContext(io) {
            val marks = hidden.now()
            PerfLog.mark("balances begins")
            val texts = messages.balanceTexts().filterNot { marks.hides(it) }
            PerfLog.mark("balances read, ${texts.size} texts")
            Balances.read(texts.map { BalanceText(it.address, it.body, it.date, conversations.primary(it.threadId)) })
        }

    /**
     * What the texts of the last two months say is coming up, soonest first (v2.6). Hidden and blocked texts are left
     * out, and so is a bill whose amount has been paid since.
     */
    suspend fun comingUp(): List<UpcomingText> =
        withContext(io) {
            PerfLog.mark("coming up begins")
            val marks = hidden.now()
            val rules = blocks.all()
            val today = LocalDate.now()
            val since =
                today
                    .minusDays(ComingUp.DAYS_AHEAD)
                    .atStartOfDay(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            messages
                .datedTexts(since)
                .asReversed()
                .filterNot { marks.hides(it) || isBlocked(rules, it.address, it.body) }
                .mapNotNull { m -> ComingUp.read(m.address, m.body, today)?.let { UpcomingText(m, it) } }
                .let(::oneLineEach)
                // shortcut: a payment reversed later still settles its bill, until a reversal is stored as one.
                .filterNot { line -> line.what.amountMinor?.let { smart.paidSince(it, line.since) } ?: false }
                .sortedBy { it.what.day }
                .also { PerfLog.mark("coming up ends") }
        }

    /** The services operators' texts of the last 90 days say are charging, newest first; hidden and blocked texts are left out. */
    suspend fun paidServices(): List<PaidServiceText> =
        withContext(io) {
            val marks = hidden.now()
            val rules = blocks.all()
            messages
                .serviceTexts(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(90))
                .asReversed()
                .filterNot { marks.hides(it) || isBlocked(rules, it.address, it.body) }
                .mapNotNull { m -> PaidServices.read(m.address, m.body)?.let { PaidServiceText(m, it) } }
                .let(::stillCharging)
        }

    /**
     * The code in [text] that came in the last quarter of an hour, to ask about before [text] goes out. Read from the
     * texts themselves: a hidden chat's code is filed without its digits, and one that has just come may not be filed
     * yet. A hidden code is asked about without a word on whose it is.
     */
    suspend fun codeIn(text: String): SentCode? =
        try {
            withContext(io) {
                val marks = hidden.now()
                val rules = blocks.all()
                messages
                    .receivedSince(System.currentTimeMillis() - CODE_LIFE_MS)
                    .filterNot { isBlocked(rules, it.address, it.body) }
                    .lastOrNull { m -> CodeExtractor.extract(m.address, normalizeDigits(m.body))?.let { holdsCode(text, it) } ?: false }
                    ?.let { m ->
                        if (marks.hides(m)) {
                            SentCode()
                        } else {
                            SentCode(contacts.find(m.address).name ?: m.address, CodePurposes.read(m.address, m.body))
                        }
                    }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            // The message store or the database can't be read: the text goes out as it always did.
            null
        }

    /**
     * What went between the user and the person in [chat] since 1 January, and what they asked for, newest first (v2.8).
     * Nothing for a group, a business or a short code. The person's hidden and blocked texts are left out.
     */
    suspend fun moneyWith(chat: Conversation): List<PersonLine> =
        withContext(io) {
            val number = chat.addresses.singleOrNull()
            val digits = number?.let(PersonMoney::key) ?: return@withContext emptyList()
            val since =
                LocalDate
                    .now()
                    .withDayOfYear(1)
                    .atStartOfDay(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            val marks = hidden.now()
            val rules = blocks.all()
            val money = smart.moneyAmong(messages.textsNaming(digits, since)).deliveredOnce { it }
            val texts =
                messages
                    .receivedSince(chat.threadIds, since)
                    .filterNot { marks.hides(it) || isBlocked(rules, it.address, it.body) }

            fun read(list: List<Message>) = list.map { MoneyText(it.body, it.date, it.threadId) }
            PersonMoney.read(number, read(money), read(texts))
        }

    /** A tab the home-screen widget asked the inbox to open; the inbox clears it once it has. */
    val openTab = MutableStateFlow<InboxTab?>(null)

    /** Texts waiting to go out, without those to hidden chats: these show in the chat itself. */
    fun scheduled(): Flow<List<ScheduledMessage>> =
        combine(scheduler.waiting(), hidden.items()) { list, marks -> list.filterNot { marks.hidesChat(it.recipients, it.threadId) } }

    /** The user's settings for work done without a screen; the defaults if they can't be read. */
    suspend fun options(): AppSettings = runCatching { settings.settings.first() }.getOrDefault(AppSettings())

    /**
     * Files the threads of something just hidden or shown again, finishing even if the screen that asked is gone: until
     * then its codes and payments would still be on the home screen.
     */
    private suspend fun onHiddenChanged(
        threadIds: List<Long>,
        chatHidden: Boolean,
    ): Unit =
        withContext(io + NonCancellable) {
            if (chatHidden) threadIds.forEach(notifier::forget)
            search.refile(threadIds)
            // A hidden bank's balance leaves the home screen too.
            runCatching { BalanceWidget.refresh(context, this@AppGraph) }
        }

    private suspend fun syncIndex() {
        try {
            search.sync()
        } catch (e: SecurityException) {
            // Not the default SMS app yet: nothing to read. The next change, or the next start, tries again.
        }
    }

    /**
     * Called by the receiver after the SMS is saved (or failed to save), off the main thread. [id] is its row, when
     * known. Blocked texts and muted threads stay quiet; everything else is announced. A failure in any of these
     * checks errs towards notifying, so an OTP is never lost to a bug (spec §8). A hidden chat's text says only that it
     * came, unless it couldn't be saved: then the notification is the only place it exists.
     */
    suspend fun onSmsReceived(
        sms: IncomingSms,
        saved: Boolean,
        knownThread: Long? = null,
        id: Long? = null,
    ) {
        val threadId = knownThread ?: runCatching { Telephony.Threads.getOrCreateThreadId(context, sms.address) }.getOrDefault(-1L)
        // A new balance redraws the home-screen widget, muted sender or not; no widget, no work.
        if (saved && BalanceWidget.states(sms.address, sms.body)) runCatching { BalanceWidget.refresh(context, this) }
        val filed = runCatching { classify(listOf(sms.asMessage(threadId, id ?: -1))).single() }.getOrNull()
        if (filed != null && id != null && !indexing) runCatching { search.fileNow(filed) }
        if (filed?.category == SmartRepository.BLOCKED || runCatching { threadPrefs.isMuted(threadId) }.getOrDefault(false)) return
        if (saved && runCatching { hidden.now().hidesChat(sms.address, threadId) }.getOrDefault(false)) {
            notifier.onHidden(threadId, options())
            return
        }
        val smart = filed?.let(::resultOf) ?: SmartResult(SmartCategory.People)
        if (!saved || smart.category != SmartCategory.Money) {
            notifier.onReceived(sms, threadId, saved, smart, options())
            return
        }
        // Two bank texts often land together (a transfer's two halves). Reading the day and posting it one at a time
        // means the last card posted has both, whichever receiver finishes first.
        moneyToday.withLock {
            val newest =
                MoneyItem(id ?: -1, threadId, sms.address, sms.body, sms.receivedAt, smart.amountMinor, smart.direction, sms.address)
            notifier.onReceived(sms, threadId, saved, smart, options(), moneyDay(newest))
        }
    }

    /** One Money today at a time (ADR-016). */
    private val moneyToday = Mutex()

    /**
     * The day's bank texts with [newest] in it (ADR-016), leaving out chats that are muted or hidden. Null when the
     * day can't be read: the text is then announced on its own.
     */
    private suspend fun moneyDay(newest: MoneyItem): MoneyDay? {
        val day = runCatching { smart.moneyDay(newest.date, newest) }.getOrNull() ?: return null
        val marks = runCatching { hidden.now() }.getOrNull()
        val muted =
            day.items
                .map { it.threadId }
                .toSet()
                .filter { runCatching { threadPrefs.isMuted(it) }.getOrDefault(false) }
                .toSet()
        val shown =
            day.items.filter {
                it.providerId == newest.providerId || (it.threadId !in muted && marks?.hidesChat(it.address, it.threadId) != true)
            }
        return if (shown.size == day.items.size) day else MoneyDay.of(shown)
    }
}

private fun resultOf(filed: MessageMeta) =
    SmartResult(
        SmartCategory.entries.find { it.name == filed.category } ?: SmartCategory.People,
        filed.code,
        filed.amountMinor,
        MoneyDirection.entries.find { it.name == filed.direction },
    )

private const val INDEX_DELAY_MS = 500L
private const val FIRST_INDEX_DELAY_MS = 1_500L

/** Few codes live longer than this, and one that has run out can be sent without a question. */
private const val CODE_LIFE_MS = 15 * 60 * 1000L
