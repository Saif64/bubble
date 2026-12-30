package io.github.saif64.bubble.chat

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/** A reaction to a message, as iPhones send it over SMS: "Loved “See you at 8”". */
data class Reaction(
    val emoji: String,
    val quoted: String,
)

/** The six iOS tapbacks in the reaction bar's order (screen 2), with the verb iOS writes for each. */
val Tapbacks =
    linkedMapOf(
        "❤️" to "Loved",
        "👍" to "Liked",
        "👎" to "Disliked",
        "😂" to "Laughed at",
        "‼️" to "Emphasized",
        "❓" to "Questioned",
    )

/** More reactions behind the bar's last button, sent the way iOS sends any other emoji. */
val MoreReactions = listOf("😮", "😢", "🙏", "🎉", "🔥", "👏")

/** Reads a reaction text (`questions.rs`), or null when [body] is an ordinary message. */
fun reactionOf(body: String): Reaction? =
    ask(Call.Reaction, body) {
        val said = text() ?: return@ask null
        // iOS's six come with their verb, any other with its emoji.
        Reaction(Tapbacks.entries.find { it.value == said }?.key ?: said, text().orEmpty())
    }

/** The text to send for a reaction, in iOS's wording, so iPhones show it as a tapback. */
fun reactionText(
    emoji: String,
    body: String,
): String = Tapbacks[emoji]?.let { "$it “$body”" } ?: "Reacted $emoji to “$body”"

/** True when [quoted] names [body]; iPhones shorten long messages with "…". */
fun quotes(
    quoted: String,
    body: String,
): Boolean = quoted == body || (quoted.endsWith("…") && body.startsWith(quoted.removeSuffix("…")))
