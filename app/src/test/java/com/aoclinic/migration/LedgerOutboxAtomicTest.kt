package com.aoclinic.migration

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkerParameters
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.system.*
import dagger.Lazy
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LedgerOutboxAtomicTest {

    private lateinit var db: AppDatabase
    private lateinit var ledgerEngine: LedgerEngine
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", clinicId = "clinic-A"))
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "doc-1",
                email = "doc@clinic.com",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                sessionState = SessionState.SESSION_READY
            )
        )
        ledgerEngine = LedgerEngine(db, Lazy { syncManager }, authManager, sessionManager)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testLedgerAndOutboxAtomicityAndRollback() = runBlocking {
        db.ledgerDao().upsert(
            LedgerEntry(
                id = "PAY_SEED",
                clinicId = "clinic-A",
                patientId = "PAT_1",
                type = LedgerEntryType.PAYMENT,
                amount = 500.0,
                source = TransactionSource.CASH
            )
        )
        ledgerEngine.recordRefund("REF_1", "PAT_1", null, 500.0, source = TransactionSource.CASH)
        var pending = db.pendingPushDao().getAll()
        assertEquals(1, pending.size)
        assertEquals("REF_REF_1", pending[0].id)

        ledgerEngine.walletDeposit("DEP_1", "PAT_1", 1000.0)
        pending = db.pendingPushDao().getAll()
        assertEquals(2, pending.size)

        ledgerEngine.updateSettlementEntry("REF_REF_1", 100.0, 50.0)
        ledgerEngine.reverseEntry("REF_REF_1")
        val reversedOutbox = db.pendingPushDao().getAll().find { it.id == "REV_REF_REF_1" }
        assertNotNull(reversedOutbox)

        ledgerEngine.reverseAllForPatient("PAT_1")
        assertTrue(db.pendingPushDao().getAll().isNotEmpty())
    }

    @Test
    fun testReverseAllForPatientTwoEntries() = runBlocking {
        val entry1 = LedgerEntry(
            id = "LEDGER_PAT2_1",
            clinicId = "clinic-A",
            patientId = "PAT_2",
            type = LedgerEntryType.CHARGE,
            amount = 100.0,
            version = 1,
            isDeleted = false
        )
        val entry2 = LedgerEntry(
            id = "LEDGER_PAT2_2",
            clinicId = "clinic-A",
            patientId = "PAT_2",
            type = LedgerEntryType.PAYMENT,
            amount = 100.0,
            version = 1,
            isDeleted = false
        )
        db.ledgerDao().upsert(entry1)
        db.ledgerDao().upsert(entry2)

        ledgerEngine.reverseAllForPatient("PAT_2")

        val reloaded1 = db.ledgerDao().getById("LEDGER_PAT2_1")
        val reloaded2 = db.ledgerDao().getById("LEDGER_PAT2_2")

        assertTrue(reloaded1!!.isDeleted)
        assertEquals(2, reloaded1.version)
        assertTrue(reloaded2!!.isDeleted)
        assertEquals(2, reloaded2.version)

        val outbox1 = db.pendingPushDao().getPendingPush("ledger_entries", "LEDGER_PAT2_1")
        val outbox2 = db.pendingPushDao().getPendingPush("ledger_entries", "LEDGER_PAT2_2")

        assertNotNull(outbox1)
        assertFalse("Ledger outbox row 1 must be isDelete = false", outbox1!!.isDelete)
        assertNotNull(outbox2)
        assertFalse("Ledger outbox row 2 must be isDelete = false", outbox2!!.isDelete)
    }

    @Test
    fun testReverseEntryAndProcedureChargeOutboxIsDeleteFalse() = runBlocking {
        val entry = LedgerEntry(
            id = "CHG_REV_1",
            clinicId = "clinic-A",
            patientId = "PAT_3",
            type = LedgerEntryType.CHARGE,
            amount = 150.0,
            version = 1
        )
        db.ledgerDao().upsert(entry)

        ledgerEngine.reverseEntry("CHG_REV_1")
        val revOutbox = db.pendingPushDao().getPendingPush("ledger_entries", "REV_CHG_REV_1")
        assertNotNull(revOutbox)
        assertFalse("REV_ entry outbox isDelete must be false", revOutbox!!.isDelete)

        ledgerEngine.reverseProcedureCharge("PROC_999", "PAT_3", "VIS_1", 200.0)
        val procOutbox = db.pendingPushDao().getPendingPush("ledger_entries", "REV_PROC_999")
        assertNotNull(procOutbox)
        assertFalse("Procedure reversal outbox isDelete must be false", procOutbox!!.isDelete)
    }

    @Test
    fun testSyncWorkerProcessDeletePushOldLedgerRowSoftDeletePushed() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val worker = SyncWorker(
            context = context,
            params = mockk<WorkerParameters>(relaxed = true),
            patientRepository = mockk(relaxed = true),
            clinicalRepository = mockk(relaxed = true),
            toothRecordRepo = mockk(relaxed = true),
            treatmentCaseRepo = mockk(relaxed = true),
            treatmentPlanRepo = mockk(relaxed = true),
            mediaRepo = mockk(relaxed = true),
            labOrderRepository = mockk(relaxed = true),
            appointmentRepository = mockk(relaxed = true),
            expenseRepository = mockk(relaxed = true),
            memoRepository = mockk(relaxed = true),
            priceListRepository = mockk(relaxed = true),
            pendingPushDao = db.pendingPushDao(),
            syncManager = syncManager,
            sessionManager = sessionManager,
            dbInstance = db
        )

        val softDeletedEntry = LedgerEntry(
            id = "OLD_L1",
            clinicId = "clinic-A",
            patientId = "PAT_4",
            type = LedgerEntryType.CHARGE,
            amount = 300.0,
            isDeleted = true
        )
        db.ledgerDao().upsert(softDeletedEntry)

        val oldPush = PendingPushEntity(
            id = "PUSH_L1",
            clinicId = "clinic-A",
            collection = "ledger_entries",
            documentId = "OLD_L1",
            dataJson = "",
            isDelete = true
        )
        db.pendingPushDao().insert(oldPush)

        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs
        coEvery { syncManager.pushToCloud(any(), any(), any(), any(), any()) } just Runs

        worker.processDeletePush(oldPush)

        coVerify(exactly = 1) { syncManager.pushLedgerEntry(softDeletedEntry, "clinic-A") }
        coVerify(exactly = 0) { syncManager.pushToCloud(any(), any(), any(), any(), true) }
        assertNull(db.pendingPushDao().getPendingPush("ledger_entries", "OLD_L1"))
    }

    @Test
    fun testSyncWorkerProcessDeletePushMissingLedgerRowRemovesOutbox() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val worker = SyncWorker(
            context = context,
            params = mockk<WorkerParameters>(relaxed = true),
            patientRepository = mockk(relaxed = true),
            clinicalRepository = mockk(relaxed = true),
            toothRecordRepo = mockk(relaxed = true),
            treatmentCaseRepo = mockk(relaxed = true),
            treatmentPlanRepo = mockk(relaxed = true),
            mediaRepo = mockk(relaxed = true),
            labOrderRepository = mockk(relaxed = true),
            appointmentRepository = mockk(relaxed = true),
            expenseRepository = mockk(relaxed = true),
            memoRepository = mockk(relaxed = true),
            priceListRepository = mockk(relaxed = true),
            pendingPushDao = db.pendingPushDao(),
            syncManager = syncManager,
            sessionManager = sessionManager,
            dbInstance = db
        )

        val missingPush = PendingPushEntity(
            id = "PUSH_MISSING_L2",
            clinicId = "clinic-A",
            collection = "ledger_entries",
            documentId = "MISSING_L2",
            dataJson = "",
            isDelete = true
        )
        db.pendingPushDao().insert(missingPush)

        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs
        coEvery { syncManager.pushToCloud(any(), any(), any(), any(), any()) } just Runs

        worker.processDeletePush(missingPush)

        coVerify(exactly = 0) { syncManager.pushLedgerEntry(any(), any()) }
        coVerify(exactly = 0) { syncManager.pushToCloud(any(), any(), any(), any(), true) }
        assertNull(db.pendingPushDao().getPendingPush("ledger_entries", "MISSING_L2"))
    }

    @Test
    fun testSyncWorkerProcessDeletePushOtherCollectionCallsPushToCloudDelete() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val worker = SyncWorker(
            context = context,
            params = mockk<WorkerParameters>(relaxed = true),
            patientRepository = mockk(relaxed = true),
            clinicalRepository = mockk(relaxed = true),
            toothRecordRepo = mockk(relaxed = true),
            treatmentCaseRepo = mockk(relaxed = true),
            treatmentPlanRepo = mockk(relaxed = true),
            mediaRepo = mockk(relaxed = true),
            labOrderRepository = mockk(relaxed = true),
            appointmentRepository = mockk(relaxed = true),
            expenseRepository = mockk(relaxed = true),
            memoRepository = mockk(relaxed = true),
            priceListRepository = mockk(relaxed = true),
            pendingPushDao = db.pendingPushDao(),
            syncManager = syncManager,
            sessionManager = sessionManager,
            dbInstance = db
        )

        val visitDeletePush = PendingPushEntity(
            id = "PUSH_VIS_1",
            clinicId = "clinic-A",
            collection = "visits",
            documentId = "VIS_DEL_1",
            dataJson = "",
            isDelete = true
        )
        db.pendingPushDao().insert(visitDeletePush)

        coEvery { syncManager.pushToCloud(any(), any(), any(), any(), any()) } just Runs

        worker.processDeletePush(visitDeletePush)

        coVerify(exactly = 1) { syncManager.pushToCloud("visits", "VIS_DEL_1", any(), "clinic-A", isDelete = true) }
        assertNull(db.pendingPushDao().getPendingPush("visits", "VIS_DEL_1"))
    }

    @Test
    fun testShouldRetryWorkOnlyForNonNetworkFailures() {
        assertFalse(SyncWorker.shouldRetryWork(false, false))
        assertFalse(SyncWorker.shouldRetryWork(false, true))
        assertTrue(SyncWorker.shouldRetryWork(true, false))
        assertTrue(SyncWorker.shouldRetryWork(true, true))
    }

    @Test
    fun testRecordRefundSameIdTwiceAddsOneRow() = runBlocking {
        db.ledgerDao().upsert(
            LedgerEntry(
                id = "PAY_R1",
                clinicId = "clinic-A",
                patientId = "PAT_R1",
                type = LedgerEntryType.PAYMENT,
                amount = 300.0,
                amountPiastres = 30000L,
                source = TransactionSource.CASH
            )
        )
        ledgerEngine.recordRefund("RF1", "PAT_R1", null, 100.0, source = TransactionSource.CASH)
        ledgerEngine.recordRefund("RF1", "PAT_R1", null, 100.0, source = TransactionSource.CASH)

        val ledgerRows = db.ledgerDao().forPatientOnce("clinic-A", "PAT_R1").filter { it.id == "REF_RF1" }
        assertEquals(1, ledgerRows.size)

        val outboxRows = db.pendingPushDao().getAll().filter { it.documentId == "REF_RF1" }
        assertEquals(1, outboxRows.size)
    }

    @Test
    fun testReverseProcedureChargeKeepsCallerPartialAmount() = runBlocking {
        db.ledgerDao().upsert(
            LedgerEntry(
                id = "CHG_PROC_A",
                clinicId = "clinic-A",
                patientId = "PAT_R2",
                type = LedgerEntryType.CHARGE,
                amount = 500.0,
                amountPiastres = 50000L
            )
        )
        ledgerEngine.reverseProcedureCharge("PROC_A", "PAT_R2", "VIS_1", 350.0)

        val rev = db.ledgerDao().getById("REV_PROC_A")
        assertNotNull(rev)
        assertEquals(-350.0, rev!!.amount, 0.001)
        assertEquals(-35000L, rev.amountPiastres)
        assertEquals(LedgerEntryType.CHARGE, rev.type)

        val outbox = db.pendingPushDao().getPendingPush("ledger_entries", "REV_PROC_A")
        assertNotNull(outbox)
        assertFalse(outbox!!.isDelete)
    }

    @Test
    fun testSummaryIgnoresWalletRefund() = runBlocking {
        val now = System.currentTimeMillis()
        db.ledgerDao().upsert(LedgerEntry(id = "PAY_SUM_1", clinicId = "clinic-A", patientId = "PAT_S1", type = LedgerEntryType.PAYMENT, amount = 500.0, amountPiastres = 50000L, source = TransactionSource.CASH, date = now))
        db.ledgerDao().upsert(LedgerEntry(id = "REF_SUM_W", clinicId = "clinic-A", patientId = "PAT_S1", type = LedgerEntryType.REFUND, amount = 200.0, amountPiastres = 20000L, source = TransactionSource.WALLET, date = now))
        db.ledgerDao().upsert(LedgerEntry(id = "REF_SUM_C", clinicId = "clinic-A", patientId = "PAT_S1", type = LedgerEntryType.REFUND, amount = 100.0, amountPiastres = 10000L, source = TransactionSource.CASH, date = now))

        val summary = ledgerEngine.getFinancialSummaryFlow(now - 10000L).first()
        assertEquals(400.0, summary.totalIncome, 0.001)
    }

    @Test
    fun testRecordRefundSameIdFullLimit() = runBlocking {
        db.ledgerDao().upsert(
            LedgerEntry(
                id = "PAY_R3",
                clinicId = "clinic-A",
                patientId = "PAT_R3",
                type = LedgerEntryType.PAYMENT,
                amount = 300.0,
                amountPiastres = 30000L,
                source = TransactionSource.CASH
            )
        )
        ledgerEngine.recordRefund("RF2", "PAT_R3", null, 300.0, source = TransactionSource.CASH)
        val firstRef = db.ledgerDao().getById("REF_RF2")
        assertNotNull(firstRef)
        val firstUpdatedAt = firstRef!!.updatedAt

        // Second call with same refundId should be idempotent and not throw
        ledgerEngine.recordRefund("RF2", "PAT_R3", null, 300.0, source = TransactionSource.CASH)

        val ledgerRows = db.ledgerDao().forPatientOnce("clinic-A", "PAT_R3").filter { it.id == "REF_RF2" }
        assertEquals(1, ledgerRows.size)
        assertEquals(300.0, ledgerRows[0].amount, 0.001)
        assertEquals(firstUpdatedAt, ledgerRows[0].updatedAt)

        val outboxRows = db.pendingPushDao().getAll().filter { it.documentId == "REF_RF2" }
        assertEquals(1, outboxRows.size)
    }
}
