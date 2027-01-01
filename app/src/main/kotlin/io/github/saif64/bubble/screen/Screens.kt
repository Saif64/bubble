package io.github.saif64.bubble.screen

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.BackStack
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.inbox.InboxPage
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.record

/** Bubble's screens as Android sees them: the view they are drawn in, the back stack, and a [Page] for each. */
internal class Screens(
    val activity: ComponentActivity,
    val graph: AppGraph,
    routes: List<Route>,
) {
    val view = ScreenView(activity) { key, what, with -> said(key, what, with) }
    val stack = BackStack(routes, ::changed)
    private val pages = LinkedHashMap<String, Page>()
    private val started = HashSet<Page>()

    private val back =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackStarted(backEvent: BackEventCompat) = view.back(0, backEvent.progress)

            override fun handleOnBackProgressed(backEvent: BackEventCompat) = view.back(1, backEvent.progress)

            override fun handleOnBackPressed() = view.back(2)

            override fun handleOnBackCancelled() = view.back(3)
        }

    init {
        activity.onBackPressedDispatcher.addCallback(activity, back)
        view.onWantsBack = { back.isEnabled = it }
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
        pages.values.filter { started.add(it) }.forEach(Page::start)
        started.retainAll(pages.values.toSet())
    }

    private fun page(route: Route): Page? =
        when (route) {
            Route.Inbox -> InboxPage(this)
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
