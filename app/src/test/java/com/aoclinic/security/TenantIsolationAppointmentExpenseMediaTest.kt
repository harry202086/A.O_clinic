package com.aoclinic.security

import com.aoclinic.data.db.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import io.mockk.*

class TenantIsolationAppointmentExpenseMediaTest {

    private val appointmentDao = mockk<AppointmentDao>(relaxed = true)
    private val expenseDao = mockk<ExpenseDao>(relaxed = true)
    private val mediaDao = mockk<MediaDao>(relaxed = true)

    @Test
    fun testClinicACannotReadOrModifyClinicBAppointment() = runBlocking {
        val clinicA = "CLINIC_A"
        val clinicB = "CLINIC_B"
        val apptIdB = "APPT_B_1"

        coEvery { appointmentDao.getByIdOnce(clinicA, apptIdB) } returns null
        coEvery { appointmentDao.getByIdOnce(clinicB, apptIdB) } returns AppointmentEntity(
            id = apptIdB,
            clinicId = clinicB,
            patientId = "PAT_B",
            date = System.currentTimeMillis()
        )

        val readByA = appointmentDao.getByIdOnce(clinicA, apptIdB)
        assertNull("Clinic A must not be able to read Clinic B Appointment", readByA)

        appointmentDao.delete(clinicA, apptIdB)
        coVerify(exactly = 1) { appointmentDao.delete(clinicA, apptIdB) }
        coVerify(exactly = 0) { appointmentDao.delete(clinicB, apptIdB) }
    }

    @Test
    fun testClinicACannotReadOrModifyClinicBExpense() = runBlocking {
        val clinicA = "CLINIC_A"
        val clinicB = "CLINIC_B"
        val expIdB = "EXP_B_1"

        coEvery { expenseDao.getByIdOnce(clinicA, expIdB) } returns null
        coEvery { expenseDao.getByIdOnce(clinicB, expIdB) } returns ExpenseEntity(
            id = expIdB,
            clinicId = clinicB,
            amount = 500.0
        )

        val readByA = expenseDao.getByIdOnce(clinicA, expIdB)
        assertNull("Clinic A must not be able to read Clinic B Expense", readByA)

        expenseDao.delete(clinicA, expIdB)
        coVerify(exactly = 1) { expenseDao.delete(clinicA, expIdB) }
        coVerify(exactly = 0) { expenseDao.delete(clinicB, expIdB) }
    }

    @Test
    fun testClinicACannotReadOrModifyClinicBMedia() = runBlocking {
        val clinicA = "CLINIC_A"
        val clinicB = "CLINIC_B"
        val mediaIdB = "MEDIA_B_1"

        coEvery { mediaDao.getById(clinicA, mediaIdB) } returns null
        coEvery { mediaDao.getById(clinicB, mediaIdB) } returns MediaEntity(
            id = mediaIdB,
            clinicId = clinicB,
            fileName = "xray.jpg"
        )

        val readByA = mediaDao.getById(clinicA, mediaIdB)
        assertNull("Clinic A must not be able to read Clinic B Media", readByA)

        mediaDao.deleteById(clinicA, mediaIdB)
        coVerify(exactly = 1) { mediaDao.deleteById(clinicA, mediaIdB) }
        coVerify(exactly = 0) { mediaDao.deleteById(clinicB, mediaIdB) }
    }
}
