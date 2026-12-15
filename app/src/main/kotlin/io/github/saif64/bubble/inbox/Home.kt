package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.smart.SmartCategory

/** Each section lists this many; "See all" opens the rest. */
const val SECTION_SHOWN = 7

/** How many unread chats the big cards go through. */
const val STACK_SHOWN = 8

/** The home's sections, in the order they show. Unknown numbers are the one line under People. */
enum class HomeSection(
    val label: Int,
    val icon: Int,
) {
    People(R.string.filter_people, BubbleIcons.Users),
    Banking(R.string.filter_money, BubbleIcons.Money),
    Courier(R.string.filter_deliveries, BubbleIcons.Delivery),

    /** Codes, bills and every other business: what fits nowhere else. */
    Updates(R.string.filter_updates, BubbleIcons.Updates),
    Promos(R.string.filter_promos, BubbleIcons.Tag),
    Spam(R.string.filter_blocked, BubbleIcons.Block),
    ;

    /** "See all" filters the inbox by this. */
    val filter = "Section$name"
}

/**
 * The section for a chat whose newest text is filed under [category]; null for unknown numbers. A [bank]'s chat stays
 * in Banking whether its newest text is a payment, a code or an offer, so it doesn't hop between sections.
 */
fun sectionOf(
    category: String,
    bank: Boolean,
): HomeSection? =
    when {
        category == SmartRepository.BLOCKED -> HomeSection.Spam
        category == SmartCategory.People.name -> HomeSection.People
        category == SmartCategory.Unknown.name -> null
        bank || category == SmartCategory.Money.name -> HomeSection.Banking
        category == SmartCategory.Deliveries.name -> HomeSection.Courier
        category == SmartCategory.Promos.name -> HomeSection.Promos
        else -> HomeSection.Updates
    }

/** One section: its newest unpinned chats, how many there are, and the unread ones its "Mark read" clears. */
data class SectionRows(
    val section: HomeSection,
    val rows: List<HomeRow>,
    val count: Int,
    val unread: List<Long> = emptyList(),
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
    /** The sections that have chats, in order. */
    val sections: List<SectionRows> = emptyList(),
    val unknown: Int = 0,
    val month: MonthLine? = null,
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
    /** A bank or mobile wallet, unless the user moved it elsewhere. */
    val bank: Boolean = false,
    /** Its code is on the ticket, so the big card doesn't repeat it. */
    val onTicket: Boolean = false,
)

/**
 * Sorts [chats] (newest first) into the home screen's parts. A pinned chat, of any kind, leaves its section for the
 * grid; the chat on the top card is never shown twice. Blocked chats show in Spam only.
 */
fun homeOf(
    chats: List<HomeChat>,
    date: String,
    month: MonthLine? = null,
): Home {
    val shown = chats.filter { it.category != SmartRepository.BLOCKED }
    val waiting = shown.filter { it.item.unread && it.category != SmartCategory.Promos.name && !it.onTicket }
    val featured = waiting.firstOrNull()
    val bySection =
        chats
            .filter { it.pinnedAt == null || it.category == SmartRepository.BLOCKED }
            .groupBy { sectionOf(it.category, it.bank) }
    return Home(
        date = date,
        digest = digestOf(shown),
        stack = waiting.take(STACK_SHOWN).map { UnreadCard(it.item, it.unreadCount.coerceAtLeast(1), it.category) },
        pinned = shown.filter { it.pinnedAt != null && it != featured }.sortedBy { it.pinnedAt }.map { it.row() },
        sections =
            HomeSection.entries.mapNotNull { section ->
                val all = bySection[section] ?: return@mapNotNull null
                // The top card belongs to its section too: the section counts it, and "Mark read" clears it.
                val listed = all.filter { it != featured }
                SectionRows(
                    section,
                    listed.take(SECTION_SHOWN).map { it.row() },
                    all.size,
                    all.filter { it.item.unread }.map { it.item.threadId },
                ).takeIf { it.rows.isNotEmpty() }
            },
        unknown = bySection[null].orEmpty().count { it != featured },
        month = month,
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
