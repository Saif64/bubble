package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Test

class MerchantsTest {
    @Test fun countryDropped_andCapitalsCalmed() = assertEquals("Foodpanda", Merchants.tidy("FOODPANDA BANGLADESH"))

    @Test fun companyAndCityDropped() = assertEquals("Amana Funville", Merchants.tidy("AMANA FUNVILLE LTD DHAKA"))

    @Test fun shortNamesStayInCapitals() = assertEquals("KFC", Merchants.tidy("KFC"))

    @Test fun aNameWrittenNormally_staysAsItIs() = assertEquals("Shwapno", Merchants.tidy("Shwapno"))

    @Test fun aNumber_isMasked() = assertEquals("017••••019", Merchants.tidy("01711482019"))
}
