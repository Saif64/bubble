package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/**
 * Reads the main amount and its direction from a money SMS (spec §9, §10) by the rules in `money.rs`. Input must
 * already be digit-normalised. Amounts are exact poisha; fees and balances are skipped.
 */
internal object MoneyParser {
    data class Money(
        val amountMinor: Long?,
        val direction: MoneyDirection?,
    )

    fun parse(text: String): Money = ask(Call.Money, text) { Money(long(), direction()) }

    /** Where the main amount sits in [text], currency included, and its value in poisha: for highlighting it. */
    fun mainAmount(text: String): Pair<IntRange, Long>? =
        ask(Call.MainAmount, text) { range()?.let { at -> long()?.let { minor -> at to minor } } }
}
