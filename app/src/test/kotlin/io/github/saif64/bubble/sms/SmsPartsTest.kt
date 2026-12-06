package io.github.saif64.bubble.sms

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SmsPartsTest {
    @Test fun english_fitsOnePartUpTo160() {
        assertEquals(SmsParts(1, 160, 160), smsParts("a".repeat(160)))
        assertEquals(SmsParts(2, 161, 306), smsParts("a".repeat(161)))
    }

    @Test fun bangla_switchesTo70PerPart() {
        assertEquals(SmsParts(1, 70, 70), smsParts("ক".repeat(70)))
        assertEquals(SmsParts(2, 71, 134), smsParts("ক".repeat(71)))
    }

    @Test fun oneBanglaLetter_makesTheWholeMessageUcs2() = assertEquals(SmsParts(2, 71, 134), smsParts("a".repeat(70) + "ক"))

    @Test fun conjunct_countsEachCodeUnit() = assertEquals(SmsParts(1, 3, 70), smsParts("ক্ষ"))
}
