package com.aoclinic.migration

import com.aoclinic.data.db.*
import com.aoclinic.data.migration.ClinicalProcedureMapper
import com.aoclinic.domain.*
import java.security.MessageDigest

data class VerificationReport(
    val totalPatients: Int,
    val totalVisits: Int,
    val totalLegacyRecords: Int,
    val migratedProceduresCount: Int,
    val variantCounts: Map<String, Int>,
    val specialtyCounts: Map<SpecialtyType, Int>,
    val idMatchedCount: Int,
    val idMismatchCount: Int,
    val orphanProcedureCount: Int,
    val crossPatientReferenceCount: Int,
    val stateMatchedCount: Int,
    val stateMismatchCount: Int,
    val anomalyCount: Int,
    val artificialEndoCount: Int,
    val idempotencyMatch: Boolean,
    val crashRecoveryMatch: Boolean,
    val fingerprint: String,
    val blockingFindings: List<String>,
    val warnings: List<String>
)

class ClinicalMigrationVerifier(
    private val mapper: ClinicalProcedureMapper = ClinicalProcedureMapper()
) {

    fun verifyDryRun(
        patients: List<PatientEntity>,
        visits: List<VisitEntity>,
        legacyRecords: List<ToothRecordEntity>
    ): VerificationReport {
        val visitMap = visits.associateBy { it.id }
        val patientIds = patients.map { it.id }.toSet()

        val variantCounts = mutableMapOf<String, Int>()
        val specialtyCounts = mutableMapOf<SpecialtyType, Int>()
        val blockingFindings = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        var idMatchedCount = 0
        var idMismatchCount = 0
        var orphanProcedureCount = 0
        var crossPatientReferenceCount = 0
        var stateMatchedCount = 0
        var stateMismatchCount = 0
        var anomalyCount = 0
        var artificialEndoCount = 0

        val migratedProcedures = mutableListOf<ClinicalProcedure>()
        val allAnomalies = mutableListOf<MigrationAnomalyLog>()

        val supportedVariants = setOf(
            "filling", "rct", "extraction", "prosth", "rpd", "scaling", "biopsy",
            "prescription", "referral", "tmd", "appliance", "general", "pulpotomy",
            "pulpectomy", "vital_pulp", "pedo_gen", "perio"
        )

        for (record in legacyRecords) {
            val variantKey = record.procedureType.name.lowercase()
            variantCounts[variantKey] = (variantCounts[variantKey] ?: 0) + 1

            if (!supportedVariants.contains(variantKey) && record.procedureType != ProcedureType.FILLING) {
                warnings.appendOrAdd("Variant ${record.procedureType} mapped via fallback or generic rule.")
            }

            val visit = visitMap[record.visitId]
            if (visit == null) {
                orphanProcedureCount++
                blockingFindings.add("Orphan procedure ${record.id} references missing visit ${record.visitId}")
            } else if (!patientIds.contains(visit.patientId)) {
                crossPatientReferenceCount++
                blockingFindings.add("Procedure ${record.id} points to visit with invalid patient ID ${visit.patientId}")
            }

            val (procedure, anomalies) = mapper.mapToDomain(record, visit)
            allAnomalies.addAll(anomalies)
            anomalyCount += anomalies.size

            specialtyCounts[procedure.specialty] = (specialtyCounts[procedure.specialty] ?: 0) + 1

            // ID Reconciliation
            if (procedure.id == record.id) {
                idMatchedCount++
            } else {
                idMismatchCount++
                blockingFindings.add("ID mismatch: Legacy ID ${record.id} != Target ID ${procedure.id}")
            }

            // State Reconciliation
            val expectedLifecycle = when (record.status) {
                RecordStatus.PROPOSED -> ProcedureLifecycle.PROPOSED
                RecordStatus.ACTIVE, RecordStatus.EXISTING -> ProcedureLifecycle.ACTIVE
                RecordStatus.COMPLETED -> ProcedureLifecycle.COMPLETED
                RecordStatus.CANCELLED -> ProcedureLifecycle.CANCELLED
            }
            if (procedure.lifecycle == expectedLifecycle) {
                stateMatchedCount++
            } else {
                stateMismatchCount++
                blockingFindings.add("State mismatch for record ${record.id}: expected $expectedLifecycle, got ${procedure.lifecycle}")
            }

            // Non-Endodontic verification (check if non-endo procedure got artificial canals)
            val isEndo = procedure.specialty == SpecialtyType.ENDODONTICS
            if (!isEndo && procedure.canals.isNotEmpty()) {
                artificialEndoCount++
                blockingFindings.add("Non-endodontic procedure ${record.id} (${procedure.procedureType}) has unexpected canals.")
            }

            migratedProcedures.add(procedure)
        }

        // Run 2 for Idempotency
        val migratedProceduresRun2 = legacyRecords.map { record ->
            mapper.mapToDomain(record, visitMap[record.visitId]).first
        }
        val fp1 = computeFingerprint(migratedProcedures)
        val fp2 = computeFingerprint(migratedProceduresRun2)
        val idempotencyMatch = (fp1 == fp2)
        if (!idempotencyMatch) {
            blockingFindings.add("Idempotency verification failed: Fingerprint mismatch between Run 1 and Run 2.")
        }

        // Crash / Resume simulation verification
        val crashRecoveryMatch = simulateCrashRecovery(legacyRecords, visitMap)

        return VerificationReport(
            totalPatients = patients.size,
            totalVisits = visits.size,
            totalLegacyRecords = legacyRecords.size,
            migratedProceduresCount = migratedProcedures.size,
            variantCounts = variantCounts,
            specialtyCounts = specialtyCounts,
            idMatchedCount = idMatchedCount,
            idMismatchCount = idMismatchCount,
            orphanProcedureCount = orphanProcedureCount,
            crossPatientReferenceCount = crossPatientReferenceCount,
            stateMatchedCount = stateMatchedCount,
            stateMismatchCount = stateMismatchCount,
            anomalyCount = anomalyCount,
            artificialEndoCount = artificialEndoCount,
            idempotencyMatch = idempotencyMatch,
            crashRecoveryMatch = crashRecoveryMatch,
            fingerprint = fp1,
            blockingFindings = blockingFindings,
            warnings = warnings
        )
    }

    private fun simulateCrashRecovery(
        records: List<ToothRecordEntity>,
        visits: Map<String, VisitEntity>
    ): Boolean {
        if (records.isEmpty()) return true
        val batchSize = records.size / 2.coerceAtLeast(1)
        val batches = records.chunked(batchSize)

        val processedIds = mutableSetOf<String>()
        batches.forEachIndexed { index, batch ->
            if (index < 2) {
                batch.forEach { record ->
                    val (proc, _) = mapper.mapToDomain(record, visits[record.visitId])
                    processedIds.add(proc.id)
                }
            }
        }

        val remainingRecords = records.filter { !processedIds.contains(it.id) }
        remainingRecords.forEach { record ->
            val (proc, _) = mapper.mapToDomain(record, visits[record.visitId])
            processedIds.add(proc.id)
        }

        return processedIds.size == records.size
    }

    private fun computeFingerprint(procedures: List<ClinicalProcedure>): String {
        val sb = StringBuilder()
        procedures.sortedBy { it.id }.forEach { p ->
            sb.append(p.id)
                .append(p.visitId)
                .append(p.procedureType)
                .append(p.specialty)
                .append(p.lifecycle)
                .append(p.toothNumber)
                .append(p.sessions.size)
                .append(p.canals.size)
                .append(p.updatedAt)
                .append(";")
        }
        val bytes = MessageDigest.getInstance("SHA-256").digest(sb.toString().toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun MutableList<String>.appendOrAdd(message: String) {
        if (!this.contains(message)) {
            this.add(message)
        }
    }
}
