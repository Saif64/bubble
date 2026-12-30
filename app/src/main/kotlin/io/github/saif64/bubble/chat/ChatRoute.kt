package io.github.saif64.bubble.chat

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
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
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.data.ThreadPrefs
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.LocalOwnBubble
import io.github.saif64.bubble.design.PhotoViewer
import io.github.saif64.bubble.design.avatarHeroKey
import io.github.saif64.bubble.design.hero
import io.github.saif64.bubble.design.heroText
import io.github.saif64.bubble.design.nameHeroKey
import io.github.saif64.bubble.hidden.HideGuardSheet
import io.github.saif64.bubble.hidden.rememberHideGuard
import io.github.saif64.bubble.notify.copyText
import io.github.saif64.bubble.schedule.SendLater
import io.github.saif64.bubble.schedule.SendLaterOverlay
import io.github.saif64.bubble.schedule.quickTimes
import io.github.saif64.bubble.schedule.rememberScheduleWords
import io.github.saif64.bubble.settings.rememberSettings
import io.github.saif64.bubble.settings.rememberWallpaper
import io.github.saif64.bubble.smart.TextLink
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/** Connects [ChatScreen] to its ViewModel, the system dialer and speech input. */
@Composable
fun ChatRoute(
    graph: AppGraph,
    threadId: Long,
    onBack: () -> Unit,
    onProfile: () -> Unit,
    onForward: (String) -> Unit,
    onEditReplies: () -> Unit = {},
) {
    val context = LocalContext.current
    val attach = rememberAttachState()
    var viewing by remember { mutableStateOf<String?>(null) }
    val today = stringResource(R.string.time_today)
    val yesterday = stringResource(R.string.time_yesterday)
    val words = rememberScheduleWords(lowercase = true)
    val receiptWords =
        ReceiptWords(
            other = stringResource(R.string.money_other),
            billDue = stringResource(R.string.money_bill_due),
            payBy = stringResource(R.string.money_pay_by),
        )
    var later by remember { mutableStateOf<SendLater?>(null) }
    var selecting by remember { mutableStateOf<String?>(null) }
    var reminding by remember { mutableStateOf<Long?>(null) }
    val guard = rememberHideGuard()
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
                graph.drafts,
                graph.reminders,
                graph.hidden,
                words,
                graph.mms,
                context.applicationContext.contentResolver,
                graph.io,
                graph::codeIn,
                today,
                yesterday,
                receiptWords,
            )
        }
    val state by chat.state.collectAsStateWithLifecycle()
    val sentCode by chat.codes.asking.collectAsStateWithLifecycle()
    val voice = rememberVoiceInput(chat.draft)
    // The state only updates while the chat is on screen, so this reads what the user actually sees.
    val newestIncoming = state.rows.lastOrNull { it is ChatRow.Bubble && !it.outgoing }?.key
    LaunchedEffect(newestIncoming) { chat.markRead() }
    LifecycleResumeEffect(chat) { onPauseOrDispose { chat.saveDraft() } }
    // While this chat is on screen its texts aren't announced, and opening it clears its notification.
    val threadIds by chat.threadIds.collectAsStateWithLifecycle()
    LifecycleResumeEffect(threadIds) {
        graph.notifier.visibleThreads = threadIds.toSet()
        threadIds.forEach(graph.notifier::cancel)
        onPauseOrDispose { graph.notifier.visibleThreads = emptySet() }
    }

    val label = stringResource(R.string.app_name)
    // A merged chat keeps its colour under its first thread (ADR-008), whichever of them this one was opened by.
    val prefs by remember(threadIds) { graph.threadPrefs.observe(threadIds.min()) }
        .collectAsStateWithLifecycle(ThreadPrefs(threadId))
    val settings = rememberSettings(graph)
    val wallpaper = rememberWallpaper(graph, settings)
    CompositionLocalProvider(LocalOwnBubble provides (prefs.bubbleColor?.let(::Color) ?: BubbleColors.Accent)) {
        Box(Modifier.fillMaxSize()) {
            val avatar = Modifier.hero(avatarHeroKey(threadId))
            val name = Modifier.heroText(nameHeroKey(threadId))
            ChatScreen(
                state,
                chat.draft,
                wallpaper = wallpaper,
                avatarModifier = avatar,
                nameModifier = name,
                quickReplies = settings.quickReplies,
                onEvent = { event ->
                    when (event) {
                        is ChatEvent.CopyText -> {
                            copyText(context, label, event.text)
                        }

                        ChatEvent.Attach -> {
                            attach.open()
                        }

                        is ChatEvent.OpenAttachment -> {
                            if (event.attachment.isImage) viewing = event.attachment.uri else openFile(context, event.attachment)
                        }

                        is ChatEvent.OpenLink -> {
                            openLink(context, event.link)
                        }

                        ChatEvent.SelectText -> {
                            selecting = state.menu?.text
                            chat.onEvent(ChatEvent.Dismiss)
                        }

                        ChatEvent.Remind -> {
                            state.menu?.let { if (it.reminded) chat.cancelReminder(it.id) else reminding = it.id }
                            chat.onEvent(ChatEvent.Dismiss)
                        }

                        ChatEvent.Hide -> {
                            guard.hide { chat.onEvent(event) }
                            if (guard.asking) chat.onEvent(ChatEvent.Dismiss)
                        }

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
                },
            )
            AttachOverlay(
                attach,
                settings.quickReplies,
                onAttach = chat::attach,
                onQuickReply = { chat.draft.setTextAndPlaceCursorAtEnd(it) },
                onEditReplies = onEditReplies,
                // Scheduled texts are plain SMS.
                onSendLater =
                    if (state.canSend && state.attachment == null) {
                        { later = SendLater(sendAt = quickTimes().first()) }
                    } else {
                        null
                    },
            )
            HideGuardSheet(guard)
            sentCode?.let { SentCodeSheet(it, onSend = { chat.codes.confirm() }, onCancel = chat.codes::cancel) }
            viewing?.let { PhotoViewer(it) { viewing = null } }
            selecting?.let { SelectTextSheet(it) { selecting = null } }
            reminding?.let { id ->
                RemindSheet(onDismiss = { reminding = null }) { at ->
                    chat.remind(id, at)
                    reminding = null
                }
            }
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

/** Hands a contact card or other file to the app that opens it, as a copy in the shared cache folder. */
private fun openFile(
    context: Context,
    attachment: Attachment,
) {
    try {
        val name = if (attachment.type.contains("vcard", ignoreCase = true)) "contact.vcf" else "attachment"
        val file = File(context.cacheDir, "mms").apply { mkdirs() }.resolve(name)
        context.contentResolver.openInputStream(attachment.uri.toUri())?.use { input -> file.outputStream().use { input.copyTo(it) } }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, attachment.type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    } catch (e: ActivityNotFoundException) {
        // Nothing on this phone opens that kind of file.
    } catch (e: IOException) {
        // The part couldn't be read.
    }
}

/** Hands a link in a message to the browser, the mail app or the dialer. Bubble itself never goes online (ADR-003). */
private fun openLink(
    context: Context,
    link: TextLink,
) {
    val intent =
        when (link.kind) {
            TextLink.Kind.Web -> Intent(Intent.ACTION_VIEW, link.target.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
            TextLink.Kind.Email -> Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", link.target, null))
            TextLink.Kind.Phone -> return dial(context, link.target)
        }
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        // Nothing on this phone opens that kind of link.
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
