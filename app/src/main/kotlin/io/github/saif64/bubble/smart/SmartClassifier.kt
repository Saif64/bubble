package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/**
 * Sorts one SMS into a smart inbox category, on the device and deterministically (spec §10). The rules are in
 * `classifier.rs`. The caller applies block rules and a saved "Move to …".
 */
object SmartClassifier {
    /**
     * True when Clean up may offer to delete a text filed under [category], Promos or Codes: only what is surely an
     * offer or a used-up code.
     */
    fun isClutter(
        category: SmartCategory,
        sender: String,
        body: String,
    ): Boolean = ask(Call.Clutter, category == SmartCategory.Promos, sender, body) { flag() }

    /**
     * @param sender the SMS address: a phone number, a short code or an alphanumeric sender ID.
     * @param body the full message text, English, Bangla or mixed.
     * @param isKnownContact true when [sender] is in the user's contacts.
     * @param hasOutgoing true when the user has ever sent a message to [sender].
     */
    fun classify(
        sender: String,
        body: String,
        isKnownContact: Boolean,
        hasOutgoing: Boolean,
    ): SmartResult =
        ask(Call.Classify, sender, body, isKnownContact, hasOutgoing) {
            SmartResult(int()?.let(SmartCategory.entries::get) ?: SmartCategory.Unknown, text(), long(), direction())
        }
}
