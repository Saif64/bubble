package io.github.saif64.bubble.profile

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.result.contract.ActivityResultContracts
import io.github.saif64.bubble.R
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.chat.dial
import io.github.saif64.bubble.data.BlockType
import io.github.saif64.bubble.hidden.hasScreenLock
import io.github.saif64.bubble.hidden.hideChat
import io.github.saif64.bubble.hidden.openLockSettings
import io.github.saif64.bubble.notify.copyText
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.maybe
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Screens
import io.github.saif64.bubble.screen.Shared
import io.github.saif64.bubble.screen.Typed
import io.github.saif64.bubble.smart.MoneyDirection
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** A chat's profile; what it looks like is `rust/src/app/profile.rs`. */
internal class ProfilePage(
    screens: Screens,
    private val profile: Route.Profile,
) : Page(screens, profile, Kind.Profile) {
    private val model =
        model {
            ProfileViewModel(
                profile.threadId,
                graph.conversations,
                graph.contacts,
                graph.threadPrefs,
                graph.blocks,
                graph.hidden,
                graph.notifier,
                graph.search,
                graph.io,
                graph::moneyWith,
            )
        }

    /** Hiding was asked for on a phone without a lock. */
    private val asking = MutableStateFlow(false)

    private val picker =
        launcher("number", ActivityResultContracts.StartActivityForResult()) { result ->
            result.data?.data?.let { uri -> graph.contacts.picked(uri)?.let { model.blockValue.text = it.number } }
        }

    override fun start() {
        show(combine(model.state, model.blockValue.words, asking, ::Triple)) { (state, block, asking) ->
            state.packed(profile.threadId, block, asking)
        }
        // Back from Android's contact editor or sound settings: show what changed there.
        whileOpen {
            model.refresh()
            awaitCancellation()
        }
    }

    override fun said(
        what: Int,
        with: Answer,
    ) {
        when (Shared.of(what)) {
            Shared.Coloured -> with.long().let { with.int() }?.let(::colour)
            Shared.Uncoloured -> colour(null)
            else -> on(what, with)
        }
    }

    private fun colour(argb: Int?) = graph.scope.launch { graph.threadPrefs.setBubbleColor(profile.threadId, argb) }

    /** As `Said` in `rust/src/app/profile.rs`. */
    private fun on(
        what: Int,
        with: Answer,
    ) {
        val number = model.state.value.callNumber
        when (what) {
            0 -> back()

            1 -> model.address?.let { launch(editContact(model.contactUri, it)) }

            2 -> number?.let { dial(activity, it) }

            // Sensitive, so Android's clipboard preview keeps it masked too.
            3 -> number?.let { copyText(activity, activity.getString(R.string.profile_number), it, sensitive = true) }

            4 -> open(Route.Search(profile.threadId))

            5 -> with.long()?.let { open(Route.Chat(graph.conversations.primary(it))) }

            6 -> model.toggleMute()

            7 -> model.togglePin()

            8 -> model.address?.let { launch(graph.notifier.conversationSettings(profile.threadId, model.title, it)) }

            9 -> open(Route.Media(profile.threadId))

            10 -> model.block()

            11 -> hide()

            12 -> model.askDelete()

            13 -> model.confirmDelete(::leave)

            14 -> model.blockValue.typed(with.text().orEmpty())

            15 -> model.confirmBlock(BlockType.Number, model.blockValue.text)

            16 -> launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI), picker::launch)

            17 -> model.dismissSheet()

            18 -> asking.value = false

            19 -> openLockSettings(activity).also { asking.value = false }
        }
    }

    /** The chat is gone, or hidden: back to the inbox. */
    private fun leave() {
        if (screens.stack.top == route) screens.stack.popToRoot()
    }

    private fun hide() {
        when {
            // Showing it again needs no lock: it is open already.
            model.state.value.hidden -> model.toggleHidden(::leave)

            hasScreenLock(activity) -> hideChat(activity) { model.toggleHidden(::leave) }

            else -> asking.value = true
        }
    }

    private fun launch(
        intent: Intent,
        start: (Intent) -> Unit = activity::startActivity,
    ) {
        try {
            start(intent)
        } catch (e: ActivityNotFoundException) {
            // No app on this phone handles it: the tap does nothing.
        }
    }
}

/** Android's contact editor: the saved contact, or a new one with this number filled in. Bubble never writes contacts. */
private fun editContact(
    contactUri: Uri?,
    address: String,
): Intent =
    if (contactUri != null) {
        Intent(Intent.ACTION_EDIT, contactUri)
    } else {
        Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI).putExtra(ContactsContract.Intents.Insert.PHONE, address)
    }

/** As `Profile::read` in `rust/src/app/profile.rs` reads it. */
internal fun ProfileUiState.packed(
    threadId: Long,
    block: Typed.Words,
    asking: Boolean = false,
): Record =
    record(
        threadId,
        title,
        photoUri,
        detail,
        maskedNumber,
        callNumber != null,
        address != null,
        pinned,
        muted,
        blocked,
        hidden,
        bubbleColor,
        sound,
        maybe(money?.packed()),
        sheet == ProfileSheet.Block,
        sheet == ProfileSheet.Delete,
        asking,
        block.text,
        block.version,
    )

private fun MoneyBetween.packed(): Record =
    record(
        sent,
        received,
        lines.map { record(it.threadId, it.direction?.let { way -> way == MoneyDirection.Out }, it.amount, it.date, it.paid) },
    )
