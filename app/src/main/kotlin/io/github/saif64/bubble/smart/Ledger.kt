package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/** One money text as the ledger reads it. Fields the text doesn't state are null. */
data class LedgerEntry(
    val amountMinor: Long?,
    val direction: MoneyDirection?,
    val feeMinor: Long?,
    val balanceMinor: Long?,
    /** The account's last digits, when the text names one. */
    val account: String? = null,
)

/**
 * A balance that doesn't follow from the one before: entry [index] says [toMinor], but the texts since [fromMinor]
 * explain only part of the change. [missingMinor] is what left with no text (negative: what came in with none).
 */
data class LedgerGap(
    val index: Int,
    val fromMinor: Long,
    val toMinor: Long,
    val missingMinor: Long,
)

/** What a sender's balances say: each text's direction where the words didn't, and where the balances jump. */
data class LedgerReading(
    val directions: List<MoneyDirection?>,
    val gaps: List<LedgerGap>,
    /** Whether each text's balance followed from the one before. */
    val verified: List<Boolean>,
) {
    /** How many balances followed from the one before. */
    val checked: Int get() = verified.count { it }
}

/**
 * Reads a sender's balances in order (v2.7, `ledger.rs`). A bank's card text may say "BDT 382.00 at FOODPANDA … balance
 * BDT 67.20" without a word for which way the money went; the balance before it does: 449.20 − 382 = 67.20 is spending.
 * Works on poisha, so a match is exact.
 */
object Ledger {
    /** Out when [after] is [before] less the amount (and its fee), In when it is more; null when neither adds up. */
    fun direction(
        before: Long,
        amount: Long,
        fee: Long?,
        after: Long,
    ): MoneyDirection? = ask(Call.LedgerDirection, before, amount, fee, after) { direction() }

    /** [entries] oldest first. A text for another account starts its own run of balances. */
    fun read(entries: List<LedgerEntry>): LedgerReading =
        ask(Call.Ledger, entries.map { arrayOf<Any?>(it.amountMinor, it.direction?.ordinal, it.feeMinor, it.balanceMinor, it.account) }) {
            LedgerReading(
                directions = list { direction() },
                gaps = list { LedgerGap(int() ?: 0, long() ?: 0, long() ?: 0, long() ?: 0) },
                verified = list { flag() },
            )
        }
}
