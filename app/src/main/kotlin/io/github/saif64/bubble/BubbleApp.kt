package io.github.saif64.bubble

import android.app.Application
import android.provider.Telephony
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.BlockRepository
import io.github.saif64.bubble.data.BubbleDatabase
import io.github.saif64.bubble.data.ContactLookup
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.data.MessageMeta
import io.github.saif64.bubble.data.MessageMetaRepository
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.data.MmsStore
import io.github.saif64.bubble.data.SettingsRepository
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.data.ThreadPrefsRepository
import io.github.saif64.bubble.data.changes
import io.github.saif64.bubble.data.isBlocked
import io.github.saif64.bubble.notify.Notifier
import io.github.saif64.bubble.schedule.Scheduler
import io.github.saif64.bubble.search.SearchIndex
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.SmartClassifier
import io.github.saif64.bubble.smart.SmartResult
import io.github.saif64.bubble.sms.IncomingSms
import io.github.saif64.bubble.sms.Sims
import io.github.saif64.bubble.sms.SmsSender
import io.github.saif64.bubble.sms.mms.MmsService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BubbleApp : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }

    override fun onCreate() {
        super.onCreate()
        graph.notifier.createChannels()
        graph.keepSearchIndexed()
    }
}

/** Hand-wired dependencies (ADR-001). Created once per process. */
class AppGraph(
    private val app: Application,
) {
    val io = Dispatchers.IO
    val contacts = ContactLookup(app)
    val conversations = ConversationRepository(app.contentResolver, contacts, io)
    val messages = MessageRepository(app.contentResolver, io)
    val sender = SmsSender(app)
    val sims = Sims(app)
    val mms = MmsService(app, MmsStore(app.contentResolver), onReceived = { sms, thread -> onSmsReceived(sms, true, thread) })
    val notifier = Notifier(app, contacts, messages)
    private val db = BubbleDatabase.open(app)
    val threadPrefs = ThreadPrefsRepository(db.threadPrefs())
    val blocks = BlockRepository(db.blockRules())
    val meta = MessageMetaRepository(db.messageMeta())
    val settings = SettingsRepository(app)
    val scheduler =
        Scheduler(app, db.scheduled(), sender, io, deliveryReports = {
            settings.settings
                .first()
                .deliveryReports
        })
    val search = SearchIndex(db.messageFts(), messages, db.messageMeta(), ::classify)
    val smart = SmartRepository(db.messageMeta(), db.categoryOverrides(), messages, settings, io)

    /** Bumped when a new wallpaper photo is saved, so open screens reload it. */
    val wallpaperVersion = MutableStateFlow(0)

    /** Lives as long as the process; receivers use it with goAsync() for work that mustn't block. */
    val scope = CoroutineScope(SupervisorJob() + io)

    private val context: Application = app

    /**
     * Files received texts for the smart inbox (spec §10): blocked ones under Spam & blocked, the rest by the
     * classifier. A classifier failure files the text under People.
     */
    private suspend fun classify(batch: List<Message>): List<MessageMeta> {
        val received = batch.filter { !it.outgoing }
        if (received.isEmpty()) return emptyList()
        val rules = blocks.all()
        val talkedTo = messages.threadsWithOutgoing()
        val moved = smart.overrides()
        return received.map { m ->
            val own = moved[m.address]
            if (own != null) {
                // The user's "Move to …" comes first (spec §10).
                MessageMeta("sms", m.id, category = own, counterparty = m.address)
            } else if (isBlocked(rules, m.address, m.body)) {
                MessageMeta("sms", m.id, category = SmartRepository.BLOCKED, counterparty = m.address)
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
                MessageMeta("sms", m.id, r.category.name, r.code, r.amountMinor, r.direction?.name, m.address)
            }
        }
    }

    /** Brings the search index up to date now and after every change to the message store (spec §8). */
    @OptIn(FlowPreview::class)
    fun keepSearchIndexed() {
        scope.launch {
            app.contentResolver.changes(ConversationRepository.MMS_SMS).debounce(INDEX_DELAY_MS).collect {
                try {
                    search.sync()
                } catch (e: SecurityException) {
                    // Not the default SMS app yet: nothing to read. The next change, or the next start, tries again.
                }
            }
        }
    }

    /**
     * Called by the receiver after the SMS is saved (or failed to save), off the main thread. Blocked texts and muted
     * threads stay quiet; everything else is classified and announced. A failure in any of these checks errs
     * towards notifying, so an OTP is never lost to a bug (spec §8).
     */
    suspend fun onSmsReceived(
        sms: IncomingSms,
        saved: Boolean,
        knownThread: Long? = null,
    ) {
        val threadId = knownThread ?: runCatching { Telephony.Threads.getOrCreateThreadId(context, sms.address) }.getOrDefault(-1L)
        if (runCatching { blocks.isBlocked(sms.address, sms.body) || threadPrefs.isMuted(threadId) }.getOrDefault(false)) return
        val smart =
            runCatching {
                SmartClassifier.classify(sms.address, sms.body, contacts.find(sms.address).name != null, messages.hasOutgoing(threadId))
            }.getOrDefault(SmartResult(SmartCategory.People))
        val options = runCatching { settings.settings.first() }.getOrDefault(AppSettings())
        notifier.onReceived(sms, threadId, saved, smart, options)
    }
}

private const val INDEX_DELAY_MS = 500L
