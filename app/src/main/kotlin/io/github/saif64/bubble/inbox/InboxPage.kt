package io.github.saif64.bubble.inbox

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.ContactsContract
import io.github.saif64.bubble.R
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.chat.dial
import io.github.saif64.bubble.hidden.hasScreenLock
import io.github.saif64.bubble.hidden.hideChat
import io.github.saif64.bubble.hidden.openLockSettings
import io.github.saif64.bubble.inboxModel
import io.github.saif64.bubble.notify.copyText
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Screens
import io.github.saif64.bubble.screen.Tell
import io.github.saif64.bubble.smart.SmartCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** The inbox's texts and taps; what it looks like is `rust/src/app/inbox`. */
internal class InboxPage(
    screens: Screens,
) : Page(screens, Route.Inbox, Kind.Inbox) {
    private val model = activity.inboxModel(graph)

    /** Hiding was asked for on a phone without a lock. */
    private val asking = MutableStateFlow(false)

    override fun start() {
        show(combine(model.state, asking, ::Pair)) { (state, asking) -> state.packed(activity.resources, asking) }
        scope.launch {
            graph.openTab.filterNotNull().collect { tab ->
                if (model.state.value.filter != Filters.ALL) model.onEvent(InboxEvent.PickFilter(Filters.ALL))
                screens.view.tell(Tell.Tab, tab.ordinal)
                graph.openTab.value = null
            }
        }
    }

    override fun said(
        what: Int,
        with: Answer,
    ) {
        when (what) {
            SAVE_CONTACT -> save(with.text().orEmpty())
            DRAWN -> activity.reportFullyDrawn()
            GUARD_DISMISSED -> asking.value = false
            GUARD_LOCK -> openLockSettings(activity).also { asking.value = false }
            else -> inboxEvent(what, with, model.state.value)?.let(::on)
        }
    }

    private fun on(event: InboxEvent) {
        when (event) {
            is InboxEvent.Hide -> {
                if (hasScreenLock(activity)) {
                    hideChat(activity) { model.onEvent(event) }
                } else {
                    asking.value = true
                    model.onEvent(InboxEvent.CloseMenu)
                }
            }

            is InboxEvent.CopyCode -> {
                copyText(activity, activity.getString(R.string.app_name), event.code, sensitive = true)
                model.onEvent(event)
            }

            is InboxEvent.Call -> {
                dial(activity, event.number)
            }

            is InboxEvent.Open -> {
                open(Route.Chat(event.threadId))
            }

            InboxEvent.NewMessage -> {
                open(Route.NewMessage())
            }

            InboxEvent.Settings -> {
                open(Route.Settings())
            }

            is InboxEvent.OpenPage -> {
                open(event.page)
            }

            InboxEvent.Search -> {
                open(Route.Search())
            }

            is InboxEvent.PickFilter -> {
                val page = PAGES[event.key]
                if (page == null) {
                    model.onEvent(event)
                } else {
                    open(page)
                    model.onEvent(InboxEvent.CloseFilter)
                }
            }

            else -> {
                model.onEvent(event)
            }
        }
    }

    /** Android's contact editor with the number filled in. Bubble never writes contacts. */
    private fun save(number: String) {
        val insert =
            Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI).putExtra(ContactsContract.Intents.Insert.PHONE, number)
        try {
            activity.startActivity(insert)
        } catch (e: ActivityNotFoundException) {
            // No contacts app on this phone: the tap does nothing.
        }
    }

    private companion object {
        // What the page does itself (`Said` in `rust/src/app/inbox/mod.rs`).
        const val SAVE_CONTACT = 35
        const val DRAWN = 36
        const val GUARD_DISMISSED = 37
        const val GUARD_LOCK = 38

        /** The filters that are screens of their own. */
        val PAGES =
            mapOf(
                SmartCategory.Codes.name to Route.Codes,
                SmartCategory.Money.name to Route.Money,
                Filters.SCHEDULED to Route.Scheduled,
                Filters.HIDDEN to Route.Hidden,
            )
    }
}
