package com.aoclinic.domain.pricing

object ExtractionPricing {
    fun priceKeyFor(extractionType: String): String? {
        return when {
            extractionType.equals("SURGICAL", true) -> "SURGICAL"
            extractionType.equals("SIMPLE", true) -> "DEFAULT"
            else -> null
        }
    }

    fun variantPrice(priceKey: String?, variants: List<Pair<String, Double>>): Double? {
        if (priceKey == null) return null
        return variants.find { it.first.equals(priceKey, true) }?.second
    }

    fun resolveCost(price: Double?, override: Double?): Double {
        return override ?: price ?: 0.0
    }

    fun snapshotVariantFor(extractionType: String, selectedVariantKey: String?): String {
        return if (extractionType.isNotBlank()) {
            priceKeyFor(extractionType) ?: "DEFAULT"
        } else {
            selectedVariantKey ?: "DEFAULT"
        }
    }
}
