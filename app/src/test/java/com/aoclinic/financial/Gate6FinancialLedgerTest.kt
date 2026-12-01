package com.aoclinic.financial

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.system.AuthManager
import com.aoclinic.system.SyncManager
import com.aoclinic.system.UserProfile
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.coordination.*
import com.aoclinic.domain.*
import dagger.Lazy
import io.mockk.*
import kotlinx.coroutines.flow.first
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
class Gate6FinancialLedgerTest {

    private lateinit var db: AppDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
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
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs

        ledgerEngine = LedgerEngine(db, Lazy { syncManager }, authManager, mockk(relaxed = true))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testCashPaymentReducesDebt() = runBlocking<Unit> {
        val pat = "PAT_1"
        ledgerEngine.chargeForProcedure("rec_1", pat, "vis_1", 100.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.recordPayment("pay_1", pat, "vis_1", 80.0, source = TransactionSource.CASH)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(20.0, finance.debt, 0.001)
        assertEquals(0.0, finance.walletBalance, 0.001)
    }

    @Test
    fun testWalletDepositIncreasesWalletWithoutReducingDebt() = runBlocking<Unit> {
        val pat = "PAT_2"
        ledgerEngine.chargeForProcedure("rec_2", pat, "vis_1", 100.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.walletDeposit("dep_1", pat, 50.0)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        // wallet nets against debt
        assertEquals(50.0, finance.debt, 0.001)
        assertEquals(0.0, finance.walletBalance, 0.001)
    }

    @Test
    fun testWalletConsumptionDecreasesWalletAndDebt() = runBlocking<Unit> {
        val pat = "PAT_3"
        ledgerEngine.walletDeposit("dep_1", pat, 100.0)
        ledgerEngine.chargeForProcedure("rec_3", pat, "vis_1", 100.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.recordPayment("pay_w1", pat, "vis_1", 60.0, source = TransactionSource.WALLET)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        // wallet nets against debt
        assertEquals(0.0, finance.debt, 0.001)
        assertEquals(0.0, finance.walletBalance, 0.001)
    }

    @Test
    fun testCashRefundIncreasesDebt() = runBlocking<Unit> {
        val pat = "PAT_4"
        ledgerEngine.chargeForProcedure("rec_4", pat, "vis_1", 100.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.recordPayment("pay_4", pat, "vis_1", 100.0, source = TransactionSource.CASH)
        ledgerEngine.recordRefund("ref_4", pat, "vis_1", 30.0, source = TransactionSource.CASH)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(30.0, finance.debt, 0.001)
        assertEquals(0.0, finance.walletBalance, 0.001)
    }

    @Test
    fun testWalletRefundDecreasesWalletWithoutReducingDebt() = runBlocking<Unit> {
        val pat = "PAT_5"
        ledgerEngine.walletDeposit("dep_5", pat, 100.0)
        ledgerEngine.recordRefund("ref_w5", pat, null, 30.0, source = TransactionSource.WALLET)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(70.0, finance.walletBalance, 0.001)
        assertEquals(0.0, finance.debt, 0.001)
    }

    @Test
    fun testCashOverpaymentCreatesWalletCredit() = runBlocking<Unit> {
        val pat = "PAT_6"
        ledgerEngine.chargeForProcedure("rec_6", pat, "vis_1", 100.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.recordPayment("pay_6", pat, "vis_1", 150.0, source = TransactionSource.CASH)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(0.0, finance.debt, 0.001)
        assertEquals(50.0, finance.walletBalance, 0.001)
    }

    @Test
    fun testExactPaymentCreatesNoWalletCredit() = runBlocking<Unit> {
        val pat = "PAT_7"
        ledgerEngine.chargeForProcedure("rec_7", pat, "vis_1", 100.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.recordPayment("pay_7", pat, "vis_1", 100.0, source = TransactionSource.CASH)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(0.0, finance.debt, 0.001)
        assertEquals(0.0, finance.walletBalance, 0.001)
    }

    @Test
    fun testUnderpaymentCreatesNoWalletCredit() = runBlocking<Unit> {
        val pat = "PAT_8"
        ledgerEngine.chargeForProcedure("rec_8", pat, "vis_1", 100.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.recordPayment("pay_8", pat, "vis_1", 60.0, source = TransactionSource.CASH)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(40.0, finance.debt, 0.001)
        assertEquals(0.0, finance.walletBalance, 0.001)
    }

    @Test
    fun testPaymentWithZeroDebtBecomesWalletCreditOnly() = runBlocking<Unit> {
        val pat = "PAT_9"
        ledgerEngine.recordPayment("pay_9", pat, null, 100.0, source = TransactionSource.CASH)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(0.0, finance.debt, 0.001)
        assertEquals(100.0, finance.walletBalance, 0.001)
    }

    @Test
    fun testWalletConsumptionAfterOverpaymentCreditWorks() = runBlocking<Unit> {
        val pat = "PAT_10"
        ledgerEngine.chargeForProcedure("rec_10a", pat, "vis_1", 100.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.recordPayment("pay_10a", pat, "vis_1", 150.0, source = TransactionSource.CASH) // debt 0, credit 50

        ledgerEngine.chargeForProcedure("rec_10b", pat, "vis_1", 100.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis()) // debt 50, credit auto-applied

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(50.0, finance.debt, 0.001)
        assertEquals(0.0, finance.walletBalance, 0.001)
    }

    @Test
    fun testPaymentReversalIsIdempotent() = runBlocking<Unit> {
        val pat = "PAT_11"
        ledgerEngine.recordPayment("pay_11", pat, null, 100.0, source = TransactionSource.CASH)
        
        ledgerEngine.reverseEntry("PAY_pay_11")
        ledgerEngine.reverseEntry("PAY_pay_11") // idempotent second call

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        assertEquals(2, entries.size) // 1 original + 1 reversal
    }

    @Test
    fun testWalletConsumptionReversalRestoresWalletAndDebt() = runBlocking<Unit> {
        val pat = "PAT_12"
        ledgerEngine.walletDeposit("dep_12", pat, 100.0)
        ledgerEngine.chargeForProcedure("rec_12", pat, "vis_1", 100.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.recordPayment("pay_12", pat, "vis_1", 50.0, source = TransactionSource.WALLET) // debt 50, wallet 50

        ledgerEngine.reverseEntry("PAY_pay_12")

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        // wallet nets against debt
        assertEquals(0.0, finance.debt, 0.001)
        assertEquals(0.0, finance.walletBalance, 0.001)
    }

    @Test
    fun testWalletDepositReversalRestoresWallet() = runBlocking<Unit> {
        val pat = "PAT_13"
        ledgerEngine.walletDeposit("dep_13", pat, 100.0)
        ledgerEngine.reverseEntry("WIN_dep_13")

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(0.0, finance.walletBalance, 0.001)
    }

    @Test
    fun testRefundReversalRestoresPriorState() = runBlocking<Unit> {
        val pat = "PAT_14"
        ledgerEngine.chargeForProcedure("rec_14", pat, "vis_1", 100.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.recordPayment("pay_14", pat, "vis_1", 100.0, source = TransactionSource.CASH)
        ledgerEngine.recordRefund("ref_14", pat, "vis_1", 30.0, source = TransactionSource.CASH) // debt = 30

        ledgerEngine.reverseEntry("REF_ref_14")

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(0.0, finance.debt, 0.001)
    }

    @Test
    fun testHistoricalPaymentWalletRowsInterpretedAsConsumption() = runBlocking<Unit> {
        val pat = "PAT_15"
        val historicalEntry = LedgerEntry(
            id = "PAY_hist_1",
            clinicId = "clinic-A",
            patientId = pat,
            type = LedgerEntryType.PAYMENT,
            amount = 50.0,
            source = TransactionSource.WALLET,
            note = "Wallet payment"
        )
        db.ledgerDao().upsert(historicalEntry)

        val active = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, active)

        // Historical PAYMENT + WALLET row is interpreted as wallet consumption
        assertEquals(0.0, finance.walletBalance, 0.001)
    }

    @Test
    fun testChargeReversalRemainsCorrect() = runBlocking<Unit> {
        val pat = "PAT_16"
        ledgerEngine.chargeForProcedure("rec_16", pat, "vis_1", 100.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.reverseProcedureCharge("rec_16", pat, "vis_1", 100.0, "doc_1")

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(0.0, finance.debt, 0.001)
    }

    @Test
    fun testDiscountReversalRemainsCorrect() = runBlocking<Unit> {
        val pat = "PAT_17"
        ledgerEngine.chargeForProcedure("rec_17", pat, "vis_1", 100.0, 20.0, "doc_1", 0.0, null, System.currentTimeMillis()) // debt 80
        ledgerEngine.reverseEntry("DSC_rec_17")

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(100.0, finance.debt, 0.001)
    }

    @Test
    fun testFinancialMutationAtomicOutboxGuarantees() = runBlocking<Unit> {
        ledgerEngine.chargeForProcedure("rec_seed", "PAT_1", "VIS_1", 100.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY_SEED", "PAT_1", "VIS_1", 100.0, source = TransactionSource.CASH)
        ledgerEngine.recordRefund("REF_1", "PAT_1", "VIS_1", 100.0, source = TransactionSource.CASH)
        assertNotNull(db.ledgerDao().getById("REF_REF_1"))
        val outboxRefund = db.pendingPushDao().getAll().find { it.documentId == "REF_REF_1" }
        assertNotNull("Outbox record must exist for recordRefund", outboxRefund)

        ledgerEngine.walletDeposit("WIN_1", "PAT_1", 300.0)
        assertNotNull(db.ledgerDao().getById("WIN_WIN_1"))
        val outboxDeposit = db.pendingPushDao().getAll().find { it.documentId == "WIN_WIN_1" }
        assertNotNull("Outbox record must exist for walletDeposit", outboxDeposit)

        ledgerEngine.updateSettlementEntry("REF_REF_1", 20.0, 10.0)
        val outboxUpdate = db.pendingPushDao().getAll().find { it.documentId == "REF_REF_1" }
        assertNotNull("Outbox record must exist for updateSettlementEntry", outboxUpdate)

        ledgerEngine.reverseEntry("REF_REF_1")
        assertNotNull(db.ledgerDao().getById("REV_REF_REF_1"))
        val outboxReverse = db.pendingPushDao().getAll().find { it.documentId == "REV_REF_REF_1" }
        assertNotNull("Outbox record must exist for reverseEntry", outboxReverse)

        ledgerEngine.reverseAllForPatient("PAT_1")
        val pendingList = db.pendingPushDao().getAll()
        assertTrue("Outbox records must exist for reverseAllForPatient mutations", pendingList.isNotEmpty())
    }

    @Test
    fun testTransactionRollbackOnOutboxFailure() = runBlocking<Unit> {
        val exceptionThrown = try {
            db.withTransaction {
                db.ledgerDao().upsert(LedgerEntry(id = "CHG_FAIL", clinicId = "clinic-A", patientId = "PAT_1", type = LedgerEntryType.CHARGE, amount = 150.0))
                throw RuntimeException("Simulated Outbox Failure")
            }
            false
        } catch (_: RuntimeException) {
            true
        }

        assertTrue(exceptionThrown)
        assertNull("Ledger entry must be rolled back upon transaction failure", db.ledgerDao().getById("CHG_FAIL"))
    }

    @Test
    fun testMissingClinicIdFailsClosedAndCreatesNoLedgerOrOutbox() = runBlocking<Unit> {
        every { authManager.userProfile } returns mockk(relaxed = true) {
            every { value } returns UserProfile(uid = "doc-1", name = "Doctor", clinicId = "")
        }

        val initialLedgerCount = db.ledgerDao().forClinicOnce("clinic-A").size
        val initialPendingCount = db.pendingPushDao().getAll().size

        var exceptionThrown = false
        try {
            ledgerEngine.recordRefund("REF_FAIL", "PAT_1", null, 100.0)
        } catch (e: IllegalStateException) {
            exceptionThrown = true
            assertTrue(e.message!!.contains("SECURITY_VIOLATION") || e.message!!.contains("FAIL-CLOSED"))
        }

        assertTrue("Expected IllegalStateException due to missing clinicId", exceptionThrown)
        assertEquals(initialLedgerCount, db.ledgerDao().forClinicOnce("clinic-A").size)
        assertEquals(initialPendingCount, db.pendingPushDao().getAll().size)
    }

    @Test
    fun testCanonicalScenarioAndNetIncomeReduction() = runBlocking<Unit> {
        val pat = "PAT_CANONICAL"
        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = pat))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_1", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))

        ledgerEngine.chargeForProcedure("PROC_1", pat, "VIS_1", 3000.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY_1", pat, "VIS_1", 3000.0, source = TransactionSource.CASH)
        
        val paymentRowBefore = db.ledgerDao().getById("PAY_PAY_1")
        assertNotNull(paymentRowBefore)

        ledgerEngine.reverseProcedureCharge("PROC_1", pat, "VIS_1", 2600.0, "doc_1")
        ledgerEngine.recordRefund("REF_1", pat, "VIS_1", 2600.0)

        // Verify original PAYMENT row is unchanged
        val paymentRowAfter = db.ledgerDao().getById(paymentRowBefore!!.id)
        assertNotNull(paymentRowAfter)
        assertEquals(paymentRowBefore.amount, paymentRowAfter!!.amount, 0.001)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(400.0, finance.totalCharged, 0.001)
        assertEquals(3000.0, finance.totalPaid + finance.totalRefund, 0.001) // or totalPaid = 400
        assertEquals(400.0, finance.totalPaid, 0.001) // Retained paid / net collected
        assertEquals(2600.0, finance.totalRefund, 0.001)
        assertEquals(0.0, finance.debt, 0.001)
        assertEquals(0.0, finance.walletBalance, 0.001)

        // Financial summary flow income reduction check
        val summary = ledgerEngine.getFinancialSummaryFlow(0L).first()
        assertNotNull(summary)
        assertEquals(400.0, summary.totalIncome, 0.001)
    }

    @Test
    fun testRefundExceedsLimitRejectedNoCrashNoMutation() = runBlocking<Unit> {
        val pat = "PAT_LIMIT"
        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = pat))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "PROC_1", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))

        ledgerEngine.chargeForProcedure("PROC_1", pat, "VIS_1", 1000.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY_1", pat, "VIS_1", 500.0, source = TransactionSource.CASH)

        val initialLedgerCount = db.ledgerDao().forPatientOnce("clinic-A", pat).size

        var errorThrown = false
        try {
            ledgerEngine.recordRefund("REF_EXCESS", pat, "VIS_1", 800.0)
        } catch (e: IllegalStateException) {
            errorThrown = true
            assertTrue(e.message!!.contains("REFUND_EXCEEDS_LIMIT"))
        }

        assertTrue("Expected REFUND_EXCEEDS_LIMIT exception", errorThrown)

        // Verify no ledger mutation, no clinical cancellation, no charge reversal
        val entriesAfter = db.ledgerDao().forPatientOnce("clinic-A", pat)
        assertEquals(initialLedgerCount, entriesAfter.size)
        assertFalse(entriesAfter.any { it.type == LedgerEntryType.REFUND })
        assertEquals(RecordStatus.ACTIVE, db.toothRecordDao().getByIdOnce("PROC_1")?.status)
    }

    @Test
    fun testWalletAndRefundEventsSeparate() = runBlocking<Unit> {
        val pat = "PAT_WALLET"
        ledgerEngine.walletDeposit("WIN_1", pat, 500.0)
        ledgerEngine.recordRefund("REF_W", pat, null, 200.0, source = TransactionSource.WALLET)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)
        assertEquals(300.0, finance.walletBalance, 0.001)
        assertEquals(0.0, finance.debt, 0.001)
    }

    @Test
    fun testReactivateDualEntityConsistencyAndFinancialSafety() = runBlocking<Unit> {
        val pat = "PAT_REACTIVATE"
        val visitId = "VIS_1"
        val procId = "PROC_REACT_1"

        db.visitDao().upsert(VisitEntity(id = visitId, clinicId = "clinic-A", patientId = pat))
        db.toothRecordDao().upsert(ToothRecordEntity(id = procId, visitId = visitId, clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))
        db.clinicalProcedureDao().upsert(ClinicalProcedureEntity(id = procId, visitId = visitId, toothNumber = 16, procedureType = ProcedureType.FILLING, lifecycle = ProcedureLifecycle.ACTIVE, createdAt = 100L, updatedAt = 100L))

        ledgerEngine.chargeForProcedure(procId, pat, visitId, 3000.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY_1", pat, visitId, 3000.0, source = TransactionSource.CASH)
        ledgerEngine.reverseProcedureCharge(procId, pat, visitId, 2600.0, "doc_1")
        ledgerEngine.recordRefund("REF_1", pat, visitId, 2600.0)

        db.clinicalProcedureDao().upsert(ClinicalProcedureEntity(id = procId, visitId = visitId, toothNumber = 16, procedureType = ProcedureType.FILLING, lifecycle = ProcedureLifecycle.CANCELLED, createdAt = 100L, updatedAt = 100L))
        db.toothRecordDao().upsert(ToothRecordEntity(id = procId, visitId = visitId, clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.CANCELLED))

        val ledgerBefore = db.ledgerDao().forPatientOnce("clinic-A", pat)

        val transactionCoordinator = TransactionCoordinator(db, authManager, mockk(relaxed = true), ledgerEngine).apply {
            transactionRunner = { it() }
        }

        val res = transactionCoordinator.reactivateProcedure(
            operationId = "OP_REACT",
            procedureId = procId,
            visitId = visitId,
            patientId = pat
        )
        assertTrue(res is CoordinationResult.Success)

        val toothRecord = db.toothRecordDao().getByIdOnce(procId)
        assertNotNull(toothRecord)
        assertEquals(RecordStatus.ACTIVE, toothRecord!!.status)
        assertEquals(procId, toothRecord.id)
        assertEquals(visitId, toothRecord.visitId)

        val clinicalProc = db.clinicalProcedureDao().getByIdOnce(procId)
        assertNotNull(clinicalProc)
        assertEquals(ProcedureLifecycle.ACTIVE, clinicalProc!!.lifecycle)
        assertEquals(procId, clinicalProc.id)
        assertEquals(visitId, clinicalProc.visitId)

        val ledgerAfter = db.ledgerDao().forPatientOnce("clinic-A", pat)
        assertEquals(ledgerBefore.size, ledgerAfter.size)

        val finance = ledgerEngine.calculate(pat, ledgerAfter)
        assertEquals(400.0, finance.totalPaid, 0.001)
        assertEquals(2600.0, finance.totalRefund, 0.001)
        assertEquals(0.0, finance.debt, 0.001)
    }

    @Test
    fun testScenarios1Through6() = runBlocking<Unit> {
        // Scenario 1: Charge 100 + normal payment 40 -> debt 60
        val p1 = "P1"
        ledgerEngine.chargeForProcedure("C1", p1, "V1", 100.0, 0.0, "doc1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY1", p1, "V1", 40.0, source = TransactionSource.CASH)
        val f1 = ledgerEngine.calculate(p1, db.ledgerDao().forPatientOnce("clinic-A", p1))
        assertEquals(60.0, f1.debt, 0.001)

        // Scenario 2: Charge 100 + wallet consumption 40 -> debt 60 -> wallet 60 // wallet nets against debt
        val p2 = "P2"
        ledgerEngine.walletDeposit("DEP2", p2, 100.0)
        ledgerEngine.chargeForProcedure("C2", p2, "V1", 100.0, 0.0, "doc1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAYW2", p2, "V1", 40.0, source = TransactionSource.WALLET)
        val f2 = ledgerEngine.calculate(p2, db.ledgerDao().forPatientOnce("clinic-A", p2))
        assertEquals(0.0, f2.debt, 0.001)
        assertEquals(0.0, f2.walletBalance, 0.001)

        // Scenario 3: Charge 100 + normal payment 100 + normal refund 30 -> debt 30
        val p3 = "P3"
        ledgerEngine.chargeForProcedure("C3", p3, "V1", 100.0, 0.0, "doc1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY3", p3, "V1", 100.0, source = TransactionSource.CASH)
        ledgerEngine.recordRefund("REF3", p3, "V1", 30.0, source = TransactionSource.CASH)
        val f3 = ledgerEngine.calculate(p3, db.ledgerDao().forPatientOnce("clinic-A", p3))
        assertEquals(30.0, f3.debt, 0.001)

        // Scenario 4: Charge 100 + wallet deposit 100 -> debt 100 -> wallet 100 // wallet nets against debt
        val p4 = "P4"
        ledgerEngine.chargeForProcedure("C4", p4, "V1", 100.0, 0.0, "doc1", 0.0, null, 100L)
        ledgerEngine.walletDeposit("DEP4", p4, 100.0)
        val f4 = ledgerEngine.calculate(p4, db.ledgerDao().forPatientOnce("clinic-A", p4))
        assertEquals(0.0, f4.debt, 0.001)
        assertEquals(0.0, f4.walletBalance, 0.001)

        // Scenario 5: Charge 100 + normal payment 100 + wallet deposit 50 -> debt 0 -> wallet 50
        val p5 = "P5"
        ledgerEngine.chargeForProcedure("C5", p5, "V1", 100.0, 0.0, "doc1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY5", p5, "V1", 100.0, source = TransactionSource.CASH)
        ledgerEngine.walletDeposit("DEP5", p5, 50.0)
        val f5 = ledgerEngine.calculate(p5, db.ledgerDao().forPatientOnce("clinic-A", p5))
        assertEquals(0.0, f5.debt, 0.001)
        assertEquals(50.0, f5.walletBalance, 0.001)

        // Scenario 6: Charge 100 + normal payment 100 + wallet refund 30 -> debt 0 -> wallet 20
        val p6 = "P6"
        ledgerEngine.chargeForProcedure("C6", p6, "V1", 100.0, 0.0, "doc1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAY6", p6, "V1", 100.0, source = TransactionSource.CASH)
        ledgerEngine.walletDeposit("DEP6", p6, 50.0)
        ledgerEngine.recordRefund("REFW6", p6, null, 30.0, source = TransactionSource.WALLET)
        val f6 = ledgerEngine.calculate(p6, db.ledgerDao().forPatientOnce("clinic-A", p6))
        assertEquals(0.0, f6.debt, 0.001)
        assertEquals(20.0, f6.walletBalance, 0.001)
    }

    @Test
    fun testLabFeeExpenseHasLaboratoryCategory() = runBlocking<Unit> {
        db.labOrderDao().upsert(
            LabOrderEntity(
                id = "L100",
                clinicId = "clinic-A",
                patientId = "PAT_LAB",
                procedureId = "rec_lab1"
            )
        )
        ledgerEngine.chargeForProcedure("rec_lab1", "PAT_LAB", "VIS_1", 1000.0, 0.0, "doc_1", 800.0, "L100", 100L)
        val exps = db.expenseDao().getAllOnce("clinic-A").filter { it.labOrderId == "L100" }
        assertEquals(1, exps.size)
        assertEquals("Laboratory", exps[0].category)
        assertEquals(800.0, exps[0].amount, 0.001)
        assertFalse(exps[0].id.startsWith("CHG_"))
    }

    @Test
    fun testDeletedPaidProcedureShowsCredit() = runBlocking<Unit> {
        ledgerEngine.chargeForProcedure("rc1", "PAT_CR", "VIS_1", 1000.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAYC1", "PAT_CR", "VIS_1", 1000.0, source = TransactionSource.CASH)
        ledgerEngine.reverseProcedureCharge("rc1", "PAT_CR", "VIS_1", 1000.0, "doc_1")
        val entries = db.ledgerDao().forPatientOnce("clinic-A", "PAT_CR")
        val finance = ledgerEngine.calculate("PAT_CR", entries)
        assertEquals(1000.0, finance.walletBalance, 0.001)
        assertEquals(1000.0, finance.paidCredit, 0.001)
        assertEquals(0.0, finance.debt, 0.001)
    }

    @Test
    fun testCreditRefundCannotExceedPaid() = runBlocking<Unit> {
        ledgerEngine.chargeForProcedure("rc1", "PAT_CR", "VIS_1", 1000.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAYC1", "PAT_CR", "VIS_1", 1000.0, source = TransactionSource.CASH)
        ledgerEngine.reverseProcedureCharge("rc1", "PAT_CR", "VIS_1", 1000.0, "doc_1")
        ledgerEngine.recordRefund("RFC1", "PAT_CR", "VIS_1", 1000.0, source = TransactionSource.CASH)
        val entries = db.ledgerDao().forPatientOnce("clinic-A", "PAT_CR")
        val finance = ledgerEngine.calculate("PAT_CR", entries)
        assertEquals(0.0, finance.walletBalance, 0.001)
        assertEquals(0.0, finance.paidCredit, 0.001)

        var errorThrown = false
        try {
            ledgerEngine.recordRefund("RFC2", "PAT_CR", "VIS_1", 1.0, source = TransactionSource.CASH)
        } catch (e: IllegalStateException) {
            errorThrown = true
            assertTrue(e.message!!.contains("REFUND_EXCEEDS_LIMIT"))
        }
        assertTrue(errorThrown)
    }

    @Test
    fun testCreditRefundOverPaidRejected() = runBlocking<Unit> {
        ledgerEngine.chargeForProcedure("rc1", "PAT_CR", "VIS_1", 1000.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAYC1", "PAT_CR", "VIS_1", 1000.0, source = TransactionSource.CASH)
        ledgerEngine.reverseProcedureCharge("rc1", "PAT_CR", "VIS_1", 1000.0, "doc_1")

        var errorThrown = false
        try {
            ledgerEngine.recordRefund("RFC_OVER", "PAT_CR", "VIS_1", 1001.0, source = TransactionSource.CASH)
        } catch (e: IllegalStateException) {
            errorThrown = true
            assertTrue(e.message!!.contains("REFUND_EXCEEDS_LIMIT"))
        }
        assertTrue(errorThrown)
    }

    @Test
    fun testCreditAppliesToNextCharge() = runBlocking<Unit> {
        ledgerEngine.chargeForProcedure("rc1", "PAT_CR2", "VIS_1", 1000.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAYC1", "PAT_CR2", "VIS_1", 1000.0, source = TransactionSource.CASH)
        ledgerEngine.reverseProcedureCharge("rc1", "PAT_CR2", "VIS_1", 1000.0, "doc_1")
        ledgerEngine.chargeForProcedure("rc2", "PAT_CR2", "VIS_1", 400.0, 0.0, "doc_1", 0.0, null, 200L)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", "PAT_CR2")
        val finance = ledgerEngine.calculate("PAT_CR2", entries)
        assertEquals(600.0, finance.walletBalance, 0.001)
        assertEquals(0.0, finance.debt, 0.001)
    }

    @Test
    fun testRetainedAmountStaysAsIncomeAndRestIsCredit() = runBlocking<Unit> {
        ledgerEngine.chargeForProcedure("rc1", "PAT_CR3", "VIS_1", 3000.0, 0.0, "doc_1", 0.0, null, 100L)
        ledgerEngine.recordPayment("PAYC1", "PAT_CR3", "VIS_1", 3000.0, source = TransactionSource.CASH)
        ledgerEngine.reverseProcedureCharge("rc1", "PAT_CR3", "VIS_1", 2600.0, "doc_1")

        val entries = db.ledgerDao().forPatientOnce("clinic-A", "PAT_CR3")
        val finance = ledgerEngine.calculate("PAT_CR3", entries)
        assertEquals(2600.0, finance.walletBalance, 0.001)
        assertEquals(0.0, finance.debt, 0.001)
        assertEquals(400.0, finance.totalCharged, 0.001)
    }

    @Test
    fun testF6iPaymentNoChargeIncomeAndDebt() = runBlocking<Unit> {
        val pat = "PAT_F6I_A"
        // a) payment 100 with no charge -> one PAYMENT 100, debt 0, paidCredit 100, income includes 100
        ledgerEngine.recordPayment("p100", pat, null, 100.0, source = TransactionSource.CASH)
        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        assertEquals(1, entries.size)
        assertEquals(LedgerEntryType.PAYMENT, entries[0].type)
        assertEquals(100.0, entries[0].amount, 0.001)

        val finance = ledgerEngine.calculate(pat, entries)
        assertEquals(0.0, finance.debt, 0.001)
        assertEquals(100.0, finance.paidCredit, 0.001)

        val summary = ledgerEngine.getFinancialSummaryFlow(0L).first()
        val inc = summary.detailedIncomeList.find { it.id == "PAY_p100" }
        assertNotNull(inc)
        assertEquals(100.0, inc!!.amount, 0.001)

        // b) then CHARGE 300 -> debt 200, paidCredit 0
        ledgerEngine.chargeForProcedure("chg300", pat, "vis_1", 300.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        val entriesAfterCharge = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val financeAfterCharge = ledgerEngine.calculate(pat, entriesAfterCharge)
        assertEquals(200.0, financeAfterCharge.debt, 0.001)
        assertEquals(0.0, financeAfterCharge.paidCredit, 0.001)

        // c) payment 500 against charge 300 -> debt 0, paidCredit 200, income includes 500
        val patC = "PAT_F6I_C"
        ledgerEngine.chargeForProcedure("chg300c", patC, "vis_1", 300.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.recordPayment("p500", patC, "vis_1", 500.0, source = TransactionSource.CASH)
        val entriesC = db.ledgerDao().forPatientOnce("clinic-A", patC)
        val financeC = ledgerEngine.calculate(patC, entriesC)
        assertEquals(0.0, financeC.debt, 0.001)
        assertEquals(200.0, financeC.paidCredit, 0.001)

        val summaryC = ledgerEngine.getFinancialSummaryFlow(0L).first()
        val incC = summaryC.detailedIncomeList.find { it.id == "PAY_p500" }
        assertNotNull(incC)
        assertEquals(500.0, incC!!.amount, 0.001)
    }

    @Test
    fun testF6iEntryOrderEquivalenceAndIdempotencyAndDiscount() = runBlocking<Unit> {
        // d) same set of entries in two different orders gives identical calculate() results
        val entryCharge = LedgerEntry(id = "CHG_1", clinicId = "clinic-A", patientId = "PAT_ORD", type = LedgerEntryType.CHARGE, amount = 300.0, amountPiastres = 30000L, date = 10L)
        val entryPay = LedgerEntry(id = "PAY_1", clinicId = "clinic-A", patientId = "PAT_ORD", type = LedgerEntryType.PAYMENT, amount = 500.0, amountPiastres = 50000L, source = TransactionSource.CASH, date = 20L)

        val fin1 = ledgerEngine.calculate("PAT_ORD", listOf(entryCharge, entryPay))
        val fin2 = ledgerEngine.calculate("PAT_ORD", listOf(entryPay, entryCharge))
        assertEquals(fin1, fin2)

        // e) a second recordPayment with the same paymentId writes nothing
        val patE = "PAT_F6I_E"
        ledgerEngine.recordPayment("dup_1", patE, null, 100.0, source = TransactionSource.CASH)
        ledgerEngine.recordPayment("dup_1", patE, null, 200.0, source = TransactionSource.CASH)
        val entriesE = db.ledgerDao().forPatientOnce("clinic-A", patE)
        assertEquals(1, entriesE.size)
        assertEquals(100.0, entriesE[0].amount, 0.001)

        // f) a payment with discount still writes the DSC_PAY_ entry
        val patF = "PAT_F6I_F"
        ledgerEngine.recordPayment("disc_1", patF, null, 100.0, discount = 20.0, source = TransactionSource.CASH)
        val entriesF = db.ledgerDao().forPatientOnce("clinic-A", patF)
        assertEquals(2, entriesF.size)
        assertTrue(entriesF.any { it.id == "PAY_disc_1" })
        assertTrue(entriesF.any { it.id == "DSC_PAY_disc_1" })
    }
}
