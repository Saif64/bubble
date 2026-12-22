package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class BanglaDigitsTest {
    @Test fun mapsEveryBanglaDigit() = assertEquals("0123456789", normalizeDigits("০১২৩৪৫৬৭৮৯"))

    @Test fun keepsTextAndLength() = assertEquals("কোড 42 ক্ষ", normalizeDigits("কোড ৪2 ক্ষ"))

    @Test fun returnsSameStringWithoutBanglaDigits() {
        val text = "OTP 1234"
        assertSame(text, normalizeDigits(text))
    }

    @Test fun readersTakeEitherSpellingOfYaAndRa() {
        // The same words as phones and banks write them: a letter and a dot, or one character.
        fun single(text: String) = text.replace("\u09AF\u09BC", "\u09DF").replace("\u09A1\u09BC", "\u09DC")
        val received = "আপনি 500 টাকা পেয়েছেন"
        val offer = "ঈদে বিশেষ ছাড়"
        listOf(received, single(received)).forEach { assertEquals(MoneyDirection.In, MoneyParser.parse(it).direction) }
        listOf(offer, single(offer)).forEach {
            assertEquals(SmartCategory.Promos, SmartClassifier.classify("Aarong", it, isKnownContact = false, hasOutgoing = false).category)
        }
    }
}
