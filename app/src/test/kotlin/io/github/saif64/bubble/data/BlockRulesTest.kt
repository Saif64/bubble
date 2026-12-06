package io.github.saif64.bubble.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockRulesTest {
    private val number = BlockRule(1, BlockType.Number, "01711000456")
    private val word = BlockRule(2, BlockType.Word, "লটারি")
    private val sender = BlockRule(3, BlockType.Number, "PromoBD")

    @Test fun number_matchesHoweverItIsWritten() {
        assertTrue(isBlocked(listOf(number), "+8801711000456", "hi"))
        assertTrue(isBlocked(listOf(number), "+880 1711-000456", "hi"))
        assertFalse(isBlocked(listOf(number), "01711000457", "hi"))
    }

    @Test fun senderIds_matchIgnoringCase() {
        assertTrue(isBlocked(listOf(sender), "PROMOBD", "hi"))
        assertFalse(isBlocked(listOf(sender), "bKash", "hi"))
    }

    @Test fun banglaWord_matchesInsideText() {
        assertTrue(isBlocked(listOf(word), "01811000000", "আপনি লটারি জিতেছেন!"))
        assertFalse(isBlocked(listOf(word), "01811000000", "আপনার কোড ৪৮২৯১৩"))
    }

    @Test fun englishWord_ignoresCase() = assertTrue(isBlocked(listOf(BlockRule(4, BlockType.Word, "loan")), "x", "Instant LOAN approved"))

    @Test fun blankWord_blocksNothing() = assertFalse(isBlocked(listOf(BlockRule(5, BlockType.Word, " ")), "x", "anything"))
}
