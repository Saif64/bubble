package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/** What a bank or wallet takes a fee for, in the order the page lists them and `fees.rs` numbers them. */
enum class FeeKind { Card, Sms, Excise, Account, Transfer }

/** One fee a text says was taken. */
data class Fee(
    val kind: FeeKind,
    val amountMinor: Long,
)

/** Reads the fees a bank's or wallet's text says it took (v2.8), by the rules in `fees.rs`. */
object Fees {
    /** The fees [body] says were taken; none when it isn't sure. */
    fun read(body: String): List<Fee> = ask(Call.Fees, body) { list { Fee(FeeKind.entries[int() ?: 0], long() ?: 0) } }
}
