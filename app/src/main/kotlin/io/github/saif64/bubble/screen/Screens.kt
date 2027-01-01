package io.github.saif64.bubble.screen

import android.os.Bundle
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.BackStack
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.chat.ChatPage
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.inbox.InboxPage
import io.github.saif64.bubble.newmessage.NewMessagePage
import io.github.saif64.bubble.profile.MediaPage
import io.github.saif64.bubble.profile.ProfilePage
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.search.SearchPage

/** Bubble's screens as Android sees them: the view they are drawn in, the back stack, and a [Page] for each. */
internal class Screens(
    val activity: ComponentActivity,
    val graph: AppGraph,
    routes: List<Route>,
    /** What [save] gave when Android threw Bubble out of memory. */
    private val kept: Bundle? = null,
) {
    val view = ScreenView(activity) { key, what, with -> said(key, what, with) }
    val stack = BackStack(routes, ::changed)
    private val pages = LinkedHashMap<String, Page>()
    private val started = HashSet<Page>()

    /** A back swipe shows the screen under the top one. */
    private var uncovered = false

    private val back =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackStarted(backEvent: BackEventCompat) {
                uncovered = true
                see()
                view.back(0, backEvent.progress)
            }

            override fun handleOnBackProgressed(backEvent: BackEventCompat) = view.back(1, backEvent.progress)

            override fun handleOnBackPressed() {
                view.back(2)
                uncovered = false
            }

            override fun handleOnBackCancelled() {
                view.back(3)
                uncovered = false
                see()
            }
        }

    init {
        activity.onBackPressedDispatcher.addCallback(activity, back)
        view.onWantsBack = { back.isEnabled = it }
        view.onDrawn = { pages[stack.top.key]?.drawn(it) }
    }

    /** Shows the screens in the user's theme; [settings] may change at any time. */
    fun dress(
        settings: AppSettings,
        night: Boolean,
    ) {
        view.textScale = settings.textScale
        view.tell(
            Tell.Choices,
            night,
            settings.theme.ordinal,
            settings.accent,
            settings.theirBubble,
            settings.highContrast,
            (settings.textScale * 1000).toLong(),
        )
    }

    /** The back stack changed: the screens that are new start, the ones that are gone stop. */
    fun changed() {
        val routes = stack.all
        routes.forEach { route -> if (route.key !in pages) page(route)?.let { pages[route.key] = it } }
        view.tell(Tell.Stack, routes.map { record(it.key, (pages[it.key]?.kind ?: Kind.Blank).ordinal) })
        pages.keys
            .toList()
            .filter { key -> routes.none { it.key == key } }
            .forEach { pages.remove(it)?.close() }
        see()
        pages.values.filter { started.add(it) }.forEach(Page::start)
        started.retainAll(pages.values.toSet())
    }

    /** Tells each screen whether it can be seen. */
    private fun see() {
        val routes = stack.all
        pages.forEach { (key, page) ->
            val under = routes.indexOfLast { it.key == key } - routes.lastIndex
            page.onTop.value = under == 0
            page.seen.value = under == 0 || (uncovered && under == -1)
        }
    }

    fun kept(key: String): Bundle? = kept?.getBundle(key)

    /** What the screens remember, for when Android throws Bubble out of memory. */
    fun save() =
        Bundle().also { all ->
            pages.forEach { (key, page) -> page.save()?.let { all.putBundle(key, it) } }
        }

    private fun page(route: Route): Page? =
        when (route) {
            Route.Inbox -> InboxPage(this)
            is Route.Chat -> ChatPage(this, route)
            is Route.NewMessage -> NewMessagePage(this, route)
            is Route.Search -> SearchPage(this, route)
            is Route.Profile -> ProfilePage(this, route)
            is Route.Media -> MediaPage(this, route)
            else -> null
        }

    private fun said(
        key: String,
        what: Int,
        with: Answer,
    ) {
        if (what == BACK) {
            if (stack.top.key == key) stack.pop()
        } else {
            pages[key]?.said(what, with)
        }
    }

    fun close() {
        pages.values.forEach(Page::close)
        view.close()
    }

    private companion object {
        /** Back was pressed, and the screen had no use for it. */
        const val BACK = -1
    }
}
