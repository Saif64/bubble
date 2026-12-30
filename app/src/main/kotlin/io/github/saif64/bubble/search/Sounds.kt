package io.github.saif64.bubble.search

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask
import io.github.saif64.bubble.smart.range

// Bangla words by how they sound (v2.8), so "taka" typed in English letters finds "টাকা", and "bhalo" and "valo" both
// find "ভালো". How a word sounds is in `search.rs`.

/** The Bangla words of [text] as they sound, each behind a mark: what the search index keeps after the text. */
fun soundsIn(text: String): String = ask(Call.Sounds, text) { text() }.orEmpty()

/** The FTS phrase for a Bangla word that sounds like [typed]; null when that isn't a word in English letters. */
fun soundPhrase(typed: String): String? = ask(Call.SoundPhrase, typed) { text() }

/** Where the first Bangla word of [text] is that [soundPhrase] finds for [typed]. */
fun findBySound(
    text: String,
    typed: String,
): IntRange? = ask(Call.FindBySound, text, typed) { range() }
