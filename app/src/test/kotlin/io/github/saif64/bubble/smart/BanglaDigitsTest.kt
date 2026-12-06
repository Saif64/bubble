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
}
