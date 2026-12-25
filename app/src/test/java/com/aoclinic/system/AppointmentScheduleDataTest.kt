package com.aoclinic.system

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.repo.AppointmentRepositoryImpl
import com.aoclinic.domain.scheduledEnd
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppointmentScheduleDataTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)

    private lateinit var repo: AppointmentRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .allowMainThreadQueries()
            .build()

        every { sessionManager.session } returns MutableStateFlow<ClinicSession>(
            ClinicSession(
                uid = "doc-1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        repo = AppointmentRepositoryImpl(
            db = db,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            syncManagerLazy = dagger.Lazy { syncManager }
        )
    }

    @After
    fun tearDown() = runBlocking {
        kotlinx.coroutines.yield()
        db.close()
        unmockkAll()
    }

    @Test
    fun testSaveDurationMinutes45() = runBlocking {
        val date = 1_000_000_000L
        val appt = AppointmentEntity(id = "APT_1", clinicId = "clinic-A", patientId = "PAT_1", date = date, durationMinutes = 45)
        repo.upsertAppointment(appt)

        val saved = repo.getAppointmentByIdOnce("APT_1")
        assertNotNull(saved)
        assertEquals(45, saved!!.durationMinutes)
        assertEquals(date + 2_700_000L, saved.scheduledEnd())
    }

    @Test
    fun testSaveAgainWithDurationMinutes60() = runBlocking {
        val date = 1_000_000_000L
        val appt = AppointmentEntity(id = "APT_1", clinicId = "clinic-A", patientId = "PAT_1", date = date, durationMinutes = 45)
        repo.upsertAppointment(appt)

        val saved1 = repo.getAppointmentByIdOnce("APT_1")!!
        repo.upsertAppointment(saved1.copy(durationMinutes = 60))

        val saved2 = repo.getAppointmentByIdOnce("APT_1")!!
        assertEquals(60, saved2.durationMinutes)
        assertEquals(date + 3_600_000L, saved2.scheduledEnd())
    }

    @Test
    fun testScheduledEndFollowsNewDate() = runBlocking {
        val date1 = 1_000_000_000L
        val date2 = date1 + 86_400_000L
        val appt = AppointmentEntity(id = "APT_1", clinicId = "clinic-A", patientId = "PAT_1", date = date1, durationMinutes = 45)
        repo.upsertAppointment(appt)

        val saved1 = repo.getAppointmentByIdOnce("APT_1")!!
        repo.upsertAppointment(saved1.copy(date = date2))

        val saved2 = repo.getAppointmentByIdOnce("APT_1")!!
        assertEquals(date2 + 2_700_000L, saved2.scheduledEnd())
    }

    @Test
    fun testZeroAndNegativeDurationNormalizedTo30() = runBlocking {
        val date = 1_000_000_000L
        val appt0 = AppointmentEntity(id = "APT_0", clinicId = "clinic-A", patientId = "PAT_1", date = date, durationMinutes = 0)
        repo.upsertAppointment(appt0)

        val saved0 = repo.getAppointmentByIdOnce("APT_0")!!
        assertEquals(30, saved0.durationMinutes)
        assertEquals(date + 1_800_000L, saved0.scheduledEnd())

        val apptNeg = AppointmentEntity(id = "APT_NEG", clinicId = "clinic-A", patientId = "PAT_1", date = date, durationMinutes = -15)
        repo.upsertAppointment(apptNeg)

        val savedNeg = repo.getAppointmentByIdOnce("APT_NEG")!!
        assertEquals(30, savedNeg.durationMinutes)
        assertEquals(date + 1_800_000L, savedNeg.scheduledEnd())
    }

    @Test
    fun testProcedureIdPersistence() = runBlocking {
        val appt = AppointmentEntity(id = "APT_1", clinicId = "clinic-A", patientId = "PAT_1", date = 1000L, procedureId = "TR_1")
        repo.upsertAppointment(appt)

        val saved1 = repo.getAppointmentByIdOnce("APT_1")!!
        assertEquals("TR_1", saved1.procedureId)

        repo.upsertAppointment(saved1.copy(procedureId = null))
        val saved2 = repo.getAppointmentByIdOnce("APT_1")!!
        assertNull(saved2.procedureId)
    }

    @Test
    fun testConflictingAppointmentsOverlapLogic() = runBlocking {
        val t1345 = 1_700_000_000_000L
        val apptA = AppointmentEntity(id = "APT_A", clinicId = "clinic-A", patientId = "PAT_A", date = t1345, durationMinutes = 45)
        repo.upsertAppointment(apptA)

        val t1430 = t1345 + 45 * 60_000L
        val apptB_no_conflict = AppointmentEntity(id = "APT_B", clinicId = "clinic-A", patientId = "PAT_B", date = t1430, durationMinutes = 30)
        val conflictsNoOverlap = repo.conflictingAppointments(apptB_no_conflict.date, apptB_no_conflict.scheduledEnd())
        assertTrue(conflictsNoOverlap.isEmpty())

        val t1415 = t1345 + 30 * 60_000L
        val apptB_conflict = AppointmentEntity(id = "APT_B", clinicId = "clinic-A", patientId = "PAT_B", date = t1415, durationMinutes = 30)
        val conflictsOverlap = repo.conflictingAppointments(apptB_conflict.date, apptB_conflict.scheduledEnd())
        assertEquals(1, conflictsOverlap.size)
        assertEquals("APT_A", conflictsOverlap[0].id)

        repo.upsertAppointment(apptB_conflict)
        val savedB = repo.getAppointmentByIdOnce("APT_B")
        assertNotNull(savedB)
    }

    @Test
    fun testExcludedStatusAndClinicIdNoConflictAndExcludeId() = runBlocking {
        val tStart = 1_700_000_000_000L
        val tEnd = tStart + 30 * 60_000L

        val apptCancelled = AppointmentEntity(id = "APT_CANCEL", clinicId = "clinic-A", patientId = "P1", date = tStart, durationMinutes = 30, contactStatus = "CANCELLED")
        repo.upsertAppointment(apptCancelled)

        val apptNoShow = AppointmentEntity(id = "APT_NOSHOW", clinicId = "clinic-A", patientId = "P2", date = tStart, durationMinutes = 30, contactStatus = "NO_SHOW")
        repo.upsertAppointment(apptNoShow)

        val apptDeleted = AppointmentEntity(id = "APT_DEL", clinicId = "clinic-A", patientId = "P3", date = tStart, durationMinutes = 30, isDeleted = true)
        db.appointmentDao().upsert(apptDeleted)

        val apptOtherClinic = AppointmentEntity(id = "APT_OTHER", clinicId = "clinic-B", patientId = "P4", date = tStart, durationMinutes = 30)
        db.appointmentDao().upsert(apptOtherClinic)

        val conflicts1 = repo.conflictingAppointments(tStart, tEnd)
        assertTrue(conflicts1.isEmpty())

        val apptA = AppointmentEntity(id = "APT_A", clinicId = "clinic-A", patientId = "P5", date = tStart, durationMinutes = 30, contactStatus = "CONFIRMED")
        repo.upsertAppointment(apptA)

        val conflictsExcludeA = repo.conflictingAppointments(tStart, tEnd, excludeId = "APT_A")
        assertTrue(conflictsExcludeA.isEmpty())

        val conflictsIncludeA = repo.conflictingAppointments(tStart, tEnd)
        assertEquals(1, conflictsIncludeA.size)
        assertEquals("APT_A", conflictsIncludeA[0].id)
    }
}
