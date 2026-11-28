package com.aoclinic.security

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.MaintenanceRepositoryImpl
import com.aoclinic.system.*
import kotlinx.coroutines.flow.MutableStateFlow
import dagger.Lazy
import io.mockk.*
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
class MaintenanceClearLocalDataTenantIsolationTest {

    private lateinit var db: AppDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private lateinit var maintenanceRepo: MaintenanceRepositoryImpl

    private var activeClinicId = "CLINIC_A"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { authManager.userProfile } returns mockk(relaxed = true) {
            every { value } returns UserProfile(uid = "doc-1", name = "Doctor", clinicId = activeClinicId)
        }
        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "doc-1",
                activeClinicId = activeClinicId,
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )
        every { syncManager.deviceId } returns "dev-1"

        maintenanceRepo = MaintenanceRepositoryImpl(
            db = db,
            systemDb = mockk(relaxed = true),
            patientDao = db.patientDao(),
            appointmentDao = db.appointmentDao(),
            visitDao = db.visitDao(),
            toothDao = db.toothRecordDao(),
            mediaDao = db.mediaDao(),
            labDao = db.labOrderDao(),
            expenseDao = db.expenseDao(),
            auditLogDao = db.auditLogDao(),
            memoDao = db.memoDao(),
            priceListDao = db.priceListDao(),
            medicalReportDao = db.medicalReportDao(),
            drugDao = mockk(relaxed = true),
            noteDao = mockk(relaxed = true),
            mediaManager = mockk(relaxed = true),
            authManager = authManager,
            sessionManager = sessionManager,
            syncManagerLazy = Lazy { syncManager },
            auditRepo = mockk(relaxed = true),
            patientRepo = mockk(relaxed = true),
            clinicalRepo = mockk(relaxed = true),
            appointmentRepo = mockk(relaxed = true)
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testClearLocalDataTenantIsolation() = runBlocking<Unit> {
        // 1. Insert data for CLINIC_A and CLINIC_B
        val visitA = VisitEntity(id = "VISIT_A", clinicId = "CLINIC_A", patientId = "P1", visitDate = 1000L)
        val visitB = VisitEntity(id = "VISIT_B", clinicId = "CLINIC_B", patientId = "P2", visitDate = 2000L)
        db.visitDao().upsert(visitA)
        db.visitDao().upsert(visitB)

        val ledgerA = LedgerEntry(id = "LEDGER_A", clinicId = "CLINIC_A", patientId = "P1", amount = 100.0)
        val ledgerB = LedgerEntry(id = "LEDGER_B", clinicId = "CLINIC_B", patientId = "P2", amount = 200.0)
        db.ledgerDao().upsert(ledgerA)
        db.ledgerDao().upsert(ledgerB)

        // 2. Clear local data for CLINIC_A
        activeClinicId = "CLINIC_A"
        maintenanceRepo.clearLocalData()

        // 3. Assert CLINIC_A records are deleted, but CLINIC_B records remain untouched
        val visits = db.visitDao().getAllOnce()
        assertEquals(1, visits.size)
        assertEquals("VISIT_B", visits[0].id)
        assertEquals("CLINIC_B", visits[0].clinicId)

        val ledgers = db.ledgerDao().forClinicOnce("CLINIC_B")
        assertEquals(1, ledgers.size)
        assertEquals("LEDGER_B", ledgers[0].id)

        // 4. Assert missing, blank, or DEFAULT_CLINIC clinicId fails closed and does not wipe data
        val invalidProfiles = listOf(null, UserProfile(uid = "doc", name = "Doc", clinicId = ""), UserProfile(uid = "doc", name = "Doc", clinicId = "DEFAULT_CLINIC"))
        for (profile in invalidProfiles) {
            every { authManager.userProfile.value } returns profile
            val exception = assertThrows(IllegalStateException::class.java) {
                runBlocking {
                    maintenanceRepo.clearLocalData()
                }
            }
            assertTrue(exception.message?.contains("SECURITY_VIOLATION") == true)
        }

        // Verify CLINIC_B data is still intact after failed attempts
        val visitsAfterFail = db.visitDao().getAllOnce()
        assertEquals(1, visitsAfterFail.size)
        assertEquals("VISIT_B", visitsAfterFail[0].id)
    }
}
