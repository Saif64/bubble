package io.github.saif64.bubble.smart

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
 * Reads a sender's balances in order (v2.7). A bank's card text may say "BDT 382.00 at FOODPANDA … balance BDT
 * 67.20" without a word for which way the money went; the balance before it does: 449.20 − 382 = 67.20 is spending.
 * Works on poisha, so a match is exact.
 */
object Ledger {
    /** Fees and VAT a text doesn't name stay this small: a gap below it isn't worth a warning. */
    private const val UNNAMED_FEE_PERCENT = 3
    private const val UNNAMED_FEE_FLOOR = 5_000L

    /** Out when [after] is [before] less the amount (and its fee), In when it is more; null when neither adds up. */
    fun direction(
        before: Long,
        amount: Long,
        fee: Long?,
        after: Long,
    ): MoneyDirection? {
        if (amount <= 0) return null
        val f = fee ?: 0
        return when (after) {
            before - amount, before - amount - f -> MoneyDirection.Out
            before + amount, before + amount - f -> MoneyDirection.In
            else -> null
        }
    }

    /** [entries] oldest first. A text for another account starts its own run of balances. */
    fun read(entries: List<LedgerEntry>): LedgerReading {
        val directions = entries.map { it.direction }.toMutableList()
        val gaps = mutableListOf<LedgerGap>()
        val verified = MutableList(entries.size) { false }
        var running: Long? = null
        var account: String? = null
        entries.forEachIndexed { i, e ->
            if (e.account != null && account != null && e.account != account) running = null
            if (e.account != null) account = e.account
            val before = running
            val amount = e.amountMinor?.takeIf { it > 0 }
            val balance = e.balanceMinor
            if (before != null && amount != null && balance != null && directions[i] == null) {
                directions[i] = direction(before, amount, e.feeMinor, balance)
            }
            val expected =
                when {
                    before == null -> null
                    amount == null -> before
                    directions[i] == MoneyDirection.Out -> before - amount - (e.feeMinor ?: 0)
                    directions[i] == MoneyDirection.In -> before + amount - (e.feeMinor ?: 0)
                    else -> null
                }
            running =
                if (balance == null) {
                    expected
                } else {
                    if (before != null && expected != null && amount != null) {
                        val missing = expected - balance
                        if (missing == 0L || unnamedFee(missing, amount, directions[i])) {
                            verified[i] = true
                        } else {
                            gaps += LedgerGap(i, before, balance, missing)
                        }
                    }
                    balance
                }
        }
        return LedgerReading(directions, gaps, verified)
    }

    private fun unnamedFee(
        missing: Long,
        amount: Long,
        direction: MoneyDirection?,
    ) = direction == MoneyDirection.Out && missing > 0 && missing <= maxOf(amount * UNNAMED_FEE_PERCENT / 100, UNNAMED_FEE_FLOOR)
}
