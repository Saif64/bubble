package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.smart.SmartCategory

/** One line of the filter menu: a smart inbox category and how many chats it holds. */
data class FilterEntry(
    val key: String,
    val count: Int,
)

/** The filter menu's keys: "All", the classifier's categories, "Blocked" (Spam & blocked), "Scheduled" and "Hidden". */
object Filters {
    const val ALL = "All"
    const val SCHEDULED = "Scheduled"
    const val UNREAD = "Unread"
    const val HIDDEN = SmartRepository.HIDDEN

    /** Also names a home section's "See all" filter, which isn't in the menu. */
    fun label(key: String): Int =
        when (key) {
            SmartCategory.People.name -> R.string.filter_people
            SmartCategory.Codes.name -> R.string.filter_codes
            SmartCategory.Money.name -> R.string.filter_money
            SmartCategory.Deliveries.name -> R.string.filter_deliveries
            SmartCategory.Bills.name -> R.string.filter_bills
            SmartCategory.Updates.name -> R.string.filter_updates
            SmartCategory.Promos.name -> R.string.filter_promos
            SmartCategory.Unknown.name -> R.string.filter_unknown
            SmartRepository.BLOCKED -> R.string.filter_blocked
            SCHEDULED -> R.string.filter_scheduled
            HIDDEN -> R.string.filter_hidden
            UNREAD -> R.string.filter_unread
            else -> HomeSection.entries.find { it.filter == key }?.label ?: R.string.filter_all
        }

    fun icon(key: String): Int =
        when (key) {
            SmartCategory.People.name -> BubbleIcons.Users
            SmartCategory.Codes.name -> BubbleIcons.Key
            SmartCategory.Money.name -> BubbleIcons.Money
            SmartCategory.Deliveries.name -> BubbleIcons.Delivery
            SmartCategory.Bills.name -> BubbleIcons.Bill
            SmartCategory.Updates.name -> BubbleIcons.Updates
            SmartCategory.Promos.name -> BubbleIcons.Tag
            SmartCategory.Unknown.name -> BubbleIcons.Unknown
            SmartRepository.BLOCKED -> BubbleIcons.Block
            SCHEDULED -> BubbleIcons.Scheduled
            HIDDEN -> BubbleIcons.Lock
            UNREAD -> BubbleIcons.Unread
            else -> BubbleIcons.Chat
        }
}
