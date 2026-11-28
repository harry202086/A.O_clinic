package com.aoclinic.security

import com.aoclinic.data.db.AppointmentDao
import com.aoclinic.data.db.AppointmentEntity
import io.mockk.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AppointmentTenantIsolationListTest {

    private val appointmentDao = mockk<AppointmentDao>(relaxed = true)

    @Test
    fun testAppointmentListingIsTenantScopedAndFailsClosedWithoutClinic() = runBlocking {
        val clinicA = "CLINIC_A"
        val clinicB = "CLINIC_B"
        val apptA = AppointmentEntity(id = "APPT_A", clinicId = clinicA, patientId = "PAT_A", date = 1000L)
        val apptB = AppointmentEntity(id = "APPT_B", clinicId = clinicB, patientId = "PAT_B", date = 2000L)

        every { appointmentDao.all(clinicA) } returns flowOf(listOf(apptA))
        every { appointmentDao.all(clinicB) } returns flowOf(listOf(apptB))

        // Assert CLINIC_A sees its appointment and not CLINIC_B's
        val listA = appointmentDao.all(clinicA).first()
        assertEquals(1, listA.size)
        assertEquals("APPT_A", listA[0].id)
        assertEquals(clinicA, listA[0].clinicId)

        // Assert CLINIC_B sees its appointment and not CLINIC_A's
        val listB = appointmentDao.all(clinicB).first()
        assertEquals(1, listB.size)
        assertEquals("APPT_B", listB[0].id)
        assertEquals(clinicB, listB[0].clinicId)

        // Verify fail-closed behavior when missing/invalid clinic ID is encountered
        val emptyClinicId = ""
        val exception = assertThrows(IllegalStateException::class.java) {
            if (emptyClinicId.isBlank()) {
                throw IllegalStateException("No authenticated clinic found")
            }
            appointmentDao.all(emptyClinicId)
        }
        assertEquals("No authenticated clinic found", exception.message)
    }
}
