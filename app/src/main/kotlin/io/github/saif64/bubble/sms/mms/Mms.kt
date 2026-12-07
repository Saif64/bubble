package io.github.saif64.bubble.sms.mms

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.FileProvider
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.data.MmsStore
import io.github.saif64.bubble.sms.IncomingSms
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * MMS receive and send (spec §8). The system does the network work through `SmsManager`, so Bubble still has no
 * internet permission. Every message is stored before anything else happens to it.
 */
class MmsService(
    private val context: Context,
    private val store: MmsStore,
    /** Tells the user about a received MMS, as for an SMS. */
    private val onReceived: suspend (IncomingSms, threadId: Long) -> Unit,
) {
    /** A "you have an MMS" push: note it, then fetch it. If fetching fails the note stays, to tap and retry. */
    fun onPush(
        pdu: ByteArray,
        subId: Int,
    ) {
        val notice = MmsPduParser.parse(pdu) as? NotificationInd ?: return
        val from = notice.from.orEmpty()
        val threadId = threadId(setOf(from.ifEmpty { UNKNOWN }))
        val id =
            store.save(
                MmsStore.Draft(
                    box = Telephony.Mms.MESSAGE_BOX_INBOX,
                    type = MmsStore.NOTIFICATION,
                    threadId = threadId,
                    from = from,
                    to = emptyList(),
                    parts = emptyList(),
                    subId = subId,
                    location = notice.contentLocation,
                ),
            ) ?: return
        download(id, notice.contentLocation, subId)
    }

    fun download(
        id: Long,
        location: String,
        subId: Int,
    ) {
        val file = file("in${-id}")
        file.delete()
        manager(subId).downloadMultimediaMessage(context, location, uriFor(file), null, result(ACTION_DOWNLOADED, id, subId))
    }

    suspend fun onDownloaded(
        id: Long,
        subId: Int,
        ok: Boolean,
    ) {
        val file = file("in${-id}")
        val message = if (ok && file.exists()) MmsPduParser.parse(file.readBytes()) as? RetrieveConf else null
        file.delete()
        val now = System.currentTimeMillis()
        if (message == null) {
            // Often just mobile data being off: say so, and the message waits in the chat to tap.
            val waiting = store.find(id) ?: return
            onReceived(IncomingSms(waiting.address, PHOTO, now, now, subId), waiting.threadId)
            return
        }
        // Group chats are v1.1: until then a group MMS lands in its sender's chat, so nothing is lost.
        val threadId = threadId(setOf(message.from ?: UNKNOWN))
        store.save(
            MmsStore.Draft(
                box = Telephony.Mms.MESSAGE_BOX_INBOX,
                type = MmsStore.RETRIEVED,
                threadId = threadId,
                from = message.from,
                to = message.to + message.cc,
                parts = message.parts,
                subId = subId,
            ),
        ) ?: return
        store.delete(id)
        val text =
            message.parts
                .filter { it.contentType.equals("text/plain", ignoreCase = true) }
                .joinToString("\n") { it.text() }
        onReceived(IncomingSms(message.from.orEmpty(), text.ifEmpty { PHOTO }, now, now, subId), threadId)
    }

    /** Stores and sends an MMS. Returns the conversation it went to, or null if it couldn't be stored. */
    fun send(
        recipient: String,
        parts: List<MmsPart>,
        subId: Int,
    ): Long? =
        runCatching {
            val recipients = listOf(recipient)
            val threadId = threadId(recipients.toSet())
            val id =
                store.save(
                    MmsStore.Draft(
                        box = Telephony.Mms.MESSAGE_BOX_OUTBOX,
                        type = MmsStore.SEND,
                        threadId = threadId,
                        from = null,
                        to = recipients,
                        parts = parts,
                        subId = subId,
                    ),
                ) ?: return null
            transmit(id, recipients, parts, subId)
            threadId
        }.getOrNull()

    /** Tries a failed send, or a failed download, again. */
    fun retry(id: Long) {
        val message = store.find(id) ?: return
        if (message.downloadable) {
            store.location(id)?.let { download(id, it, message.subId) }
        } else {
            store.setBox(id, Telephony.Mms.MESSAGE_BOX_OUTBOX)
            transmit(id, store.recipients(id), store.partsToSend(message), message.subId)
        }
    }

    fun onSent(
        id: Long,
        ok: Boolean,
    ) {
        file("out${-id}").delete()
        store.setBox(id, if (ok) Telephony.Mms.MESSAGE_BOX_SENT else Telephony.Mms.MESSAGE_BOX_FAILED)
    }

    /** The largest message the carrier accepts, less room for the headers. */
    fun sizeLimit(subId: Int): Int =
        manager(subId).carrierConfigValues.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE, DEFAULT_LIMIT) - HEADER_ROOM

    private fun transmit(
        id: Long,
        recipients: List<String>,
        parts: List<MmsPart>,
        subId: Int,
    ) {
        try {
            val file = file("out${-id}")
            file.writeBytes(SendReqComposer.compose(UUID.randomUUID().toString(), recipients, parts))
            manager(subId).sendMultimediaMessage(context, uriFor(file), null, null, result(ACTION_SENT, id, subId))
        } catch (e: IllegalArgumentException) {
            store.setBox(id, Telephony.Mms.MESSAGE_BOX_FAILED)
        }
    }

    private fun threadId(members: Set<String>) = Telephony.Threads.getOrCreateThreadId(context, members)

    private fun manager(subId: Int): SmsManager =
        context.getSystemService(SmsManager::class.java).let {
            if (SubscriptionManager.isValidSubscriptionId(subId)) it.createForSubscriptionId(subId) else it
        }

    private fun file(name: String): File = File(context.cacheDir, "mms").apply { mkdirs() }.resolve(name)

    private fun uriFor(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    private fun result(
        action: String,
        id: Long,
        subId: Int,
    ): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            id.toInt(),
            Intent(context, MmsResultReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id).putExtra(EXTRA_SUB, subId),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    companion object {
        const val ACTION_DOWNLOADED = "io.github.saif64.bubble.MMS_DOWNLOADED"
        const val ACTION_SENT = "io.github.saif64.bubble.MMS_SENT"
        const val EXTRA_ID = "id"
        const val EXTRA_SUB = "sub"

        /** Shown in notifications and the inbox for an MMS without text. */
        const val PHOTO = "Picture message"
        private const val UNKNOWN = "Unknown"
        private const val DEFAULT_LIMIT = 300 * 1024
        private const val HEADER_ROOM = 12 * 1024
    }
}

/** The system's answer to a download or a send. Not exported; the intents are explicit. */
class MmsResultReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val id = intent.getLongExtra(MmsService.EXTRA_ID, 0)
        if (id == 0L) return
        val subId = intent.getIntExtra(MmsService.EXTRA_SUB, SubscriptionManager.INVALID_SUBSCRIPTION_ID)
        val ok = resultCode == Activity.RESULT_OK
        val action = intent.action
        val graph = (context.applicationContext as BubbleApp).graph
        val pending = goAsync()
        graph.scope.launch {
            try {
                if (action == MmsService.ACTION_DOWNLOADED) graph.mms.onDownloaded(id, subId, ok)
                if (action == MmsService.ACTION_SENT) graph.mms.onSent(id, ok)
            } finally {
                pending.finish()
            }
        }
    }
}
