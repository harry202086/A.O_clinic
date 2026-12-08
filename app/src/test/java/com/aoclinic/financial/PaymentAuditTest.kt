package com.aoclinic.financial

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.coordination.CoordinationResult
import com.aoclinic.data.coordination.TransactionCoordinator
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
            every { value } returns UserProfile(uid = "profile-doc-id", name = "Profile Doctor Name", clinicId = "profile-clinic")
        }
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "session-doc-id",
                displayName = "Dr Session Name",
                activeClinicId = "session-clinic-A",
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
    fun testSessionActorUsedWhenDoctorIdBlank() = runBlocking {
        val paymentId = "pay_test_a"
        val patientId = "patient_1"

        ledgerEngine.recordPayment(
            paymentId = paymentId,
            patientId = patientId,
            visitId = null,
            amount = 50.0,
            doctorId = ""
        )

        val auditLogs = db.auditLogDao().getAllOnce("session-clinic-A")
        assertEquals(1, auditLogs.size)

        val log = auditLogs.single()
        assertEquals("RECORD_PAYMENT", log.action)
        assertEquals("PAY_$paymentId", log.entityId)
        assertEquals("50.0", log.newValue)
        assertEquals("session-clinic-A", log.clinicId)
        assertEquals("session-doc-id", log.doctorId)
        assertEquals("Dr Session Name", log.doctorName)
        println("DoctorName in test a: ${log.doctorName}")
    }

    @Test
    fun testPassedUidKeptAndSessionNameUsedWhenDoctorIdEqualsSessionUid() = runBlocking {
        val paymentId = "pay_test_b"
        val patientId = "patient_1"

        ledgerEngine.recordPayment(
            paymentId = paymentId,
            patientId = patientId,
            visitId = null,
            amount = 100.0,
            doctorId = "session-doc-id"
        )

        val auditLogs = db.auditLogDao().getAllOnce("session-clinic-A")
        assertEquals(1, auditLogs.size)

        val log = auditLogs.single()
        assertEquals("RECORD_PAYMENT", log.action)
        assertEquals("PAY_$paymentId", log.entityId)
        assertEquals("100.0", log.newValue)
        assertEquals("session-doc-id", log.doctorId)
        assertEquals("Dr Session Name", log.doctorName)
    }

    @Test
    fun testDiscountOnlyPaymentAudited() = runBlocking {
        val paymentId = "pay_test_c"
        val patientId = "patient_1"

        ledgerEngine.recordPayment(
            paymentId = paymentId,
            patientId = patientId,
            visitId = null,
            amount = 0.0,
            discount = 25.0,
            doctorId = ""
        )

        val auditLogs = db.auditLogDao().getAllOnce("session-clinic-A")
        assertEquals(1, auditLogs.size)

        val log = auditLogs.single()
        assertEquals("RECORD_PAYMENT", log.action)
        assertEquals("DSC_PAY_$paymentId", log.entityId)
        assertEquals("25.0", log.newValue)
        assertEquals("session-clinic-A", log.clinicId)
        assertEquals("session-doc-id", log.doctorId)
        assertEquals("Dr Session Name", log.doctorName)
    }

    @Test
    fun testActiveClinicFromSessionUsed() = runBlocking {
        val paymentId = "pay_test_d"
        val patientId = "patient_1"

        ledgerEngine.recordPayment(
            paymentId = paymentId,
            patientId = patientId,
            visitId = null,
            amount = 75.0,
            doctorId = ""
        )

        val auditLogsSession = db.auditLogDao().getAllOnce("session-clinic-A")
        val auditLogsProfile = db.auditLogDao().getAllOnce("profile-clinic")

        assertEquals(1, auditLogsSession.size)
        assertEquals(0, auditLogsProfile.size)

        val log = auditLogsSession.single()
        assertEquals("session-clinic-A", log.clinicId)
    }

    @Test
    fun testIdempotentReplayWithOperationId() = runBlocking {
        val operationId = "op_replay_1"
        val paymentId = "pay_test_e"
        val patientId = "patient_1"

        val coordinator = TransactionCoordinator(db, authManager, sessionManager, ledgerEngine).apply {
            transactionRunner = { it() }
        }

        val result1 = coordinator.recordPayment(
            operationId = operationId,
            paymentId = paymentId,
            patientId = patientId,
            visitId = null,
            amount = 100.0
        )
        assertTrue(result1 is CoordinationResult.Success)

        val result2 = coordinator.recordPayment(
            operationId = operationId,
            paymentId = paymentId,
            patientId = patientId,
            visitId = null,
            amount = 100.0
        )
        assertTrue(result2 is CoordinationResult.IdempotentReplay)

        val auditLogs = db.auditLogDao().getAllOnce("session-clinic-A")
        assertEquals(1, auditLogs.size)
    }
}
