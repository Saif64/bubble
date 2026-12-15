package io.github.saif64.bubble.smartinbox

import io.github.saif64.bubble.data.SmartMessage
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.normalizeDigits
import java.time.Instant
import java.time.ZoneId

/** A code as the Codes screen shows it: "482 913", "1234 5678"; other lengths as they are. */
fun spacedCode(code: String): String =
    when (code.length) {
        6 -> code.take(3) + " " + code.drop(3)
        8 -> code.take(4) + " " + code.drop(4)
        else -> code
    }

private val codeKinds =
    listOf(
        Regex("log\\s?in|sign\\s?in|লগইন", RegexOption.IGNORE_CASE) to "Login code",
        Regex("verif|ভেরিফিকেশন|যাচাই", RegexOption.IGNORE_CASE) to "Verification",
        Regex("\\bOTP\\b|one[- ]time|ওটিপি", RegexOption.IGNORE_CASE) to "One-time code",
        Regex("\\bPIN\\b|পিন", RegexOption.IGNORE_CASE) to "PIN",
    )

/** What kind of code a text carries ("Login code"), or null when it doesn't say. */
fun codeKind(body: String): String? = codeKinds.firstOrNull { (pattern, _) -> pattern.containsMatchIn(body) }?.second

private val moneyKinds =
    listOf(
        Regex("cash\\s?in|ক্যাশ\\s?ইন", RegexOption.IGNORE_CASE) to "Cash In",
        Regex("cash\\s?out|ক্যাশ\\s?আউট", RegexOption.IGNORE_CASE) to "Cash Out",
        Regex("send\\s?money|সেন্ড\\s?মানি", RegexOption.IGNORE_CASE) to "Send Money",
        Regex("purchase|POS\\b", RegexOption.IGNORE_CASE) to "Card purchase",
        Regex("recharge|top[- ]?up|রিচার্জ", RegexOption.IGNORE_CASE) to "Recharge",
        Regex("bill", RegexOption.IGNORE_CASE) to "Bill payment",
        Regex("payment|পেমেন্ট", RegexOption.IGNORE_CASE) to "Payment",
        Regex("transfer|ট্রান্সফার", RegexOption.IGNORE_CASE) to "Transfer",
        Regex("received|credited|deposit|জমা", RegexOption.IGNORE_CASE) to "Received",
        Regex("debited|withdraw", RegexOption.IGNORE_CASE) to "Withdrawal",
    )

/** The kind of money text ("Cash In"), read from its words, or null. */
fun moneyKind(body: String): String? = moneyKinds.firstOrNull { (pattern, _) -> pattern.containsMatchIn(normalizeDigits(body)) }?.second

/** This calendar month's money in and out, in poisha. */
fun monthTotals(
    list: List<SmartMessage>,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Pair<Long, Long> {
    val month = Instant.ofEpochMilli(now).atZone(zone).let { it.year to it.monthValue }
    val inMonth = list.filter { Instant.ofEpochMilli(it.message.date).atZone(zone).let { d -> d.year to d.monthValue } == month }

    fun total(direction: MoneyDirection) = inMonth.filter { it.meta.direction == direction.name }.sumOf { it.meta.amountMinor ?: 0 }
    return total(MoneyDirection.In) to total(MoneyDirection.Out)
}

/** A payment as lists show it: "+৳2,500", "−৳1,820", "৳500" when the text doesn't say which way; empty without an amount. */
fun signedTaka(
    amountMinor: Long?,
    direction: String?,
): String =
    amountMinor
        ?.let {
            val sign =
                when (direction) {
                    MoneyDirection.In.name -> "+"
                    MoneyDirection.Out.name -> "−"
                    else -> ""
                }
            sign + taka(it)
        }
        .orEmpty()
