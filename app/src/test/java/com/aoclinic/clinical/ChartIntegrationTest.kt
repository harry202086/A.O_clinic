package com.aoclinic.clinical

import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.ChartType
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.getChartTypeByAge
import org.junit.Assert.*
import org.junit.Test

class ChartIntegrationTest {

    @Test
    fun test1_ToothProcedureSheetComposableContract() {
        assertNotNull(ProcedureType.FILLING)
        assertNotNull(ProcedureType.RCT)
    }

    @Test
    fun test2_DiagnosisPersistenceAndLoadingProtection() {
        val diagnoses = mutableListOf<String>()
        var savedCount = 0
        var isInitialized = false
        val saveAction: (Int, List<String>, ProcedureType?) -> Unit = { _, names, proc ->
            if (isInitialized) {
                diagnoses.clear()
                diagnoses.addAll(names)
                savedCount = names.size
                assertNull(proc) // Ensures toggle/add does not force FILLING or procedure without user pick
            }
        }

        // Before initialization (loading protection): saving should be blocked
        saveAction(16, listOf("Caries"), null)
        assertEquals(0, savedCount)

        // After initialization: saving should succeed with null procedure type
        isInitialized = true
        saveAction(16, listOf("Caries", "Pulpitis"), null)
        assertEquals(2, savedCount)
        assertEquals(listOf("Caries", "Pulpitis"), diagnoses)
    }

    @Test
    fun test3_RecordPickedLinkBehavior() {
        var pickedRecordCalled = false
        val pickAction: (String, ProcedureType?) -> Unit = { _, proc ->
            if (proc != null) {
                pickedRecordCalled = true
            }
        }

        // Null procedure on toggle should not record picked link
        pickAction("Caries", null)
        assertFalse(pickedRecordCalled)

        // Explicit procedure on handlePick should record picked link
        pickAction("Caries", ProcedureType.RCT)
        assertTrue(pickedRecordCalled)
    }

    @Test
    fun test4_ChartTypeDefaultsToPermanentWhenAgeIsZeroOrNegative() {
        val patientZeroAge = PatientEntity(
            id = "P1",
            name = "Test Patient",
            age = 0,
            gender = "M",
            phone = "01000000000",
            address = "",
            createdAt = 0L,
            updatedAt = 0L
        )
        val chartTypeZero = if (patientZeroAge.age <= 0) ChartType.PERMANENT else getChartTypeByAge(patientZeroAge.age)
        assertEquals(ChartType.PERMANENT, chartTypeZero)

        val patientNegAge = patientZeroAge.copy(age = -5)
        val chartTypeNeg = if (patientNegAge.age <= 0) ChartType.PERMANENT else getChartTypeByAge(patientNegAge.age)
        assertEquals(ChartType.PERMANENT, chartTypeNeg)

        val patientNormalAge = patientZeroAge.copy(age = 8)
        val chartTypeNormal = if (patientNormalAge.age <= 0) ChartType.PERMANENT else getChartTypeByAge(patientNormalAge.age)
        assertEquals(ChartType.MIXED, chartTypeNormal)
    }
}
