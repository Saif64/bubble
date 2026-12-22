package io.github.saif64.bubble.smart

/** A received text that may state a balance. */
data class BalanceText(
    val address: String,
    val body: String,
    val date: Long,
    val threadId: Long,
)

/** One account's last balance, as the newest text that states one gives it (v2.5.1). */
data class Balance(
    /** The sender as it writes itself: "bKash", "DBBL". */
    val sender: String,
    /** The account's last digits, at most four, or null when the text names no account (a wallet's own number). */
    val account: String?,
    val amountMinor: Long,
    /** When that text came in. */
    val date: Long,
    val threadId: Long,
)

/**
 * Reads the last balance of each bank account and wallet from its texts, on this phone only. A text that states no
 * balance is skipped, so an account shows only once a text has told its balance. Only the last four digits of an
 * account number are ever kept.
 */
object Balances {
    private const val NUMBER = """([0-9](?:[0-9,]*[0-9])?(?:\.[0-9]+)?)"""
    private const val TAKA = """(?:(?:tk|bdt|taka)\.?|৳)?\s*"""

    // "Balance Tk 1,234.56", "Avl Bal BDT 12,000.00", "Current balance is Tk 500", "ব্যালেন্স ৳৫০০".
    // "Minimum balance of Tk 500" and "balance transfer" don't match: only a colon, a dot or "is" may come between.
    private val balance =
        Regex(
            """(?:(?<![a-z])(?:balance|bal)(?![a-z])|ব্যালেন্স|ব্যালান্স)[\s:.]*(?:is\s*)?(?:now\s*)?$TAKA$NUMBER""",
            RegexOption.IGNORE_CASE,
        )

    // "A/C 1234***7890", "A/C No: XXXX1234", "Account ending 1234", "Card ending with 1234".
    private val account =
        Regex(
            """(?<![a-z])(?:a/c|acc|acct|account|card)(?![a-z])(?:\s*(?:no|number|ending(?:\s+(?:with|in))?)\.?)?[\s:#.-]*""" +
                """([0-9Xx*•.]*[0-9]{2,})""",
            RegexOption.IGNORE_CASE,
        )

    /** One line per account, newest balance first; texts from senders that aren't banks or wallets are left out. */
    fun read(texts: List<BalanceText>): List<Balance> {
        val seen = HashSet<String>()
        return texts
            .sortedByDescending { it.date }
            .asSequence()
            .filter { Senders.isMoney(it.address) }
            .mapNotNull { t ->
                val text = normalizeDigits(t.body)
                val amount = balance.find(text)?.let { MoneyParser.toMinor(it.groupValues[1]) } ?: return@mapNotNull null
                val last = accountOf(text)
                Balance(nameOf(t.address), last, amount, t.date, t.threadId)
            }.filter { seen.add(Senders.key(it.sender) + "/" + it.account.orEmpty()) }
            .toList()
    }

    /** The last digits of the account a text names, at most four; null when it names none. [text] is digit-normalised. */
    fun accountOf(text: String): String? =
        account
            .find(text)
            ?.groupValues
            ?.get(1)
            ?.let(::lastDigits)
            ?.takeIf(String::isNotEmpty)

    /** The account as it may be shown: its last four digits after two dots, "••7890". */
    fun masked(account: String): String = "••$account"

    /** The wallets' short codes by the names people know them by; any other sender as it writes itself. */
    private fun nameOf(sender: String): String =
        when (Senders.key(sender)) {
            "16247" -> "bKash"
            "16167" -> "Nagad"
            "16216" -> "Rocket"
            else -> sender
        }

    private fun lastDigits(number: String): String = number.takeLastWhile(Char::isDigit).takeLast(4)
}
