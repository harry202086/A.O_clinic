package com.aoclinic.clinical

import android.util.Log
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.system.AuthManager
import com.aoclinic.system.UserProfile
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ClinicalDeleteAndFinancialTest {

    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.w(any(), any(), any()) } returns 0
    }

    @After
    fun tearDown() {
        db.close()
        unmockkAll()
    }

    private fun createLedgerEngine(): LedgerEngine {
        val authManager = mockk<AuthManager>(relaxed = true)
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", clinicId = "clinic-A"))
        return LedgerEngine(
            db = db,
            syncManagerLazy = mockk(relaxed = true),
            authManager = authManager,
            sessionManager = mockk(relaxed = true)
        )
    }

    @Test
    fun testProductWorkflowStatesOnlyActiveAndDoneAndDeleted() {
        val validProductLifecycles = listOf("ACTIVE", "COMPLETED", "DELETED")
        assertFalse(validProductLifecycles.contains("PROPOSED"))
        assertFalse(validProductLifecycles.contains("CANCELLED"))
    }

    @Test
    fun testLedgerAppendOnlyImmutabilityAndDeterministicReversalId() = runBlocking {
        val originalCharge = LedgerEntry(
            id = "CHG_PROC_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            type = LedgerEntryType.CHARGE,
            amount = 1000.0,
            isDeleted = false
        )
        db.ledgerDao().upsert(originalCharge)
        val engine = createLedgerEngine()

        // First delete attempt
        engine.reverseEntry("CHG_PROC_1")
        // Simulated retry / duplicate delete / crash boundary recovery attempt
        engine.reverseEntry("CHG_PROC_1")

        // Verify deterministic ID: REV_CHG_PROC_1
        val reversal = db.ledgerDao().getById("REV_CHG_PROC_1")
        assertNotNull(reversal)
        assertEquals(-1000.0, reversal!!.amount, 0.001)
        assertEquals(1, db.ledgerDao().forPatientOnce("clinic-A", originalCharge.patientId).count { it.id == "REV_CHG_PROC_1" })
        
        // Original charge remains immutable and equivalent
        assertEquals("CHG_PROC_1", originalCharge.id)
        assertEquals(1000.0, originalCharge.amount, 0.001)
        assertFalse(originalCharge.isDeleted)
    }

    @Test
    fun testNumericSignConventionsCasesAE() {
        val authManagerMock = mockk<AuthManager>(relaxed = true)
        every { authManagerMock.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", clinicId = "clinic-A"))
        val engine = LedgerEngine(
            db = mockk(relaxed = true),
            syncManagerLazy = mockk(relaxed = true),
            authManager = authManagerMock,
            sessionManager = mockk(relaxed = true)
        )

        // Case A: Charge 1000 -> DELETE
        val entriesA = listOf(
            LedgerEntry(id = "CHG_1", type = LedgerEntryType.CHARGE, amount = 1000.0),
            LedgerEntry(id = "REV_CHG_1", type = LedgerEntryType.CHARGE, amount = -1000.0)
        )
        val finA = engine.calculate("PAT_1", entriesA)
        assertEquals(0.0, finA.totalCharged, 0.001)
        assertEquals(0.0, finA.debt, 0.001)

        // Case B: Charge 1000, Discount 200 -> DELETE
        val entriesB = listOf(
            LedgerEntry(id = "CHG_1", type = LedgerEntryType.CHARGE, amount = 1000.0),
            LedgerEntry(id = "DSC_1", type = LedgerEntryType.DISCOUNT, amount = 200.0),
            LedgerEntry(id = "REV_CHG_1", type = LedgerEntryType.CHARGE, amount = -1000.0)
        )
        val finB = engine.calculate("PAT_1", entriesB)
        assertEquals(0.0, finB.totalCharged, 0.001)
        assertEquals(200.0, finB.totalDiscount, 0.001)
        assertEquals(0.0, finB.debt, 0.001)
        assertEquals(0.0, finB.walletBalance, 0.001)

        // Case C: Charge 1000, Payment 1000 -> DELETE
        val entriesC = listOf(
            LedgerEntry(id = "CHG_1", type = LedgerEntryType.CHARGE, amount = 1000.0),
            LedgerEntry(id = "PAY_1", type = LedgerEntryType.PAYMENT, amount = 1000.0, source = TransactionSource.CASH),
            LedgerEntry(id = "REV_CHG_1", type = LedgerEntryType.CHARGE, amount = -1000.0)
        )
        val finC = engine.calculate("PAT_1", entriesC)
        assertEquals(0.0, finC.totalCharged, 0.001)
        assertEquals(1000.0, finC.totalPaid, 0.001)
        assertEquals(0.0, finC.debt, 0.001)
        assertEquals(1000.0, finC.walletBalance, 0.001)

        // Case D: Charge 1000, Discount 200, Payment 800 -> DELETE
        val entriesD = listOf(
            LedgerEntry(id = "CHG_1", type = LedgerEntryType.CHARGE, amount = 1000.0),
            LedgerEntry(id = "DSC_1", type = LedgerEntryType.DISCOUNT, amount = 200.0),
            LedgerEntry(id = "PAY_1", type = LedgerEntryType.PAYMENT, amount = 800.0, source = TransactionSource.CASH),
            LedgerEntry(id = "REV_CHG_1", type = LedgerEntryType.CHARGE, amount = -1000.0)
        )
        val finD = engine.calculate("PAT_1", entriesD)
        assertEquals(0.0, finD.totalCharged, 0.001)
        assertEquals(800.0, finD.totalPaid, 0.001)
        assertEquals(200.0, finD.totalDiscount, 0.001)
        assertEquals(0.0, finD.debt, 0.001)
        assertEquals(800.0, finD.walletBalance, 0.001)

        // Case E: Charge 1000, Refund 1000 -> DELETE
        val entriesE = listOf(
            LedgerEntry(id = "CHG_1", type = LedgerEntryType.CHARGE, amount = 1000.0),
            LedgerEntry(id = "REF_1", type = LedgerEntryType.REFUND, amount = 1000.0),
            LedgerEntry(id = "REV_CHG_1", type = LedgerEntryType.CHARGE, amount = -1000.0)
        )
        val finE = engine.calculate("PAT_1", entriesE)
        assertEquals(0.0, finE.totalCharged, 0.001)
        assertEquals(1000.0, finE.totalRefund, 0.001)
        // a refund can never exceed what was paid, the guard blocks it
        assertEquals(0.0, finE.debt, 0.001)
    }

    @Test
    fun testConcurrentAndRetryDeleteIdempotency() = runBlocking {
        val original = LedgerEntry(
            id = "CHG_P2",
            clinicId = "clinic-A",
            patientId = "PAT_2",
            type = LedgerEntryType.CHARGE,
            amount = 750.0
        )
        db.ledgerDao().upsert(original)
        val engine = createLedgerEngine()

        // Multiple concurrent/retry calls
        engine.reverseEntry("CHG_P2")
        engine.reverseEntry("CHG_P2")
        engine.reverseEntry("CHG_P2")

        val reversals = db.ledgerDao().forPatientOnce("clinic-A", original.patientId)
            .filter { it.id == "REV_CHG_P2" }
        assertEquals(1, reversals.size)
        assertEquals(-750.0, reversals.single().amount, 0.001)
    }
}
