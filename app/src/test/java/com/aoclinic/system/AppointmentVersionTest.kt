package com.aoclinic.system

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.repo.AppointmentRepositoryImpl
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppointmentVersionTest {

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

        every { sessionManager.session } returns MutableStateFlow(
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
    fun testNewAppointmentVersion0Becomes1() = runBlocking {
        val appt = AppointmentEntity(id = "APT_1", clinicId = "clinic-A", patientId = "PAT_1", date = 1000L, version = 0L)
        repo.upsertAppointment(appt)

        val saved = repo.getAppointmentByIdOnce("APT_1")
        assertNotNull(saved)
        assertEquals(1L, saved!!.version)
        assertTrue(saved.updatedAt > 0L)
    }

    @Test
    fun testSavingVersion3TwiceLeavesVersion5AndNewerUpdatedAt() = runBlocking {
        val appt = AppointmentEntity(id = "APT_2", clinicId = "clinic-A", patientId = "PAT_1", date = 1000L, version = 3L)

        repo.upsertAppointment(appt)
        val saved1 = repo.getAppointmentByIdOnce("APT_2")!!
        assertEquals(4L, saved1.version)
        val time1 = saved1.updatedAt

        Thread.sleep(10)

        // Save again (second edit)
        repo.upsertAppointment(saved1)
        val saved2 = repo.getAppointmentByIdOnce("APT_2")!!
        assertEquals(5L, saved2.version)
        assertTrue(saved2.updatedAt > time1)
    }
}
