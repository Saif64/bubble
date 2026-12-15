package io.github.saif64.bubble.smart

/** Smart inbox categories the classifier assigns. Overrides and block rules are applied by the caller first (spec §10). */
enum class SmartCategory { People, Codes, Money, Deliveries, Bills, Updates, Promos, Unknown }

/** Whether a money SMS says money came in or went out. */
enum class MoneyDirection { In, Out }

/**
 * What [SmartClassifier] found in one SMS.
 *
 * @property code the one-time code as ASCII digits, set only for [SmartCategory.Codes].
 * @property amountMinor the main amount in poisha (1 Tk = 100), set only for [SmartCategory.Money] when it could be read.
 * @property direction set only for [SmartCategory.Money] when the text says which way the money went.
 */
data class SmartResult(
    val category: SmartCategory,
    val code: String? = null,
    val amountMinor: Long? = null,
    val direction: MoneyDirection? = null,
)
