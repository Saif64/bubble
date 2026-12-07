package io.github.saif64.bubble.chat

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ThreadPrefs
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.LocalOwnBubble
import io.github.saif64.bubble.notify.copyText
import io.github.saif64.bubble.schedule.SendLater
import io.github.saif64.bubble.schedule.SendLaterOverlay
import io.github.saif64.bubble.schedule.quickTimes
import io.github.saif64.bubble.schedule.rememberScheduleWords
import io.github.saif64.bubble.settings.rememberWallpaper
import kotlinx.coroutines.launch

/** Connects [ChatScreen] to its ViewModel, the system dialer and speech input. */
@Composable
fun ChatRoute(
    graph: AppGraph,
    threadId: Long,
    onBack: () -> Unit,
    onProfile: () -> Unit,
    onForward: (String) -> Unit,
) {
    val today = stringResource(R.string.time_today)
    val yesterday = stringResource(R.string.time_yesterday)
    val words = rememberScheduleWords(lowercase = true)
    var later by remember { mutableStateOf<SendLater?>(null) }
    val scope = rememberCoroutineScope()
    // shortcut: chat ViewModels stay in the activity's store until it finishes; scope them per back-stack entry if that grows.
    val chat =
        viewModel(key = "chat/$threadId") {
            ChatViewModel(
                threadId,
                graph.conversations,
                graph.messages,
                graph.sender,
                graph.sims,
                graph.settings,
                graph.meta,
                graph.scheduler,
                words,
                graph.io,
                today,
                yesterday,
            )
        }
    val state by chat.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val voice = rememberVoiceInput(chat.draft)
    // The state only updates while the chat is on screen, so this reads what the user actually sees.
    val newestIncoming = state.rows.lastOrNull { it is ChatRow.Bubble && !it.outgoing }?.key
    LaunchedEffect(newestIncoming) { chat.markRead() }
    // While this chat is on screen its texts aren't announced, and opening it clears its notification.
    LifecycleResumeEffect(threadId) {
        graph.notifier.visibleThread = threadId
        graph.notifier.cancel(threadId)
        onPauseOrDispose { graph.notifier.visibleThread = null }
    }

    val label = stringResource(R.string.app_name)
    val prefs by graph.threadPrefs.observe(threadId).collectAsStateWithLifecycle(ThreadPrefs(threadId))
    val settings by graph.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val wallpaper = rememberWallpaper(graph, settings)
    CompositionLocalProvider(LocalOwnBubble provides (prefs.bubbleColor?.let(::Color) ?: BubbleColors.Accent)) {
        Box(Modifier.fillMaxSize()) {
            ChatScreen(state, chat.draft, wallpaper = wallpaper, onEvent = { event ->
                when (event) {
                    ChatEvent.SendLater -> {
                        later = SendLater(sendAt = quickTimes().first())
                    }

                    is ChatEvent.EditScheduled -> {
                        scope.launch { chat.scheduled(event.id)?.let { later = SendLater(it.sendAt, it.repeat, it.id) } }
                    }

                    ChatEvent.Back -> {
                        onBack()
                    }

                    ChatEvent.Call -> {
                        state.callNumber?.let { dial(context, it) }
                    }

                    ChatEvent.Voice -> {
                        voice()
                    }

                    ChatEvent.Profile -> {
                        onProfile()
                    }

                    ChatEvent.Copy, ChatEvent.CopyCode, ChatEvent.CopyAmount, ChatEvent.Forward -> {
                        state.menu?.let { m ->
                            when (event) {
                                ChatEvent.Copy -> copyText(context, label, m.text)
                                ChatEvent.CopyCode -> m.code?.let { copyText(context, label, it, sensitive = true) }
                                ChatEvent.CopyAmount -> m.amount?.let { copyText(context, label, it) }
                                else -> onForward(m.text)
                            }
                        }
                        chat.onEvent(ChatEvent.Dismiss)
                    }

                    else -> {
                        chat.onEvent(event)
                    }
                }
            })
            later?.let { chosen ->
                SendLaterOverlay(
                    chosen,
                    onChange = { later = it },
                    onSave = chat::schedule,
                    onSendNow = chat::sendScheduledNow,
                    onDelete = chat::cancelScheduled,
                )
            }
        }
    }
}

/** ACTION_DIAL opens the dialer with the number filled in, so Bubble needs no call permission. */
fun dial(
    context: Context,
    number: String,
) {
    try {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
    } catch (e: ActivityNotFoundException) {
        // No dialer on this phone: the tap does nothing.
    }
}
