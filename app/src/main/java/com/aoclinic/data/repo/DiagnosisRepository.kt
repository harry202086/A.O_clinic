package com.aoclinic.data.repo

import com.aoclinic.data.db.ClinicDiagnosisCatalogDao
import com.aoclinic.data.db.ClinicDiagnosisCatalogEntity
import com.aoclinic.data.db.DiagnosisProcedureLinkDao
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
    private val linkDao: DiagnosisProcedureLinkDao
) {
    fun observeCatalog(clinicId: String): Flow<List<ClinicDiagnosisCatalogEntity>> =
        catalogDao.observeCatalog(clinicId)

    fun observeToothDiagnoses(clinicId: String, patientId: String, toothNumber: Int): Flow<List<ToothDiagnosisEntity>> =
        toothDiagnosisDao.observeToothDiagnoses(clinicId, patientId, toothNumber)

    suspend fun suggestedProcedure(clinicId: String, diagnosisName: String): ProcedureType? {
        val typeStr = linkDao.getSuggestedProcedureForDiagnosis(clinicId, diagnosisName)
        if (typeStr == null) return null
        return runCatching { ProcedureType.valueOf(typeStr) }.getOrNull()
    }

    suspend fun saveDiagnosis(
        clinicId: String,
        patientId: String,
        toothNumber: Int,
        diagnosisName: String,
        procedure: ProcedureType
    ) {
        if (diagnosisName.isBlank()) {
            toothDiagnosisDao.deleteToothDiagnoses(clinicId, patientId, toothNumber)
            return
        }
        toothDiagnosisDao.deleteToothDiagnoses(clinicId, patientId, toothNumber)
        val entity = ToothDiagnosisEntity(
            id = UUID.randomUUID().toString(),
            clinicId = clinicId,
            patientId = patientId,
            toothNumber = toothNumber,
            diagnosisName = diagnosisName
        )
        toothDiagnosisDao.upsert(entity)
        catalogDao.incrementUsage(clinicId, diagnosisName)
        linkDao.recordLink(clinicId, diagnosisName, procedure.name)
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
    }
}
