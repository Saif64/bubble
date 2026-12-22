package io.github.saif64.bubble.smart

import io.github.saif64.bubble.chat.reactionOf

/** Tells, on the phone, whether a text from a person asks something: "Kobe asba", "আসবে কখন", "Dinner at 8?". */
object Questions {
    private val mark = Regex("[?؟？]")
    private val sentenceEnd = Regex("""[?؟？.!।\n]+""")
    private val blank = Regex("""\s+""")

    /** English asks with the first words of a sentence. "When you get home" and "How nice" only look like questions. */
    private const val ENGLISH =
        """^\s*(?:(?:what|where|why|who|how)(?:['’]?s""" +
            """|(?! (?:a|an|the|my|your|i|we|he|she|they|you|it|ever|nice|sweet|cute|lovely|funny|beautiful|cool)(?![a-z])))""" +
            """|when(?:['’]?s|\s*$| (?:is|are|r|will|do|does|did|can|could|should|would|was|were|to)""" +
            """| u(?! (?:get|come|reach|go|are|r)(?![a-z])| (?:free|done|finish|have) .*(?<![a-z])me(?![a-z])))""" +
            """|(?:can|could|will|are|do|did) (?:you|u)|is it)(?![a-z'’])"""

    /** "Parba na" says no, "parba naki" asks. */
    private const val BANGLISH =
        """(?<![a-z])(?:ki|kobe|kothay|kothai|keno|kemon|koto|kokhon|(?:jabe|asbe) naki""" +
            """|(?:(?<!tumi )parba|parben|asba)(?! na(?![a-z])))(?![a-z])"""

    private const val BANGLA =
        """(?<![\u0980-\u09FF])(?:কি|কী|কবে|কোথায়|কেন|কেমন|কত|কখন|নাকি""" +
            """|(?<!তুমি )(?:পারবে|পারবেন|পারবা)(?! না(?![\u0980-\u09FF])))(?![\u0980-\u09FF])"""

    private val question = Regex(eitherSpelling("$ENGLISH|$BANGLISH|$BANGLA"), RegexOption.IGNORE_CASE)

    /** Sentences that hold a question word and ask nothing: "jani na kobe", "কী সুন্দর", "jodi parba", "bhalo achi ar ki". */
    private val statement =
        Regex(
            """(?<![a-z])(?:jani ?na|(?:ki|keno) jani|ke jane|jodi|(?:ki|kemon|keno) jeno""" +
                """|(?:ki|koto) (?:sundor|shundor|moja|mojar|bhalo|valo|darun)|ar ki\s*$""" +
                """|janabo|(?:bole|janiye) dibo|bujhi ?na|kemon jani""" +
                """|ki (?:je|ar (?:kor(?:a|ar|bo)|bolbo|jani))|koto (?:din por(?!.*b(?:a|e|o|en)(?![a-z]))|kichu))(?![a-z])""" +
                """|(?<![\u0980-\u09FF])(?:জানি ?না|(?:কি|কী|কেন) জানি|কে জানে|যদি|(?:কি|কী|কেমন|কেন) যেন""" +
                """|(?:কি|কী|কত) (?:সুন্দর|মজা|মজার|ভালো|দারুণ)|আর কি\s*$""" +
                """|জানাবো?|বুঝি ?না|কেমন জানি""" +
                """|(?:কি|কী) (?:যে|আর (?:কর(?:া|ার|বো?)|বলবো?|জানি))""" +
                """|কত (?:দিন পর(?!.*(?:বে|বেন|বা|বো?)(?![\u0980-\u09FF]))|কিছু)|(?:সে|ও|উনি|তারা) নাকি)(?![\u0980-\u09FF])""",
            RegexOption.IGNORE_CASE,
        )

    fun asks(text: String): Boolean {
        if (reactionOf(text) != null) return false
        // A link can hold a "?" of its own. It still counts as one word.
        val plain =
            linksIn(text)
                .filter { it.kind == TextLink.Kind.Web }
                .foldRight(text) { link, rest -> rest.replaceRange(link.range, "link") }
        // "Ok?" alone needs no answer.
        if (mark.containsMatchIn(plain) && plain.split(blank).count { word -> word.any(Char::isLetterOrDigit) } > 1) return true
        return plain.split(sentenceEnd).any { question.containsMatchIn(it) && !statement.containsMatchIn(it) }
    }
}
