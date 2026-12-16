package com.aoclinic.data.repo

import com.aoclinic.data.db.ClinicDiagnosisCatalogDao
import com.aoclinic.data.db.ClinicDiagnosisCatalogEntity
import com.aoclinic.data.db.DiagnosisProcedureLinkDao
import com.aoclinic.data.db.ToothDiagnosisDao
import com.aoclinic.data.db.ToothDiagnosisEntity
import com.aoclinic.domain.ProcedureType
import com.aoclinic.system.SyncManager
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DiagnosisRepository @Inject constructor(
    private val catalogDao: ClinicDiagnosisCatalogDao,
    private val toothDiagnosisDao: ToothDiagnosisDao,
    private val linkDao: DiagnosisProcedureLinkDao,
    private val syncManager: SyncManager? = null
) {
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

        for (name in toAdd) {
            val entity = ToothDiagnosisEntity(
                id = UUID.randomUUID().toString(),
                clinicId = clinicId,
                patientId = patientId,
                toothNumber = toothNumber,
                diagnosisName = name
            )
            toothDiagnosisDao.upsert(entity)
            runCatching { syncManager?.pushToothDiagnosis(entity) }

            catalogDao.incrementUsage(clinicId, name)
            catalogDao.getByIdOnce("${clinicId}_${name.lowercase().replace(" ", "_")}")?.let { cat ->
                runCatching { syncManager?.pushClinicDiagnosisCatalog(cat) }
            }

            linkDao.recordLink(clinicId, name, procedure.name)
            linkDao.getByIdOnce("${clinicId}_${name.lowercase().replace(" ", "_")}_${procedure.name.lowercase()}")?.let { link ->
                runCatching { syncManager?.pushDiagnosisProcedureLink(link) }
            }
        }
    }

    suspend fun addToCatalog(clinicId: String, name: String) {
        val entity = ClinicDiagnosisCatalogEntity(
            id = UUID.randomUUID().toString(),
            clinicId = clinicId,
            name = name,
            category = "Other",
            isSeeded = false
        )
        catalogDao.upsert(entity)
        runCatching { syncManager?.pushClinicDiagnosisCatalog(entity) }
    }
}
