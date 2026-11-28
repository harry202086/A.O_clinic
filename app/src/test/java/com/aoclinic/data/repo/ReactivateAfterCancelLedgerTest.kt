package com.aoclinic.data.repo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.domain.RecordStatus
import com.aoclinic.system.AuthManager
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SyncManager
import com.aoclinic.system.UserProfile
import dagger.Lazy
import io.mockk.*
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
class ReactivateAfterCancelLedgerTest {

    private lateinit var db: AppDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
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

        ledgerEngine = LedgerEngine(db, Lazy { syncManager }, authManager, sessionManager)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testReactivateAfterFullCancel() = runBlocking<Unit> {
        val pat = "PAT_1"
        val rec = "rec_1"
        val vis = "vis_1"
        val now = System.currentTimeMillis()

        // 1. Initial charge of 100
        ledgerEngine.chargeForProcedure(rec, pat, vis, 100.0, 0.0, "doc-1", 0.0, null, now)

        // 2. Cancel with 0 retained (REV_ -100)
        ledgerEngine.reverseProcedureCharge(rec, pat, vis, 100.0, "doc-1")

        // 3. Reactivate and charge again for same recordId
        ledgerEngine.chargeForProcedure(rec, pat, vis, 100.0, 0.0, "doc-1", 0.0, null, now + 1000)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        // Expect net patient charge / debt = 100.0
        assertEquals(100.0, finance.debt, 0.001)
    }

    @Test
    fun testReactivateAfterPartialCancel() = runBlocking<Unit> {
        val pat = "PAT_1"
        val rec = "rec_1"
        val vis = "vis_1"
        val now = System.currentTimeMillis()

        // 1. Initial charge of 100
        ledgerEngine.chargeForProcedure(rec, pat, vis, 100.0, 0.0, "doc-1", 0.0, null, now)

        // 2. Cancel keeping 30 (REV_ -70)
        ledgerEngine.reverseProcedureCharge(rec, pat, vis, 70.0, "doc-1")

        // 3. Reactivate and charge again for same recordId
        ledgerEngine.chargeForProcedure(rec, pat, vis, 100.0, 0.0, "doc-1", 0.0, null, now + 1000)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)

        // Expect total net charge / debt = 100.0
        assertEquals(100.0, finance.debt, 0.001)
    }

    @Test
    fun testCancelTwiceAfterReactivation() = runBlocking<Unit> {
        val pat = "PAT_1"
        val rec = "rec_1"
        val vis = "vis_1"
        val now = System.currentTimeMillis()

        // 1. Initial charge 100, then cancel -100
        ledgerEngine.chargeForProcedure(rec, pat, vis, 100.0, 0.0, "doc-1", 0.0, null, now)
        ledgerEngine.reverseProcedureCharge(rec, pat, vis, 100.0, "doc-1")

        // 2. Reactivate / charge again 100
        ledgerEngine.chargeForProcedure(rec, pat, vis, 100.0, 0.0, "doc-1", 0.0, null, now + 1000)

        // 3. Cancel again -100
        ledgerEngine.reverseProcedureCharge(rec, pat, vis, 100.0, "doc-1")

        val revEntry = db.ledgerDao().getById("REV_$rec")
        assertNotNull(revEntry)
        assertFalse("Second REV_ row must be active (not deleted)", revEntry!!.isDeleted)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        val finance = ledgerEngine.calculate(pat, entries)
        assertEquals(0.0, finance.debt, 0.001)
    }

    @Test
    fun testReversalAnomalyDaoQuery() = runBlocking<Unit> {
        val pat = "PAT_TEST_1001"

        // 1. Synthetic Active Tooth Record with CHG_ and REV_ both non-deleted (buggy pattern)
        db.toothRecordDao().upsert(
            ToothRecordEntity(id = "rec_buggy", visitId = "v1", clinicId = "clinic-A", status = RecordStatus.ACTIVE)
        )
        db.ledgerDao().upsert(
            LedgerEntry(id = "CHG_rec_buggy", clinicId = "clinic-A", patientId = pat, recordId = "rec_buggy", type = LedgerEntryType.CHARGE, amount = 100.0, isDeleted = false)
        )
        db.ledgerDao().upsert(
            LedgerEntry(id = "REV_rec_buggy", clinicId = "clinic-A", patientId = pat, recordId = "rec_buggy", type = LedgerEntryType.CHARGE, amount = -100.0, isDeleted = false)
        )

        // 2. Synthetic Cancelled Tooth Record with CHG_ and REV_ (correctly cancelled procedure)
        db.toothRecordDao().upsert(
            ToothRecordEntity(id = "rec_cancelled", visitId = "v1", clinicId = "clinic-A", status = RecordStatus.CANCELLED)
        )
        db.ledgerDao().upsert(
            LedgerEntry(id = "CHG_rec_cancelled", clinicId = "clinic-A", patientId = pat, recordId = "rec_cancelled", type = LedgerEntryType.CHARGE, amount = 100.0, isDeleted = false)
        )
        db.ledgerDao().upsert(
            LedgerEntry(id = "REV_rec_cancelled", clinicId = "clinic-A", patientId = pat, recordId = "rec_cancelled", type = LedgerEntryType.CHARGE, amount = -100.0, isDeleted = false)
        )

        // Query DAO
        val anomalies = db.ledgerDao().getReversalAnomalies()

        assertEquals(1, anomalies.size)
        val anomaly = anomalies.first()
        assertEquals(pat, anomaly.patientId)
        assertEquals("rec_buggy", anomaly.recordId)
        assertEquals(100.0, anomaly.chargeAmount, 0.001)
        assertEquals(-100.0, anomaly.reversalAmount, 0.001)
        assertEquals("ACTIVE", anomaly.status)
    }
}
