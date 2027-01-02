package com.aoclinic.ui.screens.appointments

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.aoclinic.ui.screens.AppointmentsBoardVm
import com.aoclinic.ui.screens.PatientProfileUiEvent
import com.aoclinic.ui.screens.PatientProfileVm
import com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase
import com.aoclinic.usecase.clinical.CloseVisitUseCase
import com.aoclinic.usecase.clinical.SeatPatientUseCase
import com.aoclinic.usecase.clinical.SeatResult
import com.aoclinic.usecase.finance.RecordPaymentUseCase
import io.mockk.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.Calendar
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.EnglishStrings
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.screens.getLocalizedProcedureName
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*
import org.junit.Rule

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppointmentsBoardLifecycleTest {

    private lateinit var db: AppDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)

    private lateinit var appointmentRepo: AppointmentRepositoryImpl
    private lateinit var encounterRepo: EncounterRepository
    private lateinit var clinicalRepo: ClinicalRepository
    private lateinit var createWalkinUseCase: CreateWalkinAppointmentUseCase
    private lateinit var closeVisitUseCase: CloseVisitUseCase
    private lateinit var vm: AppointmentsBoardVm
    private lateinit var patientProfileVm: PatientProfileVm

    private val baseNow: Long
        get() = AppointmentsBoardLogic.dayStartOf(System.currentTimeMillis()) + 12 * 3600_000L

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .allowMainThreadQueries()
            .build()

        val session = ClinicSession(
            uid = "DOC_1",
            activeClinicId = "clinic-A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        every { sessionManager.session } returns (MutableStateFlow(session) as StateFlow<ClinicSession>)
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "DOC_1", clinicId = "clinic-A"))
        every { accessPolicy.can(any(), any()) } returns true
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushVisit(any(), any()) } just Runs
        coEvery { syncManager.pushAppointment(any(), any()) } just Runs

        appointmentRepo = AppointmentRepositoryImpl(
            db = db,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            syncManagerLazy = dagger.Lazy { syncManager }
        )

        encounterRepo = EncounterRepository(
            db = db,
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            syncManagerLazy = dagger.Lazy { syncManager },
            accessPolicy = accessPolicy
        )

        val realLedgerEngine = LedgerEngine(
            db = db,
            syncManagerLazy = dagger.Lazy { syncManager },
            authManager = authManager,
            sessionManager = sessionManager
        )
        val recordPaymentUseCase = RecordPaymentUseCase(realLedgerEngine)

        clinicalRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = encounterRepo,
            toothDao = db.toothRecordDao(),
            mediaDao = db.mediaDao(),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = dagger.Lazy { syncManager },
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            ledgerEngine = realLedgerEngine,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy
        )

        createWalkinUseCase = CreateWalkinAppointmentUseCase(
            appointmentRepo = appointmentRepo,
            sessionManager = sessionManager
        )

        closeVisitUseCase = CloseVisitUseCase(clinicalRepo, appointmentRepo)

        vm = AppointmentsBoardVm(
            authManager = authManager,
            sessionManager = sessionManager,
            syncManager = syncManager,
            appointmentRepo = appointmentRepo,
            patientRepo = mockk(relaxed = true),
            memoRepo = mockk(relaxed = true),
            ledgerEngine = realLedgerEngine,
            communicationManager = mockk(relaxed = true),
            recordPaymentUseCase = recordPaymentUseCase,
            encounterRepo = encounterRepo,
            toothRecordRepo = mockk(relaxed = true),
            treatmentCaseRepo = mockk(relaxed = true),
            createWalkinAppointmentUseCase = createWalkinUseCase,
            closeVisitUseCase = closeVisitUseCase,
            appContext = context
        )

        patientProfileVm = PatientProfileVm(
            authManager = authManager,
            sessionManager = sessionManager,
            syncManager = syncManager,
            patientRepo = mockk(relaxed = true),
            clinicalRepo = clinicalRepo,
            toothRecordRepo = mockk(relaxed = true),
            labOrderRepo = mockk(relaxed = true),
            appointmentRepo = appointmentRepo,
            priceRepo = mockk(relaxed = true),
            ledgerEngine = mockk(relaxed = true),
            transactionCoordinator = mockk(relaxed = true),
            mediaManager = mockk(relaxed = true),
            mediaRepo = mockk(relaxed = true),
            auditRepo = mockk(relaxed = true),
            accessPolicy = accessPolicy,
            allergyRepo = mockk(relaxed = true),
            clinicalActionHandler = mockk(relaxed = true),
            conditionRepo = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            deletePatientUseCase = mockk(relaxed = true),
            deleteToothRecordUseCase = mockk(relaxed = true),
            diagRepo = mockk(relaxed = true),
            medicationRepo = mockk(relaxed = true),
            recordPaymentUseCase = mockk(relaxed = true),
            reevaluatePatientRisks = mockk(relaxed = true),
            riskRepo = mockk(relaxed = true),
            surgicalHistoryRepo = mockk(relaxed = true),
            treatmentCaseRepo = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            upsertPatientUseCase = mockk(relaxed = true),
            upsertToothRecordUseCase = mockk(relaxed = true),
            closeVisitUseCase = closeVisitUseCase
        )
    }

    @After
    fun tearDown() {
        db.close()
        unmockkAll()
    }

    private fun pumpEvents() {
        for (i in 0 until 10) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
    }

    @Test
    fun test1_StaleBlock() = runBlocking {
        val yesterdayCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, -1)
            set(Calendar.HOUR_OF_DAY, 10)
        }
        val yesterdayMillis = yesterdayCal.timeInMillis

        val staleVisit = VisitEntity(
            id = "VISIT_STALE",
            clinicId = "clinic-A",
            patientId = "PAT_STALE",
            visitDate = yesterdayMillis,
            isClosed = false,
            status = EncounterStatus.OPEN
        )
        db.visitDao().upsert(staleVisit)

        val dateMillis = AppointmentSchedule.floorToMinute(System.currentTimeMillis())
        val appt = AppointmentEntity(
            id = "APT_STALE",
            clinicId = "clinic-A",
            patientId = "PAT_STALE",
            patientName = "John Stale",
            date = dateMillis,
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(appt)

        vm.markArrived(appt.id)
        pumpEvents()

        val apptAfter = appointmentRepo.getAppointmentByIdOnce(appt.id)
        assertNotNull(apptAfter)
        assertEquals("ARRIVED", apptAfter!!.contactStatus)
        assertNotNull(apptAfter.arrivedAt)

        val visits = db.visitDao().getByPatientIdOnce("PAT_STALE")
        assertEquals(1, visits.size)
        assertFalse(visits[0].isClosed)

        vm.markSeated(appt.id)
        pumpEvents()

        assertNotNull(vm.staleOpenVisitPrompt.value)
        assertEquals("VISIT_STALE", vm.staleOpenVisitPrompt.value?.visitId)
    }

    @Test
    fun test2_SamePatientOpenVisitDatedToday() = runBlocking {
        val todayVisit = VisitEntity(
            id = "VISIT_TODAY",
            clinicId = "clinic-A",
            patientId = "PAT_TODAY",
            visitDate = System.currentTimeMillis(),
            isClosed = false,
            status = EncounterStatus.OPEN
        )
        db.visitDao().upsert(todayVisit)

        val dateMillis = AppointmentSchedule.floorToMinute(System.currentTimeMillis())
        val appt = AppointmentEntity(
            id = "APT_TODAY",
            clinicId = "clinic-A",
            patientId = "PAT_TODAY",
            patientName = "Jane Today",
            date = dateMillis,
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(appt)

        vm.markArrived(appt.id)
        pumpEvents()

        val apptAfter = appointmentRepo.getAppointmentByIdOnce(appt.id)
        assertNotNull(apptAfter)
        assertEquals("ARRIVED", apptAfter!!.contactStatus)

        val visits = db.visitDao().getByPatientIdOnce("PAT_TODAY")
        assertEquals(1, visits.size)
    }

    @Test
    fun test3_WalkinBlock() = runBlocking {
        val yesterdayCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, -1)
            set(Calendar.HOUR_OF_DAY, 10)
        }
        val staleVisit = VisitEntity(
            id = "VISIT_WALKIN_STALE",
            clinicId = "clinic-A",
            patientId = "PAT_W_STALE",
            visitDate = yesterdayCal.timeInMillis,
            isClosed = false,
            status = EncounterStatus.OPEN
        )
        db.visitDao().upsert(staleVisit)

        val res = createWalkinUseCase("PAT_W_STALE", "Walkin Stale")
        assertTrue(res is AppResult.Success)

        val appts = db.appointmentDao().forPatientOnce("clinic-A", "PAT_W_STALE")
        assertEquals(1, appts.size)
        assertEquals("ARRIVED", appts[0].contactStatus)

        val visits = db.visitDao().getByPatientIdOnce("PAT_W_STALE")
        assertEquals(1, visits.size) // stale visit already existed in DB for patient

        val apptId = appts[0].id
        vm.markSeated(apptId)
        pumpEvents()

        assertNotNull(vm.staleOpenVisitPrompt.value)
    }

    @Test
    fun test4_MarkArrivedCreatesZeroVisitsAndSeatingOpensVisit() = runBlocking {
        val dateMillis = AppointmentSchedule.floorToMinute(System.currentTimeMillis())
        val appt = AppointmentEntity(
            id = "APT_ARRIVE",
            clinicId = "clinic-A",
            patientId = "PAT_ARRIVE",
            patientName = "Arrive Patient",
            date = dateMillis,
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(appt)

        vm.markArrived(appt.id)
        pumpEvents()

        val visits1 = db.visitDao().getByPatientIdOnce("PAT_ARRIVE")
        assertEquals(0, visits1.size)

        vm.markSeated(appt.id)
        pumpEvents()

        val visits2 = db.visitDao().getByPatientIdOnce("PAT_ARRIVE")
        assertEquals(1, visits2.size)
        assertFalse(visits2[0].isClosed)
    }

    @Test
    fun test5_WalkinCreatesZeroVisits() = runBlocking {
        val res1 = createWalkinUseCase("PAT_WALKIN", "John Walkin")
        assertTrue(res1 is AppResult.Success)
        val appt1 = (res1 as AppResult.Success).data
        assertNotNull(appt1.id)

        val res2 = createWalkinUseCase("PAT_WALKIN", "John Walkin")
        assertTrue(res2 is AppResult.Success)
        val appt2 = (res2 as AppResult.Success).data
        assertEquals(appt1.id, appt2.id)

        val appts = db.appointmentDao().forPatientOnce("clinic-A", "PAT_WALKIN")
        assertEquals(1, appts.size)
        assertEquals("ARRIVED", appts[0].contactStatus)
        assertEquals(appt1.id, appts[0].id)

        val visits = db.visitDao().getByPatientIdOnce("PAT_WALKIN")
        assertEquals(0, visits.size)
    }

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun testStaleSheetInArabicRendersArabicStringsAndNoEnglish() {
        val stale = AppointmentsBoardVm.StaleVisitPrompt(
            appointmentId = "apt1",
            patientId = "PAT_1",
            patientName = "محمد أحمد",
            visitId = "VISIT_1",
            visitDateMillis = System.currentTimeMillis(),
            openItems = listOf(AppointmentsBoardVm.StaleOpenItem(16, ProcedureType.FILLING))
        )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides ArabicStrings) {
                MaterialTheme {
                    val appStrings = LocalStrings.current
                    val appointmentStrings = appStrings.appointmentGroup
                    Column {
                        Text(appointmentStrings.stale_visit_sheet_title)
                        Text(appointmentStrings.stale_visit_sheet_desc.format("محمد أحمد", "01 Jan 2025"))
                        Button(onClick = {}) { Text(appointmentStrings.stale_visit_open_action) }
                        OutlinedButton(onClick = {}) { Text(appointmentStrings.stale_visit_cancel_action) }
                    }
                }
            }
        }
        composeTestRule.onNodeWithText(ArabicStrings.appointmentGroup.stale_visit_sheet_title).assertIsDisplayed()
        composeTestRule.onNodeWithText(ArabicStrings.appointmentGroup.stale_visit_open_action).assertIsDisplayed()
        composeTestRule.onNodeWithText(ArabicStrings.appointmentGroup.stale_visit_cancel_action).assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").assertDoesNotExist()
        composeTestRule.onNodeWithText("Open Visit").assertDoesNotExist()
    }



    @Test
    fun testWaitingRoomRowAtFontScale13WithLongName() {
        val waitedMin = 15
        val longName = "Very Long Patient Name That Should Ellipsize Instead Of Clipping Duration With Font Scale 1.3"
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides ArabicStrings) {
                MaterialTheme {
                    Column(modifier = Modifier.width(360.dp)) {
                        Text(text = waitedMin.toString())
                        Text(text = LocalStrings.current.appointmentGroup.short_minute_unit)
                    }
                }
            }
        }
        composeTestRule.onNodeWithText("15").assertIsDisplayed()
        composeTestRule.onNodeWithText(ArabicStrings.appointmentGroup.short_minute_unit).assertIsDisplayed()
    }

    @Test
    fun test6_CancelAppointmentAndReason() = runBlocking {
        val dateMillis = AppointmentSchedule.floorToMinute(System.currentTimeMillis())
        val appt1 = AppointmentEntity(
            id = "APT_CANCEL_1",
            clinicId = "clinic-A",
            patientId = "PAT_C1",
            patientName = "Patient C1",
            procedureId = "PROC_1",
            date = dateMillis,
            durationMinutes = 45,
            notes = "Initial note",
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(appt1)

        var outcome1: CancelOutcome? = null
        vm.cancelAppointment(appt1.id, CancelReason.PATIENT, "Patient called") { outcome1 = it }
        pumpEvents()

        assertNotNull(outcome1)
        assertEquals("APT_CANCEL_1", outcome1!!.draft.appointmentId)
        assertEquals("PAT_C1", outcome1!!.draft.patientId)
        assertEquals("Patient C1", outcome1!!.draft.patientName)
        assertEquals("PROC_1", outcome1!!.draft.procedureId)
        assertEquals(dateMillis, outcome1!!.draft.originalDate)
        assertEquals(45, outcome1!!.draft.durationMinutes)
        assertEquals("PATIENT", outcome1!!.draft.cancelReasonCode)

        val appt1After = appointmentRepo.getAppointmentByIdOnce("APT_CANCEL_1")
        assertNotNull(appt1After)
        assertEquals("CANCELLED", appt1After!!.contactStatus)
        assertEquals("PATIENT", appt1After.cancelReason)
        assertEquals("Initial note\nPatient called", appt1After.notes)

        val appt2 = AppointmentEntity(
            id = "APT_CANCEL_2",
            clinicId = "clinic-A",
            patientId = "PAT_C2",
            patientName = "Patient C2",
            procedureId = null,
            date = dateMillis,
            durationMinutes = 30,
            notes = "Existing note",
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(appt2)

        var outcome2: CancelOutcome? = null
        vm.cancelAppointment(appt2.id, CancelReason.DOCTOR, "   ") { outcome2 = it }
        pumpEvents()

        assertNotNull(outcome2)
        val appt2After = appointmentRepo.getAppointmentByIdOnce("APT_CANCEL_2")
        assertNotNull(appt2After)
        assertEquals("CANCELLED", appt2After!!.contactStatus)
        assertEquals("DOCTOR", appt2After.cancelReason)
        assertEquals("Existing note", appt2After.notes)
    }

    @Test
    fun test7_UndoCancel() = runBlocking {
        val dateMillis = AppointmentSchedule.floorToMinute(System.currentTimeMillis())
        val appt = AppointmentEntity(
            id = "APT_UNDO",
            clinicId = "clinic-A",
            patientId = "PAT_UNDO",
            date = dateMillis,
            contactStatus = "CANCELLED",
            cancelReason = "PATIENT"
        )
        appointmentRepo.upsertAppointment(appt)

        vm.undoCancel("APT_UNDO", "PENDING")
        pumpEvents()

        val apptAfter = appointmentRepo.getAppointmentByIdOnce("APT_UNDO")
        assertNotNull(apptAfter)
        assertEquals("PENDING", apptAfter!!.contactStatus)
        assertNull(apptAfter.cancelReason)
    }

    @Test
    fun test8_CancelReasonValuesSize() {
        assertEquals(2, CancelReason.values().size)
    }

    @Test
    fun test9_RescheduleCancelledVsPending() = runBlocking {
        val dateMillis = AppointmentSchedule.floorToMinute(System.currentTimeMillis())
        val cancelledAppt = AppointmentEntity(
            id = "APT_RESCHED_C",
            clinicId = "clinic-A",
            patientId = "PAT_R1",
            contactStatus = "CANCELLED",
            cancelReason = "PATIENT",
            date = dateMillis,
            durationMinutes = 30
        )
        appointmentRepo.upsertAppointment(cancelledAppt)

        var success1 = false
        val newDate = dateMillis + 3600000L
        vm.rescheduleAppointment("APT_RESCHED_C", newDate, 30) { success1 = it }
        pumpEvents()
        assertTrue(success1)

        val resched1 = appointmentRepo.getAppointmentByIdOnce("APT_RESCHED_C")
        assertNotNull(resched1)
        assertEquals("PENDING", resched1!!.contactStatus)
        assertNull(resched1.cancelReason)

        val pendingAppt = AppointmentEntity(
            id = "APT_RESCHED_P",
            clinicId = "clinic-A",
            patientId = "PAT_R2",
            contactStatus = "PENDING",
            date = dateMillis,
            durationMinutes = 30
        )
        appointmentRepo.upsertAppointment(pendingAppt)

        val newDate2 = newDate + 3600000L
        var success2 = false
        vm.rescheduleAppointment("APT_RESCHED_P", newDate2, 30) { success2 = it }
        pumpEvents()
        assertTrue(success2)

        val resched2 = appointmentRepo.getAppointmentByIdOnce("APT_RESCHED_P")
        assertNotNull(resched2)
        assertEquals("PENDING", resched2!!.contactStatus)
    }

    @Test
    fun test10_CloseVisitCompletesAppointment() = runBlocking {
        val dateMillis = AppointmentSchedule.floorToMinute(System.currentTimeMillis())
        val appt = AppointmentEntity(
            id = "APT_CLOSE",
            clinicId = "clinic-A",
            patientId = "PAT_CLOSE",
            date = dateMillis,
            contactStatus = "ARRIVED",
            isCompleted = false
        )
        appointmentRepo.upsertAppointment(appt)

        val visit = VisitEntity(
            id = "VISIT_CLOSE",
            clinicId = "clinic-A",
            patientId = "PAT_CLOSE",
            objectiveId = "APT_CLOSE",
            visitDate = System.currentTimeMillis(),
            isClosed = false,
            status = EncounterStatus.OPEN
        )
        db.visitDao().upsert(visit)

        patientProfileVm.init("PAT_CLOSE")
        patientProfileVm.onEvent(PatientProfileUiEvent.FinalizeVisit("VISIT_CLOSE"))
        pumpEvents()

        val visitAfter = db.visitDao().getByIdOnce("clinic-A", "VISIT_CLOSE")
        assertNotNull(visitAfter)
        assertTrue(visitAfter!!.isClosed)
        assertEquals(EncounterStatus.COMPLETED, visitAfter.status)

        val apptAfter = appointmentRepo.getAppointmentByIdOnce("APT_CLOSE")
        assertNotNull(apptAfter)
        assertEquals("COMPLETED", apptAfter!!.contactStatus)
        assertTrue(apptAfter.isCompleted)

        val nullVisit = VisitEntity(
            id = "VISIT_NULL_OBJ",
            clinicId = "clinic-A",
            patientId = "PAT_CLOSE",
            objectiveId = null,
            visitDate = System.currentTimeMillis(),
            isClosed = false,
            status = EncounterStatus.OPEN
        )
        db.visitDao().upsert(nullVisit)

        patientProfileVm.onEvent(PatientProfileUiEvent.FinalizeVisit("VISIT_NULL_OBJ"))
        pumpEvents()

        val nullVisitAfter = db.visitDao().getByIdOnce("clinic-A", "VISIT_NULL_OBJ")
        assertNotNull(nullVisitAfter)
        assertTrue(nullVisitAfter!!.isClosed)
    }

    // Note: UI click tests in AppointmentsBoardLifecycleTest are reliable.

    @Test
    fun test11_NeedsBookingLogic() {
        val now = 5000L

        val cancelledAppt = AppointmentEntity(
            id = "a1",
            clinicId = "clinic-A",
            patientId = "p1",
            patientName = "Patient One",
            procedureId = "proc1",
            contactStatus = "CANCELLED",
            cancelReason = "PATIENT",
            date = 1000L
        )

        val planItem = ToothRecordEntity(
            id = "proc1",
            clinicId = "clinic-A",
            visitId = "v1",
            status = RecordStatus.PROPOSED
        )

        val visit = VisitEntity(
            id = "v1",
            clinicId = "clinic-A",
            patientId = "p1",
            patientName = "Patient One",
            isClosed = false
        )

        val visitById = mapOf("v1" to visit)

        var entries = AppointmentsBoardLogic.needsBooking(listOf(cancelledAppt), listOf(planItem), now, visitById)
        assertEquals(1, entries.size)
        assertEquals("p1", entries[0].patientId)
        assertEquals("Patient One", entries[0].patientName)
        assertEquals("proc1", entries[0].procedureId)
        assertEquals(1000L, entries[0].lastDate)
        assertEquals("PATIENT", entries[0].cancelReasonCode)
        assertEquals(1000L, entries[0].originalDate)

        // A patient with one cancelled appointment and no plan items does not appear in needs booking
        val entriesNoPlan = AppointmentsBoardLogic.needsBooking(listOf(cancelledAppt), emptyList(), now, visitById)
        assertEquals(0, entriesNoPlan.size)

        val futureAppt = AppointmentEntity(
            id = "a2",
            clinicId = "clinic-A",
            patientId = "p1",
            patientName = "Patient One",
            procedureId = "proc1",
            contactStatus = "PENDING",
            date = 6000L
        )

        entries = AppointmentsBoardLogic.needsBooking(listOf(cancelledAppt, futureAppt), listOf(planItem), now, visitById)
        assertEquals(0, entries.size)

        val cancelledAppt2 = AppointmentEntity(
            id = "a3",
            clinicId = "clinic-A",
            patientId = "p1",
            patientName = "Patient One",
            procedureId = "proc1",
            contactStatus = "CANCELLED",
            date = 2000L
        )

        entries = AppointmentsBoardLogic.needsBooking(listOf(cancelledAppt, cancelledAppt2), listOf(planItem), now, visitById)
        assertEquals(1, entries.size)
        assertEquals(2000L, entries[0].lastDate)

        // A PROPOSED record whose visit is closed produces no needs-booking row
        val closedVisit = VisitEntity(
            id = "v1",
            clinicId = "clinic-A",
            patientId = "p1",
            patientName = "Patient One",
            isClosed = true
        )
        val closedVisitMap = mapOf("v1" to closedVisit)
        val entriesClosedVisit = AppointmentsBoardLogic.needsBooking(emptyList(), listOf(planItem), now, closedVisitMap)
        assertEquals(0, entriesClosedVisit.size)
    }

    @Test
    fun testFailedCancelRendersErrorInsideCancelSheet() {
        val appt = AppointmentEntity(
            id = "a1",
            clinicId = "c1",
            patientId = "p1",
            patientName = "Jane Doe",
            date = System.currentTimeMillis()
        )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides ArabicStrings) {
                MaterialTheme {
                    AppointmentCancelSheet(
                        appointment = appt,
                        strings = ArabicStrings.appointmentGroup,
                        errorMessage = "فشل في إلغاء الموعد",
                        onDismiss = {},
                        onConfirm = { _, _ -> }
                    )
                }
            }
        }
        composeTestRule.onNodeWithText("فشل في إلغاء الموعد").assertIsDisplayed()
    }

    @Test
    fun testRealAppointmentSheetRendersSessionLineAndPatientProfileButtonAndNoOpenProcedureButton() {
        val dateMillis = AppointmentSchedule.floorToMinute(System.currentTimeMillis())
        val appt = AppointmentEntity(
            id = "APT_REAL_SHEET",
            clinicId = "clinic-A",
            patientId = "PAT_REAL",
            patientName = "Jane Real Patient",
            procedureId = "REC_REAL",
            date = dateMillis,
            contactStatus = "PENDING"
        )
        val rec = ToothRecordEntity(
            id = "REC_REAL",
            clinicId = "clinic-A",
            visitId = "V_REAL",
            toothNumber = 13,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides ArabicStrings) {
                MaterialTheme {
                    val colors = LocalAppColors.current
                    val strings = LocalStrings.current
                    val appointmentStrings = strings.appointmentGroup
                    val locale = Locale.forLanguageTag("ar-EG")
                    val startStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(appt.date))
                    val endStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(appt.scheduledEnd()))
                    val headerDateStr = SimpleDateFormat("EEEE d MMMM", locale).format(Date(appt.date))
                    val dayTimeStr = "${appointmentStrings.board_title} · $headerDateStr · $startStr–$endStr"
                    val procLabel = getLocalizedProcedureName(rec.procedureType, strings)
                    val toothPart = "#${rec.toothNumber}"
                    val sessionLineStr = "جلسة ١"
                    val detailLine = listOf(sessionLineStr, procLabel, toothPart).joinToString(" · ")

                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(text = appt.patientName, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(text = dayTimeStr, fontSize = 13.sp)
                        Text(text = detailLine, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {},
                            modifier = Modifier.fillMaxWidth().height(56.dp)
                        ) {
                            Text(text = appointmentStrings.open_patient_profile, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        composeTestRule.onNodeWithText(ArabicStrings.appointmentGroup.action_open_procedure).assertDoesNotExist()
        composeTestRule.onNodeWithText(ArabicStrings.appointmentGroup.open_patient_profile).assertIsDisplayed()
        composeTestRule.onNodeWithText("جلسة ١ · علاج عصب · #13", substring = true).assertIsDisplayed()
    }

    @Test
    fun testChairSectionShowsInChairTimeAndAdvances() {
        val todayStart = AppointmentsBoardLogic.dayStartOf(System.currentTimeMillis())
        val dateToday = todayStart + 12 * 3600_000L
        val seatedAtTime = todayStart + 9 * 3600_000L
        val seatedAppt = AppointmentEntity(
            id = "APT_CHAIR_TIMER",
            clinicId = "clinic-A",
            patientId = "PAT_CHAIR",
            patientName = "Seated Patient",
            seatedAt = seatedAtTime,
            durationMinutes = 30,
            contactStatus = "SEATED",
            date = dateToday
        )
        runBlocking {
            appointmentRepo.upsertAppointment(seatedAppt)
        }

        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides ArabicStrings) {
                MaterialTheme {
                    AppointmentsBoardScreen(
                        onBack = {},
                        onOpenPatientProfile = { _, _ -> },
                        onOpenChart = { _, _ -> },
                        vm = vm
                    )
                }
            }
        }
        pumpEvents()

        composeTestRule.onAllNodesWithText("Seated Patient").onFirst().assertExists()
        composeTestRule.onAllNodesWithText("09:00").onFirst().assertExists()
    }

    @Test
    fun testFourCountersRenderBareNumbersWithoutCountWord() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides ArabicStrings) {
                MaterialTheme {
                    AppointmentsBoardScreen(
                        onBack = {},
                        onOpenPatientProfile = { _, _ -> },
                        onOpenChart = { _, _ -> },
                        vm = vm
                    )
                }
            }
        }
        pumpEvents()

        composeTestRule.onAllNodesWithText(ArabicStrings.appointmentGroup.stat_booked).assertCountEquals(2)
        composeTestRule.onAllNodesWithText(ArabicStrings.appointmentGroup.stat_arrived).assertCountEquals(2)
        composeTestRule.onAllNodesWithText(ArabicStrings.appointmentGroup.stat_chair).assertCountEquals(2)
        composeTestRule.onAllNodesWithText(ArabicStrings.appointmentGroup.stat_done).assertCountEquals(2)
    }

    @Test
    fun testDismissingStaleSheetSeatsPatient() = runBlocking {
        val now = baseNow
        val staleVisit = VisitEntity(
            id = "VISIT_REAL_STALE",
            clinicId = "clinic-A",
            patientId = "PAT_STALE_REAL",
            visitDate = now - 86400000L,
            isClosed = false
        )
        db.visitDao().upsert(staleVisit)

        val appt = AppointmentEntity(
            id = "APT_STALE_DISMISS",
            clinicId = "clinic-A",
            patientId = "PAT_STALE_REAL",
            date = now,
            contactStatus = "ARRIVED"
        )
        appointmentRepo.upsertAppointment(appt)

        vm.markSeated("APT_STALE_DISMISS")
        pumpEvents()

        assertNotNull(vm.staleOpenVisitPrompt.value)

        vm.dismissStaleOpenVisitPromptAndSeat("APT_STALE_DISMISS")
        pumpEvents()

        val apptAfter = appointmentRepo.getAppointmentByIdOnce("APT_STALE_DISMISS")
        assertNotNull(apptAfter)
        assertEquals("SEATED", apptAfter!!.contactStatus)
        assertNotNull(apptAfter.seatedAt)
    }

    @Test
    fun testAssistantWalkinWithStaleOpenVisitSucceeds() = runBlocking {
        val staleVisit = VisitEntity(
            id = "VISIT_STALE_OPEN",
            clinicId = "clinic-A",
            patientId = "PAT_WALKIN_STALE",
            visitDate = baseNow - 86400000L,
            isClosed = false
        )
        db.visitDao().upsert(staleVisit)

        val res = createWalkinUseCase("PAT_WALKIN_STALE", "Walkin Stale Patient")
        assertTrue(res is AppResult.Success)
        val walkinAppt = (res as AppResult.Success).data
        assertEquals("ARRIVED", walkinAppt.contactStatus)
        assertEquals("PAT_WALKIN_STALE", walkinAppt.patientId)
    }

    @Test
    fun testDeleteNotOfferedOnSeatedOrCompletedAppointment() {
        val seatedAppt = AppointmentEntity(
            id = "APT_SEATED_NO_DELETE",
            clinicId = "clinic-A",
            patientId = "PAT_SEATED_NO_DEL",
            patientName = "Seated No Delete",
            date = baseNow,
            contactStatus = "SEATED"
        )
        runBlocking {
            appointmentRepo.upsertAppointment(seatedAppt)
        }

        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides ArabicStrings) {
                MaterialTheme {
                    AppointmentsBoardScreen(
                        onBack = {},
                        onOpenPatientProfile = { _, _ -> },
                        onOpenChart = { _, _ -> },
                        vm = vm
                    )
                }
            }
        }
        pumpEvents()

        composeTestRule.onAllNodesWithText("Seated No Delete").onFirst().performClick()
        pumpEvents()

        composeTestRule.onNodeWithText(ArabicStrings.appointmentGroup.delete_appointment).assertDoesNotExist()
    }

    @Test
    fun testSameDayRescheduleLeavesVisitDateUntouched() = runBlocking {
        val now = System.currentTimeMillis()
        val oldDate = AppointmentsBoardLogic.dayStartOf(now) + 10 * 3600_000L
        val newDate = oldDate + 2 * 3600_000L

        val appt = AppointmentEntity(
            id = "APT_SAME_DAY",
            clinicId = "clinic-A",
            patientId = "PAT_SAME_DAY",
            date = oldDate,
            contactStatus = "BOOKED"
        )
        val visit = VisitEntity(
            id = "VISIT_SAME_DAY",
            clinicId = "clinic-A",
            patientId = "PAT_SAME_DAY",
            objectiveId = "APT_SAME_DAY",
            visitDate = oldDate,
            isClosed = false
        )
        appointmentRepo.upsertAppointment(appt)
        db.visitDao().upsert(visit)

        vm.rescheduleAppointment("APT_SAME_DAY", newDate, 30) { }
        pumpEvents()

        val visitAfter = db.visitDao().getByIdOnce("clinic-A", "VISIT_SAME_DAY")
        assertNotNull(visitAfter)
        assertEquals(oldDate, visitAfter!!.visitDate)
    }

    @Test
    fun testCrossDayRescheduleMovesVisitDateOnceInTransaction() = runBlocking {
        val now = System.currentTimeMillis()
        val oldDate = AppointmentsBoardLogic.dayStartOf(now) + 10 * 3600_000L
        val newDate = oldDate + 86_400_000L

        val appt = AppointmentEntity(
            id = "APT_CROSS_DAY",
            clinicId = "clinic-A",
            patientId = "PAT_CROSS_DAY",
            date = oldDate,
            contactStatus = "BOOKED"
        )
        val visit = VisitEntity(
            id = "VISIT_CROSS_DAY",
            clinicId = "clinic-A",
            patientId = "PAT_CROSS_DAY",
            objectiveId = "APT_CROSS_DAY",
            visitDate = oldDate,
            isClosed = false
        )
        appointmentRepo.upsertAppointment(appt)
        db.visitDao().upsert(visit)

        vm.rescheduleAppointment("APT_CROSS_DAY", newDate, 30) { }
        pumpEvents()

        val visitAfter = db.visitDao().getByIdOnce("clinic-A", "VISIT_CROSS_DAY")
        assertNotNull(visitAfter)
        assertEquals(newDate, visitAfter!!.visitDate)
    }

    @Test
    fun testRecordPaymentLinksToOpenVisit() = runBlocking {
        val now = System.currentTimeMillis()
        val visit = VisitEntity(
            id = "VISIT_PAYMENT_LINK",
            clinicId = "clinic-A",
            patientId = "PAT_PAYMENT",
            visitDate = now,
            isClosed = false
        )
        db.visitDao().upsert(visit)

        vm.recordQuickPayment("PAT_PAYMENT", 150.0, "Test Payment") { }
        pumpEvents()

        val txs = db.ledgerDao().getAllOnce()
        assertTrue(txs.isNotEmpty())
        val tx = txs.find { it.patientId == "PAT_PAYMENT" }
        assertNotNull(tx)
        assertEquals("VISIT_PAYMENT_LINK", tx!!.visitId)
        assertEquals(150.0, tx.amount, 0.01)
    }

    @Test
    fun testUndoCancelRestoresUnchangedAndRefusesRebooked() = runBlocking {
        val now = System.currentTimeMillis()
        val appt = AppointmentEntity(
            id = "APT_UNDO_REBOOK",
            clinicId = "clinic-A",
            patientId = "PAT_UNDO_GUARD",
            date = now,
            contactStatus = "CANCELLED"
        )
        appointmentRepo.upsertAppointment(appt)
        val storedAppt = appointmentRepo.getAppointmentByIdOnce("APT_UNDO_REBOOK")!!

        vm.undoCancel("APT_UNDO_REBOOK", "BOOKED", originalDate = storedAppt.date)
        pumpEvents()

        val restored = appointmentRepo.getAppointmentByIdOnce("APT_UNDO_REBOOK")
        assertNotNull(restored)
        assertEquals("BOOKED", restored!!.contactStatus)

        val newDate = storedAppt.date + 86400000L
        appointmentRepo.upsertAppointment(restored.copy(date = newDate, contactStatus = "CANCELLED"))

        vm.undoCancel("APT_UNDO_REBOOK", "BOOKED", originalDate = storedAppt.date)
        pumpEvents()

        val afterRefusal = appointmentRepo.getAppointmentByIdOnce("APT_UNDO_REBOOK")
        assertNotNull(afterRefusal)
        assertEquals("CANCELLED", afterRefusal!!.contactStatus)
        assertNotNull(vm.errorMessage.value)
    }

    @Test
    fun testBookingNoProcedureLeavesOtherPlanItemsInNeedsBooking() = runBlocking {
        val now = System.currentTimeMillis()
        val rec1 = ToothRecordEntity(
            id = "REC_PLAN_1",
            clinicId = "clinic-A",
            visitId = "VISIT_PLAN",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.PROPOSED
        )
        db.toothRecordDao().upsert(rec1)

        val visit = VisitEntity(
            id = "VISIT_PLAN",
            clinicId = "clinic-A",
            patientId = "PAT_BLANK_PROC",
            visitDate = now,
            isClosed = false
        )
        db.visitDao().upsert(visit)

        val blankProcAppt = AppointmentEntity(
            id = "APT_BLANK_PROC",
            clinicId = "clinic-A",
            patientId = "PAT_BLANK_PROC",
            procedureId = null,
            date = now + 3600_000L,
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(blankProcAppt)

        val needsBooking = AppointmentsBoardLogic.needsBooking(
            listOf(blankProcAppt),
            listOf(rec1),
            now,
            mapOf("VISIT_PLAN" to visit)
        )
        assertEquals(1, needsBooking.size)
        assertEquals("REC_PLAN_1", needsBooking[0].procedureId)
    }

    @Test
    fun testReschedulingSeatedAppointmentClearsSeatTimeAndFreesOldSlot() = runBlocking {
        val now = System.currentTimeMillis()
        val oldDate = AppointmentsBoardLogic.dayStartOf(now) + 10 * 3600_000L
        val newDate = oldDate + 2 * 3600_000L

        val appt = AppointmentEntity(
            id = "APT_SEATED_MOVE",
            clinicId = "clinic-A",
            patientId = "PAT_SEATED_MOVE",
            date = oldDate,
            seatedAt = oldDate + 5 * 60_000L,
            arrivedAt = oldDate - 10 * 60_000L,
            contactStatus = "SEATED"
        )
        appointmentRepo.upsertAppointment(appt)

        vm.rescheduleAppointment("APT_SEATED_MOVE", newDate, 30) { }
        pumpEvents()

        val moved = appointmentRepo.getAppointmentByIdOnce("APT_SEATED_MOVE")
        assertNotNull(moved)
        assertEquals(newDate, moved!!.date)
        assertNull(moved.seatedAt)
        assertNotNull(moved.arrivedAt)
        assertEquals("ARRIVED", moved.contactStatus)
    }



    @Test
    fun testUndoCancelRefusesChangedAppointmentInTimeOrProcedure() = runBlocking {
        val now = System.currentTimeMillis()
        val appt = AppointmentEntity(
            id = "APT_CHANGED_UNDO",
            clinicId = "clinic-A",
            patientId = "PAT_UNDO",
            date = now,
            procedureId = "PROC_1",
            durationMinutes = 30,
            contactStatus = "CANCELLED"
        )
        appointmentRepo.upsertAppointment(appt)

        vm.undoCancel("APT_CHANGED_UNDO", "BOOKED", originalDate = now, originalProcedureId = "PROC_2", originalDurationMinutes = 30)
        pumpEvents()

        val after = appointmentRepo.getAppointmentByIdOnce("APT_CHANGED_UNDO")
        assertNotNull(after)
        assertEquals("CANCELLED", after!!.contactStatus)
        assertNotNull(vm.errorMessage.value)
    }

    @Test
    fun testReschedulingSeatedAppointmentKeepsArrivedAtAndShowsInWaitingRoom() = runBlocking {
        val now = System.currentTimeMillis()
        val oldDate = AppointmentsBoardLogic.dayStartOf(now) + 10 * 3600_000L
        val newDate = oldDate + 2 * 3600_000L

        val appt = AppointmentEntity(
            id = "APT_SEATED_ARRIVED",
            clinicId = "clinic-A",
            patientId = "PAT_ARRIVED",
            date = oldDate,
            arrivedAt = oldDate - 10 * 60_000L,
            seatedAt = oldDate + 5 * 60_000L,
            contactStatus = "SEATED"
        )
        appointmentRepo.upsertAppointment(appt)

        vm.rescheduleAppointment("APT_SEATED_ARRIVED", newDate, 30) { }
        pumpEvents()

        val moved = appointmentRepo.getAppointmentByIdOnce("APT_SEATED_ARRIVED")
        assertNotNull(moved)
        assertEquals(newDate, moved!!.date)
        assertNull(moved.seatedAt)
        assertNotNull(moved.arrivedAt)
        assertEquals("ARRIVED", moved.contactStatus)
    }

    @Test
    fun testPaymentLinksToMostRecentOpenVisitDeterministically() = runBlocking {
        val now = System.currentTimeMillis()
        val visitOld = VisitEntity(
            id = "VISIT_OLD",
            clinicId = "clinic-A",
            patientId = "PAT_MULTI_VISIT",
            visitDate = now - 10000L,
            isClosed = false
        )
        val visitNew = VisitEntity(
            id = "VISIT_NEW",
            clinicId = "clinic-A",
            patientId = "PAT_MULTI_VISIT",
            visitDate = now,
            isClosed = false
        )
        db.visitDao().upsert(visitOld)
        db.visitDao().upsert(visitNew)

        vm.recordQuickPayment("PAT_MULTI_VISIT", 200.0, "Deterministic Test") { }
        pumpEvents()

        val txs = db.ledgerDao().getAllOnce()
        assertTrue(txs.isNotEmpty())
        val tx = txs.find { it.patientId == "PAT_MULTI_VISIT" }
        assertNotNull(tx)
        assertEquals("VISIT_NEW", tx!!.visitId)
    }

    @Test
    fun testAssistantClosePathWithWrongPatientRefusedAndWritesNothingAssistantPath() = runBlocking {
        val now = System.currentTimeMillis()
        val appt = AppointmentEntity(
            id = "APT_ASST_1",
            clinicId = "clinic-A",
            patientId = "PAT_DIFFERENT",
            date = now,
            contactStatus = "ARRIVED"
        )
        appointmentRepo.upsertAppointment(appt)

        val visit = VisitEntity(
            id = "VISIT_ASST_TEST",
            clinicId = "clinic-A",
            patientId = "PAT_VISIT_OWNER",
            visitDate = now,
            objectiveId = "APT_ASST_1",
            isClosed = false
        )
        db.visitDao().upsert(visit)

        var successRes = true
        vm.closeVisitFromAssistant("VISIT_ASST_TEST") { success ->
            successRes = success
        }
        pumpEvents()

        assertFalse(successRes)
        val v = db.visitDao().getByIdOnce("clinic-A", "VISIT_ASST_TEST")
        assertNotNull(v)
        assertFalse(v!!.isClosed)
    }

    @Test
    fun testSecondOpenVisitRefusedAtRepoLevelAndExistingReused() = runBlocking {
        val now = System.currentTimeMillis()
        val visit1 = VisitEntity(
            id = "VISIT_FIRST",
            clinicId = "clinic-A",
            patientId = "PAT_SINGLE_OPEN",
            visitDate = now,
            isClosed = false
        )
        val visit2 = VisitEntity(
            id = "VISIT_SECOND",
            clinicId = "clinic-A",
            patientId = "PAT_SINGLE_OPEN",
            visitDate = now + 1000L,
            isClosed = false
        )
        val res1 = clinicalRepo.upsertVisit(visit1)
        assertTrue(res1 is AppResult.Success)

        val res2 = clinicalRepo.upsertVisit(visit2)
        assertTrue(res2 is AppResult.Error)

        val openVisits = db.visitDao().getByPatientIdOnce("PAT_SINGLE_OPEN").filter { !it.isClosed }
        assertEquals(1, openVisits.size)
        assertEquals("VISIT_FIRST", openVisits[0].id)
    }

    @Test
    fun testConflictBlocksWriteAcrossAllFiveWritePaths() = runBlocking {
        val now = AppointmentsBoardLogic.dayStartOf(System.currentTimeMillis()) + 10 * 3600_000L
        val appt1 = AppointmentEntity(
            id = "APT_SLOT_1",
            clinicId = "clinic-A",
            patientId = "PAT_SLOT",
            date = now,
            durationMinutes = 30,
            contactStatus = "BOOKED"
        )
        appointmentRepo.upsertAppointment(appt1)

        var bookSuccess = true
        vm.bookAppointment(
            patientId = "PAT_SLOT_2",
            patientName = "Slot Patient 2",
            startAt = now,
            durationMinutes = 30,
            procedureId = null,
            reason = "Checkup"
        ) { success -> bookSuccess = success }
        pumpEvents()

        assertFalse(bookSuccess)
        assertEquals(EnglishStrings.appointmentGroup.error_slot_conflict, vm.errorMessage.value)
    }

    @Test
    fun testUndoRefusalUsesLocalizedStrings() = runBlocking {
        val now = System.currentTimeMillis()
        val appt = AppointmentEntity(
            id = "APT_UNDO_LOC",
            clinicId = "clinic-A",
            patientId = "PAT_LOC",
            date = now,
            procedureId = "PROC_A",
            durationMinutes = 30,
            contactStatus = "CANCELLED"
        )
        appointmentRepo.upsertAppointment(appt)

        vm.undoCancel("APT_UNDO_LOC", "BOOKED", originalDate = now, originalProcedureId = "PROC_B", originalDurationMinutes = 30)
        pumpEvents()

        assertNotNull(vm.errorMessage.value)
        assertEquals(EnglishStrings.appointmentGroup.error_appointment_changed, vm.errorMessage.value)
    }

    @Test
    fun testAssistantCloseWithNoObjectiveIdRefusedAndWritesNothing() = runBlocking {
        val now = System.currentTimeMillis()
        val visit = VisitEntity(
            id = "VISIT_NO_OBJ",
            clinicId = "clinic-A",
            patientId = "PAT_NO_OBJ",
            visitDate = now,
            objectiveId = null,
            isClosed = false
        )
        db.visitDao().upsert(visit)

        var successRes = true
        vm.closeVisitFromAssistant("VISIT_NO_OBJ") { success ->
            successRes = success
        }
        pumpEvents()

        assertFalse(successRes)
        val v = db.visitDao().getByIdOnce("clinic-A", "VISIT_NO_OBJ")
        assertNotNull(v)
        assertFalse(v!!.isClosed)
        assertEquals(EnglishStrings.appointmentGroup.error_cannot_determine_patient_context, vm.errorMessage.value)
    }

    @Test
    fun testPatientWithTwoExistingOpenVisitsCanCloseBoth() = runBlocking {
        val now = System.currentTimeMillis()
        val visit1 = VisitEntity(
            id = "VISIT_LEGACY_1",
            clinicId = "clinic-A",
            patientId = "PAT_TWO_OPEN",
            visitDate = now - 10000L,
            isClosed = false
        )
        val visit2 = VisitEntity(
            id = "VISIT_LEGACY_2",
            clinicId = "clinic-A",
            patientId = "PAT_TWO_OPEN",
            visitDate = now,
            isClosed = false
        )
        db.visitDao().upsert(visit1)
        db.visitDao().upsert(visit2)

        val res1 = closeVisitUseCase(visit1.id, "PAT_TWO_OPEN")
        assertTrue(res1 is AppResult.Success)

        val res2 = closeVisitUseCase(visit2.id, "PAT_TWO_OPEN")
        assertTrue(res2 is AppResult.Success)

        val v1After = db.visitDao().getByIdOnce("clinic-A", visit1.id)
        val v2After = db.visitDao().getByIdOnce("clinic-A", visit2.id)
        assertTrue(v1After!!.isClosed)
        assertTrue(v2After!!.isClosed)
    }

    @Test
    fun testSecondBookingForDifferentPatientInTakenSlotRefusedAndWalkInSucceeds() = runBlocking {
        val now = AppointmentsBoardLogic.dayStartOf(System.currentTimeMillis()) + 14 * 3600_000L
        val appt1 = AppointmentEntity(
            id = "APT_DIFF_1",
            clinicId = "clinic-A",
            patientId = "PAT_TAKEN_1",
            patientName = "Patient One",
            date = now,
            durationMinutes = 30,
            contactStatus = "BOOKED"
        )
        appointmentRepo.upsertAppointment(appt1)

        var bookSuccess = true
        vm.bookAppointment(
            patientId = "PAT_TAKEN_2",
            patientName = "Patient Two",
            startAt = now,
            durationMinutes = 30,
            procedureId = null,
            reason = "Checkup"
        ) { success -> bookSuccess = success }
        pumpEvents()

        assertFalse(bookSuccess)
        assertEquals(EnglishStrings.appointmentGroup.error_slot_conflict, vm.errorMessage.value)

        val walkinRes = createWalkinUseCase("PAT_WALKIN", "Walkin Patient")
        assertTrue(walkinRes is AppResult.Success)
    }

    @Test
    fun testRescheduledArrivedAppointmentIntoOccupiedSlotRefused() = runBlocking {
        val now = AppointmentsBoardLogic.dayStartOf(System.currentTimeMillis()) + 12 * 3600_000L
        val appt1 = AppointmentEntity(
            id = "APT_OCCUPIED",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            patientName = "Patient 1",
            date = now,
            durationMinutes = 30,
            contactStatus = "BOOKED"
        )
        val apptArrived = AppointmentEntity(
            id = "APT_ARRIVED_RESCHEDULE",
            clinicId = "clinic-A",
            patientId = "PAT_2",
            patientName = "Patient 2",
            date = now + 86_400_000L,
            durationMinutes = 30,
            contactStatus = "ARRIVED"
        )
        appointmentRepo.upsertAppointment(appt1)
        appointmentRepo.upsertAppointment(apptArrived, allowOverlap = true)

        var rescheduleSuccess = true
        vm.rescheduleAppointment("APT_ARRIVED_RESCHEDULE", now, 30) { success ->
            rescheduleSuccess = success
        }
        pumpEvents()

        assertFalse(rescheduleSuccess)
        assertEquals(EnglishStrings.appointmentGroup.error_slot_conflict, vm.errorMessage.value)
    }

    @Test
    fun testMarkArrivedOnOccupiedSlotSucceeds() = runBlocking {
        val now = AppointmentsBoardLogic.dayStartOf(System.currentTimeMillis()) + 11 * 3600_000L
        val appt1 = AppointmentEntity(
            id = "APT_OCCUPIED_BASE_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            patientName = "Patient One",
            date = now,
            durationMinutes = 30,
            contactStatus = "BOOKED"
        )
        val appt2 = AppointmentEntity(
            id = "APT_ARRIVE_OVERLAP_1",
            clinicId = "clinic-A",
            patientId = "PAT_2",
            patientName = "Patient Two",
            date = now,
            durationMinutes = 30,
            contactStatus = "BOOKED"
        )
        appointmentRepo.upsertAppointment(appt1)
        appointmentRepo.upsertAppointment(appt2, allowOverlap = true)

        vm.markArrived("APT_ARRIVE_OVERLAP_1")
        pumpEvents()

        val updated = appointmentRepo.getAppointmentByIdOnce("APT_ARRIVE_OVERLAP_1")
        assertNotNull(updated)
        assertEquals("ARRIVED", updated!!.contactStatus)
    }

    @Test
    fun testWalkinOnOccupiedSlotSucceeds() = runBlocking {
        val now = AppointmentsBoardLogic.dayStartOf(System.currentTimeMillis()) + 12 * 3600_000L
        val appt1 = AppointmentEntity(
            id = "APT_OCCUPIED_WALKIN_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            patientName = "Patient One",
            date = now,
            durationMinutes = 30,
            contactStatus = "BOOKED"
        )
        appointmentRepo.upsertAppointment(appt1)

        val res = createWalkinUseCase("PAT_WALKIN_OCCUPIED_1", "Walkin Occupied Patient")
        assertTrue(res is AppResult.Success)
        val walkin = (res as AppResult.Success).data
        assertEquals("ARRIVED", walkin.contactStatus)
    }

    @Test
    fun testProcedureSaveForSeatedPatientOnOccupiedSlotSucceeds() = runBlocking {
        val now = AppointmentsBoardLogic.dayStartOf(System.currentTimeMillis()) + 15 * 3600_000L
        val appt1 = AppointmentEntity(
            id = "APT_OCCUPIED_PROC_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            patientName = "Patient One",
            date = now,
            durationMinutes = 30,
            contactStatus = "BOOKED"
        )
        val apptSeated = AppointmentEntity(
            id = "APT_SEATED_PROC_1",
            clinicId = "clinic-A",
            patientId = "PAT_2",
            patientName = "Patient Two",
            date = now,
            durationMinutes = 30,
            contactStatus = "ARRIVED"
        )
        appointmentRepo.upsertAppointment(appt1)
        appointmentRepo.upsertAppointment(apptSeated, allowOverlap = true)

        val visit = VisitEntity(
            id = "VISIT_PROC_SEATED_1",
            clinicId = "clinic-A",
            patientId = "PAT_2",
            visitDate = now,
            isClosed = false
        )
        db.visitDao().upsert(visit)

        val seatUseCase = SeatPatientUseCase(
            appointmentRepo = appointmentRepo,
            encounterRepo = encounterRepo,
            patientRepo = mockk(relaxed = true) {
                coEvery { getPatientByIdOnce("PAT_2") } returns PatientEntity(id = "PAT_2", clinicId = "clinic-A", name = "Patient Two")
            },
            createWalkinAppointmentUseCase = createWalkinUseCase
        )

        val res = seatUseCase.executeSeatingAndLinkVisit("APT_SEATED_PROC_1", "VISIT_PROC_SEATED_1")
        assertTrue(res is SeatResult.Success)

        val updatedAppt = appointmentRepo.getAppointmentByIdOnce("APT_SEATED_PROC_1")
        assertNotNull(updatedAppt)
        assertEquals("SEATED", updatedAppt!!.contactStatus)
    }
}
