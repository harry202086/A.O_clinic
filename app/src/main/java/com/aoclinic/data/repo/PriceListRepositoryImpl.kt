package com.aoclinic.data.repo

import android.util.Log
import com.aoclinic.data.db.ClinicDiagnosisCatalogDao
import com.aoclinic.data.db.PendingPushDao
import com.aoclinic.data.db.PendingPushEntity
import com.aoclinic.data.db.PriceListDao
import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.data.db.seedDiagnosesForClinic
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.pricing.PriceVariantCatalog
import com.aoclinic.domain.Piastres
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PriceListRepositoryImpl @Inject constructor(
    private val dao: PriceListDao,
    private val catalogDao: ClinicDiagnosisCatalogDao,
    private val pendingPushDao: PendingPushDao,
    private val syncManagerLazy: dagger.Lazy<com.aoclinic.system.SyncManager>
) : PriceListRepository {

    private val syncManager: com.aoclinic.system.SyncManager get() = syncManagerLazy.get()

    override fun priceListFlow(clinicId: String): Flow<List<PriceListEntity>> =
        dao.priceListFlow(clinicId)

    override suspend fun getPriceListOnce(clinicId: String): List<PriceListEntity> =
        dao.getPriceListOnce(clinicId)

    override suspend fun getPriceByIdOnce(id: String): PriceListEntity? =
        dao.getByIdOnce(id)

    override suspend fun getPricesForProcedure(clinicId: String, type: ProcedureType): List<PriceListEntity> =
        dao.getPricesForProcedure(clinicId, type)

    override suspend fun upsertPrice(item: PriceListEntity) {
        val fixed = item.copy(pricePiastres = Piastres.fromPounds(item.price))
        dao.upsert(fixed)
        pendingPushDao.insert(
            PendingPushEntity(
                id = fixed.id,
                collection = "price_list",
                documentId = fixed.id,
                clinicId = fixed.clinicId,
                dataJson = "",
                createdAt = System.currentTimeMillis(),
                isDelete = false
            )
        )
        try { syncManager.pushPrice(fixed) } catch (_: Exception) {}
    }

    override suspend fun deletePrice(id: String) {
        val item = dao.getByIdOnce(id)
        dao.delete(id)
        if (item != null) {
            pendingPushDao.insert(
                PendingPushEntity(
                    id = id,
                    collection = "price_list",
                    documentId = id,
                    clinicId = item.clinicId,
                    dataJson = "",
                    createdAt = System.currentTimeMillis(),
                    isDelete = true
                )
            )
        }
        try { syncManager.deletePrice(id) } catch (_: Exception) {}
    }

    override suspend fun upsertPriceLocallyOnly(item: PriceListEntity) {
        dao.upsert(item)
    }

    override suspend fun deletePriceLocallyOnly(id: String) {
        dao.delete(id)
    }

    override suspend fun getDefaultPrice(clinicId: String, type: ProcedureType, variant: String): Double {
        val prices = dao.getPricesForProcedure(clinicId, type)
        // 1. البحث عن الـ variant المطلوب
        val specific = prices.find { it.variant == variant }
        if (specific != null) return specific.price
        
        // 2. البحث عن الـ DEFAULT كبديل
        val default = prices.find { it.variant == "DEFAULT" }
        if (default != null) return default.price
        
        // 3. لو مفيش خالص نرجع 0
        return 0.0
    }

    override suspend fun seedDiagnoses(clinicId: String) {
        if (clinicId.isBlank()) return
        try {
            catalogDao.insertCatalog(seedDiagnosesForClinic(clinicId))
        } catch (e: Exception) {
            Log.e("PriceListRepositoryImpl", "Failed to seed diagnoses for clinic $clinicId: ${e.message}", e)
        }
    }

    override suspend fun seedDefaultPrices(clinicId: String) {
        seedDiagnoses(clinicId)
        if (clinicId.isBlank()) return
        val existing = dao.getPriceListOnce(clinicId)
        val existingKeys = existing.map { it.procedureType to it.variant.uppercase() }.toSet()
        val validKeys = mutableSetOf<Pair<ProcedureType, String>>()
        val toCreate = mutableListOf<PriceListEntity>()

        ProcedureType.entries
            .filter {
                it !in listOf(
                    ProcedureType.MISSING, ProcedureType.CARIES, ProcedureType.EXISTING_RESTO,
                    ProcedureType.EXISTING_PROSTHO, ProcedureType.PERIODONTAL_CHART
                )
            }
            .forEach { type ->
                val defs = PriceVariantCatalog.variantsFor(type)
                val keys = defs.map { it.key.uppercase() }.toMutableSet()
                defs.forEach { def ->
                    validKeys.add(type to def.key.uppercase())
                    if ((type to def.key.uppercase()) !in existingKeys) {
                        toCreate.add(
                            PriceListEntity(
                                clinicId = clinicId,
                                procedureType = type,
                                variant = def.key,
                                label = def.labelEn,
                                price = 0.0
                            )
                        )
                    }
                }
                if (PriceVariantCatalog.DEFAULT_KEY !in keys) {
                    validKeys.add(type to PriceVariantCatalog.DEFAULT_KEY)
                    if ((type to PriceVariantCatalog.DEFAULT_KEY) !in existingKeys) {
                        toCreate.add(
                            PriceListEntity(
                                clinicId = clinicId,
                                procedureType = type,
                                variant = PriceVariantCatalog.DEFAULT_KEY,
                                label = "Other",
                                price = 0.0
                            )
                        )
                    }
                }
            }

        toCreate.forEach { upsertPrice(it) }

        existing.filter { (it.procedureType to it.variant.uppercase()) !in validKeys }
            .forEach { upsertPrice(it.copy(isActive = false, updatedAt = System.currentTimeMillis())) }
    }
}
