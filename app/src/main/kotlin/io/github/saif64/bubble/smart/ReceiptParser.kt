package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/** What a money SMS says, field by field. A field it doesn't say is null. */
data class Receipt(
    val amountMinor: Long?,
    val direction: MoneyDirection?,
    val feeMinor: Long?,
    val balanceMinor: Long?,
    val trxId: String?,
    /** The other number or the merchant, as written. */
    val party: String?,
)

/** Reads bKash, Nagad, Rocket and bank texts, in English or Bangla, on this phone only (`receipts.rs`). */
object ReceiptParser {
    fun parse(body: String): Receipt = ask(Call.Receipt, body) { Receipt(long(), direction(), long(), long(), text(), text()) }
}

/** A number as the receipt shows it, "017••••512"; a name is left as it is. */
fun maskParty(party: String): String = ask(Call.MaskParty, party) { text() }.orEmpty()
