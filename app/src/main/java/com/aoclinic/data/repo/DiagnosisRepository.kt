package com.aoclinic.data.repo

import com.aoclinic.data.db.ClinicDiagnosisCatalogDao
import com.aoclinic.data.db.ClinicDiagnosisCatalogEntity
import com.aoclinic.data.db.DiagnosisProcedureLinkDao
import com.aoclinic.data.db.PendingPushDao
import com.aoclinic.data.db.PendingPushEntity
import com.aoclinic.data.db.ToothDiagnosisDao
import com.aoclinic.data.db.ToothDiagnosisEntity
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
    private val pendingPushDao: PendingPushDao? = null
) {
    private suspend fun insertPending(entity: PendingPushEntity) {
        pendingPushDao?.insert(entity)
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
        procedure: ProcedureType
    ) {
        val existing = toothDiagnosisDao.getPatientDiagnosesOnce(clinicId, patientId)
            .filter { it.toothNumber == toothNumber && !it.isDeleted }
        val existingNames = existing.map { it.diagnosisName }.toSet()
        val targetNames = names.filter { it.isNotBlank() }.toSet()

        val toAdd = targetNames - existingNames
        val toRemove = existingNames - targetNames

        for (name in toRemove) {
            toothDiagnosisDao.deleteByToothAndName(clinicId, patientId, toothNumber, name)
        }

        val now = System.currentTimeMillis()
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
            catalogDao.getByIdOnce("${clinicId}_${name.lowercase().replace(" ", "_")}")?.let { cat ->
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
            }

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

    suspend fun addToCatalog(clinicId: String, name: String) {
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
}
