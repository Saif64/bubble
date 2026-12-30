package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/**
 * Shop names as people say them (v2.7): banks write "FOODPANDA BANGLADESH" and "AMANA FUNVILLE LTD DHAKA", the
 * receipts say "Foodpanda" and "Amana Funville" (`merchants.rs`). A number is masked as [maskParty] does.
 */
object Merchants {
    fun tidy(party: String): String = ask(Call.Merchant, party) { text() }.orEmpty()
}
