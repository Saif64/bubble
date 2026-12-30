package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/** How often a service charges. In the order of `paid_services.rs`. */
enum class ChargePeriod { Day, Week, Month }

/** What an operator's text says of a service it charges for. */
data class PaidService(
    /** Null when the text only says "your service". */
    val name: String?,
    val costMinor: Long?,
    val period: ChargePeriod?,
    /** What to send, and where, to stop it: "STOP NA" to 21213. Both or neither. */
    val stopText: String?,
    val stopNumber: String?,
    /** True when the text says that the service has ended. */
    val stopped: Boolean,
) {
    /** Only a short, plain text to a short code gets a button; anything else could be a trap. */
    val canStop: Boolean
        get() = stopText != null && stopText.length <= MAX_STOP_TEXT && stopNumber != null && Senders.isShortCode(stopNumber)

    private companion object {
        const val MAX_STOP_TEXT = 20
    }
}

/** Reads the services operators charge for again and again (v2.8): a news alert, a caller tune (`paid_services.rs`). */
object PaidServices {
    /** What [body] says of a service that charges, or that did and has ended; null when it isn't clear. */
    fun read(
        sender: String,
        body: String,
    ): PaidService? = ask(Call.PaidService, sender, body) { if (isEmpty()) null else service() }

    private fun Answer.service() = PaidService(text(), long(), int()?.let(ChargePeriod.entries::get), text(), text(), stopped = flag())
}
