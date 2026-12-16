package io.github.saif64.bubble

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Telephony
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.BlockRepository
import io.github.saif64.bubble.data.BubbleDatabase
import io.github.saif64.bubble.data.ContactLookup
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.HiddenRepository
import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.data.MessageMeta
import io.github.saif64.bubble.data.MessageMetaRepository
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.data.MmsStore
import io.github.saif64.bubble.data.ScheduledMessage
import io.github.saif64.bubble.data.SettingsRepository
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.data.ThreadPrefsRepository
import io.github.saif64.bubble.data.changes
import io.github.saif64.bubble.data.isBlocked
import io.github.saif64.bubble.island.IslandActions
import io.github.saif64.bubble.island.TextIsland
import io.github.saif64.bubble.notify.Notifier
import io.github.saif64.bubble.notify.replySim
import io.github.saif64.bubble.notify.sendReply
import io.github.saif64.bubble.schedule.Reminders
import io.github.saif64.bubble.schedule.Scheduler
import io.github.saif64.bubble.search.SearchIndex
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.MoneyParser
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.SmartClassifier
import io.github.saif64.bubble.smart.SmartResult
import io.github.saif64.bubble.smart.normalizeDigits
import io.github.saif64.bubble.sms.IncomingSms
import io.github.saif64.bubble.sms.Sims
import io.github.saif64.bubble.sms.SmsSender
import io.github.saif64.bubble.sms.mms.MmsService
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val contacts = ContactLookup(app)
    private val db = BubbleDatabase.open(app)

    /** Hidden chats and messages, and whether they are unlocked (ADR-014). */
    val hidden: HiddenRepository = HiddenRepository(db.hidden(), ::onHiddenChanged)
    val conversations: ConversationRepository =
        ConversationRepository(app.contentResolver, contacts, io, onDeleted = ::onDeleted, hidden = hidden)
    val messages: MessageRepository = MessageRepository(app.contentResolver, io, onRead = { notifier.cancel(it) }, onDeleted = ::onDeleted)
    val sender = SmsSender(app)
    val sims = Sims(app)
    val mms = MmsService(app, MmsStore(app.contentResolver), onReceived = { sms, thread -> onSmsReceived(sms, true, thread) })

    /** The text island at the camera (design of 16 Dec 2026); its buttons work as the notification's do. */
    val island = TextIsland(app, IslandWiring(this))
    val notifier = Notifier(app, contacts, messages, isHidden = { hidden.now().hides(it) }, island = island)
    val threadPrefs = ThreadPrefsRepository(db.threadPrefs())
    val blocks = BlockRepository(db.blockRules())
    val meta = MessageMetaRepository(db.messageMeta())
    val settings = SettingsRepository(app)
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

    /** Lives as long as the process; receivers use it with goAsync() for work that mustn't block. */
    val scope = CoroutineScope(SupervisorJob() + io)

    private val context: Application = app

    /** For work done without a screen, such as the island opening a chat. */
    val appContext: Application get() = app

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
                bare.copy(
                    category = category,
                    code = r.code.takeIf { category == SmartCategory.Codes.name },
                    amountMinor = money?.amountMinor,
                    direction = money?.direction?.name,
                )
            }
        }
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
                app.contentResolver.changes(ConversationRepository.MMS_SMS).debounce(INDEX_DELAY_MS).collect {
                    // Leaving the app lets a sync finish: stopping a long first one would only start it over next time.
                    withContext(NonCancellable) { syncIndex() }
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
        }
    }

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
    ) = withContext(io + NonCancellable) {
        if (chatHidden) threadIds.forEach(notifier::forget)
        search.refile(threadIds)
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
        val filed = runCatching { classify(listOf(sms.asMessage(threadId, id ?: -1))).single() }.getOrNull()
        if (filed != null && id != null && !indexing) runCatching { search.fileNow(filed) }
        if (filed?.category == SmartRepository.BLOCKED || runCatching { threadPrefs.isMuted(threadId) }.getOrDefault(false)) return
        if (saved && runCatching { hidden.now().hidesChat(sms.address, threadId) }.getOrDefault(false)) {
            notifier.onHidden(threadId, options())
            return
        }
        val smart = filed?.let(::resultOf) ?: SmartResult(SmartCategory.People)
        notifier.onReceived(sms, threadId, saved, smart, options())
    }
}

/** The island's Reply, Mark read and Open, on the app's own scope so they finish when the island has gone. */
private class IslandWiring(
    private val graph: AppGraph,
) : IslandActions {
    override fun reply(
        threadId: Long,
        address: String,
        text: String,
    ) {
        graph.scope.launch {
            // Nothing was stored: the words come back in a notification rather than vanish with the island.
            if (!graph.sendReply(threadId, address, text)) graph.notifier.onReplyNotSaved(threadId, address, text)
            graph.messages.markRead(threadId)
        }
    }

    override fun markRead(threadIds: List<Long>) {
        graph.scope.launch { threadIds.forEach { graph.messages.markRead(it) } }
    }

    override fun open(threadId: Long) {
        val context = graph.appContext
        try {
            context.startActivity(MainActivity.openThread(context, threadId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            // Bubble's own screen is always there; nothing to do otherwise.
        }
    }

    override fun sim(
        threadId: Long,
        result: (String?) -> Unit,
    ) {
        graph.scope.launch { result(runCatching { graph.replySim(threadId)?.label }.getOrNull()) }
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
