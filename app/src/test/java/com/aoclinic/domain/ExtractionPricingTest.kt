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
    fun testVariantPrice() {
        val variants = listOf("DEFAULT" to 400.0)
        assertNull(ExtractionPricing.variantPrice("SURGICAL", variants))
        assertEquals(400.0, ExtractionPricing.variantPrice("DEFAULT", variants) ?: 0.0, 0.001)

        val variantsWithSurgical = listOf("DEFAULT" to 400.0, "SURGICAL" to 650.0)
        assertEquals(650.0, ExtractionPricing.variantPrice("SURGICAL", variantsWithSurgical) ?: 0.0, 0.001)
    }

    @Test
    fun testResolveCost() {
        // override 500 with a price of 250 gives 500
        assertEquals(500.0, ExtractionPricing.resolveCost(250.0, 500.0), 0.001)
        // price 250 with no override gives 250
        assertEquals(250.0, ExtractionPricing.resolveCost(250.0, null), 0.001)
        // both null gives 0.0
        assertEquals(0.0, ExtractionPricing.resolveCost(null, null), 0.001)
    }
}
