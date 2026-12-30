package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/** Something in a text that another app opens. [target] is what that app gets: a web address, an email or a number. */
data class TextLink(
    val range: IntRange,
    val kind: Kind,
    val target: String,
) {
    /** In the order of `links.rs`. */
    enum class Kind { Web, Email, Phone }
}

/** A place in a text, sent as where it starts and where it has ended. */
internal fun Answer.range(): IntRange? = int()?.let { from -> int()?.let { end -> from until end } }

/** The links in [text], in order and never overlapping. Runs off the main thread with the chat's rows. */
fun linksIn(text: String): List<TextLink> =
    ask(Call.Links, text) {
        list { TextLink(range() ?: IntRange.EMPTY, TextLink.Kind.entries[int() ?: 0], text().orEmpty()) }
    }

/** The first mobile number in [text]: whom to call about a delivery. */
fun mobileIn(text: String): String? = ask(Call.Mobile, text) { text() }
