package com.aoclinic.migration

import com.aoclinic.data.db.*
import com.aoclinic.data.migration.*
import com.aoclinic.domain.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ClinicalReconciliationTest {

    private val engine = ClinicalReconciliationEngine()

    @Test
    fun testReconciliationPerfectMatch() {
        val visit = VisitEntity(id = "VIS_1", patientId = "PAT_1")
        val legacyRecord = ToothRecordEntity(
            id = "PROC_1",
            visitId = "VIS_1",
            clinicId = "CLINIC_A",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.COMPLETED
        )

        val canonicalProcedure = CanonicalClinicalProcedureEntity(
            id = "PROC_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            procedureType = CanonicalProcedureType.FILLING,
            specialty = SpecialtyType.RESTORATIVE,
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            sitesJson = Json.encodeToString(listOf(ProcedureSite.Tooth(16))),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val report = engine.reconcile(
            legacyRecords = listOf(legacyRecord),
            canonicalProcedures = listOf(canonicalProcedure),
            visits = listOf(visit)
        )

        assertEquals(1, report.totalLegacy)
        assertEquals(1, report.matchedCount)
        assertEquals(0, report.missingCount)
        assertEquals(0, report.orphanCount)
        assertEquals(ReconciliationStatus.MATCHED, report.results[0].status)
    }

    @Test
    fun testReconciliationOrphanAndMissing() {
        val legacyOrphan = ToothRecordEntity(
            id = "PROC_2",
            visitId = "MISSING_VISIT",
            clinicId = "CLINIC_B",
            toothNumber = 11,
            procedureType = ProcedureType.RCT
        )

        val report = engine.reconcile(
            legacyRecords = listOf(legacyOrphan),
            canonicalProcedures = emptyList(),
            visits = emptyList()
        )

        assertEquals(1, report.orphanCount)
        assertEquals(ReconciliationStatus.ORPHAN, report.results[0].status)
    }
}
