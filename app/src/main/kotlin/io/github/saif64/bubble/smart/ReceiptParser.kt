package io.github.saif64.bubble.smart

/** What a money SMS says, field by field. A field it doesn't say is null. */
data class Receipt(
    val amountMinor: Long?,
    val direction: MoneyDirection?,
    val feeMinor: Long?,
    val balanceMinor: Long?,
    val trxId: String?,
    /** The other number or the merchant, as written. */
    val party: String?,
)

/** Reads bKash, Nagad, Rocket and bank texts, in English or Bangla, on this phone only. */
object ReceiptParser {
    private const val NUMBER = """([0-9](?:[0-9,]*[0-9])?(?:\.[0-9]+)?)"""
    private const val TAKA = """(?:(?:tk|bdt|taka)\.?|৳)?\s*"""

    private val fee =
        Regex("""(?:(?<![a-z])(?:fee|charge)(?![a-z])|ফি|চার্জ)[\s:.]*(?:is\s*)?$TAKA$NUMBER""", RegexOption.IGNORE_CASE)
    private val balance =
        Regex(
            """(?:(?<![a-z])(?:balance|bal)(?![a-z])|ব্যালেন্স|ব্যালান্স)[\s:.]*(?:is\s*)?$TAKA$NUMBER""",
            RegexOption.IGNORE_CASE,
        )
    private val trx =
        Regex(
            """(?:(?<![a-z])(?:trx ?id|txn ?id|transaction ?id)|ট্রানজেকশন আইডি)[\s:.#-]*([A-Z0-9]{6,20})""",
            RegexOption.IGNORE_CASE,
        )
    private val number =
        Regex("""(?<![a-z])(?:to|from)\s+(?:agent\s+|a/c\s+)?(\+?[0-9][0-9Xx*-]{5,}[0-9])""", RegexOption.IGNORE_CASE)

    // A merchant is written capitalised ("at SHWAPNO"), which keeps "at 9:12" and "at the branch" out.
    private val merchant = Regex("""\bat\s+([A-Z][A-Za-z0-9&'-]*(?:\s+[A-Z][A-Za-z0-9&'-]*){0,3})""")

    fun parse(body: String): Receipt {
        val text = normalizeDigits(body)
        val money = MoneyParser.parse(text)

        fun amount(pattern: Regex) = pattern.find(text)?.let { MoneyParser.toMinor(it.groupValues[1]) }
        return Receipt(
            amountMinor = money.amountMinor,
            direction = money.direction,
            feeMinor = amount(fee),
            balanceMinor = amount(balance),
            trxId = trx.find(text)?.groupValues?.get(1),
            party = number.find(text)?.groupValues?.get(1) ?: merchant.find(text)?.groupValues?.get(1),
        )
    }
}

/** A number as the receipt shows it, "017••••512"; a name is left as it is. */
fun maskParty(party: String): String =
    if (party.firstOrNull()?.let { it.isDigit() || it == '+' } == true && party.length > 7) {
        party.take(3) + "••••" + party.takeLast(3)
    } else {
        party
    }
