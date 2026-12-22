package com.aoclinic.ui.screens.patient

import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import org.junit.Assert.*
import org.junit.Test

class PatientRxCountTest {

    @Test
    fun testCountedEncounterRowsExcludesDrugPrescription() {
        val fillingRecord = ToothRecordEntity(
            id = "R1",
            clinicId = "C1",
            visitId = "V1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING
        )
        val rxRecord = ToothRecordEntity(
            id = "R2",
            clinicId = "C1",
            visitId = "V1",
            toothNumber = 0,
            procedureType = ProcedureType.DRUG_PRESCRIPTION
        )
        val rows = listOf(fillingRecord to false, rxRecord to false)
        assertEquals(1, countedEncounterRows(rows))
    }

    @Test
    fun testIsUnfinishedExcludesActiveDrugPrescription() {
        val rxRecord = ToothRecordEntity(
            id = "R1",
            clinicId = "C1",
            visitId = "V1",
            toothNumber = 0,
            procedureType = ProcedureType.DRUG_PRESCRIPTION,
            status = RecordStatus.ACTIVE,
            isClosed = false
        )
        val fillingRecord = ToothRecordEntity(
            id = "R2",
            clinicId = "C1",
            visitId = "V1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            isClosed = false
        )
        assertFalse(isUnfinished(rxRecord))
        assertTrue(isUnfinished(fillingRecord))
    }

    @Test
    fun testToothBadgeTextFormatting() {
        assertEquals("Rx", toothBadgeText(0, ProcedureType.DRUG_PRESCRIPTION, "ALL", "Rx"))
        assertEquals("ALL", toothBadgeText(0, ProcedureType.FILLING, "ALL", "Rx"))
        assertEquals("16", toothBadgeText(16, ProcedureType.FILLING, "ALL", "Rx"))
        assertEquals("16", toothBadgeText(16, ProcedureType.DRUG_PRESCRIPTION, "ALL", "Rx"))
    }
}
