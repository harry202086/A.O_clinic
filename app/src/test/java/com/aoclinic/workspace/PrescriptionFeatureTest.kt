package com.aoclinic.workspace

import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureSerializer
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.ui.screens.calculateVisitProcedureCount
import com.aoclinic.ui.screens.workspace.components.resolveWorkspaceActionBarConfig
import com.aoclinic.ui.theme.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrescriptionFeatureTest {

    @Test
    fun testProcedureCountExcludesDrugPrescription() {
        val records = listOf(
            ToothRecordEntity(id = "R1", clinicId = "C1", visitId = "V1", toothNumber = 16, procedureType = ProcedureType.FILLING),
            ToothRecordEntity(id = "R2", clinicId = "C1", visitId = "V1", toothNumber = 26, procedureType = ProcedureType.RCT),
            ToothRecordEntity(id = "R3", clinicId = "C1", visitId = "V1", toothNumber = 0, procedureType = ProcedureType.DRUG_PRESCRIPTION)
        )
        val procCount = calculateVisitProcedureCount(records, "V1")
        assertEquals(2, procCount)
    }

    @Test
    fun testLinkedProcedureIdRoundTrips() {
        val details = ProcedureDetails.PrescriptionDetails(
            drugs = listOf(ProcedureDetails.PrescriptionDetails.DrugEntry("Amoxil 500mg", "1 cap", "every 8 hours", "5 days")),
            notes = "Take after meals",
            linkedProcedureId = "REC_PROC_123"
        )
        val json = ProcedureSerializer.encode(details)
        val decoded = ProcedureSerializer.parse(json, ProcedureType.DRUG_PRESCRIPTION) as ProcedureDetails.PrescriptionDetails

        assertEquals("REC_PROC_123", decoded.linkedProcedureId)
        assertEquals("Take after meals", decoded.notes)
        assertEquals(1, decoded.drugs.size)

        val defaultDecoded = ProcedureSerializer.parse("{}", ProcedureType.DRUG_PRESCRIPTION) as ProcedureDetails.PrescriptionDetails
        assertEquals("", defaultDecoded.linkedProcedureId)
    }

    @Test
    fun testActionBarGatingForDrugPrescription() {
        val config = resolveWorkspaceActionBarConfig(
            procedureType = ProcedureType.DRUG_PRESCRIPTION,
            recordStatus = RecordStatus.ACTIVE,
            canCancelCompleted = false,
            saveActiveLabel = EnglishStrings.procedureGroup.save_active,
            savePrescriptionLabel = EnglishStrings.save_prescription
        )

        assertTrue(config.isPrescription)
        assertTrue(config.showSaveButton)
        assertFalse("Complete button must be hidden for DRUG_PRESCRIPTION", config.showCompleteButton)
        assertFalse("Cancel button must be hidden for DRUG_PRESCRIPTION", config.showCancelButton)
        assertEquals("Save Prescription", config.saveLabel)
    }

    @Test
    fun testCompletedProcedureKeepsCompleteButtonVisibleAndDisabled() {
        val completedConfig = resolveWorkspaceActionBarConfig(
            procedureType = ProcedureType.FILLING,
            recordStatus = RecordStatus.COMPLETED,
            canCancelCompleted = false,
            saveActiveLabel = EnglishStrings.procedureGroup.save_active,
            savePrescriptionLabel = EnglishStrings.save_prescription
        )
        assertTrue("Complete button must be visible for completed non-prescription procedure", completedConfig.showCompleteButton)
        assertFalse("Complete button must be disabled for completed procedure", completedConfig.isCompleteEnabled)

        val prescriptionConfig = resolveWorkspaceActionBarConfig(
            procedureType = ProcedureType.DRUG_PRESCRIPTION,
            recordStatus = RecordStatus.COMPLETED,
            canCancelCompleted = false,
            saveActiveLabel = EnglishStrings.procedureGroup.save_active,
            savePrescriptionLabel = EnglishStrings.save_prescription
        )
        assertFalse("Complete button must be hidden for prescription procedure", prescriptionConfig.showCompleteButton)
    }
}
