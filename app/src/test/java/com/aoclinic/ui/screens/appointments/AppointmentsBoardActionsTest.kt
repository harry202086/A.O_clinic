package com.aoclinic.ui.screens.appointments

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.AppResult
import com.aoclinic.data.repo.AppointmentRepositoryImpl
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.MemoRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.data.repo.ToothRecordRepository
import com.aoclinic.data.repo.TreatmentCaseRepository
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.CommunicationManager
import com.aoclinic.system.MembershipStatus
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SessionState
import com.aoclinic.system.SyncManager
import com.aoclinic.system.UserProfile
import com.aoclinic.system.UserRole
import com.aoclinic.usecase.clinical.SeatPatientUseCase
import com.aoclinic.ui.screens.AppointmentsBoardVm
import com.aoclinic.ui.theme.EnglishStrings
import com.aoclinic.ui.theme.v2.AppLanguage
import com.aoclinic.ui.theme.v2.UiPrefs
import com.aoclinic.usecase.finance.RecordPaymentUseCase
import com.aoclinic.usecase.clinical.CloseVisitUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppointmentsBoardActionsTest {

    private lateinit var db: AppDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val patientRepo = mockk<PatientRepository>(relaxed = true)
    private val memoRepo = mockk<MemoRepository>(relaxed = true)
    private val ledgerEngine = mockk<LedgerEngine>(relaxed = true)
    private val communicationManager = mockk<CommunicationManager>(relaxed = true)
    private val recordPaymentUseCase = mockk<RecordPaymentUseCase>(relaxed = true)
    private val encounterRepo = mockk<EncounterRepository>(relaxed = true)
    private val toothRecordRepo = mockk<ToothRecordRepository>(relaxed = true)
    private val treatmentCaseRepo = mockk<TreatmentCaseRepository>(relaxed = true)

    private lateinit var appointmentRepo: AppointmentRepositoryImpl
    private lateinit var vm: AppointmentsBoardVm

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .allowMainThreadQueries()
            .build()

        val profileFlow: MutableStateFlow<UserProfile?> = MutableStateFlow(null)
        every { authManager.userProfile } returns profileFlow
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "assistant-1",
                activeClinicId = "DEFAULT_CLINIC",
                role = UserRole.ASSISTANT,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        coEvery { encounterRepo.checkNoStaleOpenVisit(any()) } returns com.aoclinic.domain.AppResult.Success(Unit)
        coEvery { encounterRepo.resolveOrCreateActiveVisit(any(), any()) } returns com.aoclinic.domain.AppResult.Success(mockk(relaxed = true))

        appointmentRepo = AppointmentRepositoryImpl(
            db = db,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            syncManagerLazy = dagger.Lazy { syncManager }
        )

        vm = AppointmentsBoardVm(
            authManager = authManager,
            sessionManager = sessionManager,
            syncManager = syncManager,
            appointmentRepo = appointmentRepo,
            patientRepo = patientRepo,
            memoRepo = memoRepo,
            ledgerEngine = ledgerEngine,
            communicationManager = communicationManager,
            recordPaymentUseCase = recordPaymentUseCase,
            encounterRepo = encounterRepo,
            toothRecordRepo = toothRecordRepo,
            treatmentCaseRepo = treatmentCaseRepo,
            createWalkinAppointmentUseCase = com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase(appointmentRepo, encounterRepo, sessionManager).let { cw ->
                Pair(cw, cw)
            }.first,
            closeVisitUseCase = CloseVisitUseCase(mockk(relaxed = true), appointmentRepo),
            seatPatientUseCase = SeatPatientUseCase(appointmentRepo, encounterRepo, patientRepo, com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase(appointmentRepo, encounterRepo, sessionManager)),
            appContext = context
        )
    }

    @After
    fun tearDown() = runBlocking {
        db.close()
        unmockkAll()
    }

    @Test
    fun testMarkArrivedUpdatesAppointmentAndCounters() = runBlocking {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.timeInMillis
        val apptId = "APT_PENDING_1"

        val appt = AppointmentEntity(
            id = apptId,
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_1",
            patientName = "Patient Test",
            date = dayStart,
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(appt)

        vm.markArrived(apptId)

        var stored: AppointmentEntity? = null
        for (i in 0 until 50) {
            stored = appointmentRepo.getAppointmentByIdOnce(apptId)
            if (stored?.contactStatus == "ARRIVED") break
            kotlinx.coroutines.delay(20)
        }

        assertNotNull(stored)
        assertEquals("ARRIVED", stored!!.contactStatus)
        assertNotNull(stored.arrivedAt)
        assertTrue(stored.arrivedAt!! > 0)

        val dayApps = AppointmentsBoardLogic.dayAppointments(listOf(stored), dayStart)
        val counters = AppointmentsBoardLogic.counters(dayApps)
        assertEquals(1, counters.arrived)
        assertEquals(0, counters.booked)
    }

    @Test
    fun testMarkNoShowDropsDayAppointmentsAndReturnsPlanItem() = runBlocking {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.timeInMillis
        val apptId = "APT_NO_SHOW_1"
        val recordId = "REC_1"

        val record = ToothRecordEntity(
            id = recordId,
            clinicId = "DEFAULT_CLINIC",
            visitId = "VIS_1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.PROPOSED
        )

        val appt = AppointmentEntity(
            id = apptId,
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_1",
            patientName = "Patient Test",
            procedureId = recordId,
            date = dayStart + 3600000L,
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(appt)

        vm.markAppointmentStatus(apptId, "NO_SHOW")

        var stored: AppointmentEntity? = null
        for (i in 0 until 50) {
            stored = appointmentRepo.getAppointmentByIdOnce(apptId)
            if (stored?.contactStatus == "NO_SHOW") break
            kotlinx.coroutines.delay(20)
        }

        assertNotNull(stored)
        assertEquals("NO_SHOW", stored!!.contactStatus)

        val dayApps = AppointmentsBoardLogic.dayAppointments(listOf(stored), dayStart)
        assertTrue(dayApps.isEmpty())

        val now = dayStart
        val planItems = AppointmentsBoardLogic.planItems(listOf(record), listOf(stored), now)
        assertEquals(1, planItems.size)
        assertEquals(recordId, planItems[0].id)
    }

    @Test
    fun testBookAppointmentSuccessAndExcludesPlanItem() = runBlocking {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.timeInMillis
        val recordId = "REC_BOOK_1"

        val record = ToothRecordEntity(
            id = recordId,
            clinicId = "DEFAULT_CLINIC",
            visitId = "VIS_1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.PROPOSED
        )

        var successResult = false
        vm.bookAppointment(
            patientId = "PAT_1",
            patientName = "Mona",
            startAt = dayStart,
            durationMinutes = 45,
            procedureId = recordId,
            reason = "حشو"
        ) { res ->
            successResult = res
        }

        var allApps = emptyList<AppointmentEntity>()
        for (i in 0 until 50) {
            allApps = appointmentRepo.getAllAppointmentsOnce()
            if (allApps.isNotEmpty()) break
            kotlinx.coroutines.delay(20)
        }

        assertTrue(successResult)
        assertEquals(1, allApps.size)
        val stored = allApps[0]
        assertEquals(dayStart, stored.date)
        assertEquals(45, stored.durationMinutes)
        assertEquals(recordId, stored.procedureId)
        assertEquals("PENDING", stored.contactStatus)
        assertEquals("حشو", stored.nextStep)

        val planItems = AppointmentsBoardLogic.planItems(listOf(record), allApps, dayStart)
        assertTrue(planItems.isEmpty())
    }

    @Test
    fun testBookAppointmentWithReasonOnly() = runBlocking {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.timeInMillis

        var successResult = false
        vm.bookAppointment(
            patientId = "PAT_2",
            patientName = "Ali",
            startAt = dayStart,
            durationMinutes = 30,
            procedureId = null,
            reason = "كشف"
        ) { res ->
            successResult = res
        }

        var allApps = emptyList<AppointmentEntity>()
        for (i in 0 until 50) {
            allApps = appointmentRepo.getAllAppointmentsOnce()
            if (allApps.isNotEmpty()) break
            kotlinx.coroutines.delay(20)
        }

        assertTrue(successResult)
        assertEquals(1, allApps.size)
        assertEquals("كشف", allApps[0].nextStep)
        assertNull(allApps[0].procedureId)
    }

    @Test
    fun testBookAppointmentClashSucceeds() = runBlocking {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 13)
            set(Calendar.MINUTE, 45)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val t1345 = cal.timeInMillis

        val appt = AppointmentEntity(
            id = "EXISTING_1",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_A",
            patientName = "Alice",
            date = t1345,
            durationMinutes = 45,
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(appt)

        val t1400 = t1345 + 15 * 60_000L
        var successResult = false
        vm.bookAppointment(
            patientId = "PAT_B",
            patientName = "Bob",
            startAt = t1400,
            durationMinutes = 30,
            procedureId = null,
            reason = "ألم"
        ) { res ->
            successResult = res
        }

        kotlinx.coroutines.delay(100)
        assertTrue(successResult)

        val allApps = appointmentRepo.getAllAppointmentsOnce()
        assertEquals(2, allApps.size)
        val existingStored = appointmentRepo.getAppointmentByIdOnce("EXISTING_1")!!
        assertEquals(t1345, existingStored.date)
        assertEquals(45, existingStored.durationMinutes)
    }

    @Test
    fun testRescheduleAppointmentClashSucceeds() = runBlocking {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 13)
            set(Calendar.MINUTE, 45)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val t1345 = cal.timeInMillis

        val existing = AppointmentEntity(
            id = "EXISTING_1",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_A",
            patientName = "Alice",
            date = t1345,
            durationMinutes = 45,
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(existing)

        val t0900 = cal.clone().let {
            (it as Calendar).set(Calendar.HOUR_OF_DAY, 9)
            it.set(Calendar.MINUTE, 0)
            it.timeInMillis
        }

        val moveAppt = AppointmentEntity(
            id = "MOVE_1",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_B",
            patientName = "Bob",
            date = t0900,
            durationMinutes = 30,
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(moveAppt)

        val targetStart = t1345 + 15 * 60_000L
        var successResult = false
        vm.rescheduleAppointment("MOVE_1", targetStart, 30) { res ->
            successResult = res
        }

        kotlinx.coroutines.delay(100)
        assertTrue(successResult)

        val moveStored = appointmentRepo.getAppointmentByIdOnce("MOVE_1")!!
        assertEquals(targetStart, moveStored.date)
        assertEquals(30, moveStored.durationMinutes)

        val allApps = appointmentRepo.getAllAppointmentsOnce()
        assertEquals(2, allApps.size)
    }

    @Test
    fun testConflictingAppointmentsFlooring() = runBlocking {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 11)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val t1100 = cal.timeInMillis
        val t1100s37 = t1100 + 37_000L

        val appt1 = AppointmentEntity(
            id = "A1",
            clinicId = "DEFAULT_CLINIC",
            patientId = "P1",
            patientName = "P1",
            date = t1100s37,
            durationMinutes = 60,
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(appt1)

        val conflicts1 = appointmentRepo.conflictingAppointments(t1100 + 60 * 60_000L, t1100 + 120 * 60_000L, "")
        assertTrue(conflicts1.isEmpty())

        val t1159 = t1100 + 59 * 60_000L
        val appt2 = AppointmentEntity(
            id = "A2",
            clinicId = "DEFAULT_CLINIC",
            patientId = "P2",
            patientName = "P2",
            date = t1159,
            durationMinutes = 60,
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(appt2)

        val conflicts2 = appointmentRepo.conflictingAppointments(t1100 + 60 * 60_000L, t1100 + 120 * 60_000L, "")
        assertEquals(1, conflicts2.size)
        assertEquals("A2", conflicts2[0].id)
    }

    @Test
    fun testRepositoryMinuteAlignmentAndWalkin() = runBlocking {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 11)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val t1100 = cal.timeInMillis
        val t1100s37 = t1100 + 37_000L

        val appt = AppointmentEntity(
            id = "WALK_TEST",
            clinicId = "DEFAULT_CLINIC",
            patientId = "P1",
            patientName = "P1",
            date = t1100s37,
            contactStatus = "PENDING"
        )
        appointmentRepo.upsertAppointment(appt)

        val stored = appointmentRepo.getAppointmentByIdOnce("WALK_TEST")!!
        assertEquals(t1100, stored.date)
    }

    @Test
    fun testRescheduleKeeps45Minutes() = runBlocking {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val t1200 = cal.timeInMillis
        val appt = AppointmentEntity(id = "R45", clinicId = "DEFAULT_CLINIC", patientId = "P1", patientName = "P1", date = t1200, durationMinutes = 45, contactStatus = "PENDING")
        appointmentRepo.upsertAppointment(appt)

        var res1 = false
        vm.rescheduleAppointment("R45", t1200, 45) { success -> res1 = success }
        kotlinx.coroutines.delay(100)
        assertTrue(res1)
        assertEquals(45, appointmentRepo.getAppointmentByIdOnce("R45")!!.durationMinutes)

        val t1400 = t1200 + 120 * 60_000L
        var res2 = false
        vm.rescheduleAppointment("R45", t1400, 45) { success -> res2 = success }
        kotlinx.coroutines.delay(100)
        assertTrue(res2)
        val updated = appointmentRepo.getAppointmentByIdOnce("R45")!!
        assertEquals(t1400, updated.date)
        assertEquals(45, updated.durationMinutes)
    }

    @Test
    fun testCancelAndUndoStatusTransitions() = runBlocking {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.timeInMillis
        val apptId = "APT_UNDO"
        val appt = AppointmentEntity(id = apptId, clinicId = "DEFAULT_CLINIC", patientId = "P1", patientName = "P1", date = dayStart, durationMinutes = 30, contactStatus = "ARRIVED")
        appointmentRepo.upsertAppointment(appt)

        vm.markAppointmentStatus(apptId, "CANCELLED")
        kotlinx.coroutines.delay(100)
        val cancelled = appointmentRepo.getAppointmentByIdOnce(apptId)!!
        assertEquals("CANCELLED", cancelled.contactStatus)
        assertTrue(AppointmentsBoardLogic.dayAppointments(listOf(cancelled), dayStart).isEmpty())
        assertTrue(appointmentRepo.conflictingAppointments(dayStart, dayStart + 30 * 60_000L, "").isEmpty())

        vm.markAppointmentStatus(apptId, "ARRIVED")
        kotlinx.coroutines.delay(100)
        val restored = appointmentRepo.getAppointmentByIdOnce(apptId)!!
        assertEquals("ARRIVED", restored.contactStatus)
        assertEquals(1, AppointmentsBoardLogic.dayAppointments(listOf(restored), dayStart).size)
        assertEquals(1, appointmentRepo.conflictingAppointments(dayStart, dayStart + 30 * 60_000L, "").size)
    }

    @Test
    fun testBackToBackConflictingAppointments() = runBlocking {
        val cal = Calendar.getInstance().apply { set(12, 0); set(Calendar.MILLISECOND, 0); set(Calendar.SECOND, 0); set(Calendar.MINUTE, 0); set(Calendar.HOUR_OF_DAY, 0) }
        val dayStart = cal.timeInMillis
        val t1100 = dayStart + 11 * 60 * 60_000L
        val t1130 = t1100 + 30 * 60_000L
        val t1200 = dayStart + 12 * 60 * 60_000L

        val appt1 = AppointmentEntity(id = "1", clinicId = "DEFAULT_CLINIC", patientId = "P1", patientName = "P1", date = t1100, durationMinutes = 30, contactStatus = "PENDING")
        appointmentRepo.upsertAppointment(appt1)

        val conflicts1 = appointmentRepo.conflictingAppointments(t1130, t1200, "")
        assertTrue(conflicts1.isEmpty())

        appointmentRepo.deleteAppointment("1")

        val appt2 = AppointmentEntity(id = "2", clinicId = "DEFAULT_CLINIC", patientId = "P2", patientName = "P2", date = t1200, durationMinutes = 60, contactStatus = "PENDING")
        appointmentRepo.upsertAppointment(appt2)

        val conflicts2 = appointmentRepo.conflictingAppointments(t1100, t1200, "")
        assertTrue(conflicts2.isEmpty())
    }

    @Test
    fun testDeleteAppointmentSoftDeletesAndLeavesDayAppointments() = runBlocking {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.timeInMillis
        val appt = AppointmentEntity(id = "DEL_1", clinicId = "DEFAULT_CLINIC", patientId = "P1", patientName = "P1", date = dayStart, contactStatus = "PENDING")
        appointmentRepo.upsertAppointment(appt)

        val dayAppsBefore = AppointmentsBoardLogic.dayAppointments(listOf(appt), dayStart)
        assertEquals(1, dayAppsBefore.size)

        vm.deleteAppointment("DEL_1")
        for (i in 0 until 50) {
            val stored = db.appointmentDao().getAnyByIdOnce("DEFAULT_CLINIC", "DEL_1")
            if (stored?.isDeleted == true) break
            kotlinx.coroutines.delay(20)
        }

        val stored = db.appointmentDao().getAnyByIdOnce("DEFAULT_CLINIC", "DEL_1")
        assertNotNull(stored)
        assertTrue(stored!!.isDeleted)

        val allApps = appointmentRepo.getAllAppointmentsOnce()
        val dayAppsAfter = AppointmentsBoardLogic.dayAppointments(allApps, dayStart)
        assertTrue(dayAppsAfter.isEmpty())
    }

    @Test
    fun testFailedBookingSetsAndClearsErrorMessage() = runBlocking {
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "assistant-1",
                activeClinicId = "",
                role = UserRole.ASSISTANT,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )
        var success = true
        vm.bookAppointment("P1", "Test", 0L, 30, null, "Reason") { res -> success = res }
        for (i in 0 until 50) {
            if (vm.errorMessage.value != null) break
            kotlinx.coroutines.delay(20)
        }
        assertFalse(success)
        assertNotNull(vm.errorMessage.value)

        vm.clearErrorMessage()
        assertNull(vm.errorMessage.value)
    }

    private fun createTestVm(): AppointmentsBoardVm {
        return AppointmentsBoardVm(
            authManager = authManager,
            sessionManager = sessionManager,
            syncManager = syncManager,
            appointmentRepo = appointmentRepo,
            patientRepo = patientRepo,
            memoRepo = memoRepo,
            ledgerEngine = ledgerEngine,
            communicationManager = communicationManager,
            recordPaymentUseCase = recordPaymentUseCase,
            encounterRepo = encounterRepo,
            toothRecordRepo = toothRecordRepo,
            treatmentCaseRepo = treatmentCaseRepo,
            createWalkinAppointmentUseCase = com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase(appointmentRepo, encounterRepo, sessionManager).let { cw ->
                Pair(cw, cw)
            }.first,
            closeVisitUseCase = CloseVisitUseCase(mockk(relaxed = true), appointmentRepo),
            seatPatientUseCase = SeatPatientUseCase(appointmentRepo, encounterRepo, patientRepo, com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase(appointmentRepo, encounterRepo, sessionManager)),
            appContext = ApplicationProvider.getApplicationContext()
        )
    }

    @Test
    fun testMarkSeatedWithOpenVisitTriggersPromptAndDoesNotSeat() = runBlocking {
        val olderVisit = VisitEntity(
            id = "VISIT_OLD",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_OLD",
            visitDate = System.currentTimeMillis() - 3600_000L,
            isClosed = false
        )
        every { encounterRepo.allVisitsFlow() } returns flowOf(listOf(olderVisit))
        coEvery { encounterRepo.getAllVisitsOnce() } returns listOf(olderVisit)
        val testVm = createTestVm()
        val job = testVm.visitById.onEach {}.launchIn(this)

        val appt = AppointmentEntity(
            id = "APPT_NEW",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_NEW",
            patientName = "New Patient",
            date = System.currentTimeMillis(),
            durationMinutes = 30,
            contactStatus = "ARRIVED"
        )
        appointmentRepo.upsertAppointment(appt)

        testVm.markSeated("APPT_NEW")
        for (i in 0 until 50) {
            if (testVm.closePreviousVisitPrompt.value != null) break
            kotlinx.coroutines.delay(20)
        }

        assertNotNull(testVm.closePreviousVisitPrompt.value)
        assertEquals("VISIT_OLD", testVm.closePreviousVisitPrompt.value?.openVisit?.id)

        val currentAppt = appointmentRepo.getAppointmentByIdOnce("APPT_NEW")
        assertEquals("ARRIVED", currentAppt?.contactStatus)
        job.cancel()
    }

    @Test
    fun testLeaveOpenSeatsNewPatientAndClosesNothing() = runBlocking {
        val olderVisit = VisitEntity(
            id = "VISIT_OLD",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_OLD",
            visitDate = System.currentTimeMillis() - 3600_000L,
            isClosed = false
        )
        every { encounterRepo.allVisitsFlow() } returns flowOf(listOf(olderVisit))
        coEvery { encounterRepo.getAllVisitsOnce() } returns listOf(olderVisit)
        val testVm = createTestVm()
        val job = testVm.visitById.onEach {}.launchIn(this)

        val appt = AppointmentEntity(
            id = "APPT_NEW",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_NEW",
            patientName = "New Patient",
            date = System.currentTimeMillis(),
            durationMinutes = 30,
            contactStatus = "ARRIVED"
        )
        appointmentRepo.upsertAppointment(appt)

        testVm.markSeated("APPT_NEW")
        for (i in 0 until 50) {
            if (testVm.closePreviousVisitPrompt.value != null) break
            kotlinx.coroutines.delay(20)
        }

        val prompt = testVm.closePreviousVisitPrompt.value!!
        testVm.leavePreviousVisitOpenAndSeat(prompt)
        for (i in 0 until 50) {
            if (appointmentRepo.getAppointmentByIdOnce("APPT_NEW")?.contactStatus == "SEATED") break
            kotlinx.coroutines.delay(20)
        }

        val seatedAppt = appointmentRepo.getAppointmentByIdOnce("APPT_NEW")
        assertEquals("SEATED", seatedAppt?.contactStatus)
        assertNull(testVm.closePreviousVisitPrompt.value)
        job.cancel()
    }

    @Test
    fun testClosePreviousVisitAndSeatClosesAndSeats() = runBlocking {
        val olderVisit = VisitEntity(
            id = "VISIT_OLD",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_OLD",
            visitDate = System.currentTimeMillis() - 3600_000L,
            isClosed = false
        )
        val mockClinicalRepo = mockk<com.aoclinic.data.repo.ClinicalRepository>(relaxed = true)
        coEvery { mockClinicalRepo.getVisitById("VISIT_OLD") } returns olderVisit
        coEvery { mockClinicalRepo.upsertVisit(any()) } returns AppResult.Success(Unit)
        every { encounterRepo.allVisitsFlow() } returns flowOf(listOf(olderVisit))
        coEvery { encounterRepo.getAllVisitsOnce() } returns listOf(olderVisit)

        val closeUseCase = CloseVisitUseCase(mockClinicalRepo, appointmentRepo)
        val testVm = AppointmentsBoardVm(
            authManager = authManager,
            sessionManager = sessionManager,
            syncManager = syncManager,
            appointmentRepo = appointmentRepo,
            patientRepo = patientRepo,
            memoRepo = memoRepo,
            ledgerEngine = ledgerEngine,
            communicationManager = communicationManager,
            recordPaymentUseCase = recordPaymentUseCase,
            encounterRepo = encounterRepo,
            toothRecordRepo = toothRecordRepo,
            treatmentCaseRepo = treatmentCaseRepo,
            createWalkinAppointmentUseCase = com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase(appointmentRepo, encounterRepo, sessionManager),
            closeVisitUseCase = closeUseCase,
            seatPatientUseCase = SeatPatientUseCase(appointmentRepo, encounterRepo, patientRepo, com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase(appointmentRepo, encounterRepo, sessionManager)),
            appContext = ApplicationProvider.getApplicationContext()
        )
        val job = testVm.visitById.onEach {}.launchIn(this)

        val appt = AppointmentEntity(
            id = "APPT_NEW",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_NEW",
            patientName = "New Patient",
            date = System.currentTimeMillis(),
            durationMinutes = 30,
            contactStatus = "ARRIVED"
        )
        appointmentRepo.upsertAppointment(appt)

        testVm.markSeated("APPT_NEW")
        for (i in 0 until 50) {
            if (testVm.closePreviousVisitPrompt.value != null) break
            kotlinx.coroutines.delay(20)
        }

        val prompt = testVm.closePreviousVisitPrompt.value!!
        testVm.closePreviousVisitAndSeat(prompt)
        for (i in 0 until 50) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (appointmentRepo.getAppointmentByIdOnce("APPT_NEW")?.contactStatus == "SEATED") break
            kotlinx.coroutines.delay(20)
        }

        val seatedAppt = appointmentRepo.getAppointmentByIdOnce("APPT_NEW")
        assertEquals("SEATED", seatedAppt?.contactStatus)
        job.cancel()
    }

    @Test
    fun testClosePreviousVisitFailureDoesNotSeat() = runBlocking {
        val olderVisit = VisitEntity(
            id = "VISIT_OLD",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_OLD",
            visitDate = System.currentTimeMillis() - 3600_000L,
            isClosed = false
        )
        val mockClinicalRepo = mockk<com.aoclinic.data.repo.ClinicalRepository>(relaxed = true)
        coEvery { mockClinicalRepo.getVisitById("VISIT_OLD") } returns olderVisit
        coEvery { mockClinicalRepo.upsertVisit(any()) } returns AppResult.Error(com.aoclinic.domain.AppError.DatabaseError("Close failed"))
        every { encounterRepo.allVisitsFlow() } returns flowOf(listOf(olderVisit))
        coEvery { encounterRepo.getAllVisitsOnce() } returns listOf(olderVisit)

        val closeUseCase = CloseVisitUseCase(mockClinicalRepo, appointmentRepo)
        val testVm = AppointmentsBoardVm(
            authManager = authManager,
            sessionManager = sessionManager,
            syncManager = syncManager,
            appointmentRepo = appointmentRepo,
            patientRepo = patientRepo,
            memoRepo = memoRepo,
            ledgerEngine = ledgerEngine,
            communicationManager = communicationManager,
            recordPaymentUseCase = recordPaymentUseCase,
            encounterRepo = encounterRepo,
            toothRecordRepo = toothRecordRepo,
            treatmentCaseRepo = treatmentCaseRepo,
            createWalkinAppointmentUseCase = com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase(appointmentRepo, encounterRepo, sessionManager),
            closeVisitUseCase = closeUseCase,
            seatPatientUseCase = SeatPatientUseCase(appointmentRepo, encounterRepo, patientRepo, com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase(appointmentRepo, encounterRepo, sessionManager)),
            appContext = ApplicationProvider.getApplicationContext()
        )
        val job = testVm.visitById.onEach {}.launchIn(this)

        val appt = AppointmentEntity(
            id = "APPT_NEW",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_NEW",
            patientName = "New Patient",
            date = System.currentTimeMillis(),
            durationMinutes = 30,
            contactStatus = "ARRIVED"
        )
        appointmentRepo.upsertAppointment(appt)

        testVm.markSeated("APPT_NEW")
        for (i in 0 until 50) {
            if (testVm.closePreviousVisitPrompt.value != null) break
            kotlinx.coroutines.delay(20)
        }

        val prompt = testVm.closePreviousVisitPrompt.value!!
        testVm.closePreviousVisitAndSeat(prompt)
        kotlinx.coroutines.delay(50)

        val currentAppt = appointmentRepo.getAppointmentByIdOnce("APPT_NEW")
        assertEquals("ARRIVED", currentAppt?.contactStatus)
        job.cancel()
    }

    @Test
    fun testOfferedVisitPrefersSeatedPatient() = runBlocking {
        val now = System.currentTimeMillis()
        val dayStart = AppointmentsBoardLogic.dayStartOf(now)

        val oldestVisit = VisitEntity(
            id = "VISIT_OLDEST",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_OLD_1",
            visitDate = now - 7_200_000L,
            isClosed = false
        )
        val seatedPatientVisit = VisitEntity(
            id = "VISIT_SEATED",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_SEATED",
            visitDate = now - 3_600_000L,
            isClosed = false
        )
        every { encounterRepo.allVisitsFlow() } returns flowOf(listOf(oldestVisit, seatedPatientVisit))
        coEvery { encounterRepo.getAllVisitsOnce() } returns listOf(oldestVisit, seatedPatientVisit)
        val testVm = createTestVm()
        val job = testVm.visitById.onEach {}.launchIn(this)

        val seatedAppt = AppointmentEntity(
            id = "APPT_SEATED",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_SEATED",
            date = dayStart + 10 * 3600_000L,
            contactStatus = "SEATED"
        )
        val newAppt = AppointmentEntity(
            id = "APPT_NEW",
            clinicId = "DEFAULT_CLINIC",
            patientId = "PAT_NEW",
            date = dayStart + 11 * 3600_000L,
            contactStatus = "ARRIVED"
        )
        appointmentRepo.upsertAppointment(seatedAppt)
        appointmentRepo.upsertAppointment(newAppt)

        testVm.markSeated("APPT_NEW")
        for (i in 0 until 50) {
            if (testVm.closePreviousVisitPrompt.value != null) break
            kotlinx.coroutines.delay(20)
        }

        assertNotNull(testVm.closePreviousVisitPrompt.value)
        assertEquals("VISIT_SEATED", testVm.closePreviousVisitPrompt.value?.openVisit?.id)
        job.cancel()
    }
}
