package io.github.saif64.bubble.screen

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** The words of a text field. The field tells each change ([typed]); setting [text] puts other words in the field. */
class Typed(
    text: String = "",
) {
    /** [version] goes up with words the field doesn't have yet. */
    data class Words(
        val text: String,
        val version: Int,
    )

    private val state = MutableStateFlow(Words(text, 1))
    val words: StateFlow<Words> = state

    var text: String
        get() = state.value.text
        set(value) = state.update { Words(value, it.version + 1) }

    fun typed(text: String) = state.update { it.copy(text = text) }
}
