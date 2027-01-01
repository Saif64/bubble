package io.github.saif64.bubble.profile

import io.github.saif64.bubble.smart.MoneyDirection

/** What went between the user and this person this year (v2.8), already formatted for display. */
data class MoneyBetween(
    /** The totals; null for a side with nothing on it. */
    val sent: String? = null,
    val received: String? = null,
    /** The newest few, newest first. */
    val lines: List<MoneyLine> = emptyList(),
)

data class MoneyLine(
    /** The chat a tap opens. */
    val threadId: Long,
    /** Null for a request. */
    val direction: MoneyDirection?,
    /** "৳1,200". */
    val amount: String,
    /** "12 Dec". */
    val date: String,
    /** The day a request was paid; null while it hasn't been. */
    val paid: String? = null,
)

data class ProfileUiState(
    val title: String = "",
    val photoUri: String? = null,
    /** "Mobile · GP". */
    val detail: String = "",
    /** "+880 1••• ••• 456": enough to tell numbers apart. A tap copies the whole of [callNumber]. */
    val maskedNumber: String? = null,
    val callNumber: String? = null,
    /** The single number of a 1:1 chat; null for groups, which can't be blocked as one. */
    val address: String? = null,
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val blocked: Boolean = false,
    val hidden: Boolean = false,
    /** This person's own bubble colour; null when they use the app's. */
    val bubbleColor: Int? = null,
    /** The conversation's sound in Android's settings; null while it's the default. */
    val sound: String? = null,
    /** Null until it is read, and when there is nothing to show. */
    val money: MoneyBetween? = null,
    val sheet: ProfileSheet? = null,
)

enum class ProfileSheet { Block, Delete }
