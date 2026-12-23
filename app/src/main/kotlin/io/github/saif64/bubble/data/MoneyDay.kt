package io.github.saif64.bubble.data

import io.github.saif64.bubble.smart.MoneyDirection
import kotlin.math.abs

/**
 * One bank text of the day on Money today (ADR-016): every text filed under Money gets one, with or without an amount
 * that could be read. [providerId] is the text's id in Android's store.
 */
data class MoneyItem(
    val providerId: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val amountMinor: Long? = null,
    val direction: MoneyDirection? = null,
    val counterparty: String? = null,
    /** Half of the user's own money moving between two accounts: shown, but not counted as in or out. */
    val ownTransfer: Boolean = false,
)

/** The day's bank texts, newest first, and what came in and went out. */
data class MoneyDay(
    val items: List<MoneyItem>,
    val moneyIn: Long,
    val moneyOut: Long,
) {
    companion object {
        /** The same window and test as `moneySince`: the same amount out of one sender and into another. */
        const val OWN_TRANSFER_MS = 10 * 60 * 1000L

        /**
         * The day from what the index has filed, with [newest] added when the index doesn't have it yet. Both halves of
         * a transfer between the user's own accounts are left out of the totals, whichever text arrived first: before
         * 2.9.1 only the earlier half was, so money in read ৳0 while the out half still counted.
         */
        fun of(
            filed: List<MoneyItem>,
            newest: MoneyItem? = null,
        ): MoneyDay {
            val all =
                (filed + listOfNotNull(newest))
                    .distinctBy { it.providerId }
                    .sortedWith(compareByDescending<MoneyItem> { it.date }.thenByDescending { it.providerId })
            val paired = ownTransfers(all)
            val items = all.map { it.copy(ownTransfer = it.providerId in paired) }

            fun total(d: MoneyDirection) = items.filter { it.direction == d && !it.ownTransfer }.sumOf { it.amountMinor ?: 0 }
            return MoneyDay(items, total(MoneyDirection.In), total(MoneyDirection.Out))
        }

        /**
         * The texts with an opposite one of the same amount from another sender within ten minutes: the rule
         * `moneySince` applies to the month, so Money today and the Money tab agree.
         */
        private fun ownTransfers(items: List<MoneyItem>): Set<Long> =
            items
                .filter { m ->
                    m.amountMinor != null &&
                        m.direction != null &&
                        m.counterparty != null &&
                        items.any { o ->
                            o.direction != null &&
                                o.direction != m.direction &&
                                o.amountMinor == m.amountMinor &&
                                o.counterparty != null &&
                                o.counterparty != m.counterparty &&
                                abs(o.date - m.date) <= OWN_TRANSFER_MS
                        }
                }.map { it.providerId }
                .toSet()
    }
}
