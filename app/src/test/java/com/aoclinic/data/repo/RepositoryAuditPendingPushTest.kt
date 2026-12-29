package com.aoclinic.data.repo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.*
import com.aoclinic.system.*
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
class RepositoryAuditPendingPushTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private lateinit var labRepo: LabOrderRepository
    private lateinit var surgRepo: PatientSurgicalHistoryRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                email = "doc@clinic.com",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        every { syncManager.deviceId } returns "DEV_1"
        coEvery { syncManager.pushLabOrder(any(), any()) } throws RuntimeException("Simulated network push failure")
        coEvery { syncManager.pushPatientSurgicalHistory(any()) } throws RuntimeException("Simulated network push failure")

        labRepo = LabOrderRepository(
            db = db,
            labDao = db.labOrderDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            syncManagerLazy = mockk(relaxed = true) { every { get() } returns syncManager },
            accessPolicy = accessPolicy,
            ledgerEngine = mockk(relaxed = true)
        )

        surgRepo = PatientSurgicalHistoryRepository(
            db = db,
            surgicalHistoryDao = db.patientSurgicalHistoryDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            accessPolicy = accessPolicy,
            syncManagerLazy = mockk(relaxed = true) { every { get() } returns syncManager }
        )

        runBlocking {
            db.patientDao().upsert(PatientEntity(id = "PAT_1", clinicId = "clinic-A", name = "Test Patient"))
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testLabOrderAuditLeavesPendingPushAndKeepsOnFailure() = runBlocking {
        val createRes = labRepo.createLabOrder(
            patientId = "PAT_1",
            procedureId = "REC_1",
            labName = "Apex Lab",
            labPhone = "555-0199",
            workType = "Zirconia Crown",
            units = 1,
            toothNumbers = "14",
            shade = "A2",
            expectedDate = 2000L
        )
        assertTrue(createRes is AppResult.Success)

        // Verify push was attempted
        coVerify(exactly = 1) { syncManager.pushLabOrder(any(), any()) }

        val pendingPushes = db.pendingPushDao().getAll()
        val auditPushes = pendingPushes.filter { it.collection == "audit_logs" }
        assertEquals(1, auditPushes.size)

        // Verify that even though the push failed (threw RuntimeException above), the pending push row survives in Room
        val survivingPush = auditPushes.first()
        assertNotNull(survivingPush)
        assertEquals("audit_logs", survivingPush.collection)
    }

    @Test
    fun testPatientSurgicalHistoryAuditLeavesPendingPushAndKeepsOnFailure() = runBlocking {
        val createRes = surgRepo.createSurgicalHistory(
            patientId = "PAT_1",
            procedureName = "Appendectomy",
            eventDate = 1000L,
            notes = "None"
        )
        assertTrue(createRes is AppResult.Success)

        // Verify push was attempted
        coVerify(exactly = 1) { syncManager.pushPatientSurgicalHistory(any()) }

        val pendingPushes = db.pendingPushDao().getAll()
        val auditPushes = pendingPushes.filter { it.collection == "audit_logs" }
        assertEquals(1, auditPushes.size)

        // Verify that even though the push failed (threw RuntimeException above), the pending push row survives in Room
        val survivingPush = auditPushes.first()
        assertNotNull(survivingPush)
        assertEquals("audit_logs", survivingPush.collection)
    }
}
