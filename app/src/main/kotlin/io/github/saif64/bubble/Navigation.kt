package io.github.saif64.bubble

import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.text.Charsets.UTF_8

/** Bubble's screens. Each has a string [key], so the back stack can be saved without Parcelize. */
sealed interface Route {
    val key: String

    data object Inbox : Route {
        override val key = "inbox"
    }

    /** What Bubble shows until it is the phone's SMS app, and once it no longer is. Never kept: the next start asks again. */
    data object Welcome : Route {
        override val key = "welcome"
    }

    data object NotDefault : Route {
        override val key = "not-default"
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

/** A plain back stack (no navigation library): push opens a screen, pop goes back. Its keys survive process death. */
class BackStack(
    routes: List<Route>,
    /** Told after every change. */
    private val onChange: () -> Unit = {},
) {
    private val routes = routes.ifEmpty { listOf(Route.Inbox) }.toMutableList()

    val all: List<Route> get() = routes.toList()

    val top: Route get() = routes.last()

    val canPop: Boolean get() = routes.size > 1

    /** The screen Back goes to, shown under the top one while a back swipe is in progress. */
    val previous: Route? get() = routes.getOrNull(routes.lastIndex - 1)

    fun push(route: Route) = change { add(route) }

    /** Opens [route] for something outside Bubble: goes back to it when it is already underneath, rather than stacking a second one. */
    fun show(route: Route) =
        change {
            if (route in this) subList(indexOf(route) + 1, size).clear() else add(route)
        }

    fun pop() {
        if (canPop) change { removeAt(lastIndex) }
    }

    /** Goes back to the inbox, as after deleting the conversation being viewed. */
    fun popToRoot() {
        if (canPop) change { subList(1, size).clear() }
    }

    /** Swaps the screen on top, so Back skips it (New message → the chat it sent to). */
    fun replaceTop(route: Route) = change { this[lastIndex] = route }

    /** Starts over, as once Bubble has become the SMS app. */
    fun reset(routes: List<Route>) =
        change {
            clear()
            addAll(routes)
        }

    private fun change(how: MutableList<Route>.() -> Unit) {
        routes.how()
        onChange()
    }

    /** What to keep so that [of] brings the same screens back. */
    val keys: List<String> get() = routes.map { it.key }

    companion object {
        fun of(
            keys: List<String>,
            onChange: () -> Unit = {},
        ) = BackStack(keys.mapNotNull(Route::fromKey), onChange)
    }
}
