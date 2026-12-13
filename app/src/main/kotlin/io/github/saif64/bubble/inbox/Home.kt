package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.smart.SmartCategory

/** At most this many small people cards under the big one. */
const val SMALL_PEOPLE = 4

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

data class ServiceRow(
    val item: ConversationItem,
    /** The latest payment, signed; empty when the chat has none. */
    val amount: String = "",
    val incoming: Boolean = false,
)

/** v2's sorted inbox, shown when nothing is filtered or selected. */
data class Home(
    val date: String,
    val digest: Digest = Digest(),
    /** The newest unread person, as the big card. */
    val featured: ConversationItem? = null,
    val featuredNew: Int = 0,
    val people: List<ConversationItem> = emptyList(),
    val peopleCount: Int = 0,
    val services: List<ServiceRow> = emptyList(),
    val promos: Int = 0,
    val unknown: Int = 0,
    val month: MonthLine? = null,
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

/** Sorts [chats] (newest first) into the home screen's parts. Blocked chats appear nowhere. */
fun homeOf(
    chats: List<HomeChat>,
    promosOutOfInbox: Boolean,
    date: String,
    month: MonthLine? = null,
): Home {
    val shown = chats.filter { it.category != SmartRepository.BLOCKED }
    val people = shown.filter { it.category == SmartCategory.People.name }
    val featured = people.firstOrNull { it.item.unread }
    val rest = people - setOfNotNull(featured)
    val small = (rest.filter { it.pinnedAt != null }.sortedBy { it.pinnedAt } + rest.filter { it.pinnedAt == null }).take(SMALL_PEOPLE)
    val services =
        shown.filter {
            it.category == SmartCategory.Codes.name ||
                it.category == SmartCategory.Money.name ||
                (!promosOutOfInbox && it.category == SmartCategory.Promos.name)
        }
    return Home(
        date = date,
        digest = digestOf(shown),
        featured = featured?.item,
        featuredNew = featured?.unreadCount?.coerceAtLeast(1) ?: 0,
        people = small.map { it.item },
        peopleCount = people.size,
        services =
            (services.filter { it.pinnedAt != null }.sortedBy { it.pinnedAt } + services.filter { it.pinnedAt == null })
                .map { ServiceRow(it.item, it.amount, it.incoming) },
        promos = if (promosOutOfInbox) shown.count { it.category == SmartCategory.Promos.name } else 0,
        unknown = shown.count { it.category == SmartCategory.Unknown.name },
        month = month,
    )
}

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
