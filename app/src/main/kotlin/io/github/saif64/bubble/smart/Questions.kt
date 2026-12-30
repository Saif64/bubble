package io.github.saif64.bubble.smart

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/** Tells, on the phone, whether a text from a person asks something: "Kobe asba", "আসবে কখন", "Dinner at 8?" (`questions.rs`). */
object Questions {
    fun asks(text: String): Boolean = ask(Call.Question, text) { flag() }
}
