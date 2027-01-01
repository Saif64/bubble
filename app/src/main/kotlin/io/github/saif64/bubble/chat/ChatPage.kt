package io.github.saif64.bubble.chat

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import io.github.saif64.bubble.R
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.hidden.hasScreenLock
import io.github.saif64.bubble.hidden.hideChat
import io.github.saif64.bubble.hidden.openLockSettings
import io.github.saif64.bubble.notify.copyText
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.schedule.HOUR_MS
import io.github.saif64.bubble.schedule.LaterSheet
import io.github.saif64.bubble.schedule.SendLater
import io.github.saif64.bubble.schedule.pickDateTime
import io.github.saif64.bubble.schedule.scheduleWords
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Screens
import io.github.saif64.bubble.screen.Shared
import io.github.saif64.bubble.settings.SettingsPageId
import io.github.saif64.bubble.settings.paper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A chat's texts and taps; what it looks like is `rust/src/app/chat`. */
internal class ChatPage(
    screens: Screens,
    private val chat: Route.Chat,
) : Page(screens, chat, Kind.Chat) {
    private val model =
        model {
            val context = activity.applicationContext
            val res = context.resources
            val (today, yesterday) = res.getString(R.string.time_today) to res.getString(R.string.time_yesterday)
            ChatViewModel(
                chat.threadId,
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
                scheduleWords(res, lowercase = true),
                graph.mms,
                context.contentResolver,
                graph.io,
                graph::codeIn,
                today,
                yesterday,
                ReceiptWords(
                    other = res.getString(R.string.money_other),
                    billDue = res.getString(R.string.money_bill_due),
                    payBy = res.getString(R.string.money_pay_by),
                ),
            )
        }
    private val pickers = Pickers(this, kept, model::attach)
    private val later = LaterSheet(this, model::schedule, model::sendScheduledNow, model::cancelScheduled)

    /** Hiding was asked for on a phone without a lock. */
    private val asking = MutableStateFlow(false)

    /** The message that waits for the time to be reminded of it. */
    private val reminding = MutableStateFlow<Long?>(null)

    /** A merged chat keeps its colour under its first thread (ADR-008), whichever of them this one was opened by. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val own =
        model.threadIds
            .flatMapLatest { graph.threadPrefs.observe(it.min()) }
            .map { it.bubbleColor }
            .onStart { emit(null) }

    private val look =
        combine(
            graph.settings.latest
                .filterNotNull()
                .map { it.quickReplies },
            own,
            graph.paper(activity),
            ::ChatLook,
        )

    override fun start() {
        val state = model.state
        show(
            combine(
                state.map {
                    it.copy(rows = emptyList(), receipts = null, money = null)
                },
                model.draft.words,
                look,
                ::Triple,
            ).distinctUntilChanged(),
        ) { (state, draft, look) ->
            state.head(chat.threadId, draft, look)
        }
        show(state.map { it.rows }.distinctUntilChanged(), ::rowsPart)
        show(state.map { it.receipts to it.money }.distinctUntilChanged()) { (receipts, money) -> moneyPart(receipts, money) }
        val over =
            combine(state, model.codes.asking, asking, reminding, later.chosen) { s, code, asking, reminding, later ->
                ChatOver(s.menu, s.deleting != null, asking, code, reminding != null, later)
            }
        show(over.distinctUntilChanged()) { it.packed(activity.resources) }

        whileOpen {
            // What is typed is kept when the chat leaves the screen.
            launch { onLeaving(model::saveDraft) }
            // While this chat is on screen its texts aren't announced, and opening it clears its notification.
            launch {
                model.threadIds.collect { ids ->
                    graph.notifier.visibleThreads = ids.toSet()
                    ids.forEach(graph.notifier::cancel)
                }
            }
            launch { onLeaving { graph.notifier.visibleThreads = emptySet() } }
            // The state is what the user sees, so only what was on screen becomes read.
            state
                .map { s -> s.rows.lastOrNull { it is ChatRow.Bubble && !it.outgoing }?.key }
                .distinctUntilChanged()
                .collect { model.markRead() }
        }
    }

    private suspend fun onLeaving(act: () -> Unit) {
        try {
            awaitCancellation()
        } finally {
            act()
        }
    }

    override fun save() = pickers.save()

    override fun said(
        what: Int,
        with: Answer,
    ) {
        val shared = Shared.of(what)
        if (shared == null) return on(what, with)
        if (pickers.said(shared) || later.said(shared, with)) return
        if (shared == Shared.EditReplies) open(Route.Settings(SettingsPageId.QuickReplies.key))
    }

    /** As `Said` in `rust/src/app/chat/mod.rs`. */
    private fun on(
        what: Int,
        with: Answer,
    ) {
        val state = model.state.value

        fun id() = with.long() ?: 0

        fun row(id: Long) = state.rows.firstNotNullOfOrNull { row -> (row as? ChatRow.Bubble)?.takeIf { it.id == id } }
        when (what) {
            0 -> {
                back()
            }

            1 -> {
                open(Route.Profile(chat.threadId))
            }

            2 -> {
                state.callNumber?.let { dial(activity, it) }
            }

            3 -> {
                pickers.listen()
            }

            4 -> {
                model.onEvent(ChatEvent.Send)
            }

            5 -> {
                later.open()
            }

            6 -> {
                model.onEvent(ChatEvent.SwitchSim)
            }

            7 -> {
                model.draft.typed(with.text().orEmpty())
            }

            8 -> {
                model.draft.text = with.text().orEmpty()
            }

            9 -> {
                model.onEvent(ChatEvent.RemoveAttachment)
            }

            10 -> {
                model.onEvent(ChatEvent.Older)
            }

            11 -> {
                model.onEvent(ChatEvent.Retry(id()))
            }

            12 -> {
                model.onEvent(ChatEvent.ToggleInfo(id()))
            }

            13 -> {
                model.onEvent(ChatEvent.LongPress(id()))
            }

            14 -> {
                model.onEvent(ChatEvent.React(with.text().orEmpty()))
            }

            15 -> {
                model.onEvent(ChatEvent.MoreReactions)
            }

            in 16..19 -> {
                state.menu?.let { onMenu(what, it) }
            }

            20 -> {
                model.onEvent(ChatEvent.Info)
            }

            21 -> {
                hide()
            }

            22 -> {
                model.onEvent(ChatEvent.AskDelete)
            }

            23 -> {
                model.onEvent(ChatEvent.ConfirmDelete)
            }

            24 -> {
                model.onEvent(ChatEvent.Dismiss)
            }

            25 -> {
                remind(state.menu)
            }

            26 -> {
                with.long()?.let(::remindAt)
            }

            27 -> {
                pickDateTime(activity, System.currentTimeMillis() + HOUR_MS, ::remindAt)
            }

            28 -> {
                reminding.value = null
            }

            29 -> {
                row(id())?.attachments?.getOrNull(with.int() ?: -1)?.let { openFile(activity, it) }
            }

            30 -> {
                row(id())
                    ?.let { row ->
                        with.text().let { target -> row.links.find { it.target == target } }
                    }?.let { openLink(activity, it) }
            }

            31 -> {
                row(id())?.amount?.let { copy(plainAmount(it.minor)) }
            }

            32 -> {
                id().let { scope.launch { model.scheduled(it)?.let { s -> later.chosen.value = SendLater(s.sendAt, s.repeat, s.id) } } }
            }

            33 -> {
                model.codes.confirm()
            }

            34 -> {
                model.codes.cancel()
            }

            35 -> {
                asking.value = false
            }

            36 -> {
                openLockSettings(activity).also { asking.value = false }
            }

            37 -> {
                copy(with.text().orEmpty())
            }

            38 -> {
                model.onEvent(ChatEvent.KnowGap(id()))
            }

            39 -> {
                model.onEvent(ChatEvent.LowBalance(id()))
            }

            40 -> {
                model.onEvent(ChatEvent.LowAlert(with.flag()))
            }
        }
    }

    private fun onMenu(
        what: Int,
        menu: MessageMenu,
    ) {
        when (what) {
            16 -> copy(menu.text)
            17 -> menu.code?.let { copy(it, sensitive = true) }
            18 -> menu.amount?.let { copy(it) }
            else -> open(Route.NewMessage(body = menu.text))
        }
        model.onEvent(ChatEvent.Dismiss)
    }

    private fun copy(
        text: String,
        sensitive: Boolean = false,
    ) = copyText(activity, activity.getString(R.string.app_name), text, sensitive)

    private fun hide() {
        if (hasScreenLock(activity)) {
            hideChat(activity) { model.onEvent(ChatEvent.Hide) }
        } else {
            asking.value = true
            model.onEvent(ChatEvent.Dismiss)
        }
    }

    private fun remind(menu: MessageMenu?) {
        menu?.let { if (it.reminded) model.cancelReminder(it.id) else reminding.value = it.id }
        model.onEvent(ChatEvent.Dismiss)
    }

    private fun remindAt(at: Long) {
        reminding.value?.let { model.remind(it, at) }
        reminding.value = null
    }

    /** The receipt that was asked for as a picture: any app that takes images can have it. */
    override fun drawn(picture: Bitmap) {
        scope.launch { shareReceipt(activity, picture) }
    }
}

/** Saves the picture where only Bubble's file provider reaches, and offers it to any app that takes images. */
private suspend fun shareReceipt(
    context: Context,
    picture: Bitmap,
) {
    val file =
        withContext(Dispatchers.IO) {
            runCatching {
                File(context.cacheDir, "shared").apply { mkdirs() }.resolve("receipt.png").also { f ->
                    f.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }.getOrNull()
        } ?: return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send =
        Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    runCatching { context.startActivity(Intent.createChooser(send, context.getString(R.string.share_title))) }
}
