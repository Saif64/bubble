package io.github.saif64.bubble.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarriersTest {
    @Test fun prefixes_mapToOperators() {
        assertEquals("GP", carrierOf("01711000000"))
        assertEquals("GP", carrierOf("01311000000"))
        assertEquals("Robi", carrierOf("01811000000"))
        assertEquals("Airtel", carrierOf("01611000000"))
        assertEquals("Banglalink", carrierOf("01911000000"))
        assertEquals("Banglalink", carrierOf("01411000000"))
        assertEquals("Teletalk", carrierOf("01511000000"))
    }

    @Test fun countryCodeAndSpacing_areIgnored() {
        assertEquals("GP", carrierOf("+880 1711-000000"))
        assertEquals("Robi", carrierOf("8801811000000"))
    }

    @Test fun shortCodesAndForeignNumbers_haveNone() {
        assertNull(carrierOf("16216"))
        assertNull(carrierOf("bKash"))
        assertNull(carrierOf("+447700900123"))
        assertNull(carrierOf("01211000000"))
    }
}
