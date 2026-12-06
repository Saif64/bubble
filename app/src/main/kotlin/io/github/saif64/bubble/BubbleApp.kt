package io.github.saif64.bubble

import android.app.Application
import android.provider.Telephony
import io.github.saif64.bubble.data.BlockRepository
import io.github.saif64.bubble.data.BubbleDatabase
import io.github.saif64.bubble.data.ContactLookup
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.MessageMetaRepository
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.data.SettingsRepository
import io.github.saif64.bubble.data.ThreadPrefsRepository
import io.github.saif64.bubble.data.changes
import io.github.saif64.bubble.notify.Notifier
import io.github.saif64.bubble.search.SearchIndex
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.SmartClassifier
import io.github.saif64.bubble.smart.SmartResult
import io.github.saif64.bubble.sms.IncomingSms
import io.github.saif64.bubble.sms.Sims
import io.github.saif64.bubble.sms.SmsSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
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
    val notifier = Notifier(app, contacts, messages)
    private val db = BubbleDatabase.open(app)
    val threadPrefs = ThreadPrefsRepository(db.threadPrefs())
    val blocks = BlockRepository(db.blockRules())
    val meta = MessageMetaRepository(db.messageMeta())
    val settings = SettingsRepository(app)
    val search = SearchIndex(db.messageFts(), messages)

    /** Lives as long as the process; receivers use it with goAsync() for work that mustn't block. */
    val scope = CoroutineScope(SupervisorJob() + io)

    private val context: Application = app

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
    ) {
        val threadId = runCatching { Telephony.Threads.getOrCreateThreadId(context, sms.address) }.getOrDefault(-1L)
        if (runCatching { blocks.isBlocked(sms.address, sms.body) || threadPrefs.isMuted(threadId) }.getOrDefault(false)) return
        val smart =
            runCatching {
                SmartClassifier.classify(sms.address, sms.body, contacts.find(sms.address).name != null, messages.hasOutgoing(threadId))
            }.getOrDefault(SmartResult(SmartCategory.People))
        notifier.onReceived(sms, threadId, saved, smart)
    }
}

private const val INDEX_DELAY_MS = 500L
