package io.github.saif64.bubble.newmessage

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Resources
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.result.contract.ActivityResultContracts
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.chat.Pickers
import io.github.saif64.bubble.chat.SentCode
import io.github.saif64.bubble.chat.packed
import io.github.saif64.bubble.chat.question
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.maybe
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.schedule.LaterSheet
import io.github.saif64.bubble.schedule.SendLater
import io.github.saif64.bubble.schedule.packed
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Screens
import io.github.saif64.bubble.screen.Shared
import io.github.saif64.bubble.screen.Typed
import io.github.saif64.bubble.settings.SettingsPageId
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map

/** A new message's recipient, text and taps; what it looks like is `rust/src/app/new_message.rs`. */
internal class NewMessagePage(
    screens: Screens,
    private val new: Route.NewMessage,
) : Page(screens, new, Kind.NewMessage) {
    private val model =
        // A filled-in message starts afresh each time it is opened; an empty one keeps what was typed.
        model(keep = new.body.isEmpty()) {
            NewMessageViewModel(
                graph.contacts,
                graph.messages,
                graph.sender,
                graph.sims,
                graph.scheduler,
                graph.mms,
                activity.applicationContext.contentResolver,
                graph.settings,
                graph.io,
                graph::codeIn,
                new.to,
                new.body,
            )
        }
    private val pickers = Pickers(this, kept, model::attach)
    private val later = LaterSheet(this, { model.schedule(it, ::sent) })

    /** The picker grants read access to the one number chosen, so no contacts permission is needed for it. */
    private val contact =
        launcher("number", ActivityResultContracts.StartActivityForResult()) { result ->
            result.data?.data?.let { uri -> graph.contacts.picked(uri)?.let(model::pick) }
        }

    /** The chat it went to takes this sheet's place. */
    private fun sent(threadId: Long) {
        if (screens.stack.top == route) screens.stack.replaceTop(Route.Chat(threadId))
    }

    override fun start() {
        val state = model.state
        val replies =
            graph.settings.latest
                .filterNotNull()
                .map { it.quickReplies }
        val asked = combine(replies, model.codes.asking, later.chosen, ::Triple)
        val typed = combine(model.query.words, model.draft.words, ::Pair)
        show(
            combine(state.map { it.copy(contacts = emptyList()) }, asked, typed, ::Triple).distinctUntilChanged(),
        ) { (state, asked, typed) ->
            val (replies, code, later) = asked
            state.head(activity.resources, typed.first, typed.second, replies, code, later)
        }
        show(state.map { it.contacts }.distinctUntilChanged(), ::contactsPart)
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

    /** As `Said` in `rust/src/app/new_message.rs`. */
    private fun on(
        what: Int,
        with: Answer,
    ) {
        when (what) {
            0 -> {
                back()
            }

            1 -> {
                model.state.value.contacts
                    .getOrNull(with.int() ?: -1)
                    ?.let(model::pick)
            }

            2 -> {
                with
                    .text()
                    .let { number ->
                        model.state.value.recipients
                            .find { it.address == number }
                    }?.let(model::remove)
            }

            3 -> {
                model.addTyped()
            }

            4 -> {
                pick()
            }

            5 -> {
                pickers.listen()
            }

            6 -> {
                model.send(::sent)
            }

            7 -> {
                later.open()
            }

            8 -> {
                model.switchSim()
            }

            9 -> {
                model.draft.typed(with.text().orEmpty())
            }

            10 -> {
                model.draft.text = with.text().orEmpty()
            }

            11 -> {
                model.attach(null)
            }

            12 -> {
                model.query.typed(with.text().orEmpty())
            }

            13 -> {
                model.sendAnyway(::sent)
            }

            14 -> {
                model.codes.cancel()
            }
        }
    }

    private fun pick() {
        try {
            contact.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI))
        } catch (e: ActivityNotFoundException) {
            // No contacts app: typing a number still works.
        }
    }
}

/** What a new message shows, as `NewMessage::read` in `rust/src/app/new_message.rs` reads it: all but the contacts. */
internal fun NewMessageUiState.head(
    res: Resources,
    query: Typed.Words,
    draft: Typed.Words,
    replies: List<String> = emptyList(),
    code: SentCode? = null,
    later: SendLater? = null,
): Record =
    record(
        0,
        recipients.map { record(it.name, it.address) },
        sim?.label,
        maybe(parts?.packed()),
        canSend,
        maybe(attachment?.packed()),
        replies,
        code?.question(res),
        maybe(later?.packed(res)),
        query.text,
        query.version,
        draft.text,
        draft.version,
    )

internal fun contactsPart(contacts: List<ContactItem>): Record =
    record(1, contacts.map { record(it.name, it.number, it.detail, it.photoUri) })
