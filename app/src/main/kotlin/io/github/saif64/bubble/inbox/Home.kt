package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.smart.SmartCategory

/** The People section lists this many; "See all" opens the rest. */
const val PEOPLE_SHOWN = 5

/** The Services section lists this many; "See all" opens the rest. */
const val SERVICES_SHOWN = 5

/** How many unread chats the big cards go through. */
const val STACK_SHOWN = 8

/** The categories behind the Services section, besides promos the user keeps in the inbox. */
val SERVICES =
    setOf(
        SmartCategory.Codes.name,
        SmartCategory.Money.name,
        SmartCategory.Deliveries.name,
        SmartCategory.Bills.name,
        SmartCategory.Updates.name,
    )

/** Everything unread but promos, for the inbox's headline. */
data class Digest(
    val codes: Int = 0,
    val payments: Int = 0,
    /** Deliveries, bills and other businesses' texts. */
    val updates: Int = 0,
    /** From people and unsaved numbers. */
    val texts: Int = 0,
    /** How many people sent those texts, and the name when it is just one. */
    val people: Int = 0,
    val name: String? = null,
)

data class MonthLine(
    val label: String,
    val moneyIn: String,
    val moneyOut: String,
)

/** A chat on the home screen: a pinned card or a row. */
data class HomeRow(
    val item: ConversationItem,
    /** The latest payment, signed; empty when the chat has none. */
    val amount: String = "",
    val incoming: Boolean = false,
)

/** v2's sorted inbox, shown when nothing is filtered or selected. */
data class Home(
    val date: String,
    val digest: Digest = Digest(),
    /** The unread chats that aren't promos, newest first and pinned or not, up to [STACK_SHOWN]: the stack of big cards. */
    val stack: List<UnreadCard> = emptyList(),
    /** Pinned chats of any kind, in pin order: the card grid. */
    val pinned: List<HomeRow> = emptyList(),
    /** The newest unpinned people, up to [PEOPLE_SHOWN]. */
    val people: List<HomeRow> = emptyList(),
    /** Every person chat, for "See all". */
    val peopleCount: Int = 0,
    /** The newest unpinned services, up to [SERVICES_SHOWN]. */
    val services: List<HomeRow> = emptyList(),
    val servicesCount: Int = 0,
    val promos: Int = 0,
    val unknown: Int = 0,
    val month: MonthLine? = null,
    /** The unread chats each section's "Mark read" clears, hidden rows included. */
    val peopleUnread: List<Long> = emptyList(),
    val servicesUnread: List<Long> = emptyList(),
) {
    /** The card on top. The others are also in their sections; this one isn't. */
    val featured: ConversationItem? get() = stack.firstOrNull()?.item
}

/** One big card: an unread chat, how many texts wait in it, and its category. */
data class UnreadCard(
    val item: ConversationItem,
    val count: Int,
    val category: String,
)

/** One chat with what the home screen needs to sort it. */
data class HomeChat(
    val item: ConversationItem,
    /** The effective smart category; people when nothing filed it. */
    val category: String = SmartCategory.People.name,
    val unreadCount: Int = 0,
    /** Position among the pinned chats, or null. */
    val pinnedAt: Int? = null,
    val amount: String = "",
    val incoming: Boolean = false,
    /** Its code is on the ticket, so the big card doesn't repeat it. */
    val onTicket: Boolean = false,
)

/**
 * Sorts [chats] (newest first) into the home screen's parts. A pinned chat, of any kind, leaves its section for the
 * grid; the featured chat is never shown twice. Blocked chats appear nowhere.
 */
fun homeOf(
    chats: List<HomeChat>,
    promosOutOfInbox: Boolean,
    date: String,
    month: MonthLine? = null,
): Home {
    val shown = chats.filter { it.category != SmartRepository.BLOCKED }
    val people = shown.filter { it.category == SmartCategory.People.name }
    val waiting = shown.filter { it.item.unread && it.category != SmartCategory.Promos.name && !it.onTicket }
    val featured = waiting.firstOrNull()
    val loose = shown.filter { it.pinnedAt == null && it != featured }
    val listed = loose.filter { it.category == SmartCategory.People.name }
    val services =
        loose.filter { it.category in SERVICES || (!promosOutOfInbox && it.category == SmartCategory.Promos.name) }

    fun unread(list: List<HomeChat>) = list.filter { it.item.unread }.map { it.item.threadId }

    // The big card belongs to its section too: that section's "Mark read" clears it, unless it is pinned.
    fun card(category: (String) -> Boolean) = listOfNotNull(featured?.takeIf { it.pinnedAt == null && category(it.category) })
    return Home(
        date = date,
        digest = digestOf(shown),
        stack = waiting.take(STACK_SHOWN).map { UnreadCard(it.item, it.unreadCount.coerceAtLeast(1), it.category) },
        pinned = shown.filter { it.pinnedAt != null && it != featured }.sortedBy { it.pinnedAt }.map { it.row() },
        people = listed.take(PEOPLE_SHOWN).map { it.row() },
        peopleCount = people.size,
        services = services.take(SERVICES_SHOWN).map { it.row() },
        servicesCount = services.size,
        promos = if (promosOutOfInbox) loose.count { it.category == SmartCategory.Promos.name } else 0,
        unknown = loose.count { it.category == SmartCategory.Unknown.name },
        month = month,
        peopleUnread = unread(card { it == SmartCategory.People.name } + listed),
        servicesUnread = unread(card { it in SERVICES } + services),
    )
}

private fun HomeChat.row() = HomeRow(item, amount, incoming)

/** Every unread text but promos, so "all caught up" is only ever true. */
private fun digestOf(chats: List<HomeChat>): Digest {
    val unread = chats.filter { it.item.unread }

    fun count(list: List<HomeChat>) = list.sumOf { it.unreadCount.coerceAtLeast(1) }
    fun count(vararg categories: SmartCategory) = count(unread.filter { c -> categories.any { it.name == c.category } })
    val texting = unread.filter { it.category == SmartCategory.People.name || it.category == SmartCategory.Unknown.name }
    return Digest(
        codes = count(SmartCategory.Codes),
        payments = count(SmartCategory.Money),
        updates = count(SmartCategory.Deliveries, SmartCategory.Bills, SmartCategory.Updates),
        texts = count(texting),
        people = texting.size,
        name = texting.singleOrNull()?.item?.title,
    )
}
