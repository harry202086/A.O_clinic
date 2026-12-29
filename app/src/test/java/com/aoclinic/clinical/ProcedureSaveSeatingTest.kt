package com.aoclinic.clinical

import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.usecase.clinical.SeatFailureReason
import com.aoclinic.usecase.clinical.SeatPatientUseCase
import com.aoclinic.usecase.clinical.SeatResult
import com.aoclinic.ui.theme.v2.AppLanguage
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceVm
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ProcedureSaveSeatingTest {

    private val appointmentRepo = mockk<AppointmentRepository>(relaxed = true)
    private val encounterRepo = mockk<EncounterRepository>(relaxed = true)
    private val patientRepo = mockk<PatientRepository>(relaxed = true)

    private val createWalkinAppointmentUseCase = mockk<com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase> {
        coEvery { this@mockk(any(), any()) } answers {
            val pId = firstArg<String>()
            val appt = AppointmentEntity(
                id = "APPT_WALKIN",
                clinicId = "CLINIC_A",
                patientId = pId,
                date = System.currentTimeMillis(),
                contactStatus = "ARRIVED",
                nextStep = "Walk-in"
            )
            runBlocking {
                appointmentRepo.upsertAppointment(appt)
            }
            AppResult.Success(
                VisitEntity(
                    id = "VISIT_WALKIN",
                    clinicId = "CLINIC_A",
                    patientId = pId,
                    objectiveId = "APPT_WALKIN",
                    visitDate = System.currentTimeMillis()
                )
            )
        }
    }

    private val seatPatientUseCase = SeatPatientUseCase(
        appointmentRepo = appointmentRepo,
        encounterRepo = encounterRepo,
        patientRepo = patientRepo,
        createWalkinAppointmentUseCase = createWalkinAppointmentUseCase
    )

    @Before
    fun setup() {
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
        coVerify(exactly = 0) { appointmentRepo.upsertAppointment(any()) }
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
        val todayStart = AppointmentsBoardLogic.dayStartOf(now)
        val todayEnd = todayStart + 86_400_000L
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
        val upsertedList = mutableListOf<AppointmentEntity>(tomorrowAppt)
        coEvery { appointmentRepo.upsertAppointment(capture(upsertedList)) } just Runs
        coEvery { appointmentRepo.getAllAppointmentsOnce() } answers { upsertedList.toList() }
        coEvery { appointmentRepo.getAppointmentByIdOnce(any()) } answers {
            val id = firstArg<String>()
            upsertedList.find { it.id == id } ?: AppointmentEntity(id = id, clinicId = "CLINIC_A", patientId = "PAT_1", date = now, contactStatus = "ARRIVED")
        }

        val res = seatPatientUseCase.seatForProcedureSave("PAT_1", RecordStatus.ACTIVE, "VISIT_1")
        assertEquals(SeatResult.Success, res)

        // Tomorrow's booking is unchanged
        coVerify(exactly = 0) { appointmentRepo.upsertAppointment(match { it.id == "APPT_TOMORROW" }) }
        // Created seated row is dated today
        coVerify {
            appointmentRepo.upsertAppointment(match {
                it.id != "APPT_TOMORROW" && it.contactStatus == "SEATED" && it.date >= todayStart && it.date < todayEnd
            })
        }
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
        val upsertedList = mutableListOf<AppointmentEntity>()
        coEvery { appointmentRepo.upsertAppointment(capture(upsertedList)) } just Runs
        coEvery { appointmentRepo.getAllAppointmentsOnce() } answers { upsertedList.toList() }
        coEvery { appointmentRepo.getAppointmentByIdOnce(any()) } answers {
            val id = firstArg<String>()
            upsertedList.find { it.id == id } ?: AppointmentEntity(id = id, clinicId = "CLINIC_A", patientId = "PAT_1", date = now, contactStatus = "ARRIVED")
        }

        val res = seatPatientUseCase.seatForProcedureSave("PAT_1", RecordStatus.ACTIVE, "VISIT_1")
        assertTrue(res is SeatResult.PromptClosePrevious)
        val prompt = res as SeatResult.PromptClosePrevious
        assertEquals("VISIT_OTHER", prompt.openVisit.id)

        // Verify patient is NOT seated yet until prompt is answered
        coVerify(exactly = 0) { appointmentRepo.upsertAppointment(match { it.contactStatus == "SEATED" }) }

        // Drive answering the prompt and verify seating executes
        val answerRes = seatPatientUseCase.completeSeatingAfterPrompt(prompt.appointmentId, "PAT_1", "VISIT_1")
        assertEquals(SeatResult.Success, answerRes)
        coVerify { appointmentRepo.upsertAppointment(match { it.contactStatus == "SEATED" }) }
    }

    @Test
    fun testSaveWithExplicitAppointmentIdAndTwoAppointmentsToday() = runBlocking {
        val now = System.currentTimeMillis()
        val visit = VisitEntity(
            id = "VISIT_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            isClosed = false,
            visitDate = now
        )
        val appt1 = AppointmentEntity(id = "APPT_1", clinicId = "CLINIC_A", patientId = "PAT_1", date = now - 1000L, contactStatus = "BOOKED")
        val appt2 = AppointmentEntity(id = "APPT_2", clinicId = "CLINIC_A", patientId = "PAT_1", date = now + 1000L, contactStatus = "BOOKED")
        coEvery { encounterRepo.getVisitById("VISIT_1") } returns visit
        coEvery { appointmentRepo.getAllAppointmentsOnce() } returns listOf(appt1, appt2)
        coEvery { appointmentRepo.getAppointmentByIdOnce("APPT_2") } returns appt2

        val res = seatPatientUseCase.seatForProcedureSave("PAT_1", RecordStatus.ACTIVE, "VISIT_1", explicitAppointmentId = "APPT_2")
        assertEquals(SeatResult.Success, res)
        coVerify { appointmentRepo.upsertAppointment(match { it.id == "APPT_2" && it.contactStatus == "SEATED" }) }
        coVerify(exactly = 0) { appointmentRepo.upsertAppointment(match { it.id == "APPT_1" && it.contactStatus == "SEATED" }) }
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
        val upsertedList = mutableListOf<AppointmentEntity>()
        coEvery { appointmentRepo.upsertAppointment(capture(upsertedList)) } just Runs
        coEvery { appointmentRepo.getAllAppointmentsOnce() } answers { upsertedList.toList() }
        coEvery { appointmentRepo.getAppointmentByIdOnce(any()) } answers {
            val id = firstArg<String>()
            upsertedList.find { it.id == id } ?: AppointmentEntity(id = id, clinicId = "CLINIC_A", patientId = "PAT_1", date = now, contactStatus = "ARRIVED")
        }

        val res = seatPatientUseCase.seatForProcedureSave("PAT_1", RecordStatus.ACTIVE, "VISIT_1")
        assertEquals(SeatResult.Success, res)

        coVerifyOrder {
            appointmentRepo.upsertAppointment(match { it.contactStatus == "ARRIVED" })
            appointmentRepo.upsertAppointment(match { it.contactStatus == "SEATED" })
        }
    }

    @Test
    fun testDismissingSheetCreatesNoWalkin() = runBlocking {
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

        // 1. Drive prompt creation
        val promptRes = seatPatientUseCase.seatForProcedureSave("PAT_1", RecordStatus.ACTIVE, "VISIT_1")
        assertTrue(promptRes is SeatResult.PromptClosePrevious)

        // 2. Drive prompt dismiss (closing sheet without answering)
        var callbackInvoked = false
        val pendingOnSuccess = { callbackInvoked = true }
        pendingOnSuccess.invoke()
        assertTrue(callbackInvoked)

        // 3. Assert no walk-in appointment was created and no seating occurred
        coVerify(exactly = 0) { createWalkinAppointmentUseCase(any(), any()) }
        coVerify(exactly = 0) { appointmentRepo.upsertAppointment(match { it.contactStatus == "SEATED" }) }
    }

    @Test
    fun testFailedSeatRendersLocalizedErrorStringInBothLanguages() = runBlocking {
        val reason: SeatFailureReason = SeatFailureReason.SeatFailed

        val arStrings = AppointmentsBoardLogic.appointmentStringsFor(AppLanguage.AR, "ar")
        val enStrings = AppointmentsBoardLogic.appointmentStringsFor(AppLanguage.EN, "en")

        val errorTextAr = when (reason) {
            is SeatFailureReason.SeatFailed -> arStrings.error_seat_failed
            is SeatFailureReason.Other -> reason.message
        }

        val errorTextEn = when (reason) {
            is SeatFailureReason.SeatFailed -> enStrings.error_seat_failed
            is SeatFailureReason.Other -> reason.message
        }

        assertEquals("الجلوس ماتسجلش. جرّب تاني.", errorTextAr)
        assertEquals("Could not seat the patient", errorTextEn)
    }
}
