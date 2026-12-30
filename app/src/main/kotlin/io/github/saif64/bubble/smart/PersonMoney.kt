package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/** A received text, as [PersonMoney] reads it. */
data class MoneyText(
    val body: String,
    val date: Long,
    val threadId: Long,
)

/** Money that went between the user and one person, or money that person asked for. */
data class PersonLine(
    val amountMinor: Long,
    /** Null for a request: nothing has moved yet. */
    val direction: MoneyDirection?,
    val date: Long,
    /** The chat of the text it is read from. */
    val threadId: Long,
    /** When a request was paid; null while it hasn't been. */
    val paidOn: Long? = null,
)

/**
 * Reads what went between the user and one phone number, on the phone: payments out of the bank and wallet texts that
 * name the number, and requests out of the person's own texts (`person_money.rs`).
 */
object PersonMoney {
    /** The last ten digits, which are the same however a number is written. Null for a name, a short code or a masked number. */
    fun key(number: String): String? = ask(Call.PersonKey, number) { text() }

    /** Payments with [number] in the bank and wallet texts [money], and requests in the person's own [texts], newest first. */
    fun read(
        number: String,
        money: List<MoneyText>,
        texts: List<MoneyText>,
    ): List<PersonLine> {
        fun sent(texts: List<MoneyText>) = texts.map { arrayOf<Any?>(it.body, it.date, it.threadId) }
        return ask(Call.PersonMoney, number, sent(money), sent(texts)) {
            list { PersonLine(long() ?: 0, direction(), long() ?: 0, long() ?: 0, long()) }
        }
    }
}
