package io.github.saif64.bubble

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.text.Charsets.UTF_8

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

    /** Settings ([page] "" is the main list; others are [io.github.saif64.bubble.settings.SettingsPageId] keys). */
    data class Settings(
        val page: String = "",
    ) : Route {
        override val key = "settings/$page"
    }

    /** Search everything, or one chat ([threadId] ≥ 0) from its profile. */
    data class Search(
        val threadId: Long = -1,
    ) : Route {
        override val key = "search/$threadId"
    }

    /** Screen 7. */
    data object Codes : Route {
        override val key = "codes"
    }

    /** Screen 14. */
    data object Scheduled : Route {
        override val key = "scheduled"
    }

    /** Hidden chats and messages, behind the phone's lock (ADR-014). */
    data object Hidden : Route {
        override val key = "hidden"
    }

    /** Screen 8. */
    data object Money : Route {
        override val key = "money"
    }

    /** What banks and wallets took this year (v2.8). */
    data object Fees : Route {
        override val key = "fees"
    }

    /** The services operators charge for (v2.8). */
    data object PaidServices : Route {
        override val key = "paid-services"
    }

    /** The money texts as a file (v2.8). */
    data object MoneyFile : Route {
        override val key = "money-file"
    }

    /** Screen 21: a chat's photos and links. */
    data class Media(
        val threadId: Long,
    ) : Route {
        override val key = "media/$threadId"
    }

    data class Profile(
        val threadId: Long,
    ) : Route {
        override val key = "profile/$threadId"
    }

    /** The New message sheet, optionally prefilled by another app (`SENDTO`, `SEND`). */
    data class NewMessage(
        val to: List<String> = emptyList(),
        val body: String = "",
    ) : Route {
        override val key = "new/" + listOf(to.joinToString(","), body).joinToString("/") { URLEncoder.encode(it, UTF_8) }
    }

    companion object {
        fun fromKey(key: String): Route? =
            when {
                key == Inbox.key -> {
                    Inbox
                }

                key == Codes.key -> {
                    Codes
                }

                key == Money.key -> {
                    Money
                }

                key == Fees.key -> {
                    Fees
                }

                key == PaidServices.key -> {
                    PaidServices
                }

                key == MoneyFile.key -> {
                    MoneyFile
                }

                key == Scheduled.key -> {
                    Scheduled
                }

                key == Hidden.key -> {
                    Hidden
                }

                key.startsWith("chat/") -> {
                    key.removePrefix("chat/").toLongOrNull()?.let(::Chat)
                }

                key.startsWith("settings/") -> {
                    Settings(key.removePrefix("settings/"))
                }

                key.startsWith("search/") -> {
                    key.removePrefix("search/").toLongOrNull()?.let(::Search)
                }

                key.startsWith("media/") -> {
                    key.removePrefix("media/").toLongOrNull()?.let(::Media)
                }

                key.startsWith("profile/") -> {
                    key.removePrefix("profile/").toLongOrNull()?.let(::Profile)
                }

                key.startsWith("new/") -> {
                    val parts = key.removePrefix("new/").split("/", limit = 2).map { URLDecoder.decode(it, UTF_8) }
                    NewMessage(parts[0].split(",").filter(String::isNotBlank), parts.getOrElse(1) { "" })
                }

                else -> {
                    null
                }
            }
    }
}

/** A plain back stack (no navigation library): push opens a screen, pop goes back. Survives process death. */
class BackStack(
    routes: List<Route>,
) {
    private val routes = mutableStateListOf<Route>().apply { addAll(routes.ifEmpty { listOf(Route.Inbox) }) }

    val top: Route get() = routes.last()

    /** True while [route] is still underneath the top screen, so leaving it was a step forward. */
    fun holds(route: Route) = route != top && route in routes

    val canPop: Boolean get() = routes.size > 1

    /** The screen Back goes to, shown under the top one while a back swipe is in progress. */
    val previous: Route? get() = routes.getOrNull(routes.lastIndex - 1)

    fun push(route: Route) {
        routes += route
    }

    /** Opens [route] for something outside Bubble: goes back to it when it is already underneath, rather than stacking a second one. */
    fun show(route: Route) {
        if (route in routes) {
            while (top != route) pop()
        } else {
            push(route)
        }
    }

    fun pop() {
        if (canPop) routes.removeAt(routes.lastIndex)
    }

    /** Goes back to the inbox, as after deleting the conversation being viewed. */
    fun popToRoot() {
        while (canPop) pop()
    }

    /** Swaps the screen on top, so Back skips it (New message → the chat it sent to). */
    fun replaceTop(route: Route) {
        routes[routes.lastIndex] = route
    }

    companion object {
        val Saver =
            listSaver<BackStack, String>(
                save = { stack -> stack.routes.map { it.key } },
                restore = { keys -> BackStack(keys.mapNotNull(Route::fromKey)) },
            )
    }
}
