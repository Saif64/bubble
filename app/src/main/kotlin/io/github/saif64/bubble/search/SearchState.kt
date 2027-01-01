package io.github.saif64.bubble.search

/** One search result: a chat whose name or number matches, or a message whose text does ([match] in [text]). */
data class SearchHit(
    val threadId: Long,
    val key: String,
    val title: String,
    val time: String,
    val text: String,
    val match: IntRange? = null,
    val photoUri: String? = null,
)

data class SearchUiState(
    val chats: List<SearchHit> = emptyList(),
    val messages: List<SearchHit> = emptyList(),
    /** What was searched for; blank before typing. */
    val searched: String = "",
)
