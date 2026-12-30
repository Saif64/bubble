package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/** What is known of a sender ID (spec §10); the lists are in `senders.rs`. */
internal object Senders {
    private class Sender(
        val key: String,
        val money: Boolean,
        val otpService: Boolean,
        val courier: Boolean,
        val alphanumeric: Boolean,
        val shortCode: Boolean,
        val nameless: Boolean,
    )

    private fun read(sender: String) = ask(Call.Sender, sender) { Sender(text().orEmpty(), flag(), flag(), flag(), flag(), flag(), flag()) }

    fun isCourier(sender: String): Boolean = read(sender).courier

    /** Lowercase letters and digits only, so "BRAC BANK", "BracBank" and "brac-bank" are the same sender. */
    fun key(sender: String): String = read(sender).key

    fun isMoney(sender: String): Boolean = read(sender).money

    fun isOtpService(sender: String): Boolean = read(sender).otpService

    /** Any sender in the lists above. */
    fun isKnown(sender: String): Boolean = read(sender).run { money || otpService }

    /** A sender ID with letters in it; nobody can reply to one. */
    fun isAlphanumeric(sender: String): Boolean = read(sender).alphanumeric

    /** A phone number: neither a sender ID nor a short code. */
    fun isNumber(sender: String): Boolean = read(sender).run { !alphanumeric && !shortCode }

    /** What SMS apps store when a picture message came with no sender: Bubble's "Unknown", others' "ʼUNKNOWN_SENDER!ʼ". */
    fun isNameless(sender: String): Boolean = read(sender).nameless

    /** A numeric short code (up to 6 digits), which usually can't be replied to either. */
    fun isShortCode(sender: String): Boolean = read(sender).shortCode
}
