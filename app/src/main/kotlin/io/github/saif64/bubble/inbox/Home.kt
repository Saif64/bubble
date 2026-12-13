package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.smart.SmartCategory

/** The People section lists this many; "See all" opens the rest. */
const val PEOPLE_SHOWN = 5

/** What's new, for the inbox's headline: fresh codes, unread payments, unread people texts. */
data class Digest(
    val codes: Int = 0,
    val payments: Int = 0,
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
    /** The newest unread person, pinned or not, as the big card on top. */
    val featured: ConversationItem? = null,
    val featuredNew: Int = 0,
    /** Pinned chats of any kind, in pin order: the card grid. */
    val pinned: List<HomeRow> = emptyList(),
    /** The newest unpinned people, up to [PEOPLE_SHOWN]. */
    val people: List<HomeRow> = emptyList(),
    /** Every person chat, for "See all". */
    val peopleCount: Int = 0,
    val services: List<HomeRow> = emptyList(),
    val promos: Int = 0,
    val unknown: Int = 0,
    val month: MonthLine? = null,
    /** The unread chats each section's "Mark read" clears, hidden rows included. */
    val peopleUnread: List<Long> = emptyList(),
    val servicesUnread: List<Long> = emptyList(),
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
)

/**
 * Sorts [chats] (newest first) into the home screen's parts. A pinned chat, of any kind, leaves its section for the
 * grid; the featured person is never shown twice. Blocked chats appear nowhere.
 */
fun homeOf(
    chats: List<HomeChat>,
    promosOutOfInbox: Boolean,
    date: String,
    month: MonthLine? = null,
): Home {
    val shown = chats.filter { it.category != SmartRepository.BLOCKED }
    val people = shown.filter { it.category == SmartCategory.People.name }
    val featured = people.firstOrNull { it.item.unread }
    val loose = shown.filter { it.pinnedAt == null && it != featured }
    val listed = loose.filter { it.category == SmartCategory.People.name }
    val services =
        loose.filter {
            it.category == SmartCategory.Codes.name ||
                it.category == SmartCategory.Money.name ||
                (!promosOutOfInbox && it.category == SmartCategory.Promos.name)
        }

    fun unread(list: List<HomeChat>) = list.filter { it.item.unread }.map { it.item.threadId }
    return Home(
        date = date,
        digest = digestOf(shown),
        featured = featured?.item,
        featuredNew = featured?.unreadCount?.coerceAtLeast(1) ?: 0,
        pinned = shown.filter { it.pinnedAt != null && it != featured }.sortedBy { it.pinnedAt }.map { it.row() },
        people = listed.take(PEOPLE_SHOWN).map { it.row() },
        peopleCount = people.size,
        services = services.map { it.row() },
        promos = if (promosOutOfInbox) loose.count { it.category == SmartCategory.Promos.name } else 0,
        unknown = loose.count { it.category == SmartCategory.Unknown.name },
        month = month,
        // The big card is a person too: People's "Mark read" clears it, unless it is pinned.
        peopleUnread = unread(listOfNotNull(featured?.takeIf { it.pinnedAt == null }) + listed),
        servicesUnread = unread(services),
    )
}

private fun HomeChat.row() = HomeRow(item, amount, incoming)

/** Unread payments and people texts. Fresh codes are counted by the ticket, which watches the clock. */
private fun digestOf(chats: List<HomeChat>): Digest {
    val unread = chats.filter { it.item.unread }

    fun count(list: List<HomeChat>) = list.sumOf { it.unreadCount.coerceAtLeast(1) }
    val texting = unread.filter { it.category == SmartCategory.People.name }
    return Digest(
        payments = count(unread.filter { it.category == SmartCategory.Money.name }),
        texts = count(texting),
        people = texting.size,
        name = texting.singleOrNull()?.item?.title,
    )
}
