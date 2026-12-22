package io.github.saif64.bubble.notify

import io.github.saif64.bubble.smart.normalizeDigits

/**
 * How long a code's notification lives (ADR-016): as long as its text says it is valid, or ten minutes when it doesn't
 * say. Only what the text states is read: a number of minutes counts only next to words about validity.
 */
internal object CodeLife {
    const val DEFAULT_MINUTES = 10
    private const val MOST_MINUTES = 60

    /** Bangla has two spellings of মেয়াদ (validity) that look the same: with য় as one letter and as য plus a dot. */
    private val lifeWords =
        Regex(
            """(?<![a-z])(?:valid|validity|expires?|expiry|within)(?![a-z])""" +
                """|মেয়াদ|মেয়াদ|মধ্যে""",
            RegexOption.IGNORE_CASE,
        )
    private val minutes = Regex("""(?<![0-9])([0-9]{1,4})\s*(?:min(?:ute)?s?|mins?|মিনিট)""", RegexOption.IGNORE_CASE)

    fun minutesIn(body: String): Int {
        val text = normalizeDigits(body)
        if (!lifeWords.containsMatchIn(text)) return DEFAULT_MINUTES
        val stated =
            minutes
                .find(text)
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull() ?: return DEFAULT_MINUTES
        return stated.coerceIn(1, MOST_MINUTES)
    }
}

/** Where a parcel is, as a courier's text states it. No stage is guessed from wording that isn't there. */
internal enum class DeliveryStage {
    OnTheWay,
    Delivered,
    ;

    companion object {
        private val delivered =
            Regex(
                """(?<![a-z])(?:has been|have been|was|is|successfully|been) delivered(?![a-z])""" +
                    """|ডেলিভারি (?:সম্পন্ন|করা হয়েছে|হয়েছে)""",
                RegexOption.IGNORE_CASE,
            )
        private val onTheWay =
            Regex(
                """(?<![a-z])(?:out for delivery|on (?:the|its|his|her) way""" +
                    """|(?:rider|delivery (?:man|agent|hero|rider)) (?:is|will)""" +
                    """|will (?:be )?(?:delivered|reach you) today)(?![a-z])""" +
                    """|ডেলিভারির জন্য বের|ডেলিভারির পথে""",
                RegexOption.IGNORE_CASE,
            )

        /** Delivered is checked first: "your rider was on the way and it has been delivered" is done. */
        fun of(body: String): DeliveryStage? =
            when {
                delivered.containsMatchIn(body) -> Delivered
                onTheWay.containsMatchIn(body) -> OnTheWay
                else -> null
            }
    }
}
