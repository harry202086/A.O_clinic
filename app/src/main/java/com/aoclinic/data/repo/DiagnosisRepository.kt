package com.aoclinic.data.repo

import androidx.room.withTransaction
import com.aoclinic.data.db.*
import com.aoclinic.domain.ProcedureType
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DiagnosisRepository @Inject constructor(
    private val catalogDao: ClinicDiagnosisCatalogDao,
    private val toothDiagnosisDao: ToothDiagnosisDao,
    private val linkDao: DiagnosisProcedureLinkDao,
    private val pendingPushDao: PendingPushDao? = null,
    private val db: AppDatabase? = null
) {
    private suspend fun insertPending(entity: PendingPushEntity) {
        pendingPushDao?.insert(entity)
    }

    private suspend fun <T> runInTx(block: suspend () -> T): T {
        return if (db != null) {
            db.withTransaction(block)
        } else {
            block()
        }
    }

    fun observeCatalog(clinicId: String): Flow<List<ClinicDiagnosisCatalogEntity>> =
        catalogDao.observeCatalog(clinicId)

    fun observeToothDiagnoses(clinicId: String, patientId: String, toothNumber: Int): Flow<List<ToothDiagnosisEntity>> =
        toothDiagnosisDao.observeToothDiagnoses(clinicId, patientId, toothNumber)

    suspend fun getBestSuggestedProcedure(clinicId: String, diagnosisNames: Set<String>): ProcedureType? {
        if (diagnosisNames.isEmpty()) return null
        val bestLink = linkDao.getBestLinkForDiagnoses(clinicId, diagnosisNames.toList()) ?: return null
        return runCatching { ProcedureType.valueOf(bestLink.procedureType) }.getOrNull()
    }

    suspend fun saveDiagnosis(
        clinicId: String,
        patientId: String,
        toothNumber: Int,
        diagnosisName: String,
        procedure: ProcedureType
    ) {
        setDiagnoses(
            clinicId = clinicId,
            patientId = patientId,
            toothNumber = toothNumber,
            names = if (diagnosisName.isBlank()) emptyList() else listOf(diagnosisName),
            procedure = procedure
        )
    }

    suspend fun setDiagnoses(
        clinicId: String,
        patientId: String,
        toothNumber: Int,
        names: List<String>,
        procedure: ProcedureType? = null
    ) = runInTx {
        val existing = toothDiagnosisDao.getPatientDiagnosesOnce(clinicId, patientId)
            .filter { it.toothNumber == toothNumber && !it.isDeleted }
        val existingNames = existing.map { it.diagnosisName }.toSet()
        val targetNames = names.filter { it.isNotBlank() }.toSet()

        val toAdd = targetNames - existingNames
        val toRemove = existingNames - targetNames

        val now = System.currentTimeMillis()

        for (name in toRemove) {
            existing.find { it.diagnosisName == name }?.let { target ->
                val deletedEntity = target.copy(isDeleted = true, updatedAt = now)
                toothDiagnosisDao.upsert(deletedEntity)
                insertPending(
                    PendingPushEntity(
                        id = deletedEntity.id,
                        collection = "tooth_diagnoses",
                        documentId = deletedEntity.id,
                        clinicId = clinicId,
                        dataJson = "",
                        createdAt = now,
                        isDelete = true
                    )
                )
            }
        }

        for (name in toAdd) {
            val entity = ToothDiagnosisEntity(
                id = UUID.randomUUID().toString(),
                clinicId = clinicId,
                patientId = patientId,
                toothNumber = toothNumber,
                diagnosisName = name,
                updatedAt = now
            )
            toothDiagnosisDao.upsert(entity)
            insertPending(
                PendingPushEntity(
                    id = entity.id,
                    collection = "tooth_diagnoses",
                    documentId = entity.id,
                    clinicId = clinicId,
                    dataJson = "",
                    createdAt = now,
                    isDelete = false
                )
            )

            catalogDao.incrementUsage(clinicId, name)
            var cat = catalogDao.getByNameOnce(clinicId, name)
            if (cat == null) {
                val newId = UUID.randomUUID().toString()
                cat = ClinicDiagnosisCatalogEntity(
                    id = newId,
                    clinicId = clinicId,
                    name = name,
                    category = "Other",
                    isSeeded = false,
                    updatedAt = now
                )
                catalogDao.upsert(cat)
            }
            insertPending(
                PendingPushEntity(
                    id = cat.id,
                    collection = "clinic_diagnosis_catalog",
                    documentId = cat.id,
                    clinicId = clinicId,
                    dataJson = "",
                    createdAt = now,
                    isDelete = false
                )
            )

            if (procedure != null) {
                linkDao.recordLink(clinicId, name, procedure.name)
                linkDao.getByIdOnce("${clinicId}_${name.lowercase().replace(" ", "_")}_${procedure.name.lowercase()}")?.let { link ->
                    insertPending(
                        PendingPushEntity(
                            id = link.id,
                            collection = "diagnosis_procedure_links",
                            documentId = link.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
        }
    }

    suspend fun addToCatalog(clinicId: String, name: String) = runInTx {
        val now = System.currentTimeMillis()
        val entity = ClinicDiagnosisCatalogEntity(
            id = UUID.randomUUID().toString(),
            clinicId = clinicId,
            name = name,
            category = "Other",
            isSeeded = false,
            updatedAt = now
        )
        catalogDao.upsert(entity)
        insertPending(
            PendingPushEntity(
                id = entity.id,
                collection = "clinic_diagnosis_catalog",
                documentId = entity.id,
                clinicId = clinicId,
                dataJson = "",
                createdAt = now,
                isDelete = false
            )
        )
    }

    suspend fun recordPickedLink(clinicId: String, diagnosisName: String, procedureType: ProcedureType) = runInTx {
        val now = System.currentTimeMillis()
        linkDao.recordLink(clinicId, diagnosisName, procedureType.name)
        linkDao.getByIdOnce("${clinicId}_${diagnosisName.lowercase().replace(" ", "_")}_${procedureType.name.lowercase()}")?.let { link ->
            insertPending(
                PendingPushEntity(
                    id = link.id,
                    collection = "diagnosis_procedure_links",
                    documentId = link.id,
                    clinicId = clinicId,
                    dataJson = "",
                    createdAt = now,
                    isDelete = false
                )
            )
        }
        Unit
    }
}
