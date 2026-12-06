package io.github.saif64.bubble.notify

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import androidx.core.app.RemoteInput
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.chat.simFor
import kotlinx.coroutines.launch

/** Copy code, Reply and Mark read from a notification. Not exported: only Bubble's own pending intents reach it. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val graph = (context.applicationContext as BubbleApp).graph
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1)
        if (threadId < 0) return
        when (intent.action) {
            ACTION_COPY -> intent.getStringExtra(EXTRA_CODE)?.let { copy(context, it) }
            ACTION_REPLY, ACTION_MARK_READ -> Unit
            else -> return
        }
        val reply =
            RemoteInput
                .getResultsFromIntent(intent)
                ?.getCharSequence(KEY_REPLY)
                ?.toString()
                ?.trim()
        val address = intent.getStringExtra(EXTRA_ADDRESS)
        // goAsync keeps the receiver alive until the provider work on the app's own scope is done.
        val pending = goAsync()
        graph.scope.launch {
            try {
                if (intent.action == ACTION_REPLY && !reply.isNullOrEmpty() && address != null) {
                    val sims = graph.sims.active()
                    val subId =
                        simFor(sims, graph.messages.load(threadId), null, graph.sims.defaultSubId())?.subId ?: graph.sims.defaultSubId()
                    graph.sender.send(address, reply, subId)
                }
                graph.messages.markRead(threadId)
                graph.notifier.cancel(threadId)
            } finally {
                pending.finish()
            }
        }
    }

    /** Copies the code as ASCII digits, marked sensitive so Android hides it in the clipboard preview (spec §8). */
    private fun copy(
        context: Context,
        code: String,
    ) {
        val clip = ClipData.newPlainText(context.getString(R.string.notify_code_label), code)
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }

    companion object {
        const val ACTION_COPY = "io.github.saif64.bubble.COPY_CODE"
        const val ACTION_REPLY = "io.github.saif64.bubble.REPLY"
        const val ACTION_MARK_READ = "io.github.saif64.bubble.MARK_READ"
        const val EXTRA_THREAD_ID = "thread_id"
        const val EXTRA_CODE = "code"
        const val EXTRA_ADDRESS = "address"
        const val KEY_REPLY = "reply"
    }
}
