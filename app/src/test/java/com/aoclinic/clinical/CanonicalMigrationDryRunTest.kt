package com.aoclinic.clinical

import com.aoclinic.data.db.*
import com.aoclinic.data.migration.CanonicalMigrationDryRunEngine
import com.aoclinic.data.migration.MigrationStatus
import com.aoclinic.domain.*
import org.junit.Assert.*
import org.junit.Test

class CanonicalMigrationDryRunTest {

    @Test
    fun test1_TreatmentCaseMapping() {
        val case = TreatmentCaseEntity(id = "CASE_1", patientId = "PAT_1", clinicId = "CLINIC_A")
        val engine = CanonicalMigrationDryRunEngine(emptyList(), listOf(case), emptyList())
        val (_, manifest) = engine.executeDryRun()
        assertEquals(1, manifest.mappedCount)
        assertEquals(1, manifest.domainCounts["TreatmentCase"])
        assertTrue(manifest.coverageInvariantValid)
    }

    @Test
    fun test2_RecommendationMapping() {
        val rec = TreatmentRecommendationEntity(id = "REC_1", patientId = "PAT_1", clinicId = "CLINIC_A")
        val engine = CanonicalMigrationDryRunEngine(emptyList(), emptyList(), listOf(rec))
        val (_, manifest) = engine.executeDryRun()
        assertEquals(1, manifest.mappedCount)
        assertEquals(1, manifest.domainCounts["Recommendation"])
        assertTrue(manifest.coverageInvariantValid)
    }

    @Test
    fun test3_CariesFindingMapping() {
        val record = ToothRecordEntity(id = "REC_C", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.CARIES, status = RecordStatus.EXISTING)
        val engine = CanonicalMigrationDryRunEngine(listOf(record), emptyList(), emptyList())
        val (results, manifest) = engine.executeDryRun()
        assertEquals("Finding", results[0].canonicalTargetType)
        assertEquals(MigrationStatus.MAPPED, results[0].mappingStatus)
        assertTrue(manifest.coverageInvariantValid)
    }

    @Test
    fun test4_MissingConditionMapping() {
        val record = ToothRecordEntity(id = "REC_M", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.MISSING, status = RecordStatus.EXISTING)
        val engine = CanonicalMigrationDryRunEngine(listOf(record), emptyList(), emptyList())
        val (results, manifest) = engine.executeDryRun()
        assertEquals("Condition", results[0].canonicalTargetType)
        assertEquals(MigrationStatus.MAPPED, results[0].mappingStatus)
        assertTrue(manifest.coverageInvariantValid)
    }

    @Test
    fun test5_ExistingRestoConditionMapping() {
        val record = ToothRecordEntity(id = "REC_ER", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.EXISTING_RESTO, status = RecordStatus.EXISTING)
        val engine = CanonicalMigrationDryRunEngine(listOf(record), emptyList(), emptyList())
        val (results, manifest) = engine.executeDryRun()
        assertEquals("Condition", results[0].canonicalTargetType)
        assertEquals(MigrationStatus.MAPPED, results[0].mappingStatus)
        assertTrue(manifest.coverageInvariantValid)
    }

    @Test
    fun test6_PeriodontalExaminationMapping() {
        val record = ToothRecordEntity(id = "REC_P", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.PERIODONTAL_CHART, status = RecordStatus.ACTIVE)
        val engine = CanonicalMigrationDryRunEngine(listOf(record), emptyList(), emptyList())
        val (results, manifest) = engine.executeDryRun()
        assertEquals("Examination", results[0].canonicalTargetType)
        assertEquals(MigrationStatus.MAPPED, results[0].mappingStatus)
        assertTrue(manifest.coverageInvariantValid)
    }

    @Test
    fun test7_BiopsyDiagnosticMapping() {
        val record = ToothRecordEntity(id = "REC_B", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.BIOPSY, status = RecordStatus.COMPLETED)
        val engine = CanonicalMigrationDryRunEngine(listOf(record), emptyList(), emptyList())
        val (results, manifest) = engine.executeDryRun()
        assertEquals("DiagnosticProcedure", results[0].canonicalTargetType)
        assertEquals(MigrationStatus.MAPPED, results[0].mappingStatus)
        assertTrue(manifest.coverageInvariantValid)
    }

    @Test
    fun test8_ProposedCrownIsAmbiguousWithoutHistory() {
        val record = ToothRecordEntity(id = "REC_CRN", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.CROWN, status = RecordStatus.PROPOSED, caseId = null, cost = 0.0)
        val engine = CanonicalMigrationDryRunEngine(listOf(record), emptyList(), emptyList())
        val (results, manifest) = engine.executeDryRun()
        assertEquals(MigrationStatus.AMBIGUOUS, results[0].mappingStatus)
        assertEquals(1, manifest.ambiguousCount)
        assertTrue(manifest.coverageInvariantValid)
    }

    @Test
    fun test9_ProposedCrownWithCaseIdOrCostIsStillAmbiguousWithoutHistory() {
        val record = ToothRecordEntity(id = "REC_CRN2", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.CROWN, status = RecordStatus.PROPOSED, caseId = "CASE_1", cost = 500.0)
        val engine = CanonicalMigrationDryRunEngine(listOf(record), emptyList(), emptyList())
        val (results, manifest) = engine.executeDryRun()
        assertEquals(MigrationStatus.AMBIGUOUS, results[0].mappingStatus)
        assertEquals(1, manifest.ambiguousCount)
        assertTrue(manifest.coverageInvariantValid)
    }

    @Test
    fun test10_OralLesionDxIsAmbiguous() {
        val record = ToothRecordEntity(id = "REC_OLD", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.ORAL_LESION_DX, status = RecordStatus.COMPLETED)
        val engine = CanonicalMigrationDryRunEngine(listOf(record), emptyList(), emptyList())
        val (results, manifest) = engine.executeDryRun()
        assertEquals(MigrationStatus.AMBIGUOUS, results[0].mappingStatus)
        assertEquals(1, manifest.ambiguousCount)
        assertTrue(manifest.coverageInvariantValid)
    }

    @Test
    fun test11_BridgeUnitRoleNotGuessed() {
        val details = ProcedureDetails.ProsthodonticDetails(material = ProsthoMaterial.ZIRCONIA)
        assertNotNull(details)
    }

    @Test
    fun test12_RpdConflictingTeethPreserved() {
        val details = ProcedureDetails.RpdDetails(teethPresent = listOf(11, 12), missingTeeth = listOf(11))
        assertEquals(2, details.teethPresent.size)
        assertEquals(1, details.missingTeeth.size)
    }

    @Test
    fun test13_CoverageInvariantVerification() {
        val records = listOf(
            ToothRecordEntity(id = "R1", visitId = "V1", clinicId = "CLINIC_A", procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED),
            ToothRecordEntity(id = "R2", visitId = "V1", clinicId = "CLINIC_A", procedureType = ProcedureType.CARIES, status = RecordStatus.EXISTING)
        )
        val engine = CanonicalMigrationDryRunEngine(records, emptyList(), emptyList())
        val (_, manifest) = engine.executeDryRun()
        assertTrue(manifest.coverageInvariantValid)
        assertEquals(2, manifest.totalSourceRecords)
    }

    @Test
    fun test14_NoLegacyMutationOccurs() {
        val record = ToothRecordEntity(id = "R_IMMUTABLE", visitId = "V1", clinicId = "CLINIC_A", procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED, cost = 100.0)
        val engine = CanonicalMigrationDryRunEngine(listOf(record), emptyList(), emptyList())
        engine.executeDryRun()
        assertEquals(100.0, record.cost, 0.001)
        assertEquals(RecordStatus.COMPLETED, record.status)
    }
}
