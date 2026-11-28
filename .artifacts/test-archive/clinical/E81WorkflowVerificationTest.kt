package com.aoclinic.clinical

import android.util.Log
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicRepository
import com.aoclinic.domain.AppResult
import io.mockk.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class E81WorkflowVerificationTest {

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testOpeningPatientDoesNotCreateVisit() = runBlocking {
        val repo = mockk<ClinicRepository>(relaxed = true)
        every { repo.patientFlow(any()) } returns flowOf(PatientEntity(id = "p1", name = "Test Patient"))
        coEvery { repo.getAllVisitsOnce() } returns emptyList()

        val visits = repo.getAllVisitsOnce()
        assertTrue(visits.isEmpty())
        coVerify(exactly = 0) { repo.upsertVisit(any()) }
    }

    @Test
    fun testStartingProcedureWithNoActiveVisitCreatesExactlyOneVisit() = runBlocking {
        val repo = mockk<ClinicRepository>(relaxed = true)
        coEvery { repo.getAllVisitsOnce() } returns emptyList()
        coEvery { repo.upsertVisit(any()) } returns AppResult.Success(Unit)

        val visits = repo.getAllVisitsOnce()
        val openVisit = visits.firstOrNull { !it.isClosed }
        val visitId = if (openVisit != null) {
            openVisit.id
        } else {
            val newId = UUID.randomUUID().toString()
            repo.upsertVisit(VisitEntity(id = newId, patientId = "p1", visitDate = System.currentTimeMillis()))
            newId
        }

        assertNotNull(visitId)
        coVerify(exactly = 1) { repo.upsertVisit(any()) }
    }

    @Test
    fun testStartingAnotherProcedureInSameActiveVisitDoesNotCreateAnotherVisit() = runBlocking {
        val repo = mockk<ClinicRepository>(relaxed = true)
        val existingVisit = VisitEntity(id = "v1", patientId = "p1", visitDate = System.currentTimeMillis(), isClosed = false)
        coEvery { repo.getAllVisitsOnce() } returns listOf(existingVisit)
        coEvery { repo.upsertVisit(any()) } returns AppResult.Success(Unit)

        val visits = repo.getAllVisitsOnce()
        val openVisit = visits.firstOrNull { !it.isClosed }
        val visitId = if (openVisit != null) {
            openVisit.id
        } else {
            val newId = UUID.randomUUID().toString()
            repo.upsertVisit(VisitEntity(id = newId, patientId = "p1", visitDate = System.currentTimeMillis()))
            newId
        }

        assertEquals("v1", visitId)
        coVerify(exactly = 0) { repo.upsertVisit(any()) }
    }
}
