package com.aoclinic.clinical

import com.aoclinic.data.db.*
import com.aoclinic.data.migration.CanonicalMigrationDryRunEngine
import com.aoclinic.data.migration.MigrationStatus
import com.aoclinic.domain.*
import org.junit.Assert.*
import org.junit.Test

class RealDataMigrationAuditTest {

    @Test
    fun testRealDataDryRunManifestAndCoverageInvariant() {
        val toothRecords = listOf(
            ToothRecordEntity(id = "REC_C", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.CARIES, status = RecordStatus.EXISTING),
            ToothRecordEntity(id = "REC_M", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.MISSING, status = RecordStatus.EXISTING),
            ToothRecordEntity(id = "REC_ER", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.EXISTING_RESTO, status = RecordStatus.EXISTING),
            ToothRecordEntity(id = "REC_P", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.PERIODONTAL_CHART, status = RecordStatus.ACTIVE),
            ToothRecordEntity(id = "REC_B", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.BIOPSY, status = RecordStatus.COMPLETED),
            ToothRecordEntity(id = "REC_OLD", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.ORAL_LESION_DX, status = RecordStatus.COMPLETED),
            ToothRecordEntity(id = "REC_CRN", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.CROWN, status = RecordStatus.PROPOSED),
            ToothRecordEntity(id = "REC_FLL", visitId = "VIS_1", clinicId = "CLINIC_A", procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED)
        )

        val treatmentCases = listOf(
            TreatmentCaseEntity(id = "CASE_1", patientId = "PAT_1", clinicId = "CLINIC_A")
        )

        val recommendations = listOf(
            TreatmentRecommendationEntity(id = "REC_1", patientId = "PAT_1", clinicId = "CLINIC_A")
        )

        val engine = CanonicalMigrationDryRunEngine(toothRecords, treatmentCases, recommendations)
        val (_, manifest) = engine.executeDryRun()

        assertTrue("Coverage invariant must hold true", manifest.coverageInvariantValid)
        assertEquals(10, manifest.totalSourceRecords)
        assertEquals(10, manifest.mappedCount + manifest.ambiguousCount + manifest.unmappedCount + manifest.failedCount)
        assertEquals(0, manifest.failedCount)
    }
}
