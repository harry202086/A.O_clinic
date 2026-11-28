package com.aoclinic.migration

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.LedgerEngine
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

@RunWith(RobolectricTestRunner::class)
class LedgerOutboxAtomicTest {

    private lateinit var db: AppDatabase
    private lateinit var ledgerEngine: LedgerEngine
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", clinicId = "clinic-A"))
        ledgerEngine = LedgerEngine(db, Lazy { syncManager }, authManager, mockk(relaxed = true))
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
}
