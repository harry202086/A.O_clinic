package com.aoclinic.ui.screens.appointments

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.repo.AppointmentRepositoryImpl
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.MemoRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.data.repo.ToothRecordRepository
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
import com.aoclinic.ui.screens.AssistantAppointmentsVm
import com.aoclinic.usecase.finance.RecordPaymentUseCase
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

    private lateinit var appointmentRepo: AppointmentRepositoryImpl
    private lateinit var vm: AssistantAppointmentsVm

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

        appointmentRepo = AppointmentRepositoryImpl(
            db = db,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            syncManagerLazy = dagger.Lazy { syncManager }
        )

        vm = AssistantAppointmentsVm(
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
            toothRecordRepo = toothRecordRepo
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
}
