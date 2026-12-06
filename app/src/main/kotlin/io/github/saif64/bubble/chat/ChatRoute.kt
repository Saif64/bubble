package io.github.saif64.bubble.chat

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.R

/** Connects [ChatScreen] to its ViewModel and to the system dialer and speech input. */
@Composable
fun ChatRoute(
    graph: AppGraph,
    threadId: Long,
    onBack: () -> Unit,
) {
    val today = stringResource(R.string.time_today)
    val yesterday = stringResource(R.string.time_yesterday)
    // shortcut: chat ViewModels stay in the activity's store until it finishes; scope them per back-stack entry if that grows.
    val chat =
        viewModel(key = "chat/$threadId") {
            ChatViewModel(threadId, graph.conversations, graph.messages, graph.sender, graph.sims, graph.io, today, yesterday)
        }
    val state by chat.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val speech =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val words =
                result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                    ?: return@rememberLauncherForActivityResult
            chat.draft.edit {
                val at = selection.min
                val text = if (at > 0 && !originalText[at - 1].isWhitespace()) " $words" else words
                replace(at, selection.max, text)
                selection = TextRange(at + text.length)
            }
        }
    // The state only updates while the chat is on screen, so this reads what the user actually sees.
    val newestIncoming = state.rows.lastOrNull { it is ChatRow.Bubble && !it.outgoing }?.key
    LaunchedEffect(newestIncoming) { chat.markRead() }
    // While this chat is on screen its texts aren't announced, and opening it clears its notification.
    LifecycleResumeEffect(threadId) {
        graph.notifier.visibleThread = threadId
        graph.notifier.cancel(threadId)
        onPauseOrDispose { graph.notifier.visibleThread = null }
    }

    ChatScreen(state, chat.draft, onEvent = { event ->
        try {
            when (event) {
                ChatEvent.Back -> {
                    onBack()
                }

                // ACTION_DIAL opens the dialer with the number filled in, so Bubble needs no call permission.
                ChatEvent.Call -> {
                    state.callNumber?.let { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", it, null))) }
                }

                ChatEvent.Voice -> {
                    speech.launch(
                        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM),
                    )
                }

                else -> {
                    chat.onEvent(event)
                }
            }
        } catch (e: ActivityNotFoundException) {
            // No dialer or speech app on this phone: the tap does nothing.
        }
    })
}
