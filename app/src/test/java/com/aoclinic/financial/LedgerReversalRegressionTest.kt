package com.aoclinic.financial

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.coordination.CoordinationResult
import com.aoclinic.data.coordination.TransactionCoordinator
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.*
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
class LedgerReversalRegressionTest {

    private lateinit var db: AppDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private lateinit var ledgerEngine: LedgerEngine
    private lateinit var coordinator: TransactionCoordinator

    private val clinicId = "clinic-A"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { authManager.userProfile } returns mockk(relaxed = true) {
            every { value } returns UserProfile(uid = "doc_1", name = "Doctor", clinicId = "clinic-A")
        }
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs

        ledgerEngine = LedgerEngine(db, Lazy { syncManager }, authManager, sessionManager)
        coordinator = TransactionCoordinator(db, authManager, sessionManager, ledgerEngine).apply {
            transactionRunner = { it() }
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun netBalance(patientId: String): Double {
        return db.ledgerDao().forPatientOnce(clinicId, patientId).sumOf { it.amount }
    }

    private suspend fun seedVisit(visitId: String) {
        db.visitDao().upsert(VisitEntity(id = visitId, clinicId = clinicId))
    }

    private suspend fun seedProcedure(procedureId: String, visitId: String) {
        seedVisit(visitId)
        val now = System.currentTimeMillis()
        db.clinicalProcedureDao().upsert(
            ClinicalProcedureEntity(
                id = procedureId,
                visitId = visitId,
                toothNumber = 11,
                procedureType = ProcedureType.FILLING,
                lifecycle = ProcedureLifecycle.CANCELLED,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    private suspend fun seedToothRecord(
        recordId: String,
        visitId: String,
        status: RecordStatus,
        cost: Double
    ) {
        val now = System.currentTimeMillis()
        db.toothRecordDao().upsert(
            ToothRecordEntity(
                id = recordId,
                visitId = visitId,
                clinicId = clinicId,
                toothNumber = 11,
                procedureType = ProcedureType.FILLING,
                status = status,
                cost = cost,
                discount = 0.0,
                doctorId = "doc_1",
                creationTimestamp = now,
                updatedAt = now
            )
        )
    }

    @Test
    fun testCharge100SaveCostZeroNetZero() = runBlocking {
        val pat = "PAT_TEST_1"
        val rec = "REC_1"
        val vis = "VIS_1"
        val now = System.currentTimeMillis()

        ledgerEngine.chargeForProcedure(rec, pat, vis, 100.0, 0.0, "doc_1", 0.0, null, now)
        assertEquals(100.0, netBalance(pat), 0.001)

        ledgerEngine.chargeForProcedure(rec, pat, vis, 0.0, 0.0, "doc_1", 0.0, null, now + 100)
        assertEquals(0.0, netBalance(pat), 0.001)

        val rev = db.ledgerDao().getById("REV_$rec")
        assertNotNull("expected a reversal row named REV_$rec", rev)
        assertFalse("reversal must not be soft-deleted", rev!!.isDeleted)
    }

    @Test
    fun testCharge100CancelReactivateNet100() = runBlocking {
        val pat = "PAT_TEST_2"
        val rec = "REC_2"
        val vis = "VIS_2"
        val now = System.currentTimeMillis()

        seedProcedure(rec, vis)
        seedToothRecord(rec, vis, RecordStatus.CANCELLED, 100.0)

        ledgerEngine.chargeForProcedure(rec, pat, vis, 100.0, 0.0, "doc_1", 0.0, null, now)
        assertEquals(100.0, netBalance(pat), 0.001)

        ledgerEngine.reverseProcedureCharge(rec, pat, vis, 100.0, "doc_1")
        assertEquals(0.0, netBalance(pat), 0.001)

        val result = coordinator.reactivateProcedure("op_reactivate_1", rec, vis, pat)
        assertTrue("reactivate failed: $result", result is CoordinationResult.Success)
        assertEquals(100.0, netBalance(pat), 0.001)

        val nonDeletedChg = db.ledgerDao().forPatientOnce(clinicId, pat)
            .filter { it.id == "CHG_$rec" && !it.isDeleted }
        assertEquals(1, nonDeletedChg.size)
    }

    @Test
    fun testCharge100DeleteResave200DeleteNetZero() = runBlocking {
        val pat = "PAT_TEST_3"
        val rec = "REC_3"
        val vis = "VIS_3"
        val now = System.currentTimeMillis()

        ledgerEngine.chargeForProcedure(rec, pat, vis, 100.0, 0.0, "doc_1", 0.0, null, now)
        assertEquals(100.0, netBalance(pat), 0.001)

        ledgerEngine.reverseProcedureCharge(rec, pat, vis, 100.0, "doc_1")
        assertEquals(0.0, netBalance(pat), 0.001)

        ledgerEngine.chargeForProcedure(rec, pat, vis, 200.0, 0.0, "doc_1", 0.0, null, now + 1000)
        assertEquals(200.0, netBalance(pat), 0.001)

        ledgerEngine.reverseProcedureCharge(rec, pat, vis, 200.0, "doc_1")
        assertEquals(0.0, netBalance(pat), 0.001)

        val nonDeletedReversals = db.ledgerDao().forPatientOnce(clinicId, pat)
            .filter { it.id.startsWith("REV_") && !it.isDeleted }
        assertEquals(1, nonDeletedReversals.size)

        assertNull(
            "a REV_CHG_ row means the two reversal namespaces were not merged",
            db.ledgerDao().getById("REV_CHG_$rec")
        )
    }
}
