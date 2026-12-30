package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask
import java.time.LocalDate

/** One courier text as a line of a parcel's story: when it came and its first sentence. */
data class ParcelLine(
    val text: String,
    val date: Long,
)

/**
 * A parcel as its courier's texts tell it (v2.4): the newest first sentence leads, the texts before it follow, and a
 * code the rider asks for is lifted out of whichever recent text carries it.
 */
data class Parcel(
    val lines: List<ParcelLine>,
    val code: String?,
)

/** A bill as its text gives it: the amount and the due date, each null when the text doesn't say. */
data class Bill(
    val amountMinor: Long?,
    val due: LocalDate?,
)

/** Reads parcels and bills out of texts, on the phone (`notices.rs`). Only what a text states is taken. */
object Notices {
    /**
     * [texts] are a courier's texts, oldest first, as `(sender, body, date)`. Null when none came in.
     * [now] bounds how old the rider's code may be.
     */
    fun parcel(
        texts: List<Triple<String, String, Long>>,
        now: Long,
    ): Parcel? =
        ask(Call.Parcel, texts.map { (sender, body, date) -> arrayOf<Any?>(sender, body, date) }, now) {
            if (isEmpty()) null else Parcel(list { ParcelLine(text().orEmpty(), long() ?: 0) }, text())
        }

    /** The text's first sentence, or its first 90 characters, on one line. */
    fun firstSentence(body: String): String = ask(Call.FirstSentence, body) { text() }.orEmpty()

    /** Reads a bill text. [today] places a date that has no year. */
    fun bill(
        body: String,
        today: LocalDate,
    ): Bill = ask(Call.Bill, body, today.toEpochDay()) { Bill(long(), long()?.let(LocalDate::ofEpochDay)) }
}
