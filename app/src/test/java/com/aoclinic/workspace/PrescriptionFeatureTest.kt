package com.aoclinic.workspace

import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureSerializer
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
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
        val procCount = records.count { it.visitId == "V1" && !it.isDeleted && it.procedureType != ProcedureType.DRUG_PRESCRIPTION }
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
        val procedureType = ProcedureType.DRUG_PRESCRIPTION
        val isPrescription = procedureType == ProcedureType.DRUG_PRESCRIPTION
        val recordStatus = RecordStatus.ACTIVE

        val showCompleteButton = !isPrescription && recordStatus != RecordStatus.COMPLETED
        val showCancelButton = !isPrescription && recordStatus != RecordStatus.CANCELLED
        val saveLabel = if (isPrescription) EnglishStrings.save_prescription else EnglishStrings.procedureGroup.save_active

        assertFalse("Complete button must be hidden for DRUG_PRESCRIPTION", showCompleteButton)
        assertFalse("Cancel button must be hidden for DRUG_PRESCRIPTION", showCancelButton)
        assertEquals("Save Prescription", saveLabel)
    }
}
