package com.aoclinic.coordination

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.coordination.TransactionCoordinator
import com.aoclinic.data.coordination.CoordinationResult
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.*
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.MembershipStatus
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SessionState
import com.aoclinic.system.UserProfile
import com.aoclinic.system.UserRole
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
class Step2RefundCancellationReactivationTest {

    private lateinit var db: AppDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private lateinit var ledgerEngine: LedgerEngine
    private lateinit var transactionCoordinator: TransactionCoordinator

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doctor", clinicId = "clinic-A"))
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs

        ledgerEngine = LedgerEngine(db, Lazy { syncManager }, authManager, sessionManager)
        transactionCoordinator = TransactionCoordinator(db, authManager, sessionManager, ledgerEngine).apply {
            transactionRunner = { it() }
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testScenarioA_OneProcedureCancellation() = runBlocking {
        val pat = "PAT_1"
        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = pat))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_A", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_B", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 26, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))

        ledgerEngine.chargeForProcedure("PROC_A", pat, "VIS_1", 1500.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.chargeForProcedure("PROC_B", pat, "VIS_1", 1500.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY_1", pat, "VIS_1", 3000.0, source = TransactionSource.CASH)

        val res = transactionCoordinator.cancelProceduresWithRefund(
            operationId = "OP_A",
            procedureIds = listOf("PROC_A"),
            patientId = pat,
            refundAmount = 2600.0,
            reason = RefundReason.TREATMENT_CANCELLED
        )

        assertTrue(res is CoordinationResult.Success)
        assertEquals(RecordStatus.CANCELLED, db.toothRecordDao().getByIdOnce("PROC_A")?.status)
        assertEquals(RecordStatus.ACTIVE, db.toothRecordDao().getByIdOnce("PROC_B")?.status)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)
        assertEquals(2600.0, finance.totalRefund, 0.01)
        assertEquals(400.0, finance.totalPaid, 0.01) // retained paid
    }

    @Test
    fun testScenarioB_MultipleProcedureCancellation() = runBlocking {
        val pat = "PAT_1"
        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = pat))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_A", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_B", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 26, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))

        ledgerEngine.chargeForProcedure("PROC_A", pat, "VIS_1", 1500.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.chargeForProcedure("PROC_B", pat, "VIS_1", 1500.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY_1", pat, "VIS_1", 3000.0, source = TransactionSource.CASH)

        val res = transactionCoordinator.cancelProceduresWithRefund(
            operationId = "OP_B",
            procedureIds = listOf("PROC_A", "PROC_B"),
            patientId = pat,
            refundAmount = 2600.0,
            reason = RefundReason.TREATMENT_CANCELLED
        )

        assertTrue(res is CoordinationResult.Success)
        assertEquals(RecordStatus.CANCELLED, db.toothRecordDao().getByIdOnce("PROC_A")?.status)
        assertEquals(RecordStatus.CANCELLED, db.toothRecordDao().getByIdOnce("PROC_B")?.status)
    }

    @Test
    fun testScenarioC_NoProcedureSelectedValidationFailure() = runBlocking {
        val pat = "PAT_1"
        val res = transactionCoordinator.cancelProceduresWithRefund(
            operationId = "OP_C",
            procedureIds = emptyList(),
            patientId = pat,
            refundAmount = 2600.0,
            reason = RefundReason.TREATMENT_CANCELLED
        )
        assertTrue(res is CoordinationResult.Error)
    }

    @Test
    fun testScenarioD_OtherReason() = runBlocking {
        val pat = "PAT_1"
        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = pat))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_A", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))

        val res = transactionCoordinator.cancelProceduresWithRefund(
            operationId = "OP_D",
            procedureIds = emptyList(),
            patientId = pat,
            refundAmount = 2600.0,
            reason = RefundReason.OTHER_REASON
        )
        assertTrue(res is CoordinationResult.Success)
        assertEquals(RecordStatus.ACTIVE, db.toothRecordDao().getByIdOnce("PROC_A")?.status)
    }

    @Test
    fun testScenarioE_RefundLargerThanSelectedProcedureValue() = runBlocking {
        val pat = "PAT_1"
        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = pat))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_A", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))
        ledgerEngine.chargeForProcedure("PROC_A", pat, "VIS_1", 1500.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY_1", pat, "VIS_1", 3000.0, source = TransactionSource.CASH)

        val res = transactionCoordinator.cancelProceduresWithRefund(
            operationId = "OP_E",
            procedureIds = listOf("PROC_A"),
            patientId = pat,
            refundAmount = 2600.0,
            reason = RefundReason.TREATMENT_CANCELLED
        )
        assertTrue(res is CoordinationResult.Success)
        assertEquals(RecordStatus.CANCELLED, db.toothRecordDao().getByIdOnce("PROC_A")?.status)
    }

    @Test
    fun testScenarioF_RetainedPaidProjection() = runBlocking {
        val pat = "PAT_1"
        ledgerEngine.chargeForProcedure("PROC_A", pat, "VIS_1", 3000.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY_1", pat, "VIS_1", 3000.0, source = TransactionSource.CASH)
        ledgerEngine.recordRefund("REF_1", pat, "VIS_1", 2600.0)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)
        assertEquals(400.0, finance.totalPaid, 0.01)
    }

    @Test
    fun testScenarioH_Reactivation() = runBlocking {
        val pat = "PAT_1"
        db.clinicalProcedureDao().upsert(ClinicalProcedureEntity("PROC_A", "VIS_1", 16, ProcedureType.FILLING, ProcedureLifecycle.CANCELLED, 0L, 0L))
        transactionCoordinator.reactivateProcedure("OP_H1", "PROC_A", "VIS_1", pat, 1500.0)

        assertEquals(ProcedureLifecycle.ACTIVE, db.clinicalProcedureDao().getByIdOnce("PROC_A")?.lifecycle)
    }

    @Test
    fun testScenarioI_WalletAndDebtInvariant() = runBlocking {
        val pat = "PAT_1"
        ledgerEngine.walletDeposit("W_1", pat, 500.0)
        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)
        assertTrue(finance.walletBalance == 0.0 || finance.debt == 0.0)
    }

    @Test
    fun testPartH_PostRestartPersistenceProjection() = runBlocking {
        val pat = "PAT_H"
        ledgerEngine.chargeForProcedure("PROC_1", pat, "VIS_1", 3000.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY_1", pat, "VIS_1", 3000.0, source = TransactionSource.CASH)
        ledgerEngine.recordRefund("REF_1", pat, "VIS_1", 2600.0)

        // Recreate / read projection from persisted ledger state
        val persistedEntries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val freshFinance = ledgerEngine.calculate(pat, persistedEntries)
        assertEquals(0.0, freshFinance.debt, 0.01)
        assertEquals(400.0, freshFinance.totalPaid, 0.01) // retained paid
    }

    @Test
    fun testPartI_CrashRegressionToothRecordResolution() = runBlocking {
        val pat = "PAT_I"
        val visitId = "VIS_I"
        val recId = "REC_I"
        db.visitDao().upsert(VisitEntity(id = visitId, clinicId = "clinic-A", patientId = pat))
        db.toothRecordDao().upsert(ToothRecordEntity(id = recId, visitId = visitId, clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))
        ledgerEngine.chargeForProcedure(recId, pat, visitId, 1500.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY_I", pat, visitId, 1500.0, source = TransactionSource.CASH)

        val res = transactionCoordinator.cancelProceduresWithRefund(
            operationId = "OP_I",
            procedureIds = listOf(recId),
            patientId = pat,
            refundAmount = 1000.0,
            reason = RefundReason.TREATMENT_CANCELLED
        )
        assertTrue(res is CoordinationResult.Success)
        assertEquals(RecordStatus.CANCELLED, db.toothRecordDao().getByIdOnce(recId)?.status)
        assertEquals(ProcedureLifecycle.CANCELLED, db.clinicalProcedureDao().getByIdOnce(recId)?.lifecycle)
        assertEquals(visitId, db.clinicalProcedureDao().getByIdOnce(recId)?.visitId)
    }

    @Test
    fun testPartJ_RollbackOnInvalidProcedure() = runBlocking {
        val pat = "PAT_J"
        val visitId = "VIS_J"
        val validRecId = "REC_VALID"
        db.visitDao().upsert(VisitEntity(id = visitId, clinicId = "clinic-A", patientId = pat))
        db.toothRecordDao().upsert(ToothRecordEntity(id = validRecId, visitId = visitId, clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))
        ledgerEngine.chargeForProcedure(validRecId, pat, visitId, 1500.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY_J", pat, visitId, 1500.0, source = TransactionSource.CASH)

        val res = transactionCoordinator.cancelProceduresWithRefund(
            operationId = "OP_J",
            procedureIds = listOf(validRecId, "INVALID_REC_ID"),
            patientId = pat,
            refundAmount = 1000.0,
            reason = RefundReason.TREATMENT_CANCELLED
        )
        assertTrue(res is CoordinationResult.Error)

        // Verify NO refund is persisted, NO cancellation, NO partial mutation
        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        assertFalse(entries.any { it.type == LedgerEntryType.REFUND })
        assertEquals(RecordStatus.ACTIVE, db.toothRecordDao().getByIdOnce(validRecId)?.status)
    }
}
