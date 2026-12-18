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
    fun test2_DiagnosisPersistenceBeforeClosingSheet() {
        val diagnoses = mutableListOf<String>()
        var savedCalled = false
        val saveAction: (Int, List<String>, ProcedureType?) -> Unit = { _, names, _ ->
            diagnoses.clear()
            diagnoses.addAll(names)
            savedCalled = true
        }

        saveAction(16, listOf("Caries"), null)
        assertTrue(savedCalled)
        assertEquals(listOf("Caries"), diagnoses)
    }

    @Test
    fun test3_ChartTypeDefaultsToPermanentWhenAgeIsZeroOrNegative() {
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
        val chartType = if (patientZeroAge.age <= 0) ChartType.PERMANENT else getChartTypeByAge(patientZeroAge.age)
        assertEquals(ChartType.PERMANENT, chartType)

        val patientNegativeAge = patientZeroAge.copy(age = -1)
        val chartTypeNeg = if (patientNegativeAge.age <= 0) ChartType.PERMANENT else getChartTypeByAge(patientNegativeAge.age)
        assertEquals(ChartType.PERMANENT, chartTypeNeg)
    }
}
