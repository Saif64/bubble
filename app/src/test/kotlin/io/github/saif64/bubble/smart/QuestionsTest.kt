package io.github.saif64.bubble.smart

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Texts as people in Bangladesh write them, in both scripts. All made up. */
class QuestionsTest {
    private fun asks(vararg texts: String) = texts.forEach { assertTrue(it, Questions.asks(it)) }

    private fun asksNothing(vararg texts: String) = texts.forEach { assertFalse(it, Questions.asks(it)) }

    @Test
    fun aQuestionMark() =
        asks(
            "Dinner at 8?",
            "Tomorrow at the office ？",
            "আজ আসবে?",
            "Eid Mubarak! Ok?",
            "Ei link ta dekhso https://example.com/a?b=1 ?",
        )

    @Test
    fun aQuestionWordWithoutAMark() =
        asks(
            "Kobe",
            "Why??",
            "Bhai kothay",
            "Tumi ki asba na",
            "Kal office e jabe naki",
            "Koto taka lagbe bolo",
            "Kalke ashte parba",
            "I reached home. When are you coming",
            "What's the plan for Friday",
            "Can you call me",
            "can u pick me up",
            "How much is the ticket",
            "তুমি কি আসবে",
            "কবে ফিরবা",
            "কোথায় তুমি",
            "কোথায় তুমি".replace("\u09AF\u09BC", "\u09DF"),
            "চা নাকি কফি",
            "meeting টা কখন",
            "কাল আসতে পারবে",
        )

    @Test
    fun wordsInsideOtherWords() =
        asksNothing(
            "Kiron asbe kalke",
            "Kinte jabo",
            "Whatsapp e msg dilam",
            "কিন্তু আমি আসছি",
            "কিছু লাগবে না",
            "কেনা হয়েছে",
        )

    @Test
    fun statementsThatHoldAQuestionWord() =
        asksNothing(
            "When you get home call me",
            "What a day",
            "How nice of you",
            "Ask him when you can",
            "Jani na kobe asbe",
            "Bhalo achi ar ki",
            "Ki sundor chobi",
            "Jodi parba to janaio",
            "Ami jani tumi parba na",
            "জানি না কবে আসবে",
            "কী সুন্দর ছবি",
            "যদি পারবে জানিও",
            "সে আসতে পারবে না",
            "সে নাকি আসবে",
        )

    @Test
    fun linksReactionsAndOneWord() =
        asksNothing(
            "https://example.com/watch?v=kobe+ki",
            "Dekho example.com/a?b=1",
            "Loved “Kobe asba?”",
            "Questioned “Dinner at 8”",
            "Ok?",
            "Hello??",
            "???",
            "",
        )

    @Test
    fun questionWordsThatAskNothing() =
        asksNothing(
            "When u reach call me",
            "When u free call me",
            "Ki ar korbo, thak",
            "When mom called I was out",
            "Kobe jabo pore janabo",
            "Ki je korbo bujhi na",
            "Koto din por dekha holo",
            "Tumi parba, chinta koro na",
            "তুমি পারবে, চিন্তা করো না",
            "কবে যাব পরে জানাব",
        )

    @Test
    fun whenStillAsks() = asks("When are you free", "When r u free", "when u coming", "When", "Koto bar bolbo")

    @Test
    fun anyMore_andAfterHowLong_ask() =
        asks("Apnar ki ar kichu lagbe", "Tumi ki ar asba na", "Koto din por asba", "আপনার কি আর কিছু লাগবে", "কত দিন পর আসবে")
}
