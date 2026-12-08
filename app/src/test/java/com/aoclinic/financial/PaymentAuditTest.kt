package com.aoclinic.financial

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.system.*
import dagger.Lazy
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
class PaymentAuditTest {

    private lateinit var db: AppDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private lateinit var ledgerEngine: LedgerEngine

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { authManager.userProfile } returns mockk(relaxed = true) {
            every { value } returns UserProfile(uid = "doc-1", name = "Doctor", clinicId = "clinic-A")
        }
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "doc-1",
                displayName = "Dr Ahmed",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs
        coEvery { syncManager.pushAuditLog(any(), any()) } just Runs

        ledgerEngine = LedgerEngine(db, Lazy { syncManager }, authManager, sessionManager)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testRecordPaymentWritesAuditRow() = runBlocking {
        val paymentId = "pay_audit_test_1"
        val patientId = "patient_1"

        ledgerEngine.recordPayment(
            paymentId = paymentId,
            patientId = patientId,
            visitId = null,
            amount = 50.0,
            doctorId = "doc-1"
        )

        val auditLogs = db.auditLogDao().getAllOnce("clinic-A")
        assertEquals(1, auditLogs.size)

        val log = auditLogs.single()
        assertEquals("RECORD_PAYMENT", log.action)
        assertEquals("PAY_$paymentId", log.entityId)
        assertEquals("50.0", log.newValue)
        assertEquals("clinic-A", log.clinicId)
        assertEquals("doc-1", log.doctorId)
    }
}
