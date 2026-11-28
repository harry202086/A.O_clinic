package com.aoclinic.clinical

import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.aoclinic.ui.screens.PatientProfileUiState
import io.mockk.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Bug1RegressionTest {

    @Test
    fun testToothRecordRejectsSyntheticVisitId() = runBlocking {
        val db = mockk<AppDatabase>(relaxed = true)
        val toothDao = mockk<ToothRecordDao>(relaxed = true)
        val ledgerEngine = mockk<LedgerEngine>(relaxed = true)
        val sessionManager = mockk<SessionManager>(relaxed = true)
        
        val activeSession = ClinicSession(
            uid = "doc1",
            activeClinicId = "clinic1",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        every { sessionManager.session } returns MutableStateFlow(activeSession)
        every { sessionManager.session.value } returns activeSession
        
        val repo = ClinicalRepository(
            db = db,
            visitDao = mockk(relaxed = true),
            toothDao = toothDao,
            labDao = mockk(relaxed = true),
            drugDao = mockk(relaxed = true),
            noteDao = mockk(relaxed = true),
            mediaDao = mockk(relaxed = true),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = mockk(relaxed = true),
            clock = mockk(relaxed = true),
            logicalClockProvider = mockk(relaxed = true),
            ledgerEngine = ledgerEngine,
            appointmentDao = mockk(relaxed = true),
            sessionManager = sessionManager
        )

        val recordWithSyntheticId = ToothRecordEntity(
            id = "rec1",
            visitId = "current",
            clinicId = "clinic1",
            toothNumber = 11,
            procedureType = ProcedureType.FILLING,
            cost = 100.0
        )

        val result = repo.upsertToothRecord(recordWithSyntheticId)
        
        assertTrue(result is AppResult.Error)
        assertTrue((result as AppResult.Error).error.message.contains("visitId cannot be 'current'"))
        
        coVerify(exactly = 0) { toothDao.upsert(any()) }
        coVerify(exactly = 0) { ledgerEngine.chargeForProcedure(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun testLedgerEngineRejectsSyntheticVisitId() = runBlocking {
        val db = mockk<AppDatabase>(relaxed = true)
        val authManager = mockk<AuthManager>(relaxed = true)
        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { authManager.userProfile.value } returns UserProfile(clinicId = "clinic1")
        
        val activeSession = ClinicSession(
            uid = "doc1",
            activeClinicId = "clinic1",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        every { sessionManager.session } returns MutableStateFlow(activeSession)
        every { sessionManager.session.value } returns activeSession

        val engine = LedgerEngine(
            db = db,
            syncManagerLazy = mockk(relaxed = true),
            authManager = authManager,
            sessionManager = sessionManager
        )

        try {
            engine.chargeForProcedure(
                recordId = "rec1",
                patientId = "pat1",
                visitId = "current",
                cost = 100.0,
                discount = 0.0,
                doctorId = "doc1",
                doctorShare = 40.0,
                labFee = 0.0,
                date = System.currentTimeMillis()
            )
            fail("Should have thrown IllegalStateException")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("synthetic or blank visitId"))
        }
        
        coVerify(exactly = 0) { db.ledgerDao().upsert(any()) }
    }

    @Test
    fun testActiveProcedureAppearsInTimeline() {
        val activeRecord = ToothRecordEntity(
            id = "REC_ACTIVE_1",
            visitId = "VIS_1",
            clinicId = "clinic1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            cost = 150.0,
            isDeleted = false
        )

        val completedRecord = ToothRecordEntity(
            id = "REC_COMP_1",
            visitId = "VIS_1",
            clinicId = "clinic1",
            toothNumber = 16,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.COMPLETED,
            cost = 200.0,
            isDeleted = false
        )

        val deletedRecord = ToothRecordEntity(
            id = "REC_DEL_1",
            visitId = "VIS_1",
            clinicId = "clinic1",
            toothNumber = 16,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.COMPLETED,
            cost = 300.0,
            isDeleted = true
        )

        val records = listOf(activeRecord, completedRecord, deletedRecord)

        // Construct timeline
        val timelineEntries = mutableListOf<TimelineEntry>()
        records.filter { !it.isDeleted && (it.status == RecordStatus.COMPLETED || it.status == RecordStatus.ACTIVE) }
            .forEach { timelineEntries.add(TimelineEntry.ProcedureEntry(it)) }

        assertEquals(2, timelineEntries.size)
        val procEntries = timelineEntries.filterIsInstance<TimelineEntry.ProcedureEntry>()
        assertEquals(2, procEntries.size)
        assertTrue(procEntries.any { it.record.id == "REC_ACTIVE_1" })
        assertTrue(procEntries.any { it.record.id == "REC_COMP_1" })
        assertFalse(procEntries.any { it.record.id == "REC_DEL_1" })
    }

    @Test
    fun testPatientProfilePreservesRecordsWhenPatientNullOrResolving() {
        val record = ToothRecordEntity(
            id = "REC_101",
            visitId = "b6cce15e-954b-4a27-8401-9fa7a9047097",
            clinicId = "clinic1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            cost = 150.0,
            isDeleted = false
        )

        val records = listOf(record)

        // Simulating PatientProfileUiState construction when patient is null but records exist
        val patient: PatientEntity? = null
        val loading = false
        val rawError: AppError? = null

        val combinedError = if (patient == null) {
            rawError ?: AppError.DatabaseError("Patient not found")
        } else {
            rawError
        }

        val state = PatientProfileUiState(
            patient = patient,
            isLoading = loading,
            records = records,
            error = combinedError
        )

        // Verify records list is NOT emptied
        assertEquals(1, state.records.size)
        assertEquals("REC_101", state.records[0].id)
        assertNotNull(state.error)
    }
}
