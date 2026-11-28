package com.aoclinic.data.migration

import androidx.room.withTransaction
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class CanonicalMigrationReport(
    val totalProcessed: Int,
    val canonicalProceduresMigrated: Int,
    val canonicalSessionsMigrated: Int,
    val findingsMigrated: Int,
    val toothStatesMigrated: Int,
    val artifactsMigrated: Int,
    val anomalyCount: Int,
    val success: Boolean,
    val errors: List<String> = emptyList()
)

class CanonicalMigrationWorker(
    private val database: AppDatabase,
    private val transactionRunner: suspend (suspend () -> Unit) -> Unit = { block -> database.withTransaction(block) },
    private val batchSize: Int = 100
) {

    suspend fun runCanonicalMigration(): CanonicalMigrationReport = withContext(Dispatchers.IO) {
        val toothRecordDao = database.toothRecordDao()
        val visitDao = database.visitDao()
        val patientDao = database.patientDao()
        val canonicalDao = database.canonicalProcedureDao()
        val anomalyDao = database.migrationAnomalyDao()

        val errors = mutableListOf<String>()
        var canonicalProcedures = 0
        var canonicalSessions = 0
        var findings = 0
        var toothStates = 0
        var artifacts = 0
        var anomalyCount = 0
        var totalProcessed = 0

        try {
            val legacyRecords = toothRecordDao.getAllOnce()
            val visits = visitDao.getAllOnce().associateBy { v -> v.id }
            val clinicIds = visits.values.map { it.clinicId }.filter { it.isNotBlank() }.distinct()
            val patients = clinicIds.flatMap { patientDao.getAllOnce(it) }.associateBy { p -> p.id }

            val chunks = legacyRecords.chunked(batchSize)

            for (chunk in chunks) {
                transactionRunner {
                    for (record in chunk) {
                        totalProcessed++
                        try {
                            val visit = visits[record.visitId]
                            val patientId = visit?.patientId ?: "UNKNOWN_PATIENT_${record.id}"
                            val patient = patients[patientId]
                            val clinicId = patient?.clinicId?.takeIf { it.isNotBlank() }
                                ?: visit?.clinicId?.takeIf { it.isNotBlank() }
                                ?: "DEFAULT_CLINIC"

                            val legacyVisitId = record.visitId.ifBlank { null }
                            val specialty = SpecialtyType.GENERAL
                            val lifecycle = CanonicalClinicalLifecycle.ACTIVE
                            val procedureId = "CP_${record.id}"
                            val procedureType = try { CanonicalProcedureType.valueOf(record.procedureType.name) } catch (_: Exception) { CanonicalProcedureType.UNSPECIFIED_GENERAL }

                            val existingProc = canonicalDao.getProcedureByIdOnce(clinicId, procedureId)
                            if (existingProc == null) {
                                canonicalDao.upsertProcedure(
                                    CanonicalClinicalProcedureEntity(
                                        id = procedureId,
                                        clinicId = clinicId,
                                        patientId = patientId,
                                        procedureType = procedureType,
                                        specialty = specialty,
                                        lifecycle = lifecycle,
                                        sitesJson = Json.encodeToString<List<ProcedureSite>>(listOf(ProcedureSite.Tooth(record.toothNumber))),
                                        createdAt = if (record.creationTimestamp > 0) record.creationTimestamp else record.updatedAt,
                                        updatedAt = record.updatedAt,
                                        legacyVisitId = legacyVisitId
                                    )
                                )
                                canonicalProcedures++
                            }

                            val sessionId = "CS_${record.id}"
                            val existingSession = canonicalDao.getSessionByIdOnce(clinicId, sessionId)
                            if (existingSession == null) {
                                canonicalDao.upsertSession(
                                    CanonicalTreatmentSessionEntity(
                                        id = sessionId,
                                        clinicId = clinicId,
                                        procedureId = procedureId,
                                        sequence = 1,
                                        purpose = SessionPurpose.ASSESSMENT,
                                        timestamp = if (record.creationTimestamp > 0) record.creationTimestamp else record.updatedAt,
                                        notes = record.detailsJson,
                                        payloadJson = Json.encodeToString(mapOf("cost" to record.cost, "discount" to record.discount))
                                    )
                                )
                                canonicalSessions++
                            }

                            if (record.procedureType.name == "CARIES" || record.procedureType.name == "MISSING") {
                                val findingId = "CF_${record.id}"
                                canonicalDao.upsertFinding(
                                    CanonicalClinicalFindingEntity(
                                        id = findingId,
                                        clinicId = clinicId,
                                        patientId = patientId,
                                        siteJson = Json.encodeToString<List<ProcedureSite>>(listOf(ProcedureSite.Tooth(record.toothNumber))),
                                        findingType = FindingType.CARIES,
                                        description = record.detailsJson.ifBlank { "Migrated finding for tooth ${record.toothNumber}" },
                                        timestamp = if (record.creationTimestamp > 0) record.creationTimestamp else record.updatedAt
                                    )
                                )
                                findings++
                            }

                            if (record.toothNumber > 0) {
                                val toothStateId = "CTS_${patientId}_${record.toothNumber}"
                                canonicalDao.upsertToothState(
                                    CanonicalToothStateEntity(
                                        id = toothStateId,
                                        clinicId = clinicId,
                                        patientId = patientId,
                                        toothNumber = record.toothNumber,
                                        status = ToothStateStatus.INTACT,
                                        updatedAt = record.updatedAt
                                    )
                                )
                                toothStates++
                            }

                        } catch (e: Exception) {
                            anomalyCount++
                            errors.add("Error processing record ${record.id}: ${e.message}")
                            anomalyDao.insert(
                                MigrationAnomalyLogEntity(
                                    id = "ANOM_REC_${record.id}_${System.currentTimeMillis()}",
                                    legacyRecordId = record.id,
                                    sourceField = "ToothRecordEntity",
                                    sourceValue = record.procedureType.name,
                                    anomalyType = "PROCESSING_EXCEPTION",
                                    message = e.message ?: "Unknown error",
                                    timestamp = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
            }

            CanonicalMigrationReport(
                totalProcessed = totalProcessed,
                canonicalProceduresMigrated = canonicalProcedures,
                canonicalSessionsMigrated = canonicalSessions,
                findingsMigrated = findings,
                toothStatesMigrated = toothStates,
                artifactsMigrated = artifacts,
                anomalyCount = anomalyCount,
                success = errors.isEmpty(),
                errors = errors
            )
        } catch (e: Exception) {
            CanonicalMigrationReport(
                totalProcessed = totalProcessed,
                canonicalProceduresMigrated = canonicalProcedures,
                canonicalSessionsMigrated = canonicalSessions,
                findingsMigrated = findings,
                toothStatesMigrated = toothStates,
                artifactsMigrated = artifacts,
                anomalyCount = anomalyCount + 1,
                success = false,
                errors = errors + listOf("Fatal migration error: ${e.message}")
            )
        }
    }
}
