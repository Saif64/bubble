package io.github.saif64.bubble.hidden

import android.os.Bundle
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Screens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Whether a screen may show: [Loading] until it is known if its chat is hidden, so nothing shows too early. */
enum class Access { Open, Locked, Loading }

/**
 * Which screens may show now (ADR-014). What is hidden needs the phone's lock, and locks again as soon as Bubble
 * leaves the screen. Calls [onChange] when that may be different for any of them.
 */
internal class Gate(
    private val graph: AppGraph,
    private val scope: CoroutineScope,
    private val onChange: () -> Unit,
) {
    /** What is known of the chats whose screens are open. */
    private val hidden = HashMap<Long, Boolean>()

    /** Starts to follow what is hidden and whether it is unlocked. */
    fun watch() {
        scope.launch { graph.hidden.unlocked.collect { onChange() } }
        scope.launch {
            graph.hidden.items().collect {
                hidden.keys.toList().forEach { look(it) }
                onChange()
            }
        }
    }

    private suspend fun look(threadId: Long) {
        hidden[threadId] =
            withContext(graph.io) { graph.conversations.conversation(threadId)?.let(graph.hidden.now()::hidesChat) ?: false }
    }

    /** Null while it isn't known. */
    fun hides(route: Route): Boolean? {
        val threadId =
            when (route) {
                is Route.Chat -> route.threadId
                is Route.Profile -> route.threadId
                is Route.Media -> route.threadId
                is Route.Search -> route.threadId.takeIf { it >= 0 }
                else -> null
            } ?: return route == Route.Hidden
        hidden[threadId]?.let { return it }
        graph.conversations.known(threadId)?.let { return it.hidden.also { now -> hidden[threadId] = now } }
        scope.launch {
            look(threadId)
            onChange()
        }
        return null
    }

    fun access(route: Route): Access {
        val hidden = hides(route) ?: return Access.Loading
        return if (hidden && !graph.hidden.unlocked.value) Access.Locked else Access.Open
    }
}

/** What stands in for a screen while it may not show; what it looks like is `Locked` in `rust/src/app/hidden.rs`. */
internal class LockedPage(
    screens: Screens,
    route: Route,
) : Page(screens, route, Kind.Locked) {
    val access = MutableStateFlow(Access.Loading)

    /** Asked once by itself. Some phones show the PIN on a screen of its own, so asking on every return would never end. */
    private var asked = kept?.getBoolean(KEY_ASKED) ?: false

    override fun start() {
        scope.launch { access.collect { tellLock() } }
        // Back from choosing a screen lock, there may be one.
        whileOpen {
            access.collect {
                tellLock()
                if (it == Access.Locked && !asked && hasScreenLock(activity)) {
                    asked = true
                    activity.askToUnlock(graph.hidden::unlock)
                }
            }
        }
    }

    private fun tellLock() = tell(record(if (access.value == Access.Locked) hasScreenLock(activity) else null))

    override fun said(
        what: Int,
        with: Answer,
    ) {
        when {
            // The screens before may be locked as well, and would each ask again.
            what == 0 -> if (screens.stack.top == route) screens.stack.popToRoot()

            hasScreenLock(activity) -> activity.askToUnlock(graph.hidden::unlock)

            else -> openLockSettings(activity)
        }
    }

    override fun save() = Bundle().apply { putBoolean(KEY_ASKED, asked) }

    private companion object {
        const val KEY_ASKED = "asked"
    }
}
