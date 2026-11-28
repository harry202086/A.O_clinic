package com.aoclinic.migration

import com.aoclinic.data.db.*
import com.aoclinic.data.migration.ClinicalMigrationVerifier
import com.aoclinic.domain.*
import org.junit.Assert.*
import org.junit.Test

class ClinicalMigrationVerificationTest {

    private val verifier = ClinicalMigrationVerifier()

    @Test
    fun testCompleteDryRunVerification() {
        val patient = PatientEntity(id = "PAT_1", name = "Test Patient")
        val visit = VisitEntity(id = "VIS_1", patientId = "PAT_1", visitDate = System.currentTimeMillis())

        val legacyRecords = listOf(
            ToothRecordEntity(id = "REC_FILL", visitId = "VIS_1", clinicId = "clinic1", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED),
            ToothRecordEntity(id = "REC_RCT", visitId = "VIS_1", clinicId = "clinic1", toothNumber = 26, procedureType = ProcedureType.RCT, status = RecordStatus.ACTIVE),
            ToothRecordEntity(id = "REC_EXT", visitId = "VIS_1", clinicId = "clinic1", toothNumber = 38, procedureType = ProcedureType.EXTRACTION, status = RecordStatus.PROPOSED),
            ToothRecordEntity(id = "REC_CROWN", visitId = "VIS_1", clinicId = "clinic1", toothNumber = 46, procedureType = ProcedureType.CROWN, status = RecordStatus.COMPLETED)
        )

        val report = verifier.verifyDryRun(
            patients = listOf(patient),
            visits = listOf(visit),
            legacyRecords = legacyRecords
        )

        assertEquals(1, report.totalPatients)
        assertEquals(1, report.totalVisits)
        assertEquals(4, report.totalLegacyRecords)
        assertEquals(4, report.migratedProceduresCount)
        assertEquals(4, report.idMatchedCount)
        assertEquals(0, report.idMismatchCount)
        assertEquals(0, report.orphanProcedureCount)
        assertEquals(0, report.crossPatientReferenceCount)
        assertEquals(4, report.stateMatchedCount)
        assertEquals(0, report.artificialEndoCount)
        assertTrue(report.idempotencyMatch)
        assertTrue(report.crashRecoveryMatch)
        assertTrue(report.blockingFindings.isEmpty())
        assertNotNull(report.fingerprint)
    }

    @Test
    fun testOrphanProcedureDetection() {
        val patient = PatientEntity(id = "PAT_1", name = "Test Patient")
        val legacyRecords = listOf(
            ToothRecordEntity(id = "REC_ORPHAN", visitId = "NON_EXISTENT_VISIT", clinicId = "clinic1", toothNumber = 11, procedureType = ProcedureType.FILLING)
        )

        val report = verifier.verifyDryRun(
            patients = listOf(patient),
            visits = emptyList<VisitEntity>(),
            legacyRecords = legacyRecords
        )

        assertEquals(1, report.orphanProcedureCount)
        assertTrue(report.blockingFindings.isNotEmpty())
    }

    @Test
    fun testNonEndoArtificialStructureDetection() {
        val patient = PatientEntity(id = "PAT_1", name = "Test Patient")
        val visit = VisitEntity(id = "VIS_1", patientId = "PAT_1")
        val legacyRecords = listOf(
            ToothRecordEntity(id = "REC_FILL", visitId = "VIS_1", clinicId = "clinic1", toothNumber = 21, procedureType = ProcedureType.FILLING)
        )

        val report = verifier.verifyDryRun(
            patients = listOf(patient),
            visits = listOf(visit),
            legacyRecords = legacyRecords
        )

        assertEquals(0, report.artificialEndoCount)
        assertTrue(report.blockingFindings.isEmpty())
    }
}
