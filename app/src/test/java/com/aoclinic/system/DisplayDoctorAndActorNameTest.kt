package com.aoclinic.system

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.repo.CanonicalTreatmentPlanningRepository
import com.aoclinic.domain.AppResult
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
class DisplayDoctorAndActorNameTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private lateinit var planningRepo: CanonicalTreatmentPlanningRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .allowMainThreadQueries()
            .build()

        every { accessPolicy.can(any(), any()) } returns true

        planningRepo = CanonicalTreatmentPlanningRepository(
            db = db,
            planningDao = db.treatmentPlanningDao(),
            sessionManager = sessionManager,
            clock = SystemClockProvider(),
            accessPolicy = accessPolicy
        )
    }

    @After
    fun tearDown() = runBlocking {
        db.close()
        unmockkAll()
    }

    @Test
    fun testDisplayDoctorMapping() {
        val session = ClinicSession(email = "doctor@clinic.com", displayName = "Dr. Smith")

        assertEquals("N/A", displayDoctor(null, session))
        assertEquals("N/A", displayDoctor("", session))
        assertEquals("N/A", displayDoctor("   ", session))
        assertEquals("Dr. Smith", displayDoctor("DOCTOR@CLINIC.COM", session))
        assertEquals("other@clinic.com", displayDoctor("other@clinic.com", session))
        assertEquals("Dr. House", displayDoctor("Dr. House", session))

        val sessionNoName = ClinicSession(email = "doctor@clinic.com", displayName = "")
        assertEquals("doctor@clinic.com", displayDoctor("doctor@clinic.com", sessionNoName))
    }

    @Test
    fun testRepositoryRecordsActorName() = runBlocking {
        val session = ClinicSession(
            uid = "u1",
            email = "doc@clinic.com",
            activeClinicId = "clinic-A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY,
            displayName = "Dr. Alice"
        )
        every { sessionManager.session } returns MutableStateFlow(session)

        val res = planningRepo.createPlan("PAT_1", title = "Plan 1")
        assertTrue(res is AppResult.Success)

        val auditLogs = db.auditLogDao().getAllOnce("clinic-A")
        assertTrue(auditLogs.any { it.doctorName == "Dr. Alice" })
    }
}
