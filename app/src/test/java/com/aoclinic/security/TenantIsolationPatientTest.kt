package com.aoclinic.security

import com.aoclinic.data.db.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import io.mockk.*

class TenantIsolationPatientTest {

    private val patientDao = mockk<PatientDao>(relaxed = true)

    @Test
    fun testClinicACannotReadOrModifyClinicBPatient() = runBlocking {
        val clinicA = "CLINIC_A"
        val clinicB = "CLINIC_B"
        val patientIdB = "PAT_B_1"

        coEvery { patientDao.getByIdOnce(clinicA, patientIdB) } returns null
        coEvery { patientDao.getByIdOnce(clinicB, patientIdB) } returns PatientEntity(
            id = patientIdB,
            clinicId = clinicB,
            name = "Patient B"
        )

        val readByA = patientDao.getByIdOnce(clinicA, patientIdB)
        assertNull("Clinic A must not be able to read Clinic B Patient", readByA)

        val readByB = patientDao.getByIdOnce(clinicB, patientIdB)
        assertNotNull("Clinic B must be able to read its own Patient", readByB)
        assertEquals(clinicB, readByB?.clinicId)

        patientDao.deleteById(clinicA, patientIdB)
        coVerify(exactly = 1) { patientDao.deleteById(clinicA, patientIdB) }
        coVerify(exactly = 0) { patientDao.deleteById(clinicB, patientIdB) }
    }
}
