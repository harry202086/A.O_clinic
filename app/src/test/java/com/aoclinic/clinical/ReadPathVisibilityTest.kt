package com.aoclinic.clinical

import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.aoclinic.ui.screens.PatientProfileUiState
import io.mockk.*
import org.junit.Assert.*
import org.junit.Test

class ReadPathVisibilityTest {

    @Test
    fun testTimelineIncludesActiveProcedures() {
        val activeRecord = ToothRecordEntity(
            id = "REC_ACTIVE",
            visitId = "VIS_1",
            clinicId = "clinic1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            updatedAt = 2000L,
            isDeleted = false
        )

        val completedRecord = ToothRecordEntity(
            id = "REC_COMPLETED",
            visitId = "VIS_1",
            clinicId = "clinic1",
            toothNumber = 17,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.COMPLETED,
            updatedAt = 1000L,
            isDeleted = false
        )

        val deletedRecord = ToothRecordEntity(
            id = "REC_DELETED",
            visitId = "VIS_1",
            clinicId = "clinic1",
            toothNumber = 18,
            procedureType = ProcedureType.EXTRACTION,
            status = RecordStatus.COMPLETED,
            updatedAt = 3000L,
            isDeleted = true
        )

        val records = listOf(activeRecord, completedRecord, deletedRecord)

        // Simulating the projection logic in PatientProfileVm
        val timelineEntries = mutableListOf<TimelineEntry>()
        records.filter { !it.isDeleted && (it.status == RecordStatus.COMPLETED || it.status == RecordStatus.ACTIVE) }
            .forEach { timelineEntries.add(ClinicalHistoryProjectionAdapter.toTimelineEntry(it)) }

        assertEquals(2, timelineEntries.size)
        val ids = timelineEntries.filterIsInstance<TimelineEntry.ProcedureEntry>().map { it.record.id }
        assertTrue(ids.contains("REC_ACTIVE"))
        assertTrue(ids.contains("REC_COMPLETED"))
        assertFalse(ids.contains("REC_DELETED"))
    }

    @Test
    fun testPatientProfilePreservesRecordsWhenPatientIsSlow() {
        val records = listOf(
            ToothRecordEntity(id = "REC_1", visitId = "V1", clinicId = "clinic1", status = RecordStatus.COMPLETED)
        )
        
        // Simulating PatientProfileUiState construction when core loading finished but patient lookup returned null (race/delay)
        val patient: PatientEntity? = null
        val isLoading = false
        val coreError: AppError? = null

        val combinedError = if (patient == null && !isLoading) {
            coreError ?: AppError.DatabaseError("Patient not found")
        } else {
            coreError
        }

        val state = PatientProfileUiState(
            patient = patient,
            isLoading = isLoading,
            records = records,
            error = combinedError
        )

        // Verify records are preserved even if patient lookup is null
        assertEquals(1, state.records.size)
        assertEquals("REC_1", state.records[0].id)
        assertNotNull(state.error)
        assertEquals("Patient not found", state.error?.message)
    }

    @Test
    fun testLatestRecordSelectionForChart() {
        val oldRecord = ToothRecordEntity(
            id = "REC_OLD",
            visitId = "VIS_1",
            clinicId = "clinic1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            updatedAt = 1000L
        )
        val newRecord = ToothRecordEntity(
            id = "REC_NEW",
            visitId = "VIS_1",
            clinicId = "clinic1",
            toothNumber = 16,
            procedureType = ProcedureType.EXTRACTION,
            updatedAt = 2000L
        )

        val records = listOf(oldRecord, newRecord)

        // Simulating MiniToothChart logic
        val toothNum = 16
        val latest = records.filter { it.toothNumber == toothNum }.maxByOrNull { it.updatedAt }

        assertNotNull(latest)
        assertEquals("REC_NEW", latest!!.id)
        assertEquals(ProcedureType.EXTRACTION, latest.procedureType)
    }

    @Test
    fun testTimelineSemanticClassificationProjection() {
        val caries = ToothRecordEntity(id = "R_C", clinicId = "C1", procedureType = ProcedureType.CARIES, status = RecordStatus.EXISTING)
        val missing = ToothRecordEntity(id = "R_M", clinicId = "C1", procedureType = ProcedureType.MISSING, status = RecordStatus.EXISTING)
        val existingResto = ToothRecordEntity(id = "R_ER", clinicId = "C1", procedureType = ProcedureType.EXISTING_RESTO, status = RecordStatus.EXISTING)
        val perio = ToothRecordEntity(id = "R_P", clinicId = "C1", procedureType = ProcedureType.PERIODONTAL_CHART, status = RecordStatus.COMPLETED)
        val biopsy = ToothRecordEntity(id = "R_B", clinicId = "C1", procedureType = ProcedureType.BIOPSY, status = RecordStatus.COMPLETED)
        val prescription = ToothRecordEntity(id = "R_RX", clinicId = "C1", procedureType = ProcedureType.DRUG_PRESCRIPTION, status = RecordStatus.COMPLETED)
        val crown = ToothRecordEntity(id = "R_CRN", clinicId = "C1", procedureType = ProcedureType.CROWN, status = RecordStatus.COMPLETED)
        val oralLesion = ToothRecordEntity(id = "R_OL", clinicId = "C1", procedureType = ProcedureType.ORAL_LESION_DX, status = RecordStatus.EXISTING)

        assertTrue(ClinicalHistoryProjectionAdapter.toTimelineEntry(caries) is TimelineEntry.FindingEntry)
        assertTrue(ClinicalHistoryProjectionAdapter.toTimelineEntry(missing) is TimelineEntry.ConditionEntry)
        assertTrue(ClinicalHistoryProjectionAdapter.toTimelineEntry(existingResto) is TimelineEntry.ConditionEntry)
        assertTrue(ClinicalHistoryProjectionAdapter.toTimelineEntry(perio) is TimelineEntry.ExaminationEntry)
        assertTrue(ClinicalHistoryProjectionAdapter.toTimelineEntry(biopsy) is TimelineEntry.DiagnosticEntry)
        assertTrue(ClinicalHistoryProjectionAdapter.toTimelineEntry(prescription) is TimelineEntry.ArtifactEntry)
        assertTrue(ClinicalHistoryProjectionAdapter.toTimelineEntry(crown) is TimelineEntry.ProcedureEntry)

        val olEntry = ClinicalHistoryProjectionAdapter.toTimelineEntry(oralLesion)
        assertFalse(olEntry is TimelineEntry.FindingEntry)
        assertFalse(olEntry is TimelineEntry.DiagnosticEntry)
        assertTrue(olEntry is TimelineEntry.ProcedureEntry)
    }
}
