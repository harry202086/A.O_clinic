package com.aoclinic.coordination

import com.aoclinic.data.db.*
import com.aoclinic.data.coordination.TransactionCoordinator
import com.aoclinic.data.coordination.CoordinationResult
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.ProcedureLifecycle
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.MembershipStatus
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SessionState
import com.aoclinic.system.UserProfile
import com.aoclinic.system.UserRole
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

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
}
