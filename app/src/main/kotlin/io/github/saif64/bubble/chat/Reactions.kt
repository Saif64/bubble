package io.github.saif64.bubble.chat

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

private val tapback = Regex("""^(Loved|Liked|Disliked|Laughed at|Emphasized|Questioned) [“"](.+)[”"]$""", RegexOption.DOT_MATCHES_ALL)
private val other = Regex("""^Reacted (\S+) to [“"](.+)[”"]$""", RegexOption.DOT_MATCHES_ALL)

/** Reads a reaction text, or null when [body] is an ordinary message. */
fun reactionOf(body: String): Reaction? {
    tapback.matchEntire(body.trim())?.let { m ->
        val verb = m.groupValues[1]
        return Reaction(Tapbacks.entries.first { it.value == verb }.key, m.groupValues[2])
    }
    return other.matchEntire(body.trim())?.let { Reaction(it.groupValues[1], it.groupValues[2]) }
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
