package com.aoclinic.data.migration

import com.aoclinic.data.db.*

enum class ReconciliationStatus {
    MATCHED, MISSING, DUPLICATE, MISMATCH, ANOMALY, ORPHAN
}

data class ReconciliationItemResult(
    val recordId: String,
    val patientId: String,
    val status: ReconciliationStatus,
    val details: String
)

data class ReconciliationReport(
    val totalLegacy: Int,
    val totalCanonical: Int,
    val matchedCount: Int,
    val missingCount: Int,
    val duplicateCount: Int,
    val mismatchCount: Int,
    val anomalyCount: Int,
    val orphanCount: Int,
    val results: List<ReconciliationItemResult>
)

class ClinicalReconciliationEngine {

    fun reconcile(
        legacyRecords: List<ToothRecordEntity>,
        canonicalProcedures: List<CanonicalClinicalProcedureEntity>,
        visits: List<VisitEntity>
    ): ReconciliationReport {
        val visitMap = visits.associateBy { it.id }
        val canonicalMap = canonicalProcedures.associateBy { it.id }
        val canonicalByLegacy = canonicalProcedures.associateBy { it.legacyVisitId ?: "" }

        val results = mutableListOf<ReconciliationItemResult>()
        var matched = 0
        var missing = 0
        var duplicate = 0
        var mismatch = 0
        val anomaly = 0
        var orphan = 0

        val seenCanonicalIds = mutableSetOf<String>()

        for (record in legacyRecords) {
            val visit = visitMap[record.visitId]
            if (visit == null) {
                orphan++
                results.add(
                    ReconciliationItemResult(
                        recordId = record.id,
                        patientId = "UNKNOWN",
                        status = ReconciliationStatus.ORPHAN,
                        details = "Legacy record references missing visit ID ${record.visitId}"
                    )
                )
                continue
            }

            val canonical = canonicalMap[record.id] ?: canonicalByLegacy[visit.id]
            if (canonical == null) {
                missing++
                results.add(
                    ReconciliationItemResult(
                        recordId = record.id,
                        patientId = visit.patientId,
                        status = ReconciliationStatus.MISSING,
                        details = "Legacy record not found in canonical storage."
                    )
                )
            } else if (seenCanonicalIds.contains(canonical.id)) {
                duplicate++
                results.add(
                    ReconciliationItemResult(
                        recordId = record.id,
                        patientId = visit.patientId,
                        status = ReconciliationStatus.DUPLICATE,
                        details = "Canonical procedure ID ${canonical.id} is duplicated."
                    )
                )
            } else {
                seenCanonicalIds.add(canonical.id)
                val typeMatches = canonical.procedureType.name.equals(record.procedureType.name, ignoreCase = true)
                if (typeMatches) {
                    matched++
                    results.add(
                        ReconciliationItemResult(
                            recordId = record.id,
                            patientId = visit.patientId,
                            status = ReconciliationStatus.MATCHED,
                            details = "Successfully reconciled legacy procedure to canonical entity."
                        )
                    )
                } else {
                    mismatch++
                    results.add(
                        ReconciliationItemResult(
                            recordId = record.id,
                            patientId = visit.patientId,
                            status = ReconciliationStatus.MISMATCH,
                            details = "Type mismatch: legacy ${record.procedureType} vs canonical ${canonical.procedureType}"
                        )
                    )
                }
            }
        }

        return ReconciliationReport(
            totalLegacy = legacyRecords.size,
            totalCanonical = canonicalProcedures.size,
            matchedCount = matched,
            missingCount = missing,
            duplicateCount = duplicate,
            mismatchCount = mismatch,
            anomalyCount = anomaly,
            orphanCount = orphan,
            results = results
        )
    }
}
