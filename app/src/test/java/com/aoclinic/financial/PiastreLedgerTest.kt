package com.aoclinic.financial

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.system.AuthManager
import com.aoclinic.system.SyncManager
import com.aoclinic.system.UserProfile
import com.aoclinic.data.repo.LedgerEngine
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
class PiastreLedgerTest {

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
    fun testChargeAndDiscountPiastres() = runBlocking<Unit> {
        val pat = "PAT_1"
        ledgerEngine.chargeForProcedure("rec_1", pat, "vis_1", 100.10, 0.20, "doc_1", 0.0, null, System.currentTimeMillis())

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val chg = entries.find { it.type == LedgerEntryType.CHARGE }
        val dsc = entries.find { it.type == LedgerEntryType.DISCOUNT }

        assertNotNull(chg)
        assertEquals(10010L, chg!!.amountPiastres)
        assertNotNull(dsc)
        assertEquals(20L, dsc!!.amountPiastres)

        val finance = ledgerEngine.calculate(pat, entries)
        assertEquals(100.1, finance.totalCharged, 0.001)
        assertEquals(0.2, finance.totalDiscount, 0.001)
    }

    @Test
    fun testTwoPaymentsPiastres() = runBlocking<Unit> {
        val pat = "PAT_2"
        ledgerEngine.chargeForProcedure("rec_2", pat, "vis_1", 1.00, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.recordPayment("pay_1", pat, "vis_1", 0.10, source = TransactionSource.CASH)
        ledgerEngine.recordPayment("pay_2", pat, "vis_1", 0.20, source = TransactionSource.CASH)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val p1 = entries.find { it.id == "PAY_pay_1" }
        val p2 = entries.find { it.id == "PAY_pay_2" }
        assertNotNull(p1)
        assertNotNull(p2)
        assertEquals(10L, p1!!.amountPiastres)
        assertEquals(20L, p2!!.amountPiastres)

        val finance = ledgerEngine.calculate(pat, entries)
        assertEquals(0.30, finance.totalPaid, 0.0)
    }

    @Test
    fun testLegacyRowPiastres() = runBlocking<Unit> {
        val pat = "PAT_3"
        val legacyEntry = LedgerEntry(
            id = "CHG_LEGACY",
            clinicId = "clinic-A",
            patientId = pat,
            type = LedgerEntryType.CHARGE,
            amount = 50.0,
            amountPiastres = 0L,
            date = System.currentTimeMillis()
        )
        db.ledgerDao().upsert(legacyEntry)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)
        assertEquals(50.0, finance.debt, 0.001)
    }

    @Test
    fun testLabFeePiastres() = runBlocking<Unit> {
        val pat = "PAT_4"
        db.labOrderDao().upsert(
            LabOrderEntity(
                id = "L100",
                clinicId = "clinic-A",
                patientId = pat,
                procedureId = "rec_lab1"
            )
        )
        ledgerEngine.chargeForProcedure("rec_lab1", pat, "vis_1", 100.0, 0.0, "doc_1", 12.34, "L100", System.currentTimeMillis())

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val chg = entries.find { it.type == LedgerEntryType.CHARGE }
        assertNotNull(chg)
        assertEquals(1234L, chg!!.labFeePiastres)

        val exps = db.expenseDao().getAllOnce("clinic-A").filter { it.labOrderId == "L100" }
        assertEquals(1, exps.size)
        assertEquals(1234L, exps[0].amountPiastres)
    }

    @Test
    fun testWalletDepositPiastres() = runBlocking<Unit> {
        val pat = "PAT_5"
        ledgerEngine.walletDeposit("dep_1", pat, 0.05)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val win = entries.find { it.type == LedgerEntryType.WALLET_IN }
        assertNotNull(win)
        assertEquals(5L, win!!.amountPiastres)
    }

    @Test
    fun testReverseEntryPiastres() = runBlocking<Unit> {
        val pat = "PAT_6"
        ledgerEngine.chargeForProcedure("rec_6", pat, "vis_1", 10.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val chg = entries.find { it.type == LedgerEntryType.CHARGE }!!

        ledgerEngine.reverseEntry(chg.id)

        val allEntries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val reversals = allEntries.filter { it.type == LedgerEntryType.CHARGE && it.amount < 0 }
        assertEquals(1, reversals.size)
        assertEquals(-1000L, reversals.single().amountPiastres)
    }

    @Test
    fun testChargeOnePiastre() = runBlocking<Unit> {
        val pat = "PAT_ONE_PIASTRE"
        ledgerEngine.chargeForProcedure("rec_one", pat, "vis_1", 0.01, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val chg = entries.find { it.type == LedgerEntryType.CHARGE }
        assertNotNull(chg)
        assertEquals(1L, chg!!.amountPiastres)

        val finance = ledgerEngine.calculate(pat, entries)
        assertEquals(0.01, finance.debt, 0.001)
    }

    @Test
    fun testZeroPaymentCreatesNoEntry() = runBlocking<Unit> {
        val pat = "PAT_ZERO_PAY"
        ledgerEngine.recordPayment("pay_zero", pat, "vis_1", 0.0, source = TransactionSource.CASH)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        assertTrue(entries.isEmpty())
    }

    @Test
    fun testRefundLimit() = runBlocking<Unit> {
        val pat = "PAT_REFUND_LIMIT"
        ledgerEngine.chargeForProcedure("rec_ref", pat, "vis_1", 50.00, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.recordPayment("pay_ref", pat, "vis_1", 50.00, source = TransactionSource.CASH)

        var thrown = false
        try {
            ledgerEngine.recordRefund("ref_1", pat, "vis_1", 50.01, source = TransactionSource.CASH)
        } catch (e: IllegalStateException) {
            thrown = true
        }
        assertTrue(thrown)

        ledgerEngine.recordRefund("ref_2", pat, "vis_1", 50.00, source = TransactionSource.CASH)
        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val ref = entries.find { it.id == "REF_ref_2" }
        assertNotNull(ref)
        assertEquals(5000L, ref!!.amountPiastres)
    }
}
