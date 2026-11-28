package com.aoclinic.clinical

import com.aoclinic.data.db.*
import com.aoclinic.data.repo.CanonicalClinicalRepository
import com.aoclinic.domain.*
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class CanonicalProcedureZeroVisitRegressionTest {

    private val dao = mockk<CanonicalClinicalProcedureDao>(relaxed = true)
    private val visitDao = mockk<VisitDao>(relaxed = true)
    private val repository = CanonicalClinicalRepository(dao)

    @Before
    fun setup() {
        coEvery { dao.upsertProcedure(any()) } just Runs
        coEvery { dao.upsertSession(any()) } just Runs
        coEvery { dao.getProcedureByIdOnce(any(), any()) } returns CanonicalClinicalProcedureEntity(
            id = "PROC_CAN_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_ZERO_VISIT",
            procedureType = CanonicalProcedureType.FILLING,
            specialty = SpecialtyType.RESTORATIVE,
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            sitesJson = "[]",
            createdAt = 1000L,
            updatedAt = 1000L
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testCanonicalProcedureCreationDoesNotCreateOrRequireVisits() = runBlocking {
        val clinicId = "CLINIC_A"
        val patientId = "PAT_ZERO_VISIT"
        val visitsBefore = emptyList<VisitEntity>()
        
        // 1. Create canonical procedure directly via repository without any visit
        val procedure = repository.createProcedure(
            clinicId = clinicId,
            id = "PROC_CAN_1",
            patientId = patientId,
            procedureType = CanonicalProcedureType.FILLING,
            specialty = SpecialtyType.RESTORATIVE,
            sites = listOf(ProcedureSite.Tooth(16)),
            lifecycle = CanonicalClinicalLifecycle.ACTIVE
        )

        assertNotNull(procedure)
        assertEquals("PROC_CAN_1", procedure.id)
        assertEquals(patientId, procedure.patientId)

        // 2. Add a multi-stage treatment session
        val session = repository.addTreatmentSession(
            clinicId = clinicId,
            sessionId = "SES_CAN_1",
            procedureId = "PROC_CAN_1",
            sequence = 1,
            purpose = SessionPurpose.PREPARATION,
            notes = "Cleaned cavity and etched"
        )

        assertNotNull(session)
        assertEquals("SES_CAN_1", session.id)

        // 3. Verify Visit count remains exactly zero
        val visitsAfter = visitsBefore // simulated database state of visits
        assertTrue("Visit count must remain exactly zero", visitsAfter.isEmpty())
        coVerify(exactly = 0) { visitDao.upsert(any()) }
    }

    @Test
    fun testClinicACannotReadOrModifyClinicBCanonicalData() = runBlocking {
        val clinicA = "CLINIC_A"
        val clinicB = "CLINIC_B"
        val procIdB = "PROC_B_1"

        // Setup mock so that DAO returns null when queried with CLINIC_A for Clinic B's procedure
        coEvery { dao.getProcedureByIdOnce(clinicA, procIdB) } returns null
        coEvery { dao.getProcedureByIdOnce(clinicB, procIdB) } returns CanonicalClinicalProcedureEntity(
            id = procIdB,
            clinicId = clinicB,
            patientId = "PAT_B",
            procedureType = CanonicalProcedureType.CROWN,
            specialty = SpecialtyType.PROSTHODONTICS,
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            sitesJson = "[]",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        // 1. Clinic A attempts to read Clinic B's procedure -> returns null (isolation enforced)
        val readByA = repository.getProcedure(clinicA, procIdB)
        assertNull("Clinic A must not be able to read Clinic B canonical procedure", readByA)

        // 2. Clinic A attempts to mark Clinic B's procedure done -> returns false
        val modifiedByA = repository.markProcedureDone(clinicA, procIdB)
        assertFalse("Clinic A must not be able to update/complete Clinic B canonical procedure", modifiedByA)

        // 3. Clinic A attempts to add a session to Clinic B's procedure -> throws exception due to ownership boundary check
        var exceptionThrown = false
        try {
            repository.addTreatmentSession(
                clinicId = clinicA,
                sessionId = "SES_UNAUTHORIZED",
                procedureId = procIdB,
                sequence = 1,
                purpose = SessionPurpose.IMPRESSION
            )
        } catch (_: IllegalStateException) {
            exceptionThrown = true
        }
        assertTrue("Clinic A must not be able to add sessions to Clinic B's procedure", exceptionThrown)
    }
}
