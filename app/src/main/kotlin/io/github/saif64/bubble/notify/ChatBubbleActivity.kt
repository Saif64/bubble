package io.github.saif64.bubble.notify

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.MainActivity
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.chat.ChatRoute
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.hidden.Access
import io.github.saif64.bubble.hidden.LockedRoute
import io.github.saif64.bubble.hidden.rememberAccess

/**
 * One chat inside Android's own floating bubble (the Bubbles API), for whoever turns bubbles on for a conversation.
 * Not exported: only the notification's own pending intent opens it. A hidden chat asks for the phone's lock first,
 * as it does in the app (ADR-014).
 */
class ChatBubbleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val graph = (application as BubbleApp).graph
        val asked = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
        if (asked < 0) {
            finish()
            return
        }
        setContent {
            val settings by graph.settings.settings.collectAsStateWithLifecycle(AppSettings())
            // A notification names one Android thread; the chat it is shown in may hold several (ADR-008).
            val threadId = remember(asked) { graph.conversations.primary(asked) }
            BubbleTheme(settings) {
                Box(Modifier.fillMaxSize().background(BubbleColors.Background)) {
                    val access = rememberAccess(graph, Route.Chat(threadId))
                    if (access != Access.Open) {
                        LockedRoute(graph, access, onLeave = { finish() })
                    } else {
                        ChatRoute(
                            graph,
                            threadId,
                            onBack = { finish() },
                            onProfile = { openInApp(MainActivity.openThread(this@ChatBubbleActivity, threadId)) },
                            onForward = { text ->
                                openInApp(
                                    Intent(this@ChatBubbleActivity, MainActivity::class.java)
                                        .setAction(Intent.ACTION_SEND)
                                        .setType("text/plain")
                                        .putExtra(Intent.EXTRA_TEXT, text),
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Out of sight, hidden messages lock again, as in the app.
        if (!isChangingConfigurations) (application as BubbleApp).graph.hidden.lock()
    }

    /** The full app, for what doesn't fit a bubble: the profile, or forwarding a text. */
    private fun openInApp(intent: Intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            // Bubble's own screen is always there; nothing to do otherwise.
        }
    }

    companion object {
        private const val EXTRA_THREAD_ID = "thread_id"

        fun intent(
            context: Context,
            threadId: Long,
        ): Intent = Intent(context, ChatBubbleActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(EXTRA_THREAD_ID, threadId)
    }
}
