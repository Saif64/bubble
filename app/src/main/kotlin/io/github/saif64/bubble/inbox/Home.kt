package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.smart.Senders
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

/**
 * The category a chat is listed under, given the one its newest text is [filed] under. People holds the contacts the
 * user saved, so every other number is an unknown one, answered or not (v2.9). [saved] is read from the contacts as
 * they are now, so saving a number or deleting its contact moves the chat at once. A sender the user [moved] stays
 * where they put it, and with Unknown senders switched off ([separate] is false) numbers stay with people.
 * [address] is null for a group.
 */
fun listedUnder(
    filed: String,
    address: String?,
    saved: Boolean,
    moved: Boolean = false,
    separate: Boolean = true,
): String =
    when {
        filed == SmartCategory.Unknown.name -> if (saved) SmartCategory.People.name else filed
        filed != SmartCategory.People.name || saved || moved || !separate || address == null -> filed
        Senders.isNumber(address) || Senders.isNameless(address) -> SmartCategory.Unknown.name
        else -> filed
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
    /** v2.4's tabs. */
    val tabs: Tabs = Tabs(),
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
    /** A courier, unless the user moved it elsewhere: it stays in Deliveries even when its newest text is a code. */
    val courier: Boolean = false,
)

/**
 * Sorts [chats] (newest first) into the home screen's parts. A pinned chat, of any kind, leaves its section for the
 * grid; the chat on the top card is never shown twice. Blocked chats show in Spam only.
 */
fun homeOf(
    chats: List<HomeChat>,
    date: String,
    month: MonthLine? = null,
    scheduled: Int = 0,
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
        tabs = tabsOf(chats, scheduled),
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

/** v2.4's tabs (spec `2026-12-19-bubble-v24-tabs.md`): For you, then a tab per kind of sender, swiped like bubblePhone's. */
enum class InboxTab(
    val label: Int,
) {
    ForYou(R.string.tab_for_you),
    People(R.string.tab_people),
    Money(R.string.tab_money),
    Deliveries(R.string.tab_deliveries),

    /** Numbers that aren't saved (v2.9), after the tabs with something to do in them. */
    Unknown(R.string.tab_unknown),
    Other(R.string.tab_other),
}

/**
 * The tab a chat lives in. Unknown numbers have their own (v2.9); codes sit with money, since most come from banks and
 * wallets; a bank stays in Money whatever its newest text is. Blocked chats are spam, under Other.
 */
fun tabOf(
    category: String,
    bank: Boolean,
    courier: Boolean = false,
): InboxTab =
    when {
        category == SmartRepository.BLOCKED -> InboxTab.Other
        category == SmartCategory.People.name -> InboxTab.People
        category == SmartCategory.Unknown.name -> InboxTab.Unknown
        courier -> InboxTab.Deliveries
        bank || category == SmartCategory.Money.name || category == SmartCategory.Codes.name -> InboxTab.Money
        category == SmartCategory.Deliveries.name -> InboxTab.Deliveries
        else -> InboxTab.Other
    }

/** Each group in a tab lists this many; "See all" opens the rest. */
const val TAB_GROUP_SHOWN = 30

/** One card of rows in a tab: its title, its first rows, how many there are, and what "See all" filters by. */
data class TabGroup(
    val title: Int,
    val rows: List<HomeRow>,
    val count: Int,
    val seeAll: String,
    val unread: List<Long> = emptyList(),
)

/** The For you tab's small cards, each the newest of its kind. */
data class Widgets(
    val delivery: HomeRow? = null,
    val bill: HomeRow? = null,
    val scheduled: Int = 0,
)

/** The sender tabs, built from the same chats as the home; For you is built from [Home] itself. */
data class Tabs(
    val groups: Map<InboxTab, List<TabGroup>> = emptyMap(),
    /** Unread chats per tab, for the dots over the tab names. */
    val unread: Map<InboxTab, Int> = emptyMap(),
    /** Every pinned chat but blocked ones, in pin order: For you's faces. */
    val pinned: List<HomeRow> = emptyList(),
    val widgets: Widgets = Widgets(),
)

/** Sorts [chats] (newest first) into the tabs. Unlike the old sections, a pinned chat also stays in its tab. */
fun tabsOf(
    chats: List<HomeChat>,
    scheduled: Int = 0,
): Tabs {
    val byTab = chats.groupBy { tabOf(it.category, it.bank, it.courier) }

    fun group(
        title: Int,
        list: List<HomeChat>,
        seeAll: String,
    ) = TabGroup(
        title,
        list.take(TAB_GROUP_SHOWN).map { it.row() },
        list.size,
        seeAll,
        list.filter { it.item.unread }.map { it.item.threadId },
    ).takeIf { list.isNotEmpty() }

    /** What's unread, then the rest. */
    fun unreadFirst(
        list: List<HomeChat>,
        seeAll: String,
    ): List<TabGroup> {
        val (unread, read) = list.partition { it.item.unread }
        return listOfNotNull(group(R.string.group_unread, unread, seeAll), group(R.string.group_earlier, read, seeAll))
    }

    val money = byTab[InboxTab.Money].orEmpty()
    val (codes, banks) = money.partition { it.category == SmartCategory.Codes.name && !it.bank }
    val deliveries = byTab[InboxTab.Deliveries].orEmpty()
    val other = byTab[InboxTab.Other].orEmpty()
    val spam = other.filter { it.category == SmartRepository.BLOCKED }
    val offers = other.filter { it.category == SmartCategory.Promos.name }
    val updates = other.filter { it.category != SmartRepository.BLOCKED && it.category != SmartCategory.Promos.name }
    val shown = chats.filter { it.category != SmartRepository.BLOCKED }
    return Tabs(
        groups =
            mapOf(
                InboxTab.People to unreadFirst(byTab[InboxTab.People].orEmpty(), HomeSection.People.filter),
                InboxTab.Money to
                    listOfNotNull(
                        group(R.string.group_banks, banks, HomeSection.Banking.filter),
                        group(R.string.group_codes, codes, SmartCategory.Codes.name),
                    ),
                InboxTab.Deliveries to unreadFirst(deliveries, HomeSection.Courier.filter),
                InboxTab.Unknown to unreadFirst(byTab[InboxTab.Unknown].orEmpty(), SmartCategory.Unknown.name),
                InboxTab.Other to
                    listOfNotNull(
                        group(R.string.group_updates, updates, HomeSection.Updates.filter),
                        group(R.string.group_offers, offers, HomeSection.Promos.filter),
                        group(R.string.filter_blocked, spam, HomeSection.Spam.filter),
                    ),
            ),
        unread =
            InboxTab.entries.associateWith { tab ->
                byTab[tab].orEmpty().count {
                    it.item.unread && it.category != SmartRepository.BLOCKED &&
                        it.category != SmartCategory.Promos.name
                }
            },
        pinned = shown.filter { it.pinnedAt != null }.sortedBy { it.pinnedAt }.map { it.row() },
        widgets =
            Widgets(
                delivery = (deliveries.firstOrNull { it.item.unread } ?: deliveries.firstOrNull())?.row(),
                bill = shown.firstOrNull { it.category == SmartCategory.Bills.name && it.item.unread }?.row(),
                scheduled = scheduled,
            ),
    )
}
