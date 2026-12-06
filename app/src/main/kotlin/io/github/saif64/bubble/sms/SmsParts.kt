package io.github.saif64.bubble.sms

import android.telephony.SmsMessage

/** How a text splits into SMS parts. [used] of [capacity] characters fill [parts] parts. */
data class SmsParts(
    val parts: Int,
    val used: Int,
    val capacity: Int,
)

/** Uses the platform's own counter, so one Bangla letter switches to UCS-2 (70 per part, 67 once split) (spec §9). */
fun smsParts(text: String): SmsParts {
    val (parts, used, remaining) = SmsMessage.calculateLength(text, false)
    return SmsParts(parts, used, used + remaining)
}
