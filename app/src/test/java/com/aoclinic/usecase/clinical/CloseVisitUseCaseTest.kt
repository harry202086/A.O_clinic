package com.aoclinic.usecase.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import dagger.Lazy
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.Assert.*

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class CloseVisitUseCaseTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
    private lateinit var encounterRepo: EncounterRepository
    private lateinit var clinicalRepo: ClinicalRepository
    private lateinit var appointmentRepo: AppointmentRepository
    private lateinit var closeVisitUseCase: CloseVisitUseCase

    private val sessionState = MutableStateFlow(
        ClinicSession(
            uid = "DOC_1",
            activeClinicId = "clinic-A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { sessionManager.session } returns sessionState
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushVisit(any(), any()) } just Runs
        coEvery { syncManager.pushAppointment(any()) } just Runs

        encounterRepo = EncounterRepository(
            db = db,
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            syncManagerLazy = Lazy { syncManager },
            accessPolicy = accessPolicy
        )

        appointmentRepo = AppointmentRepositoryImpl(
            db = db,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            syncManagerLazy = Lazy { syncManager }
        )

        clinicalRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = encounterRepo,
            toothDao = db.toothRecordDao(),
            mediaDao = db.mediaDao(),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = Lazy { syncManager },
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            ledgerEngine = mockk(relaxed = true),
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy
        )

        closeVisitUseCase = CloseVisitUseCase(clinicalRepo, appointmentRepo)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testCloseVisitBoundToPendingAppointment() = runBlocking {
        val patId = "PAT_1"
        val apptId = "APPT_1"
        val visitId = "VISIT_1"

        db.appointmentDao().upsert(
            AppointmentEntity(
                id = apptId,
                clinicId = "clinic-A",
                patientId = patId,
                contactStatus = "PENDING",
                isCompleted = false
            )
        )

        db.visitDao().upsert(
            VisitEntity(
                id = visitId,
                clinicId = "clinic-A",
                patientId = patId,
                objectiveId = apptId,
                status = EncounterStatus.OPEN,
                isClosed = false
            )
        )

        val result = closeVisitUseCase(visitId)
        assertTrue(result is AppResult.Success)

        val closedVisit = db.visitDao().getByIdOnce(visitId)
        assertNotNull(closedVisit)
        assertTrue(closedVisit!!.isClosed)
        assertEquals(EncounterStatus.COMPLETED, closedVisit.status)

        val updatedAppt = db.appointmentDao().getByIdOnce(apptId)
        assertNotNull(updatedAppt)
        assertEquals("COMPLETED", updatedAppt!!.contactStatus)
        assertTrue(updatedAppt.isCompleted)
    }

    @Test
    fun testCloseVisitNoObjectiveId() = runBlocking {
        val patId = "PAT_2"
        val visitId = "VISIT_2"

        db.visitDao().upsert(
            VisitEntity(
                id = visitId,
                clinicId = "clinic-A",
                patientId = patId,
                objectiveId = null,
                status = EncounterStatus.OPEN,
                isClosed = false
            )
        )

        val result = closeVisitUseCase(visitId)
        assertTrue(result is AppResult.Success)

        val closedVisit = db.visitDao().getByIdOnce(visitId)
        assertNotNull(closedVisit)
        assertTrue(closedVisit!!.isClosed)
        assertEquals(EncounterStatus.COMPLETED, closedVisit.status)
    }

    @Test
    fun testUnknownVisitIdReturnsError() = runBlocking {
        val result = closeVisitUseCase("NON_EXISTENT")
        assertTrue(result is AppResult.Error)
        val err = (result as AppResult.Error).error
        assertTrue(err is AppError.DatabaseError)
        assertTrue(err.message!!.contains("VISIT_NOT_FOUND"))
    }

    @Test
    fun testAssistantSessionReturnsPermissionDenied() = runBlocking {
        sessionState.value = ClinicSession(
            uid = "ASSISTANT_1",
            activeClinicId = "clinic-A",
            role = UserRole.ASSISTANT,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )

        val patId = "PAT_3"
        val visitId = "VISIT_3"

        db.visitDao().upsert(
            VisitEntity(
                id = visitId,
                clinicId = "clinic-A",
                patientId = patId,
                status = EncounterStatus.OPEN,
                isClosed = false
            )
        )

        val result = closeVisitUseCase(visitId)
        assertTrue(result is AppResult.Error)
        val err = (result as AppResult.Error).error
        assertTrue(err is AppError.AuthError)
        assertTrue(err.message!!.contains("PERMISSION_DENIED"))

        val visit = db.visitDao().getByIdOnce(visitId)
        assertFalse(visit!!.isClosed)
    }

    @Test
    fun testCloseVisitEarlyShrinksDurationToElapsedWith15MinFloor() = runBlocking {
        val patId = "PAT_EARLY"
        val apptId = "APPT_EARLY"
        val visitId = "VISIT_EARLY"
        val now = System.currentTimeMillis()
        val apptDate = now - 20 * 60_000L // 20 minutes ago

        db.appointmentDao().upsert(
            AppointmentEntity(
                id = apptId,
                clinicId = "clinic-A",
                patientId = patId,
                date = apptDate,
                durationMinutes = 60, // scheduled for 60 mins -> end at now + 40 mins
                contactStatus = "PENDING",
                isCompleted = false
            )
        )

        db.visitDao().upsert(
            VisitEntity(
                id = visitId,
                clinicId = "clinic-A",
                patientId = patId,
                objectiveId = apptId,
                status = EncounterStatus.OPEN,
                isClosed = false
            )
        )

        val result = closeVisitUseCase(visitId)
        assertTrue(result is AppResult.Success)

        val updatedAppt = db.appointmentDao().getByIdOnce(apptId)
        assertNotNull(updatedAppt)
        assertEquals(20, updatedAppt!!.durationMinutes) // 20 mins elapsed
        assertEquals("COMPLETED", updatedAppt.contactStatus)
        assertTrue(updatedAppt.isCompleted)
    }

    @Test
    fun testCloseVisitLateLeavesDurationUnchanged() = runBlocking {
        val patId = "PAT_LATE"
        val apptId = "APPT_LATE"
        val visitId = "VISIT_LATE"
        val now = System.currentTimeMillis()
        val apptDate = now - 90 * 60_000L // 90 minutes ago

        db.appointmentDao().upsert(
            AppointmentEntity(
                id = apptId,
                clinicId = "clinic-A",
                patientId = patId,
                date = apptDate,
                durationMinutes = 60, // scheduled for 60 mins -> ended at now - 30 mins
                contactStatus = "PENDING",
                isCompleted = false
            )
        )

        db.visitDao().upsert(
            VisitEntity(
                id = visitId,
                clinicId = "clinic-A",
                patientId = patId,
                objectiveId = apptId,
                status = EncounterStatus.OPEN,
                isClosed = false
            )
        )

        val result = closeVisitUseCase(visitId)
        assertTrue(result is AppResult.Success)

        val updatedAppt = db.appointmentDao().getByIdOnce(apptId)
        assertNotNull(updatedAppt)
        assertEquals(60, updatedAppt!!.durationMinutes) // duration unchanged
        assertEquals("COMPLETED", updatedAppt.contactStatus)
        assertTrue(updatedAppt.isCompleted)
    }
}
