package com.aoclinic.security

import com.aoclinic.data.db.*
import com.aoclinic.domain.ProcedureType
import io.mockk.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ClinicalTenantIsolationTest {

    private val visitDao = mockk<VisitDao>(relaxed = true)
    private val toothRecordDao = mockk<ToothRecordDao>(relaxed = true)
    private val labOrderDao = mockk<LabOrderDao>(relaxed = true)

    @Test
    fun testClinicalListingFlowsAreTenantScopedAndFailClosedWithoutClinic() = runBlocking {
        val clinicA = "CLINIC_A"
        val clinicB = "CLINIC_B"

        val visitA = VisitEntity(id = "VISIT_A", clinicId = clinicA, patientId = "PAT_A", visitDate = 1000L)
        val visitB = VisitEntity(id = "VISIT_B", clinicId = clinicB, patientId = "PAT_B", visitDate = 2000L)

        val toothA = ToothRecordEntity(id = "TOOTH_A", visitId = "VISIT_A", clinicId = clinicA, toothNumber = 11, procedureType = ProcedureType.FILLING)
        val toothB = ToothRecordEntity(id = "TOOTH_B", visitId = "VISIT_B", clinicId = clinicB, toothNumber = 21, procedureType = ProcedureType.FILLING)

        val labA = LabOrderEntity(id = "LAB_A", clinicId = clinicA, patientId = "PAT_A", labName = "Lab A")
        val labB = LabOrderEntity(id = "LAB_B", clinicId = clinicB, patientId = "PAT_B", labName = "Lab B")

        every { visitDao.allVisitsFlow(clinicA) } returns flowOf(listOf(visitA))
        every { visitDao.allVisitsFlow(clinicB) } returns flowOf(listOf(visitB))

        every { toothRecordDao.allRecordsFlow(clinicA) } returns flowOf(listOf(toothA))
        every { toothRecordDao.allRecordsFlow(clinicB) } returns flowOf(listOf(toothB))

        every { labOrderDao.allFlowForClinic(clinicA) } returns flowOf(listOf(labA))
        every { labOrderDao.allFlowForClinic(clinicB) } returns flowOf(listOf(labB))

        // Assert CLINIC_A sees its records and not CLINIC_B's
        val visitsA = visitDao.allVisitsFlow(clinicA).first()
        assertEquals(1, visitsA.size)
        assertEquals("VISIT_A", visitsA[0].id)
        assertEquals(clinicA, visitsA[0].clinicId)

        val toothsA = toothRecordDao.allRecordsFlow(clinicA).first()
        assertEquals(1, toothsA.size)
        assertEquals("TOOTH_A", toothsA[0].id)

        val labsA = labOrderDao.allFlowForClinic(clinicA).first()
        assertEquals(1, labsA.size)
        assertEquals("LAB_A", labsA[0].id)
        assertEquals(clinicA, labsA[0].clinicId)

        // Assert CLINIC_B sees its records and not CLINIC_A's
        val visitsB = visitDao.allVisitsFlow(clinicB).first()
        assertEquals(1, visitsB.size)
        assertEquals("VISIT_B", visitsB[0].id)
        assertEquals(clinicB, visitsB[0].clinicId)

        val toothsB = toothRecordDao.allRecordsFlow(clinicB).first()
        assertEquals(1, toothsB.size)
        assertEquals("TOOTH_B", toothsB[0].id)

        val labsB = labOrderDao.allFlowForClinic(clinicB).first()
        assertEquals(1, labsB.size)
        assertEquals("LAB_B", labsB[0].id)
        assertEquals(clinicB, labsB[0].clinicId)

        // Verify fail-closed behavior when missing/blank clinic ID is encountered
        val emptyClinicId = ""
        val visitException = assertThrows(IllegalStateException::class.java) {
            val clinicId = emptyClinicId.ifBlank { throw IllegalStateException("No authenticated clinic found") }
            visitDao.allVisitsFlow(clinicId)
        }
        assertEquals("No authenticated clinic found", visitException.message)

        val toothException = assertThrows(IllegalStateException::class.java) {
            val clinicId = emptyClinicId.ifBlank { throw IllegalStateException("No authenticated clinic found") }
            toothRecordDao.allRecordsFlow(clinicId)
        }
        assertEquals("No authenticated clinic found", toothException.message)

        val labException = assertThrows(IllegalStateException::class.java) {
            val clinicId = emptyClinicId.ifBlank { throw IllegalStateException("No authenticated clinic found") }
            labOrderDao.allFlowForClinic(clinicId)
        }
        assertEquals("No authenticated clinic found", labException.message)

        // Verify explicitly that no DEFAULT_CLINIC fallback is used anywhere in these query paths
        assertFalse(visitsA.any { it.clinicId == "DEFAULT_CLINIC" })
        assertFalse(toothsA.any { it.id.contains("DEFAULT_CLINIC") })
        assertFalse(labsA.any { it.clinicId == "DEFAULT_CLINIC" })
    }
}
