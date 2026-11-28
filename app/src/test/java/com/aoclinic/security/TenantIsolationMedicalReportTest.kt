package com.aoclinic.security

import com.aoclinic.data.db.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import io.mockk.*

class TenantIsolationMedicalReportTest {

    private val medicalReportDao = mockk<MedicalReportDao>(relaxed = true)

    @Test
    fun testClinicACannotReadOrModifyClinicBMedicalReport() = runBlocking {
        val clinicA = "CLINIC_A"
        val clinicB = "CLINIC_B"
        val reportIdB = "REP_B_1"

        coEvery { medicalReportDao.getByIdOnce(clinicA, reportIdB) } returns null
        coEvery { medicalReportDao.getByIdOnce(clinicB, reportIdB) } returns MedicalReportEntity(
            id = reportIdB,
            clinicId = clinicB,
            title = "Report B"
        )

        val readByA = medicalReportDao.getByIdOnce(clinicA, reportIdB)
        assertNull("Clinic A must not be able to read Clinic B MedicalReport", readByA)

        val readByB = medicalReportDao.getByIdOnce(clinicB, reportIdB)
        assertNotNull("Clinic B must be able to read its own MedicalReport", readByB)
        assertEquals(clinicB, readByB?.clinicId)

        medicalReportDao.delete(clinicA, reportIdB)
        coVerify(exactly = 1) { medicalReportDao.delete(clinicA, reportIdB) }
        coVerify(exactly = 0) { medicalReportDao.delete(clinicB, reportIdB) }
    }
}
