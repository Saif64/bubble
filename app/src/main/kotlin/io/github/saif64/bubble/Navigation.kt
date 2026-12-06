package io.github.saif64.bubble

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver

/** Bubble's screens. Each has a string [key], so the back stack can be saved without Parcelize. */
sealed interface Route {
    val key: String

    data object Inbox : Route {
        override val key = "inbox"
    }

    data class Chat(
        val threadId: Long,
    ) : Route {
        override val key = "chat/$threadId"
    }

    companion object {
        fun fromKey(key: String): Route? =
            when {
                key == Inbox.key -> Inbox
                key.startsWith("chat/") -> key.removePrefix("chat/").toLongOrNull()?.let(::Chat)
                else -> null
            }
    }
}

/** A plain back stack (no navigation library): push opens a screen, pop goes back. Survives process death. */
class BackStack(
    routes: List<Route>,
) {
    private val routes = mutableStateListOf<Route>().apply { addAll(routes.ifEmpty { listOf(Route.Inbox) }) }

    val top: Route get() = routes.last()
    val canPop: Boolean get() = routes.size > 1

    fun push(route: Route) {
        routes += route
    }

    fun pop() {
        if (canPop) routes.removeAt(routes.lastIndex)
    }

    companion object {
        val Saver =
            listSaver<BackStack, String>(
                save = { stack -> stack.routes.map { it.key } },
                restore = { keys -> BackStack(keys.mapNotNull(Route::fromKey)) },
            )
    }
}
