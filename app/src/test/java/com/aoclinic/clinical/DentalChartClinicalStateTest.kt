package com.aoclinic.clinical

import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.domain.currentRecordForTooth
import org.junit.Assert.*
import org.junit.Test

class DentalChartClinicalStateTest {

    @Test
    fun test1_OldRctPlusNewerCrownSelectsCrown() {
        val rct = ToothRecordEntity(
            id = "RCT_1",
            toothNumber = 36,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.COMPLETED,
            creationTimestamp = 1000L,
            updatedAt = 1000L,
            clinicId = "C1"
        )
        val crown = ToothRecordEntity(
            id = "CROWN_1",
            toothNumber = 36,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.ACTIVE,
            creationTimestamp = 2000L,
            updatedAt = 2000L,
            clinicId = "C1"
        )
        val records = listOf(rct, crown)
        val selected = records.currentRecordForTooth(36)
        assertNotNull(selected)
        assertEquals("CROWN_1", selected!!.id)
        assertEquals(ProcedureType.CROWN, selected.procedureType)
    }

    @Test
    fun test2_OldRctEditedLaterStillSelectsCrown() {
        val rct = ToothRecordEntity(
            id = "RCT_1",
            toothNumber = 36,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.COMPLETED,
            creationTimestamp = 1000L,
            updatedAt = 3000L, // Edited later!
            clinicId = "C1"
        )
        val crown = ToothRecordEntity(
            id = "CROWN_1",
            toothNumber = 36,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.ACTIVE,
            creationTimestamp = 2000L,
            updatedAt = 2000L,
            clinicId = "C1"
        )
        val records = listOf(rct, crown)
        val selected = records.currentRecordForTooth(36)
        assertNotNull(selected)
        assertEquals("CROWN_1", selected!!.id)
        assertEquals(ProcedureType.CROWN, selected.procedureType)
    }

    @Test
    fun test3_OnlyProcedureExistsAndIsCancelledSelectsNull() {
        val cancelled = ToothRecordEntity(
            id = "CANC_1",
            toothNumber = 36,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.CANCELLED,
            creationTimestamp = 1000L,
            updatedAt = 1000L,
            clinicId = "C1"
        )
        val records = listOf(cancelled)
        val selected = records.currentRecordForTooth(36)
        assertNull("Cancelled record must not be selected as current tooth state", selected)
    }

    @Test
    fun test4_OlderRctPlusNewerCrown_CrownCancelled_RctBecomesCurrent() {
        val rct = ToothRecordEntity(
            id = "RCT_1",
            toothNumber = 36,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.COMPLETED,
            creationTimestamp = 1000L,
            updatedAt = 1000L,
            clinicId = "C1"
        )
        val crownCancelled = ToothRecordEntity(
            id = "CROWN_1",
            toothNumber = 36,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.CANCELLED,
            creationTimestamp = 2000L,
            updatedAt = 2500L,
            clinicId = "C1"
        )
        val records = listOf(rct, crownCancelled)
        val selected = records.currentRecordForTooth(36)
        assertNotNull(selected)
        assertEquals("RCT_1", selected!!.id)
        assertEquals(ProcedureType.RCT, selected.procedureType)
    }

    @Test
    fun test5_OlderRctPlusNewerCrown_RctCancelled_CrownRemainsCurrent() {
        val rctCancelled = ToothRecordEntity(
            id = "RCT_1",
            toothNumber = 36,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.CANCELLED,
            creationTimestamp = 1000L,
            updatedAt = 1500L,
            clinicId = "C1"
        )
        val crown = ToothRecordEntity(
            id = "CROWN_1",
            toothNumber = 36,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.ACTIVE,
            creationTimestamp = 2000L,
            updatedAt = 2000L,
            clinicId = "C1"
        )
        val records = listOf(rctCancelled, crown)
        val selected = records.currentRecordForTooth(36)
        assertNotNull(selected)
        assertEquals("CROWN_1", selected!!.id)
        assertEquals(ProcedureType.CROWN, selected.procedureType)
    }

    @Test
    fun test6_RctCancelledThenReactivatedWithNewerCrownExisting_CrownRemainsCurrent() {
        val rctReactivated = ToothRecordEntity(
            id = "RCT_1",
            toothNumber = 36,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.COMPLETED,
            creationTimestamp = 1000L,
            updatedAt = 3000L, // Reactivated later in Sept
            clinicId = "C1"
        )
        val crown = ToothRecordEntity(
            id = "CROWN_1",
            toothNumber = 36,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.ACTIVE,
            creationTimestamp = 2000L, // March
            updatedAt = 2000L,
            clinicId = "C1"
        )
        val records = listOf(rctReactivated, crown)
        val selected = records.currentRecordForTooth(36)
        assertNotNull(selected)
        assertEquals("CROWN_1", selected!!.id)
        assertEquals(ProcedureType.CROWN, selected.procedureType)
    }

    @Test
    fun test7_LegacyRecordCreationTimestampZero_UsesUpdatedAtFallback() {
        val legacy = ToothRecordEntity(
            id = "LEG_1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.EXISTING,
            creationTimestamp = 0L, // Legacy
            updatedAt = 5000L,
            clinicId = "C1"
        )
        val records = listOf(legacy)
        val selected = records.currentRecordForTooth(16)
        assertNotNull(selected)
        assertEquals("LEG_1", selected!!.id)
    }

    @Test
    fun test8_DeletedRecordNeverSelected() {
        val deleted = ToothRecordEntity(
            id = "DEL_1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            creationTimestamp = 5000L,
            updatedAt = 5000L,
            isDeleted = true,
            clinicId = "C1"
        )
        val records = listOf(deleted)
        val selected = records.currentRecordForTooth(16)
        assertNull("Deleted record must never be selected", selected)
    }

    @Test
    fun test9_MultipleEncountersSameToothChronology() {
        val encA = ToothRecordEntity(
            id = "ENC_A",
            visitId = "VISIT_A",
            toothNumber = 36,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.COMPLETED,
            creationTimestamp = 1000L,
            updatedAt = 1000L,
            clinicId = "C1"
        )
        val encB = ToothRecordEntity(
            id = "ENC_B",
            visitId = "VISIT_B",
            toothNumber = 36,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.ACTIVE,
            creationTimestamp = 3000L,
            updatedAt = 3000L,
            clinicId = "C1"
        )
        val records = listOf(encA, encB)
        val selected = records.currentRecordForTooth(36)
        assertNotNull(selected)
        assertEquals("ENC_B", selected!!.id)
    }
}
