package com.aoclinic.domain.pricing

object ExtractionPricing {
    fun priceKeyFor(extractionType: String): String? {
        return when {
            extractionType.equals("SURGICAL", true) -> "SURGICAL"
            extractionType.equals("SIMPLE", true) -> "DEFAULT"
            else -> null
        }
    }

    fun resolveCost(priceKey: String?, variantPrice: Double?, override: Double?): Double {
        return override ?: variantPrice ?: 0.0
    }
}
