package io.github.saif64.bubble.rust

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer

/** What the Rust code can be asked. The order is that of `rust/src/calls.rs`, which knows each by its number. */
internal enum class Call {
    Digits,
    Sender,
    Code,
    MeterToken,
    HoldsCode,
    Money,
    MainAmount,
    Classify,
    Clutter,
    Receipt,
    MaskParty,
    Merchant,
    CodePurpose,
    Fees,
    Balances,
    Account,
    ComingUp,
    Parcel,
    FirstSentence,
    Bill,
    Question,
    Reaction,
    Links,
    Mobile,
    Ledger,
    LedgerDirection,
    PersonMoney,
    PersonKey,
    PaidService,
    Sounds,
    SoundPhrase,
    FindBySound,
    ReadMms,
    WriteMms,
    MmsText,
}

/**
 * Asks the Rust code. [args] are texts, whole numbers, booleans, bytes, null, lists, and arrays for the fields of one
 * thing in a list, in the order the call reads them. [read] takes the answer apart in the order it was written
 * (`rust/src/wire.rs`). When the reading failed every value of the answer is null, so a hostile text shows as one that
 * says nothing.
 */
internal fun <T> ask(
    call: Call,
    vararg args: Any?,
    read: Answer.() -> T,
): T = Answer(RustLibrary.call(call.ordinal, pack(*args))).read()

/** [args] as the Rust code reads them. */
internal fun pack(vararg args: Any?): ByteArray {
    val sent = ByteArrayOutputStream()
    DataOutputStream(sent).run { args.forEach { put(it) } }
    return sent.toByteArray()
}

/** The fields of one thing, in the order Rust reads them. */
internal typealias Record = Array<out Any?>

internal fun record(vararg fields: Any?): Record = fields

/** A value that may be missing, as Rust reads one that is more than a number or a text: whether it is there, then it. */
internal fun maybe(value: Any?): Record = if (value == null) record(false) else record(true, value)

private fun DataOutputStream.put(value: Any?) {
    when (value) {
        null -> {
            writeByte(0)
        }

        is Boolean -> {
            put(if (value) 1L else 0L)
        }

        is Number -> {
            writeByte(1)
            writeLong(value.toLong())
        }

        is ByteArray -> {
            put(value.size)
            write(value)
        }

        // UTF-16 keeps half an emoji one character long; UTF-8 would make it a "?".
        is String -> {
            put(value.toByteArray(Charsets.UTF_16BE))
        }

        is List<*> -> {
            put(value.size)
            value.forEach { put(it) }
        }

        is Array<*> -> {
            value.forEach { put(it) }
        }

        else -> {
            error("Can't send a ${value::class}")
        }
    }
}

internal class Answer(
    bytes: ByteArray?,
) {
    private val left = ByteBuffer.wrap(bytes ?: ByteArray(0))

    /** True when there was nothing to find, or the reading failed. */
    fun isEmpty(): Boolean = !left.hasRemaining()

    fun long(): Long? = if (left.hasRemaining() && left.get() == 1.toByte()) left.getLong() else null

    fun int(): Int? = long()?.toInt()

    fun flag(): Boolean = long() == 1L

    fun bytes(): ByteArray? = int()?.let { size -> ByteArray(size).also { left.get(it) } }

    fun text(): String? = bytes()?.decodeToString()

    fun <T> list(item: Answer.() -> T): List<T> = List(int() ?: 0) { item() }
}
