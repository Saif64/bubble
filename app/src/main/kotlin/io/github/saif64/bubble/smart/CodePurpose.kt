package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/** What a one-time code lets through: an amount, and who gets it when the text names them. */
data class CodePurpose(
    val amountMinor: Long,
    /** A shop, or a number already masked. */
    val party: String?,
)

/**
 * Reads what a code is for from its own text: "OTP for payment of Tk 1,250 to Foodpanda is 482913". The rules are in
 * `code_purpose.rs`.
 */
object CodePurposes {
    /** Null when the text has no code, or doesn't clearly say what it is for. */
    fun read(
        sender: String,
        body: String,
    ): CodePurpose? = ask(Call.CodePurpose, sender, body) { long()?.let { CodePurpose(it, text()) } }
}
