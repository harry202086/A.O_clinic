package com.aoclinic.clinical

import com.aoclinic.data.db.*
import com.aoclinic.data.migration.CanonicalTransformationEngine
import com.aoclinic.data.migration.MigrationStatus
import com.aoclinic.domain.*
import org.junit.Assert.*
import org.junit.Test

class CanonicalTransformationTest {

    @Test
    fun test1_DeterministicAndUniqueCanonicalIds() {
        val records = listOf(
            ToothRecordEntity(id = "R1", visitId = "V1", clinicId = "CLINIC_A", procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED),
            ToothRecordEntity(id = "R2", visitId = "V1", clinicId = "CLINIC_A", procedureType = ProcedureType.CARIES, status = RecordStatus.EXISTING)
        )
        val engine1 = CanonicalTransformationEngine(records, emptyList(), emptyList())
        val (candidates1, _) = engine1.executeTransformation()

        val engine2 = CanonicalTransformationEngine(records, emptyList(), emptyList())
        val (candidates2, _) = engine2.executeTransformation()

        assertEquals(candidates1[0].canonicalId, candidates2[0].canonicalId)
        assertEquals(candidates1[1].canonicalId, candidates2[1].canonicalId)

        val nonNullIds = candidates1.mapNotNull { it.canonicalId }
        assertEquals(nonNullIds.size, nonNullIds.distinct().size)
    }

    @Test
    fun test2_CompleteSourceCoverageAndAmbiguousHandling() {
        val records = listOf(
            ToothRecordEntity(id = "R_CROWN", visitId = "V1", clinicId = "CLINIC_A", procedureType = ProcedureType.CROWN, status = RecordStatus.PROPOSED),
            ToothRecordEntity(id = "R_FILL", visitId = "V1", clinicId = "CLINIC_A", procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED)
        )
        val cases = listOf(TreatmentCaseEntity(id = "CASE_1", patientId = "PAT_1", clinicId = "CLINIC_A"))
        val recs = listOf(TreatmentRecommendationEntity(id = "REC_1", patientId = "PAT_1", clinicId = "CLINIC_A"))

        val engine = CanonicalTransformationEngine(records, cases, recs)
        val (_, manifest) = engine.executeTransformation()

        assertEquals(4, manifest.sourceCounts.values.sum())
        assertEquals(3, manifest.mappedCounts)
        assertEquals(1, manifest.ambiguousCounts)
        assertEquals(0, manifest.failedCounts)
    }

    @Test
    fun test3_ReadOnlyVerificationAndRelationshipPreservation() {
        val records = listOf(
            ToothRecordEntity(id = "R_PROC", visitId = "V_1", clinicId = "CLINIC_A", procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED, caseId = "CASE_1")
        )
        val cases = listOf(TreatmentCaseEntity(id = "CASE_1", patientId = "PAT_1", clinicId = "CLINIC_A"))
        val visits = listOf(VisitEntity(id = "V_1", patientId = "PAT_1", clinicId = "CLINIC_A", visitDate = 1000L))

        val engine = CanonicalTransformationEngine(records, cases, emptyList(), visits = visits)
        val (candidates, manifest) = engine.executeTransformation()

        assertEquals(2, candidates.size)
        assertTrue(candidates[1].relationships.contains("Visit:V_1"))
        assertTrue(candidates[1].relationships.contains("Case:CASE_1"))
        assertNotNull(candidates[1].lineage)
        assertEquals(0, manifest.orphanCounts)
    }
}
