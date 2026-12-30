package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/** A received text that may state a balance. */
data class BalanceText(
    val address: String,
    val body: String,
    val date: Long,
    val threadId: Long,
)

/** One account's last balance, as the newest text that states one gives it (v2.5.1). */
data class Balance(
    /** The sender as it writes itself: "bKash", "DBBL". */
    val sender: String,
    /** The account's last digits, at most four, or null when the text names no account (a wallet's own number). */
    val account: String?,
    val amountMinor: Long,
    /** When that text came in. */
    val date: Long,
    val threadId: Long,
)

/**
 * Reads the last balance of each bank account and wallet from its texts, on this phone only (`balances.rs`). Only the
 * last four digits of an account number are ever kept.
 */
object Balances {
    /** One line per account, newest balance first; texts from senders that aren't banks or wallets are left out. */
    fun read(texts: List<BalanceText>): List<Balance> =
        ask(Call.Balances, texts.map { arrayOf<Any?>(it.address, it.body, it.date, it.threadId) }) {
            list { Balance(text().orEmpty(), text(), long() ?: 0, long() ?: 0, long() ?: 0) }
        }

    /** The last digits of the account a text names, at most four; null when it names none. [text] is digit-normalised. */
    fun accountOf(text: String): String? = ask(Call.Account, text) { text() }

    /** The account as it may be shown: its last four digits after two dots, "••7890". */
    fun masked(account: String): String = "••$account"
}
