package io.github.saif64.bubble.data

import kotlinx.coroutines.flow.Flow

/** The last ten digits identify a Bangladeshi number however it's written (01…, 8801…, +880 1…). */
internal fun numberKey(address: String): String {
    val digits = address.filter(Char::isDigit)
    return if (digits.length >= 10) digits.takeLast(10) else address.trim().lowercase()
}

/** True when [address] or [body] matches any rule. Words match anywhere, ignoring case; Bangla works the same. */
fun isBlocked(
    rules: List<BlockRule>,
    address: String,
    body: String,
): Boolean =
    rules.any { rule ->
        when (rule.type) {
            BlockType.Number -> numberKey(rule.value) == numberKey(address)
            BlockType.Word -> rule.value.isNotBlank() && body.contains(rule.value.trim(), ignoreCase = true)
        }
    }

class BlockRepository(
    private val dao: BlockRuleDao,
) {
    fun rules(): Flow<List<BlockRule>> = dao.observe()

    suspend fun all() = dao.all()

    suspend fun isBlocked(
        address: String,
        body: String,
    ) = isBlocked(dao.all(), address, body)

    suspend fun isNumberBlocked(address: String) = isBlocked(dao.all().filter { it.type == BlockType.Number }, address, "")

    suspend fun block(
        type: BlockType,
        value: String,
    ) = dao.insert(BlockRule(type = type, value = value.trim()))

    /** Removes every number rule matching [address] (a number can be blocked twice in different spellings). */
    suspend fun unblockNumber(address: String) =
        dao.all().filter { it.type == BlockType.Number && isBlocked(listOf(it), address, "") }.forEach { dao.delete(it) }
}
