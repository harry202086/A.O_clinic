package com.aoclinic.financial

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.*
import com.aoclinic.system.AuthManager
import com.aoclinic.system.SyncManager
import com.aoclinic.system.UserProfile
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class SettlementMathTest {

    @Test
    fun testNetCollectionsZeroMinusRefund() {
        assertEquals(-170.0, SettlementMath.netCollections(0.0, 170.0), 0.001)
    }

    @Test
    fun testNetCollectionsThousandMinusRefund() {
        assertEquals(830.0, SettlementMath.netCollections(1000.0, 170.0), 0.001)
    }

    @Test
    fun testNetCollectionsFiveHundredMinusZero() {
        assertEquals(500.0, SettlementMath.netCollections(500.0, 0.0), 0.001)
    }

    @Test
    fun testNetCollectionsZeroMinusZero() {
        assertEquals(0.0, SettlementMath.netCollections(0.0, 0.0), 0.001)
    }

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

        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doctor", clinicId = "clinic-A"))
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs

        ledgerEngine = LedgerEngine(db, Lazy { syncManager }, authManager, mockk(relaxed = true))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testGetFinancialSummaryFlowNetCollectionsTodayOnly() = runBlocking<Unit> {
        val today = System.currentTimeMillis()
        val yesterday = today - 86400000L

        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = "PAT_SET"))
        db.toothRecordDao().upsert(ToothRecordEntity(id = "rec_set", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE))

        ledgerEngine.chargeForProcedure("rec_set", "PAT_SET", "VIS_1", 170.0, 0.0, "doc_1", 0.0, null, yesterday)
        ledgerEngine.recordPayment("pay_set", "PAT_SET", "VIS_1", 170.0, source = TransactionSource.CASH)

        // Update payment entry date to yesterday
        val payEntry = db.ledgerDao().getById("PAY_pay_set")
        if (payEntry != null) {
            db.ledgerDao().upsert(payEntry.copy(date = yesterday))
        }

        // Cancel and record refund today
        ledgerEngine.reverseProcedureCharge("rec_set", "PAT_SET", "VIS_1", 170.0, "doc_1")
        ledgerEngine.recordRefund("ref_set", "PAT_SET", "VIS_1", 170.0, source = TransactionSource.CASH)

        // Query getFinancialSummaryFlow for today
        val summary = ledgerEngine.getFinancialSummaryFlow(today - 3600000L).first()
        assertEquals(-170.0, summary.totalIncome, 0.001)
    }
}
