package com.aoclinic.coordination

import com.aoclinic.data.db.*
import com.aoclinic.data.coordination.TransactionCoordinator
import com.aoclinic.data.coordination.CoordinationResult
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.ProcedureLifecycle
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.domain.RefundReason
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.MembershipStatus
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SessionState
import com.aoclinic.system.SyncManager
import com.aoclinic.system.UserProfile
import com.aoclinic.system.UserRole
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class TransactionCoordinatorTest {

    private val database = mockk<AppDatabase>(relaxed = true)
    private val procedureDao = mockk<ClinicalProcedureDao>()
    private val ledgerDao = mockk<LedgerDao>()
    private val auditDao = mockk<AuditLogDao>()
    private val pendingPushDao = mockk<PendingPushDao>()
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val ledgerEngine = mockk<LedgerEngine>(relaxed = true)

    @Test
    fun testActivateProcedureAtomicityAndIdempotency() = runBlocking {
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doc", clinicId = "clinic-A"))
        every { database.clinicalProcedureDao() } returns procedureDao
        every { database.ledgerDao() } returns ledgerDao
        every { database.auditLogDao() } returns auditDao
        every { database.pendingPushDao() } returns pendingPushDao

        coEvery { auditDao.getByIdOnce("OP_ACT_1") } returnsMany listOf(null, AuditLogEntity(id = "OP_ACT_1"))
        coEvery { procedureDao.getByIdOnce("PROC_1") } returns null
        coEvery { procedureDao.upsert(any()) } just Runs
        coEvery { auditDao.insert(any()) } just Runs
        coEvery { pendingPushDao.insert(any()) } just Runs
        coEvery { ledgerEngine.chargeForProcedure(any(), any(), any(), any(), any(), any(), any(), any(), any()) } just Runs

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "CLINIC_A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val coordinator = TransactionCoordinator(
            db = database,
            authManager = authManager,
            sessionManager = sessionManager,
            ledgerEngine = ledgerEngine
        ).apply {
            transactionRunner = { it() }
        }

        // First execution
        val result1 = coordinator.activateProcedure(
            operationId = "OP_ACT_1",
            procedureId = "PROC_1",
            visitId = "VIS_1",
            patientId = "PAT_1",
            cost = 150.0,
            discount = 20.0,
            doctorId = "DOC_1",
            doctorShare = 75.0,
            labFee = 30.0
        )

        assertTrue(result1 is CoordinationResult.Success)
        assertEquals("OP_ACT_1", (result1 as CoordinationResult.Success).operationId)

        // Second execution (Idempotent replay)
        val result2 = coordinator.activateProcedure(
            operationId = "OP_ACT_1",
            procedureId = "PROC_1",
            visitId = "VIS_1",
            patientId = "PAT_1",
            cost = 150.0,
            discount = 20.0,
            doctorId = "DOC_1",
            doctorShare = 75.0,
            labFee = 30.0
        )

        assertTrue(result2 is CoordinationResult.IdempotentReplay)
        coVerify(exactly = 1) { ledgerEngine.chargeForProcedure(any(), any(), any(), 150.0, 20.0, any(), any(), any(), any()) }
        coVerify(exactly = 0) { ledgerDao.upsert(any()) }
        coVerify(exactly = 0) { pendingPushDao.insert(any()) }
    }

    @Test
    fun testCompleteProcedureWithoutExtraCharge() = runBlocking {
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doc", clinicId = "clinic-A"))
        every { database.clinicalProcedureDao() } returns procedureDao
        every { database.ledgerDao() } returns ledgerDao
        every { database.auditLogDao() } returns auditDao
        every { database.pendingPushDao() } returns pendingPushDao

        coEvery { auditDao.getByIdOnce("OP_COMP_1") } returns null
        coEvery { procedureDao.getByIdOnce("PROC_1") } returns ClinicalProcedureEntity(
            id = "PROC_1", visitId = "VIS_1", toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            lifecycle = ProcedureLifecycle.ACTIVE, createdAt = 0L, updatedAt = 0L
        )
        coEvery { procedureDao.upsert(any()) } just Runs
        coEvery { auditDao.insert(any()) } just Runs
        coEvery { pendingPushDao.insert(any()) } just Runs

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "CLINIC_A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val coordinator = TransactionCoordinator(
            db = database,
            authManager = authManager,
            sessionManager = sessionManager,
            ledgerEngine = ledgerEngine
        ).apply {
            transactionRunner = { it() }
        }
        val result = coordinator.completeProcedure(
            operationId = "OP_COMP_1",
            procedureId = "PROC_1",
            visitId = "VIS_1",
            patientId = "PAT_1"
        )

        assertTrue(result is CoordinationResult.Success)
        coVerify(exactly = 0) { ledgerEngine.chargeForProcedure(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { ledgerDao.upsert(any()) }
        coVerify(exactly = 0) { pendingPushDao.insert(any()) }
    }

    @Test
    fun testCancelProcedureCreatesReversal() = runBlocking {
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doc", clinicId = "clinic-A"))
        every { database.clinicalProcedureDao() } returns procedureDao
        every { database.ledgerDao() } returns ledgerDao
        every { database.auditLogDao() } returns auditDao
        every { database.pendingPushDao() } returns pendingPushDao
        val toothDao = mockk<ToothRecordDao>()
        val visitDao = mockk<VisitDao>()
        every { database.toothRecordDao() } returns toothDao
        every { database.visitDao() } returns visitDao

        coEvery { auditDao.getByIdOnce("OP_CANC_1") } returns null
        coEvery { procedureDao.getByIdOnce("PROC_1") } returns null
        coEvery { toothDao.getByIdOnce("PROC_1") } returns ToothRecordEntity(id = "PROC_1", visitId = "VIS_1", clinicId = "CLINIC_A", toothNumber = 14, procedureType = ProcedureType.CROWN, status = RecordStatus.ACTIVE)
        coEvery { visitDao.getByIdOnce("VIS_1") } returns VisitEntity(id = "VIS_1", patientId = "PAT_1", clinicId = "CLINIC_A", isDeleted = false)
        coEvery { procedureDao.upsert(any()) } just Runs
        coEvery { toothDao.upsert(any()) } returns 1L
        coEvery { auditDao.insert(any()) } just Runs
        coEvery { pendingPushDao.insert(any()) } just Runs
        coEvery { ledgerEngine.reverseProcedureCharge(any(), any(), any(), any(), any()) } just Runs
        coEvery { ledgerEngine.getLedgerByRecordIdOnce(any()) } returns emptyList()

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "CLINIC_A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val coordinator = TransactionCoordinator(
            db = database,
            authManager = authManager,
            sessionManager = sessionManager,
            ledgerEngine = ledgerEngine
        ).apply {
            transactionRunner = { it() }
        }
        val result = coordinator.cancelProcedure(
            operationId = "OP_CANC_1",
            procedureId = "PROC_1",
            visitId = "VIS_1",
            patientId = "PAT_1",
            originalChargeAmount = 150.0
        )

        assertTrue(result is CoordinationResult.Success)
        coVerify(exactly = 1) { ledgerEngine.reverseProcedureCharge("PROC_1", "PAT_1", "VIS_1", 150.0, any()) }
        coVerify(exactly = 0) { ledgerDao.upsert(any()) }
    }

    @Test
    fun testTransactionCoordinatorDelegatesToLedgerEngineWithoutDirectBypass() = runBlocking {
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doc", clinicId = "clinic-A"))
        every { database.clinicalProcedureDao() } returns procedureDao
        every { database.ledgerDao() } returns ledgerDao
        every { database.auditLogDao() } returns auditDao
        every { database.pendingPushDao() } returns pendingPushDao

        coEvery { auditDao.getByIdOnce(any()) } returns null
        coEvery { procedureDao.getByIdOnce(any()) } returns null
        coEvery { procedureDao.upsert(any()) } just Runs
        coEvery { auditDao.insert(any()) } just Runs
        coEvery { pendingPushDao.insert(any()) } just Runs
        coEvery { ledgerEngine.chargeForProcedure(any(), any(), any(), any(), any(), any(), any(), any(), any()) } just Runs

        val sessionManager = mockk<com.aoclinic.system.SessionManager>(relaxed = true)
        io.mockk.every { sessionManager.session } returns kotlinx.coroutines.flow.MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "CLINIC_A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val coordinator = TransactionCoordinator(
            db = database,
            authManager = authManager,
            sessionManager = sessionManager,
            ledgerEngine = ledgerEngine
        ).apply {
            transactionRunner = { it() }
        }

        coordinator.activateProcedure(
            operationId = "OP_TEST_DELEGATION",
            procedureId = "PROC_99",
            visitId = "VIS_99",
            patientId = "PAT_99",
            cost = 300.0,
            discount = 50.0,
            doctorId = "DOC_1",
            doctorShare = 150.0,
            labFee = 50.0
        )

        coVerify(exactly = 1) { ledgerEngine.chargeForProcedure("PROC_99", "PAT_99", "VIS_99", 300.0, 50.0, "DOC_1", 50.0, null, any()) }
        coVerify(exactly = 0) { ledgerDao.upsert(any()) }
    }

    @Test
    fun testCancelWithRetentionAndCashRefund() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val authManager = mockk<AuthManager>(relaxed = true)
        val syncManager = mockk<SyncManager>(relaxed = true)
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doctor", clinicId = "clinic-A"))
        every { authManager.currentUid } returns "doc-1"
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs
        val realLedgerEngine = LedgerEngine(db, dagger.Lazy { syncManager }, authManager, mockk(relaxed = true))

        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = "PAT_1"))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_1", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))

        realLedgerEngine.chargeForProcedure("PROC_1", "PAT_1", "VIS_1", 3000.0, 0.0, "doc_1", 0.0, null, 100L)
        realLedgerEngine.recordPayment("PAY_1", "PAT_1", "VIS_1", 3000.0, source = TransactionSource.CASH)

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val coordinator = TransactionCoordinator(
            db = db,
            authManager = authManager,
            sessionManager = sessionManager,
            ledgerEngine = realLedgerEngine
        ).apply {
            transactionRunner = { it() }
        }

        val result = coordinator.cancelProceduresWithRefund(
            operationId = "OP_CANC_1",
            procedureIds = listOf("PROC_1"),
            patientId = "PAT_1",
            refundAmount = 2600.0,
            reason = RefundReason.TREATMENT_CANCELLED,
            originalChargeAmount = 3000.0,
            retainedAmount = 400.0,
            doctorId = "doc_1"
        )

        assertTrue(result is CoordinationResult.Success)
        val entries = db.ledgerDao().forPatientOnce("clinic-A", "PAT_1")
        val fin = realLedgerEngine.calculate("PAT_1", entries)
        assertEquals(400.0, fin.totalCharged, 0.001)
        assertEquals(2600.0, fin.totalRefund, 0.001)
        assertEquals(0.0, fin.walletBalance, 0.001)
        assertEquals(0.0, fin.paidCredit, 0.001)
        assertEquals(0.0, fin.debt, 0.001)
        db.close()
    }

    @Test
    fun testCancelWithRetentionAsCredit() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val authManager = mockk<AuthManager>(relaxed = true)
        val syncManager = mockk<SyncManager>(relaxed = true)
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doctor", clinicId = "clinic-A"))
        every { authManager.currentUid } returns "doc-1"
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs
        val realLedgerEngine = LedgerEngine(db, dagger.Lazy { syncManager }, authManager, mockk(relaxed = true))

        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = "PAT_1"))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_1", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))

        realLedgerEngine.chargeForProcedure("PROC_1", "PAT_1", "VIS_1", 3000.0, 0.0, "doc_1", 0.0, null, 100L)
        realLedgerEngine.recordPayment("PAY_1", "PAT_1", "VIS_1", 3000.0, source = TransactionSource.CASH)

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val coordinator = TransactionCoordinator(
            db = db,
            authManager = authManager,
            sessionManager = sessionManager,
            ledgerEngine = realLedgerEngine
        ).apply {
            transactionRunner = { it() }
        }

        val result = coordinator.cancelProceduresWithRefund(
            operationId = "OP_CANC_2",
            procedureIds = listOf("PROC_1"),
            patientId = "PAT_1",
            refundAmount = 0.0,
            reason = RefundReason.TREATMENT_CANCELLED,
            originalChargeAmount = 3000.0,
            retainedAmount = 400.0,
            doctorId = "doc_1"
        )

        assertTrue(result is CoordinationResult.Success)
        val entries = db.ledgerDao().forPatientOnce("clinic-A", "PAT_1")
        val fin = realLedgerEngine.calculate("PAT_1", entries)
        assertEquals(400.0, fin.totalCharged, 0.001)
        assertEquals(2600.0, fin.walletBalance, 0.001)
        assertEquals(2600.0, fin.paidCredit, 0.001)
        assertEquals(0.0, fin.debt, 0.001)
        db.close()
    }

    @Test
    fun testCancelWithoutRetentionKeepsOldBehavior() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val authManager = mockk<AuthManager>(relaxed = true)
        val syncManager = mockk<SyncManager>(relaxed = true)
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doctor", clinicId = "clinic-A"))
        every { authManager.currentUid } returns "doc-1"
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs
        val realLedgerEngine = LedgerEngine(db, dagger.Lazy { syncManager }, authManager, mockk(relaxed = true))

        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = "PAT_1"))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_1", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))

        realLedgerEngine.chargeForProcedure("PROC_1", "PAT_1", "VIS_1", 3000.0, 0.0, "doc_1", 0.0, null, 100L)
        realLedgerEngine.recordPayment("PAY_1", "PAT_1", "VIS_1", 3000.0, source = TransactionSource.CASH)

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val coordinator = TransactionCoordinator(
            db = db,
            authManager = authManager,
            sessionManager = sessionManager,
            ledgerEngine = realLedgerEngine
        ).apply {
            transactionRunner = { it() }
        }

        val result = coordinator.cancelProceduresWithRefund(
            operationId = "OP_CANC_3",
            procedureIds = listOf("PROC_1"),
            patientId = "PAT_1",
            refundAmount = 3000.0,
            reason = RefundReason.TREATMENT_CANCELLED,
            originalChargeAmount = 3000.0,
            doctorId = "doc_1"
        )

        assertTrue(result is CoordinationResult.Success)
        val entries = db.ledgerDao().forPatientOnce("clinic-A", "PAT_1")
        val fin = realLedgerEngine.calculate("PAT_1", entries)
        assertEquals(0.0, fin.totalCharged, 0.001)
        assertEquals(0.0, fin.walletBalance, 0.001)
        assertEquals(0.0, fin.debt, 0.001)
        db.close()
    }

    @Test
    fun testCancelNegativeRetentionRejected() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val authManager = mockk<AuthManager>(relaxed = true)
        val syncManager = mockk<SyncManager>(relaxed = true)
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doctor", clinicId = "clinic-A"))
        every { authManager.currentUid } returns "doc-1"
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs
        val realLedgerEngine = LedgerEngine(db, dagger.Lazy { syncManager }, authManager, mockk(relaxed = true))

        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = "PAT_1"))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_1", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))

        realLedgerEngine.chargeForProcedure("PROC_1", "PAT_1", "VIS_1", 3000.0, 0.0, "doc_1", 0.0, null, 100L)
        realLedgerEngine.recordPayment("PAY_1", "PAT_1", "VIS_1", 3000.0, source = TransactionSource.CASH)

        val entriesBefore = db.ledgerDao().forPatientOnce("clinic-A", "PAT_1")

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val coordinator = TransactionCoordinator(
            db = db,
            authManager = authManager,
            sessionManager = sessionManager,
            ledgerEngine = realLedgerEngine
        ).apply {
            transactionRunner = { it() }
        }

        val result = coordinator.cancelProceduresWithRefund(
            operationId = "OP_CANC_4",
            procedureIds = listOf("PROC_1"),
            patientId = "PAT_1",
            refundAmount = 0.0,
            reason = RefundReason.TREATMENT_CANCELLED,
            originalChargeAmount = 3000.0,
            retainedAmount = -1.0,
            doctorId = "doc_1"
        )

        assertTrue(result is CoordinationResult.Error)
        assertTrue((result as CoordinationResult.Error).message.contains("retainedAmount cannot be negative"))

        val entriesAfter = db.ledgerDao().forPatientOnce("clinic-A", "PAT_1")
        assertEquals(entriesBefore.size, entriesAfter.size)
        db.close()
    }

    @Test
    fun testCompletedStaysCompletedWithoutFlag() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val authManager = mockk<AuthManager>(relaxed = true)
        val syncManager = mockk<SyncManager>(relaxed = true)
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doctor", clinicId = "clinic-A"))
        every { authManager.currentUid } returns "doc-1"
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs
        val realLedgerEngine = LedgerEngine(db, dagger.Lazy { syncManager }, authManager, mockk(relaxed = true))

        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = "PAT_1"))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_1", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED))

        realLedgerEngine.chargeForProcedure("PROC_1", "PAT_1", "VIS_1", 1000.0, 0.0, "doc_1", 0.0, null, 100L)
        realLedgerEngine.recordPayment("PAY_1", "PAT_1", "VIS_1", 1000.0, source = TransactionSource.CASH)

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val coordinator = TransactionCoordinator(
            db = db,
            authManager = authManager,
            sessionManager = sessionManager,
            ledgerEngine = realLedgerEngine
        ).apply {
            transactionRunner = { it() }
        }

        coordinator.cancelProceduresWithRefund(
            operationId = "OP_COMP_1",
            procedureIds = listOf("PROC_1"),
            patientId = "PAT_1",
            refundAmount = 0.0,
            reason = RefundReason.TREATMENT_CANCELLED,
            originalChargeAmount = 1000.0,
            doctorId = "doc_1"
        )

        val toothRecord = db.toothRecordDao().getByIdOnce("PROC_1")
        assertEquals(RecordStatus.COMPLETED, toothRecord?.status)
        val entries = db.ledgerDao().forPatientOnce("clinic-A", "PAT_1")
        val fin = realLedgerEngine.calculate("PAT_1", entries)
        assertEquals(1000.0, fin.totalCharged, 0.001)
        db.close()
    }

    @Test
    fun testCompletedCancelNeedsNote() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val authManager = mockk<AuthManager>(relaxed = true)
        val syncManager = mockk<SyncManager>(relaxed = true)
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doctor", clinicId = "clinic-A"))
        every { authManager.currentUid } returns "doc-1"
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs
        val realLedgerEngine = LedgerEngine(db, dagger.Lazy { syncManager }, authManager, mockk(relaxed = true))

        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = "PAT_1"))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_1", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED))

        realLedgerEngine.chargeForProcedure("PROC_1", "PAT_1", "VIS_1", 1000.0, 0.0, "doc_1", 0.0, null, 100L)
        realLedgerEngine.recordPayment("PAY_1", "PAT_1", "VIS_1", 1000.0, source = TransactionSource.CASH)

        val entriesBefore = db.ledgerDao().forPatientOnce("clinic-A", "PAT_1")

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val coordinator = TransactionCoordinator(
            db = db,
            authManager = authManager,
            sessionManager = sessionManager,
            ledgerEngine = realLedgerEngine
        ).apply {
            transactionRunner = { it() }
        }

        val result = coordinator.cancelProceduresWithRefund(
            operationId = "OP_COMP_2",
            procedureIds = listOf("PROC_1"),
            patientId = "PAT_1",
            refundAmount = 0.0,
            reason = RefundReason.TREATMENT_CANCELLED,
            originalChargeAmount = 1000.0,
            cancelCompleted = true,
            reasonNote = "",
            doctorId = "doc_1"
        )

        assertTrue(result is CoordinationResult.Error)
        assertTrue((result as CoordinationResult.Error).message.contains("a reason note is required"))

        val entriesAfter = db.ledgerDao().forPatientOnce("clinic-A", "PAT_1")
        assertEquals(entriesBefore.size, entriesAfter.size)
        db.close()
    }

    @Test
    fun testCompletedCancelWithNoteBecomesCredit() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val authManager = mockk<AuthManager>(relaxed = true)
        val syncManager = mockk<SyncManager>(relaxed = true)
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doctor", clinicId = "clinic-A"))
        every { authManager.currentUid } returns "doc-1"
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs
        val realLedgerEngine = LedgerEngine(db, dagger.Lazy { syncManager }, authManager, mockk(relaxed = true))

        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = "PAT_1"))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_1", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED))

        realLedgerEngine.chargeForProcedure("PROC_1", "PAT_1", "VIS_1", 1000.0, 0.0, "doc_1", 0.0, null, 100L)
        realLedgerEngine.recordPayment("PAY_1", "PAT_1", "VIS_1", 1000.0, source = TransactionSource.CASH)

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val coordinator = TransactionCoordinator(
            db = db,
            authManager = authManager,
            sessionManager = sessionManager,
            ledgerEngine = realLedgerEngine
        ).apply {
            transactionRunner = { it() }
        }

        val result = coordinator.cancelProceduresWithRefund(
            operationId = "OP_COMP_3",
            procedureIds = listOf("PROC_1"),
            patientId = "PAT_1",
            refundAmount = 0.0,
            reason = RefundReason.TREATMENT_CANCELLED,
            originalChargeAmount = 1000.0,
            retainedAmount = 100.0,
            cancelCompleted = true,
            reasonNote = "patient left",
            doctorId = "doc_1"
        )

        assertTrue(result is CoordinationResult.Success)
        val toothRecord = db.toothRecordDao().getByIdOnce("PROC_1")
        assertEquals(RecordStatus.CANCELLED, toothRecord?.status)
        val entries = db.ledgerDao().forPatientOnce("clinic-A", "PAT_1")
        val fin = realLedgerEngine.calculate("PAT_1", entries)
        assertEquals(100.0, fin.totalCharged, 0.001)
        assertEquals(900.0, fin.walletBalance, 0.001)
        assertEquals(900.0, fin.paidCredit, 0.001)
        assertEquals(0.0, fin.debt, 0.001)
        db.close()
    }

    @Test
    fun testCompletedCancelWritesNoteToAudit() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val authManager = mockk<AuthManager>(relaxed = true)
        val syncManager = mockk<SyncManager>(relaxed = true)
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doctor", clinicId = "clinic-A"))
        every { authManager.currentUid } returns "doc-1"
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs
        val realLedgerEngine = LedgerEngine(db, dagger.Lazy { syncManager }, authManager, mockk(relaxed = true))

        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = "PAT_1"))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_1", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED))

        realLedgerEngine.chargeForProcedure("PROC_1", "PAT_1", "VIS_1", 1000.0, 0.0, "doc_1", 0.0, null, 100L)
        realLedgerEngine.recordPayment("PAY_1", "PAT_1", "VIS_1", 1000.0, source = TransactionSource.CASH)

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val coordinator = TransactionCoordinator(
            db = db,
            authManager = authManager,
            sessionManager = sessionManager,
            ledgerEngine = realLedgerEngine
        ).apply {
            transactionRunner = { it() }
        }

        coordinator.cancelProceduresWithRefund(
            operationId = "OP_COMP_4",
            procedureIds = listOf("PROC_1"),
            patientId = "PAT_1",
            refundAmount = 0.0,
            reason = RefundReason.TREATMENT_CANCELLED,
            originalChargeAmount = 1000.0,
            retainedAmount = 100.0,
            cancelCompleted = true,
            reasonNote = "patient left",
            doctorId = "doc_1"
        )

        val auditLog = db.auditLogDao().getByIdOnce("OP_COMP_4_PROC_1")
        assertNotNull(auditLog)
        assertEquals("CANCELLED: patient left", auditLog?.newValue)
        db.close()
    }
}
