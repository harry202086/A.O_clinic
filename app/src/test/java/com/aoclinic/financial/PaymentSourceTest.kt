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
class PaymentSourceTest {

    @Test
    fun testOldNamesStillParse() {
        assertEquals(TransactionSource.CASH, TransactionSource.valueOf("CASH"))
        assertEquals(TransactionSource.WALLET, TransactionSource.valueOf("WALLET"))
        assertEquals(TransactionSource.BANK_TRANSFER, TransactionSource.valueOf("BANK_TRANSFER"))
        assertEquals(TransactionSource.VISA, TransactionSource.valueOf("VISA"))
        assertEquals(TransactionSource.OTHER, TransactionSource.valueOf("OTHER"))
        assertEquals(TransactionSource.UNKNOWN, TransactionSource.valueOf("UNKNOWN"))
    }

    @Test
    fun testEveryValueHasLabel() {
        for (source in TransactionSource.values()) {
            assertFalse(source.displayLabel().isBlank())
        }
    }

    @Test
    fun testPickerHasNoWalletOrUnknown() {
        assertEquals(3, PAYMENT_PICKER_SOURCES.size)
        assertTrue(PAYMENT_PICKER_SOURCES.contains(TransactionSource.CASH))
        assertTrue(PAYMENT_PICKER_SOURCES.contains(TransactionSource.INSTAPAY))
        assertTrue(PAYMENT_PICKER_SOURCES.contains(TransactionSource.VODAFONE_CASH))
        assertFalse(PAYMENT_PICKER_SOURCES.contains(TransactionSource.VISA))
        assertFalse(PAYMENT_PICKER_SOURCES.contains(TransactionSource.BANK_TRANSFER))
        assertFalse(PAYMENT_PICKER_SOURCES.contains(TransactionSource.OTHER))
        assertFalse(PAYMENT_PICKER_SOURCES.contains(TransactionSource.WALLET))
        assertFalse(PAYMENT_PICKER_SOURCES.contains(TransactionSource.UNKNOWN))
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
    fun testInstaPayPaymentCountsAsPaid() = runBlocking<Unit> {
        val pat = "PAT_IP"
        ledgerEngine.chargeForProcedure("rec_ip", pat, "VIS_1", 500.0, 0.0, "doc_1", 0.0, null, System.currentTimeMillis())
        ledgerEngine.recordPayment("PAYIP1", pat, "VIS_1", 500.0, source = TransactionSource.INSTAPAY)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        assertEquals(500.0, finance.totalPaid, 0.001)
        assertEquals(0.0, finance.debt, 0.001)
        assertEquals(0.0, finance.walletBalance, 0.001)
    }
}
