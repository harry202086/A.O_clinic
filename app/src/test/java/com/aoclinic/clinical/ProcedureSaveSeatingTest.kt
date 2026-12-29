package com.aoclinic.clinical

import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.usecase.clinical.SeatFailureReason
import com.aoclinic.usecase.clinical.SeatPatientUseCase
import com.aoclinic.usecase.clinical.SeatResult
import com.aoclinic.usecase.clinical.SaveProcedureUseCase
import com.aoclinic.ui.theme.v2.AppLanguage
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceVm
import com.aoclinic.ui.screens.workspace.resolveSeatErrorMessage
import com.aoclinic.ui.theme.v2.UiPrefs
import com.aoclinic.system.SessionManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionState
import com.aoclinic.system.MembershipStatus
import io.mockk.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ProcedureSaveSeatingTest {

    private val testDispatcher = UnconfinedTestDispatcher()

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
            AppResult.Success(appt)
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
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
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
        coEvery { encounterRepo.checkNoStaleOpenVisit(any()) } returns AppResult.Success(Unit)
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
        coEvery { encounterRepo.checkNoStaleOpenVisit(any()) } returns AppResult.Success(Unit)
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
        coEvery { encounterRepo.checkNoStaleOpenVisit(any()) } returns AppResult.Success(Unit)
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
        coEvery { encounterRepo.checkNoStaleOpenVisit(any()) } returns AppResult.Success(Unit)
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
        coEvery { encounterRepo.checkNoStaleOpenVisit(any()) } returns AppResult.Success(Unit)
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
        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepo,
            clinicalRepo = mockk(relaxed = true),
            toothRecordRepo = mockk(relaxed = true),
            templateRepo = mockk(relaxed = true),
            priceRepo = mockk(relaxed = true),
            ledgerEngine = mockk(relaxed = true),
            saveProcedureUseCase = mockk(relaxed = true),
            deleteToothRecordUseCase = mockk(relaxed = true),
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = mockk(relaxed = true),
            encounterRepo = encounterRepo,
            appointmentDao = mockk(relaxed = true),
            sessionManager = mockk(relaxed = true),
            accessPolicy = mockk(relaxed = true),
            db = mockk(relaxed = true),
            transactionCoordinator = mockk(relaxed = true),
            diagnosisRepo = mockk(relaxed = true),
            seatPatientUseCase = seatPatientUseCase,
            closeVisitUseCase = mockk(relaxed = true)
        )

        var onSuccessInvoked = false
        val prompt = ProcedureWorkspaceVm.CloseVisitPrompt(
            openVisitId = "VISIT_OTHER",
            olderPatientName = "Patient Other",
            appointmentId = "APPT_1"
        )
        vm.setClosePreviousVisitPromptForTesting(prompt) {
            onSuccessInvoked = true
        }

        assertNotNull(vm.closePreviousVisitPrompt.value)

        vm.dismissClosePreviousVisitPrompt()

        assertNull(vm.closePreviousVisitPrompt.value)
        assertTrue(onSuccessInvoked)
        coVerify(exactly = 0) { createWalkinAppointmentUseCase(any(), any()) }
        coVerify(exactly = 0) { appointmentRepo.upsertAppointment(match { it.contactStatus == "SEATED" }) }
    }

    @Test
    fun testStaleOpenVisitRendersOlderVisitOpenSentenceInBothLanguages() = runBlocking {
        val reason: SeatFailureReason = SeatFailureReason.StaleOpenVisit("", 0L)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uiPrefs = UiPrefs(context)

        uiPrefs.language = AppLanguage.AR
        val arStrings = AppointmentsBoardLogic.appointmentStringsFor(uiPrefs.language, "ar")
        val textAr = resolveSeatErrorMessage(reason, arStrings)

        uiPrefs.language = AppLanguage.EN
        val enStrings = AppointmentsBoardLogic.appointmentStringsFor(uiPrefs.language, "en")
        val textEn = resolveSeatErrorMessage(reason, enStrings)

        assertEquals("المريض عنده زيارة قديمة مفتوحة لازم تقفلها الأول.", textAr)
        assertEquals("An older visit is still open for this patient and must be closed first.", textEn)
    }

    @Test
    fun testFailedSeatRendersLocalizedErrorStringInBothLanguages() = runBlocking {
        val reason: SeatFailureReason = SeatFailureReason.SeatFailed
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uiPrefs = UiPrefs(context)

        uiPrefs.language = AppLanguage.AR
        val arStrings = AppointmentsBoardLogic.appointmentStringsFor(uiPrefs.language, "ar")
        val errorTextAr = resolveSeatErrorMessage(reason, arStrings)

        uiPrefs.language = AppLanguage.EN
        val enStrings = AppointmentsBoardLogic.appointmentStringsFor(uiPrefs.language, "en")
        val errorTextEn = resolveSeatErrorMessage(reason, enStrings)

        assertEquals("الجلوس ماتسجلش. جرّب تاني.", errorTextAr)
        assertEquals("Could not seat the patient", errorTextEn)
    }

    @Test
    fun testFailedSeatRendersArabicErrorStringThroughMappingFunction() = runBlocking {
        val reason: SeatFailureReason = SeatFailureReason.SeatFailed
        val arStrings = AppointmentsBoardLogic.appointmentStringsFor(AppLanguage.AR, "ar")
        val localized = resolveSeatErrorMessage(reason, arStrings)
        assertEquals("الجلوس ماتسجلش. جرّب تاني.", localized)
    }

    @Test
    fun testFailedSeatRendersEnglishErrorStringThroughMappingFunction() = runBlocking {
        val reason: SeatFailureReason = SeatFailureReason.SeatFailed
        val enStrings = AppointmentsBoardLogic.appointmentStringsFor(AppLanguage.EN, "en")
        val localized = resolveSeatErrorMessage(reason, enStrings)
        assertEquals("Could not seat the patient", localized)
    }

    @Test
    fun testRealStaleOpenVisitCheckCarriesVisitId() = runBlocking {
        val now = System.currentTimeMillis()
        val yesterday = now - 86400_000L * 2
        val staleVisit = VisitEntity(
            id = "VISIT_REAL_STALE",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            visitDate = yesterday,
            isClosed = false,
            status = EncounterStatus.OPEN
        )
        coEvery { encounterRepo.checkNoStaleOpenVisit("PAT_1") } returns AppResult.Error(com.aoclinic.domain.AppError.ConflictError("STALE_OPEN_VISIT|VISIT_REAL_STALE|$yesterday"))

        val appt = AppointmentEntity(
            id = "APPT_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            date = now,
            contactStatus = "ARRIVED"
        )
        coEvery { appointmentRepo.getAppointmentByIdOnce("APPT_1") } returns appt

        val res = seatPatientUseCase.seatInternal("APPT_1")
        assertTrue(res is SeatResult.Error)
        val reason = (res as SeatResult.Error).reason
        assertTrue(reason is SeatFailureReason.StaleOpenVisit)
        assertEquals("VISIT_REAL_STALE", (reason as SeatFailureReason.StaleOpenVisit).visitId)
        assertEquals(yesterday, reason.dateMillis)
    }
}
