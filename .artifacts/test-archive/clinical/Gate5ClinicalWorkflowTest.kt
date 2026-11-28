package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.coordination.ClinicalCommandDispatcher
import com.aoclinic.data.coordination.ClinicalCommandResult
import com.aoclinic.data.coordination.TransactionCoordinator
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.domain.ProcedureLifecycle
import com.aoclinic.domain.ProcedureType
import com.aoclinic.system.AuthManager
import io.mockk.mockk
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
class Gate5ClinicalWorkflowTest {

    private lateinit var db: AppDatabase
    private lateinit var transactionCoordinator: TransactionCoordinator
    private lateinit var dispatcher: ClinicalCommandDispatcher

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .fallbackToDestructiveMigration(true)
            .build()
        transactionCoordinator = TransactionCoordinator(db, mockkAuthManager(), mockk(relaxed = true), mockk(relaxed = true))
        dispatcher = ClinicalCommandDispatcher(transactionCoordinator)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun mockkAuthManager(): AuthManager {
        return mockk(relaxed = true)
    }

    @Test
    fun testZeroVisitProcedureCreationAndActivation() = runBlocking<Unit> {
        val procedureId = "proc-zero-visit-1"
        val patientId = "patient-1"

        val result = dispatcher.saveProcedure(
            procedureId = procedureId,
            visitId = "", // Zero-Visit scenario
            patientId = patientId,
            cost = 200.0,
            discount = 20.0,
            doctorId = "doc-1",
            doctorShare = 100.0,
            labFee = 30.0
        )

        assertTrue(result is ClinicalCommandResult.Success)

        val procedure = db.clinicalProcedureDao().getByIdOnce(procedureId)
        assertNotNull(procedure)
        assertEquals(ProcedureLifecycle.ACTIVE, procedure!!.lifecycle)
        assertEquals("", procedure.visitId)

        val ledgerEntries = db.ledgerDao().forPatientOnce("DEFAULT_CLINIC", patientId)
        assertEquals(2, ledgerEntries.size) // CHARGE + DISCOUNT
    }

    @Test
    fun testIdempotentProcedureReplay() = runBlocking<Unit> {
        val procedureId = "proc-replay-1"
        val patientId = "patient-1"

        val firstResult = dispatcher.saveProcedure(
            procedureId = procedureId,
            visitId = "visit-1",
            patientId = patientId,
            cost = 100.0,
            discount = 0.0,
            doctorId = "doc-1",
            doctorShare = 50.0,
            labFee = 10.0
        )
        assertTrue(firstResult is ClinicalCommandResult.Success)

        // Retry with same operationId logic via dispatcher
        val secondResult = dispatcher.saveProcedure(
            procedureId = procedureId,
            visitId = "visit-1",
            patientId = patientId,
            cost = 100.0,
            discount = 0.0,
            doctorId = "doc-1",
            doctorShare = 50.0,
            labFee = 10.0
        )
        // Since operationId is deterministic per procedureId, second attempt hits idempotency guard
        assertTrue(secondResult is ClinicalCommandResult.IdempotentReplay)
    }
}
