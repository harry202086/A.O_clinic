package com.aoclinic.data.repo

import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.domain.ProcedureType
import kotlinx.coroutines.flow.Flow

interface PriceListRepository {
    fun priceListFlow(clinicId: String): Flow<List<PriceListEntity>>
    fun hiddenPriceListFlow(clinicId: String): Flow<List<PriceListEntity>>
    suspend fun getPriceListOnce(clinicId: String): List<PriceListEntity>
    suspend fun getPriceByIdOnce(id: String): PriceListEntity?
    suspend fun getPricesForProcedure(clinicId: String, type: ProcedureType): List<PriceListEntity>
    suspend fun upsertPrice(item: PriceListEntity)
    suspend fun deletePrice(id: String)
    suspend fun setPriceActive(id: String, active: Boolean)
    suspend fun upsertPriceLocallyOnly(item: PriceListEntity)
    suspend fun deletePriceLocallyOnly(id: String)
    suspend fun getDefaultPrice(clinicId: String, type: ProcedureType, variant: String = "DEFAULT"): Double
    suspend fun seedDefaultPrices(clinicId: String)
    suspend fun seedDiagnoses(clinicId: String)
}
