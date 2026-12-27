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
        val now = System.currentTimeMillis()

        db.appointmentDao().upsert(
            AppointmentEntity(
                id = apptId,
                clinicId = "clinic-A",
                patientId = patId,
                date = now,
                contactStatus = "ARRIVED",
                isCompleted = false
            )
        )

        db.visitDao().upsert(
            VisitEntity(
                id = visitId,
                clinicId = "clinic-A",
                patientId = patId,
                objectiveId = apptId,
                visitDate = now,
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
                contactStatus = "ARRIVED",
                isCompleted = false
            )
        )

        db.visitDao().upsert(
            VisitEntity(
                id = visitId,
                clinicId = "clinic-A",
                patientId = patId,
                objectiveId = apptId,
                visitDate = apptDate,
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
                contactStatus = "SEATED",
                isCompleted = false
            )
        )

        db.visitDao().upsert(
            VisitEntity(
                id = visitId,
                clinicId = "clinic-A",
                patientId = patId,
                objectiveId = apptId,
                visitDate = apptDate,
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

    @Test
    fun testNoRawNoneComparisonOutsideHelper() {
        var root = java.io.File("app/src/main/java/com/aoclinic")
        if (!root.exists()) root = java.io.File("../app/src/main/java/com/aoclinic")
        if (!root.exists()) root = java.io.File("../../app/src/main/java/com/aoclinic")

        val violations = mutableListOf<String>()

        root.walkTopDown().filter { it.isFile && it.extension == "kt" && it.name != "Routes.kt" }.forEach { file ->
            val relPath = file.relativeTo(root).path
            file.readLines().forEachIndexed { lineIdx, line ->
                if (line.contains("visitId") || line.contains("vId") || line.contains("explicitVisitId")) {
                    if (line.contains("== \"none\"") || line.contains("!= \"none\"") || line.contains("\"none\" ==")) {
                        violations.add("$relPath:${lineIdx + 1}: $line")
                    }
                }
            }
        }

        assertTrue("No raw 'none' visitId comparisons allowed outside Routes.isSyntheticVisitId. Violations: $violations", violations.isEmpty())
    }

    @Test
    fun testTomorrowBookingUntouchedOnVisitResolutionAndClose() = runBlocking {
        val patId = "PAT_TOMORROW"
        val apptId = "APPT_TOMORROW"
        val now = System.currentTimeMillis()
        val tomorrowDate = now + 24 * 3600_000L // tomorrow

        db.appointmentDao().upsert(
            AppointmentEntity(
                id = apptId,
                clinicId = "clinic-A",
                patientId = patId,
                date = tomorrowDate,
                durationMinutes = 60,
                contactStatus = "BOOKED",
                isCompleted = false
            )
        )

        val res = encounterRepo.resolveOrCreateActiveVisit(patId, apptId)
        assertTrue(res is AppResult.Success)
        val visit = (res as AppResult.Success).data

        assertNull(visit.objectiveId)

        val apptAfterResolve = db.appointmentDao().getByIdOnce(apptId)
        assertNotNull(apptAfterResolve)
        assertEquals(60, apptAfterResolve!!.durationMinutes)
        assertEquals("BOOKED", apptAfterResolve.contactStatus)
        assertFalse(apptAfterResolve.isCompleted)

        val closeRes = closeVisitUseCase(visit.id)
        assertTrue(closeRes is AppResult.Success)

        val apptAfterClose = db.appointmentDao().getByIdOnce(apptId)
        assertNotNull(apptAfterClose)
        assertEquals(60, apptAfterClose!!.durationMinutes)
        assertEquals("BOOKED", apptAfterClose.contactStatus)
        assertFalse(apptAfterClose.isCompleted)
    }

    @Test
    fun testCloseVisitSameDayArrivedAppointmentCompleted() = runBlocking {
        val patId = "PAT_SAMEDAY"
        val apptId = "APPT_SAMEDAY"
        val now = System.currentTimeMillis()

        db.appointmentDao().upsert(
            AppointmentEntity(
                id = apptId,
                clinicId = "clinic-A",
                patientId = patId,
                date = now - 10 * 60_000L,
                durationMinutes = 30,
                contactStatus = "ARRIVED",
                isCompleted = false
            )
        )

        val res = encounterRepo.resolveOrCreateActiveVisit(patId, apptId)
        assertTrue(res is AppResult.Success)
        val visit = (res as AppResult.Success).data
        assertEquals(apptId, visit.objectiveId)

        val closeRes = closeVisitUseCase(visit.id)
        assertTrue(closeRes is AppResult.Success)

        val apptAfterClose = db.appointmentDao().getByIdOnce(apptId)
        assertNotNull(apptAfterClose)
        assertEquals("COMPLETED", apptAfterClose!!.contactStatus)
        assertTrue(apptAfterClose.isCompleted)
    }

    @Test
    fun testCloseVisitBlankObjectiveIdCompletesSameDayArrivedAppointment() = runBlocking {
        val patId = "PAT_BLANK_OBJ"
        val apptId = "APPT_ARRIVED_SAMEDAY"
        val visitId = "VISIT_BLANK_OBJ"
        val now = System.currentTimeMillis()

        db.appointmentDao().upsert(
            AppointmentEntity(
                id = apptId,
                clinicId = "clinic-A",
                patientId = patId,
                date = now - 15 * 60_000L,
                durationMinutes = 45,
                contactStatus = "SEATED",
                isCompleted = false
            )
        )

        db.visitDao().upsert(
            VisitEntity(
                id = visitId,
                clinicId = "clinic-A",
                patientId = patId,
                objectiveId = null,
                visitDate = now,
                status = EncounterStatus.OPEN,
                isClosed = false
            )
        )

        val closeRes = closeVisitUseCase(visitId)
        assertTrue(closeRes is AppResult.Success)

        val visitAfterClose = db.visitDao().getByIdOnce(visitId)
        assertNotNull(visitAfterClose)
        assertTrue(visitAfterClose!!.isClosed)
        assertEquals(apptId, visitAfterClose.objectiveId)

        val apptAfterClose = db.appointmentDao().getByIdOnce(apptId)
        assertNotNull(apptAfterClose)
        assertEquals("COMPLETED", apptAfterClose!!.contactStatus)
        assertTrue(apptAfterClose.isCompleted)
    }
}
