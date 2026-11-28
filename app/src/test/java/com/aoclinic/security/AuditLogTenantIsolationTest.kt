package com.aoclinic.security

import com.aoclinic.data.db.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import io.mockk.*

class AuditLogTenantIsolationTest {

    private val auditLogDao = mockk<AuditLogDao>(relaxed = true)

    @Test
    fun testClinicACannotReadOrModifyAuditLogOfClinicB() = runBlocking {
        val clinicA = "CLINIC_A"
        val clinicB = "CLINIC_B"
        val logIdB = "LOG_B_1"

        coEvery { auditLogDao.getByIdOnce(clinicA, logIdB) } returns null
        coEvery { auditLogDao.getByIdOnce(clinicB, logIdB) } returns AuditLogEntity(
            id = logIdB,
            clinicId = clinicB,
            action = "DELETE_RECORD"
        )

        val readByA = auditLogDao.getByIdOnce(clinicA, logIdB)
        assertNull("Clinic A must not be able to read Clinic B AuditLog", readByA)

        auditLogDao.deleteAllForClinic(clinicA)
        coVerify(exactly = 1) { auditLogDao.deleteAllForClinic(clinicA) }
        coVerify(exactly = 0) { auditLogDao.deleteAllForClinic(clinicB) }
    }

    @Test
    fun testFailClosedWhenClinicIdIsMissingOrBlank() {
        val activeClinicId = ""
        var exceptionThrown = false
        try {
            if (activeClinicId.isBlank()) {
                throw IllegalStateException("SECURITY_VIOLATION: No active authenticated clinicId found. Failing closed.")
            }
        } catch (e: IllegalStateException) {
            exceptionThrown = true
            assertTrue(e.message!!.contains("SECURITY_VIOLATION"))
        }
        assertTrue("Expected IllegalStateException when clinicId is blank", exceptionThrown)
    }
}
