package com.aoclinic.domain

import com.aoclinic.domain.pricing.ExtractionPricing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExtractionPricingTest {

    @Test
    fun testPriceKeyFor() {
        assertEquals("SURGICAL", ExtractionPricing.priceKeyFor("SURGICAL"))
        assertEquals("SURGICAL", ExtractionPricing.priceKeyFor("surgical"))
        assertEquals("DEFAULT", ExtractionPricing.priceKeyFor("SIMPLE"))
        assertEquals("DEFAULT", ExtractionPricing.priceKeyFor("simple"))
        assertNull(ExtractionPricing.priceKeyFor(""))
        assertNull(ExtractionPricing.priceKeyFor("UNKNOWN"))
    }

    @Test
    fun testResolveCost() {
        assertEquals(500.0, ExtractionPricing.resolveCost("SURGICAL", 250.0, 500.0), 0.001)
        assertEquals(250.0, ExtractionPricing.resolveCost("SURGICAL", 250.0, null), 0.001)
        assertEquals(0.0, ExtractionPricing.resolveCost("SURGICAL", null, null), 0.001)
        assertEquals(0.0, ExtractionPricing.resolveCost("SURGICAL", null, null), 0.001)
    }
}
