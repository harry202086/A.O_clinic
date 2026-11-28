package com.aoclinic.data.repo

import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CanonicalClinicalRepository @Inject constructor(
    private val dao: CanonicalClinicalProcedureDao
) {

    private fun validateClinicId(clinicId: String) {
        require(clinicId.isNotBlank()) { "Authorized clinicId must not be blank for tenant isolation" }
    }

    suspend fun createProcedure(
        clinicId: String,
        id: String,
        patientId: String,
        procedureType: CanonicalProcedureType,
        specialty: SpecialtyType,
        sites: List<ProcedureSite>,
        lifecycle: CanonicalClinicalLifecycle = CanonicalClinicalLifecycle.ACTIVE,
        createdAt: Long = System.currentTimeMillis()
    ): CanonicalClinicalProcedure {
        validateClinicId(clinicId)
        val sitesJson = Json.encodeToString(sites)
        val entity = CanonicalClinicalProcedureEntity(
            id = id,
            clinicId = clinicId,
            patientId = patientId,
            procedureType = procedureType,
            specialty = specialty,
            lifecycle = lifecycle,
            sitesJson = sitesJson,
            createdAt = createdAt,
            updatedAt = createdAt,
            legacyVisitId = null
        )
        dao.upsertProcedure(entity)
        return CanonicalClinicalProcedure(
            id = id,
            patientId = patientId,
            procedureType = procedureType,
            specialty = specialty,
            sites = sites,
            lifecycle = lifecycle,
            sessions = emptyList(),
            createdAt = createdAt,
            updatedAt = createdAt
        )
    }

    suspend fun markProcedureDone(clinicId: String, id: String): Boolean {
        validateClinicId(clinicId)
        val entity = dao.getProcedureByIdOnce(clinicId, id) ?: return false
        val updated = entity.copy(
            lifecycle = CanonicalClinicalLifecycle.DONE,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertProcedure(updated)
        return true
    }

    suspend fun deleteProcedure(clinicId: String, id: String) {
        validateClinicId(clinicId)
        val entity = dao.getProcedureByIdOnce(clinicId, id) ?: return
        val updated = entity.copy(
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertProcedure(updated)
    }

    suspend fun getProcedure(clinicId: String, id: String): CanonicalClinicalProcedure? {
        validateClinicId(clinicId)
        val entity = dao.getProcedureByIdOnce(clinicId, id) ?: return null
        val sessions = dao.getSessionsForProcedureOnce(clinicId, id).map { mapSessionToDomain(it) }
        val sites = try { Json.decodeFromString<List<ProcedureSite>>(entity.sitesJson) } catch (_: Exception) { emptyList() }
        return CanonicalClinicalProcedure(
            id = entity.id,
            patientId = entity.patientId,
            procedureType = entity.procedureType,
            specialty = entity.specialty,
            sites = sites,
            lifecycle = entity.lifecycle,
            sessions = sessions,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt
        )
    }

    suspend fun getProceduresForPatient(clinicId: String, patientId: String): List<CanonicalClinicalProcedure> {
        validateClinicId(clinicId)
        val entities = dao.getProceduresForPatientOnce(clinicId, patientId)
        return entities.map { entity ->
            val sessions = dao.getSessionsForProcedureOnce(clinicId, entity.id).map { mapSessionToDomain(it) }
            val sites = try { Json.decodeFromString<List<ProcedureSite>>(entity.sitesJson) } catch (_: Exception) { emptyList() }
            CanonicalClinicalProcedure(
                id = entity.id,
                patientId = entity.patientId,
                procedureType = entity.procedureType,
                specialty = entity.specialty,
                sites = sites,
                lifecycle = entity.lifecycle,
                sessions = sessions,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt
            )
        }
    }

    suspend fun addTreatmentSession(
        clinicId: String,
        sessionId: String,
        procedureId: String,
        sequence: Int,
        purpose: SessionPurpose,
        timestamp: Long = System.currentTimeMillis(),
        notes: String = "",
        payload: SpecializedSessionPayload = SpecializedSessionPayload.DefaultSessionData
    ): TreatmentSessionDomain {
        validateClinicId(clinicId)
        // Verify procedure ownership boundary
        dao.getProcedureByIdOnce(clinicId, procedureId) ?: throw IllegalStateException("Procedure $procedureId not found in authorized clinic $clinicId")

        val payloadJson = Json.encodeToString(payload)
        val entity = CanonicalTreatmentSessionEntity(
            id = sessionId,
            clinicId = clinicId,
            procedureId = procedureId,
            sequence = sequence,
            purpose = purpose,
            timestamp = timestamp,
            notes = notes,
            payloadJson = payloadJson
        )
        dao.upsertSession(entity)
        return TreatmentSessionDomain(
            id = sessionId,
            procedureId = procedureId,
            sequence = sequence,
            purpose = purpose,
            timestamp = timestamp,
            notes = notes,
            payload = payload
        )
    }

    suspend fun recordFinding(
        clinicId: String,
        id: String,
        patientId: String,
        site: ProcedureSite,
        findingType: FindingType,
        description: String,
        timestamp: Long = System.currentTimeMillis()
    ) {
        validateClinicId(clinicId)
        val siteJson = Json.encodeToString(site)
        val entity = CanonicalClinicalFindingEntity(
            id = id,
            clinicId = clinicId,
            patientId = patientId,
            siteJson = siteJson,
            findingType = findingType,
            description = description,
            timestamp = timestamp
        )
        dao.upsertFinding(entity)
    }

    suspend fun getFindingsForPatient(clinicId: String, patientId: String): List<CanonicalClinicalFindingEntity> {
        validateClinicId(clinicId)
        return dao.getFindingsForPatientOnce(clinicId, patientId)
    }

    fun getFindingsForPatientFlow(clinicId: String, patientId: String): Flow<List<CanonicalClinicalFindingEntity>> {
        validateClinicId(clinicId)
        return dao.getFindingsForPatientFlow(clinicId, patientId)
    }

    suspend fun recordToothState(
        clinicId: String,
        id: String,
        patientId: String,
        toothNumber: Int,
        status: ToothStateStatus,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        validateClinicId(clinicId)
        val entity = CanonicalToothStateEntity(
            id = id,
            clinicId = clinicId,
            patientId = patientId,
            toothNumber = toothNumber,
            status = status,
            updatedAt = updatedAt
        )
        dao.upsertToothState(entity)
    }

    suspend fun getToothStatesForPatient(clinicId: String, patientId: String): List<CanonicalToothStateEntity> {
        validateClinicId(clinicId)
        return dao.getToothStatesForPatientOnce(clinicId, patientId)
    }

    fun getToothStatesForPatientFlow(clinicId: String, patientId: String): Flow<List<CanonicalToothStateEntity>> {
        validateClinicId(clinicId)
        return dao.getToothStatesForPatientFlow(clinicId, patientId)
    }

    suspend fun recordAdministrativeArtifact(
        clinicId: String,
        id: String,
        patientId: String,
        type: AdministrativeArtifactType,
        content: String,
        timestamp: Long = System.currentTimeMillis()
    ) {
        validateClinicId(clinicId)
        val entity = CanonicalAdministrativeArtifactEntity(
            id = id,
            clinicId = clinicId,
            patientId = patientId,
            type = type,
            content = content,
            timestamp = timestamp
        )
        dao.upsertArtifact(entity)
    }

    suspend fun getArtifactsForPatient(clinicId: String, patientId: String): List<CanonicalAdministrativeArtifactEntity> {
        validateClinicId(clinicId)
        return dao.getArtifactsForPatientOnce(clinicId, patientId)
    }

    private fun mapSessionToDomain(entity: CanonicalTreatmentSessionEntity): TreatmentSessionDomain {
        val payload = try {
            Json.decodeFromString<SpecializedSessionPayload>(entity.payloadJson)
        } catch (_: Exception) {
            SpecializedSessionPayload.DefaultSessionData
        }
        return TreatmentSessionDomain(
            id = entity.id,
            procedureId = entity.procedureId,
            sequence = entity.sequence,
            purpose = entity.purpose,
            timestamp = entity.timestamp,
            notes = entity.notes,
            payload = payload
        )
    }
}
