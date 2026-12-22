package io.github.saif64.bubble.search

/**
 * Bangla words by how they sound (v2.8), so "taka" typed in English letters finds "টাকা", and "bhalo" and "valo" both
 * find "ভালো". Banglish has no fixed spelling, so what people write either way or leave out isn't kept: s or sh, v or
 * bh, double letters, and any "o" but a word's first, which Bangla mostly doesn't write either.
 */
private val banglaSounds: Map<Char, String> =
    listOf(
        // kh, gh, th and dh are one letter each: "tak" must not begin to match "থাক".
        "k" to "ক",
        "x" to "খ",
        "g" to "গ",
        "ɣ" to "ঘ",
        "ng" to "ঙং",
        "c" to "চছ",
        "j" to "জঝয",
        "n" to "ঞণন",
        "t" to "টতৎ",
        "θ" to "ঠথ",
        "d" to "ডদ",
        "ð" to "ঢধ",
        "p" to "প",
        "f" to "ফ",
        "b" to "ব",
        "v" to "ভ",
        "m" to "ম",
        // The letters with a dot (ড়, ঢ়, য়), written as one character here.
        "r" to "র\u09DC\u09DD",
        "l" to "ল",
        "s" to "শষস",
        "h" to "হ",
        "a" to "আা",
        "i" to "ইঈিী\u09DF",
        "u" to "উঊুূ",
        "ri" to "ঋৃ",
        "e" to "এে",
        "oi" to "ঐৈ",
        "o" to "অওো",
        "ou" to "ঔৌ",
    ).flatMap { (sound, letters) -> letters.map { it to sound } }.toMap()

private val latinSounds =
    mapOf(
        "kh" to "x",
        "gh" to "ɣ",
        "th" to "θ",
        "dh" to "ð",
        "chh" to "c",
        "ch" to "c",
        "sh" to "s",
        "jh" to "j",
        "zh" to "j",
        "z" to "j",
        "bh" to "v",
        "vh" to "v",
        "ph" to "f",
        "rh" to "r",
        "ee" to "i",
        "oo" to "u",
        "y" to "i",
        "q" to "k",
        "x" to "ks",
    )

private val latinLetters = Regex(latinSounds.keys.sortedByDescending { it.length }.joinToString("|"))

/** Written but not heard: the y of "gyan" and the w of "bishwas". A w is heard only before a vowel. */
private val silentLatin = Regex("(?<=[b-df-hj-np-tvxz])[yw](?=[aeiou])|w(?![aeiou])")

/** The w heard in "পাওয়া" and "দোয়া", whichever way Banglish writes it: pawa, paoa, paowa, dua, doa, doya. */
private val glide = Regex("[ou][iw]?(?=a)")

/** Bangla letters and signs, without digits and ৳. */
private val banglaWord = Regex("[\u0981-\u09E3\u200C\u200D]+")
private val latinWord = Regex("[a-z]+")

/** Marks a sound in the search index. No text has this letter, so "ɓcar" (চার) is never taken for "car". */
private const val MARK = 'ɓ'

/** From this many sounds a word may go on: "taka" finds "টাকার". Shorter ones begin too many other words. */
private const val PREFIX_FROM = 3

/** The Bangla words of [text] as they sound, each behind [MARK]: what the search index keeps after the text. */
fun soundsIn(text: String): String =
    banglaWord
        .findAll(text)
        .map { banglaSound(it.value) }
        // One sound is too little to find anything by.
        .filter { it.length > 1 }
        .distinct()
        .joinToString("") { " $MARK$it" }

/** The FTS phrase for a Bangla word that sounds like [typed]; null when that isn't a word in English letters. */
fun soundPhrase(typed: String): String? = latinSound(typed)?.let { "\"$MARK$it" + if (it.length >= PREFIX_FROM) "*\"" else "\"" }

/** Where the first Bangla word of [text] is that [soundPhrase] finds for [typed]. */
fun findBySound(
    text: String,
    typed: String,
): IntRange? {
    val sound = latinSound(typed) ?: return null
    return banglaWord
        .findAll(text)
        .find { banglaSound(it.value).let { s -> if (sound.length >= PREFIX_FROM) s.startsWith(sound) else s == sound } }
        ?.range
}

internal fun banglaSound(word: String): String {
    val letters =
        word
            // Phones write these as one character or as two.
            .replace("\u09A1\u09BC", "\u09DC")
            .replace("\u09A2\u09BC", "\u09DD")
            .replace("\u09AF\u09BC", "\u09DF")
            .replace("\u09C7\u09BE", "\u09CB")
            .replace("\u09C7\u09D7", "\u09CC")
            // Letters that join into another sound, and a second letter that is only written, as in "জন্য".
            .replace("ক্ষ", "খ")
            .replace("জ্ঞ", "গ")
            .replace("অ্য", "")
            .replace("্য", "")
    return squeeze(
        buildString {
            letters.forEachIndexed { i, c ->
                // The second letter of "বিশ্বাস" isn't heard either; after other letters, as in "লম্বা", it is.
                if (c == 'ব' && i > 1 && letters[i - 1] == '্' && letters[i - 2] in "সশজতদধ") return@forEachIndexed
                append(banglaSounds[c].orEmpty())
                // A consonant with no sign after it carries an unwritten "o": it keeps the k and kh of "কখন" two sounds.
                if (c in 'ক'..'হ' && letters.getOrNull(i + 1).let { it == null || it !in 'া'..'্' }) append('o')
            }
        },
    )
}

internal fun latinSound(word: String): String? {
    val letters = word.lowercase().trim { !it.isLetterOrDigit() }
    if (!latinWord.matches(letters)) return null
    // English words, not Banglish: "call" would bring every "চালু", "card" every "চার".
    if (letters.startsWith("ca")) return null
    // The wallets' own spellings: read as they stand, neither would sound like "বিকাশ" or "নগদ".
    val spoken = letters.replace(Regex("^bk"), "bik").replace(Regex("^nagad"), "nogod")
    return squeeze(spoken.replace(silentLatin, "").replace(latinLetters) { latinSounds.getValue(it.value) }).takeIf { it.length > 1 }
}

/**
 * What both scripts leave out once every letter is a sound: any "o" but the first, the second of two like letters
 * ("kkh" is one long kh), and the g of "ব্যাংক", which is the n of bank.
 */
private fun squeeze(sounds: String): String {
    val spoken = sounds.replace(glide, "w")
    return buildString {
        spoken.forEachIndexed { i, c ->
            val next = spoken.getOrNull(i + 1)
            val silent =
                when (c) {
                    'o' -> i > 0
                    'k' -> next == 'x'
                    'g' -> next == 'ɣ' || (endsWith('n') && (next == 'k' || next == 'x'))
                    't' -> next == 'θ'
                    'd' -> next == 'ð'
                    else -> false
                }
            if (!silent && lastOrNull() != c) append(c)
        }
    }
}
