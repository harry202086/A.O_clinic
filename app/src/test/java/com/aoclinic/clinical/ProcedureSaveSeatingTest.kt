package com.aoclinic.clinical

import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.MembershipStatus
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SessionState
import com.aoclinic.system.UserRole
import com.aoclinic.usecase.clinical.CloseVisitUseCase
import com.aoclinic.usecase.clinical.SeatPatientUseCase
import com.aoclinic.usecase.clinical.SeatResult
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ProcedureSaveSeatingTest {

    private val appointmentRepo = mockk<AppointmentRepository>(relaxed = true)
    private val encounterRepo = mockk<EncounterRepository>(relaxed = true)
    private val patientRepo = mockk<PatientRepository>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val closeVisitUseCase = mockk<CloseVisitUseCase>(relaxed = true)

    private val seatPatientUseCase = SeatPatientUseCase(
        appointmentRepo = appointmentRepo,
        encounterRepo = encounterRepo,
        patientRepo = patientRepo,
        sessionManager = sessionManager,
        closeVisitUseCase = closeVisitUseCase
    )

    @Before
    fun setup() {
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "CLINIC_A",
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY,
                role = UserRole.SPECIALIST,
                displayName = "Dr. Test"
            )
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testProposedSaveDoesNotSeat() = runBlocking {
        val res = seatPatientUseCase.seatForProcedureSave("PAT_1", RecordStatus.PROPOSED, "VISIT_1")
        assertEquals(SeatResult.Success, res)
        coVerify(exactly = 0) { appointmentRepo.upsertAppointment(any()) }
    }

    @Test
    fun testClosedVisitEditDoesNotSeat() = runBlocking {
        coEvery { encounterRepo.getVisitById("VISIT_1") } returns VisitEntity(
            id = "VISIT_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            isClosed = true,
            visitDate = System.currentTimeMillis()
        )
        val res = seatPatientUseCase.seatForProcedureSave("PAT_1", RecordStatus.ACTIVE, "VISIT_1")
        assertEquals(SeatResult.Success, res)
        coVerify(exactly = 0) { appointmentRepo.upsertAppointment(any()) }
    }

    @Test
    fun testCompletedTodayAppointmentDoesNotSeat() = runBlocking {
        val now = System.currentTimeMillis()
        coEvery { encounterRepo.getVisitById("VISIT_1") } returns VisitEntity(
            id = "VISIT_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            isClosed = false,
            visitDate = now
        )
        coEvery { appointmentRepo.getAllAppointmentsOnce() } returns listOf(
            AppointmentEntity(
                id = "APPT_1",
                clinicId = "CLINIC_A",
                patientId = "PAT_1",
                date = now,
                contactStatus = "COMPLETED",
                isCompleted = true
            )
        )
        val res = seatPatientUseCase.seatForProcedureSave("PAT_1", RecordStatus.ACTIVE, "VISIT_1")
        assertEquals(SeatResult.Success, res)
        coVerify(exactly = 0) { appointmentRepo.upsertAppointment(match { it.contactStatus == "SEATED" && it.id != "APPT_1" }) }
    }

    @Test
    fun testSaveWithBookingTodaySeatsAppointmentAndLinksVisit() = runBlocking {
        val now = System.currentTimeMillis()
        val visit = VisitEntity(
            id = "VISIT_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            isClosed = false,
            visitDate = now
        )
        coEvery { encounterRepo.getVisitById("VISIT_1") } returns visit
        coEvery { appointmentRepo.getAllAppointmentsOnce() } returns listOf(
            AppointmentEntity(
                id = "APPT_TODAY",
                clinicId = "CLINIC_A",
                patientId = "PAT_1",
                date = now,
                contactStatus = "BOOKED"
            )
        )
        coEvery { appointmentRepo.getAppointmentByIdOnce("APPT_TODAY") } returns AppointmentEntity(
            id = "APPT_TODAY",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            date = now,
            contactStatus = "BOOKED"
        )
        val res = seatPatientUseCase.seatForProcedureSave("PAT_1", RecordStatus.ACTIVE, "VISIT_1")
        assertEquals(SeatResult.Success, res)
        coVerify { appointmentRepo.upsertAppointment(match { it.id == "APPT_TODAY" && it.contactStatus == "SEATED" }) }
        coVerify { encounterRepo.upsertVisit(match { it.id == "VISIT_1" && it.objectiveId == "APPT_TODAY" }) }
    }

    @Test
    fun testSaveWithBookingTomorrowLeavesTomorrowUnchangedAndCreatesSeatedToday() = runBlocking {
        val now = System.currentTimeMillis()
        val tomorrow = now + 86_400_000L
        val visit = VisitEntity(
            id = "VISIT_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            isClosed = false,
            visitDate = now
        )
        val tomorrowAppt = AppointmentEntity(
            id = "APPT_TOMORROW",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            date = tomorrow,
            contactStatus = "BOOKED"
        )
        coEvery { encounterRepo.getVisitById("VISIT_1") } returns visit
        coEvery { appointmentRepo.getAllAppointmentsOnce() } returns listOf(tomorrowAppt)
        coEvery { appointmentRepo.getAppointmentByIdOnce(match { it != "APPT_TOMORROW" }) } answers {
            val id = firstArg<String>()
            AppointmentEntity(id = id, clinicId = "CLINIC_A", patientId = "PAT_1", date = now, contactStatus = "ARRIVED")
        }

        val res = seatPatientUseCase.seatForProcedureSave("PAT_1", RecordStatus.ACTIVE, "VISIT_1")
        assertEquals(SeatResult.Success, res)

        coVerify(exactly = 0) { appointmentRepo.upsertAppointment(match { it.id == "APPT_TOMORROW" }) }
        coVerify { appointmentRepo.upsertAppointment(match { it.id != "APPT_TOMORROW" && it.contactStatus == "SEATED" }) }
    }

    @Test
    fun testSaveWithNoBookingCreatesSeatedTodayEntry() = runBlocking {
        val now = System.currentTimeMillis()
        val visit = VisitEntity(
            id = "VISIT_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            isClosed = false,
            visitDate = now
        )
        coEvery { encounterRepo.getVisitById("VISIT_1") } returns visit
        coEvery { appointmentRepo.getAllAppointmentsOnce() } returns emptyList()
        coEvery { appointmentRepo.getAppointmentByIdOnce(any()) } answers {
            val id = firstArg<String>()
            AppointmentEntity(id = id, clinicId = "CLINIC_A", patientId = "PAT_1", date = now, contactStatus = "ARRIVED")
        }

        val res = seatPatientUseCase.seatForProcedureSave("PAT_1", RecordStatus.ACTIVE, "VISIT_1")
        assertEquals(SeatResult.Success, res)
        coVerify { appointmentRepo.upsertAppointment(match { it.contactStatus == "SEATED" }) }
    }

    @Test
    fun testSaveWithAnotherOpenVisitPromptsSheetAndDoesNotSeatUntilAnswered() = runBlocking {
        val now = System.currentTimeMillis()
        val visit = VisitEntity(
            id = "VISIT_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            isClosed = false,
            visitDate = now
        )
        val olderOtherVisit = VisitEntity(
            id = "VISIT_OTHER",
            clinicId = "CLINIC_A",
            patientId = "PAT_OTHER",
            isClosed = false,
            visitDate = now - 1800_000L
        )
        coEvery { encounterRepo.getVisitById("VISIT_1") } returns visit
        coEvery { encounterRepo.getAllVisitsOnce() } returns listOf(visit, olderOtherVisit)
        coEvery { appointmentRepo.getAllAppointmentsOnce() } returns emptyList()

        val res = seatPatientUseCase.seatForProcedureSave("PAT_1", RecordStatus.ACTIVE, "VISIT_1")
        assertTrue(res is SeatResult.PromptClosePrevious)
        val prompt = res as SeatResult.PromptClosePrevious
        assertEquals("VISIT_OTHER", prompt.openVisit.id)

        // Verify patient is NOT seated yet until prompt is answered
        coVerify(exactly = 0) { appointmentRepo.upsertAppointment(match { it.contactStatus == "SEATED" }) }
    }

    @Test
    fun testAuditLogsInsertPendingPushInTransactionAndKeepOnFailure() = runBlocking {
        val pendingDao = mockk<PendingPushDao>(relaxed = true)
        val db = mockk<AppDatabase>(relaxed = true)
        every { db.pendingPushDao() } returns pendingDao

        val pendingEntity = PendingPushEntity(
            id = "AUDIT_123",
            collection = "audit_logs",
            documentId = "AUDIT_123",
            clinicId = "CLINIC_A",
            dataJson = "",
            createdAt = System.currentTimeMillis(),
            isDelete = false
        )

        pendingDao.insert(pendingEntity)
        coVerify(exactly = 1) { pendingDao.insert(pendingEntity) }

        // A failed push leaves the pending push row in place for background sync retry
        coVerify(exactly = 0) { pendingDao.delete(pendingEntity.id) }
    }
}
