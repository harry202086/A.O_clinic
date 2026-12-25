package com.aoclinic.domain.pricing

import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType

object MissingPricePrompt {
    fun hasPricedVariant(variants: List<Pair<String, Double>>, priceKey: String?): Boolean =
        priceKey != null && variants.any { it.first.equals(priceKey, true) && it.second > 0.0 }

    fun shouldAsk(hasPricedVariant: Boolean, savedCost: Double?, override: Double?, selectionChosen: Boolean): Boolean =
        selectionChosen && !hasPricedVariant && (savedCost ?: 0.0) <= 0.0 && (override ?: 0.0) <= 0.0

    fun procedureTypeFor(contextType: ProcedureType?, details: ProcedureDetails): ProcedureType? =
        contextType ?: when (details) {
            is ProcedureDetails.ExtractionDetails -> ProcedureType.EXTRACTION
            is ProcedureDetails.FillingDetails -> ProcedureType.FILLING
            is ProcedureDetails.FluorideDetails -> ProcedureType.FLUORIDE
            is ProcedureDetails.SealantDetails -> ProcedureType.SEALANT
            is ProcedureDetails.PedoVisitDetails -> ProcedureType.PEDO_GEN
            else -> null
        }

    fun priceListRow(
        clinicId: String,
        type: ProcedureType,
        priceKey: String,
        label: String,
        price: Double,
        existing: PriceListEntity?
    ): PriceListEntity =
        if (existing != null) {
            existing.copy(
                price = price,
                label = label.ifBlank { existing.label },
                updatedAt = System.currentTimeMillis()
            )
        } else {
            PriceListEntity(
                clinicId = clinicId,
                procedureType = type,
                variant = priceKey,
                label = label,
                price = price
            )
        }

    suspend fun writeDefaultPrice(write: suspend () -> Unit): Boolean =
        try {
            write()
            true
        } catch (_: Exception) {
            false
        }
}
