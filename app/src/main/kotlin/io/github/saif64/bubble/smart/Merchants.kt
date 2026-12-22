package io.github.saif64.bubble.smart

/**
 * Shop names as people say them (v2.7): banks write "FOODPANDA BANGLADESH" and "AMANA FUNVILLE LTD DHAKA", the
 * receipts say "Foodpanda" and "Amana Funville". A number is masked as [maskParty] does.
 */
object Merchants {
    /** Words a bank adds after the name: the country, the city, the kind of company. */
    private val tail =
        setOf(
            "BANGLADESH",
            "BD",
            "BGD",
            "LTD",
            "LIMITED",
            "PLC",
            "PVT",
            "PRIVATE",
            "INC",
            "CO",
            "COM",
            "DHAKA",
            "DHK",
            "CTG",
            "CHATTOGRAM",
            "CHITTAGONG",
            "SYLHET",
            "KHULNA",
            "RAJSHAHI",
            "GAZIPUR",
            "SAVAR",
        )

    /** Short words in capitals are names in their own right: KFC, BFC, DBBL. */
    private const val ACRONYM = 3

    fun tidy(party: String): String {
        val trimmed = party.trim()
        if (trimmed.firstOrNull()?.let { it.isDigit() || it == '+' } == true) return maskParty(trimmed)
        val words = trimmed.split(' ').filter(String::isNotEmpty).toMutableList()
        while (words.size > 1 && words.last().trimEnd('.', ',').uppercase() in tail) words.removeAt(words.lastIndex)
        // Only a name written all in capitals is changed; "bKash" and "Shwapno" stay as their senders spell them.
        if (trimmed.any(Char::isLowerCase)) return words.joinToString(" ")
        return words.joinToString(" ") { w ->
            if (w.count(Char::isLetter) <= ACRONYM) w else w.lowercase().replaceFirstChar(Char::titlecase)
        }
    }
}
