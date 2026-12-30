package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/** Finds a one-time code (spec §9, §10) by the rules in `codes.rs`. Input must already be digit-normalised. */
internal object CodeExtractor {
    /** A prepaid meter's 20-digit token as the meter takes it, one per line when a text carries several; null without one. */
    fun meterToken(text: String): String? = ask(Call.MeterToken, text) { text() }

    fun extract(
        sender: String,
        text: String,
    ): String? = ask(Call.Code, sender, text) { text() }
}

/**
 * [text] with Bangla digits (০–৯) as ASCII digits (0–9), one char for one char, so an index into the result points at
 * the same place in [text]. Search uses it on both the index and the query (spec §9).
 */
fun normalizeDigits(text: String): String = ask(Call.Digits, text) { text() } ?: text

/**
 * True when [text] holds [code], spaced or not: "482 913", "৪৮২৯১৩", "482-913". A longer number that only contains it
 * doesn't count: a phone number, an amount or a date.
 */
fun holdsCode(
    text: String,
    code: String,
): Boolean = ask(Call.HoldsCode, text, code) { flag() }
