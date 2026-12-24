package com.aoclinic.domain.pricing

import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.domain.ProcedureType

object MissingPricePrompt {
    fun shouldAsk(hasPriceForSelection: Boolean, override: Double?, selectionChosen: Boolean): Boolean =
        selectionChosen && !hasPriceForSelection && override == null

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
