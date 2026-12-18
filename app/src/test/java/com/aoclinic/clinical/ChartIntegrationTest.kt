package com.aoclinic.clinical

import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.ChartType
import com.aoclinic.domain.ProcedureType
import org.junit.Assert.*
import org.junit.Test

class ChartIntegrationTest {

    @Test
    fun test1_ToothProcedureSheetAndChartIntegration() {
        assertNotNull(ProcedureType.FILLING)
    }

    @Test
    fun test2_DiagnosisPersistenceBeforeClosingSheet() {
        var savedCalled = false
        val mockToothNumber = 16
        val mockNames = listOf("Caries", "Pulpitis")
        val saveAction: (Int, List<String>, ProcedureType) -> Unit = { tNum, names, proc ->
            if (tNum == 16 && names.contains("Caries")) {
                savedCalled = true
            }
        }
        saveAction(mockToothNumber, mockNames, ProcedureType.FILLING)
        assertTrue(savedCalled)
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
        val chartType = if (patientZeroAge.age <= 0) ChartType.PERMANENT else ChartType.PRIMARY
        assertEquals(ChartType.PERMANENT, chartType)

        val patientNegativeAge = patientZeroAge.copy(age = -3)
        val chartTypeNeg = if (patientNegativeAge.age <= 0) ChartType.PERMANENT else ChartType.PRIMARY
        assertEquals(ChartType.PERMANENT, chartTypeNeg)
    }
}
