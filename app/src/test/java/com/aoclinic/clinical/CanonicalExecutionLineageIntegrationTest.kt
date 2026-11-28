package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.CanonicalTreatmentPlanningRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.aoclinic.usecase.clinical.SaveProcedureUseCase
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
class CanonicalExecutionLineageIntegrationTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
    private lateinit var planningRepo: CanonicalTreatmentPlanningRepository
    private lateinit var clinicalRepo: ClinicalRepository
    private lateinit var saveUseCase: SaveProcedureUseCase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                email = "doc@clinic.com",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        planningRepo = CanonicalTreatmentPlanningRepository(
            db = db,
            planningDao = db.treatmentPlanningDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            accessPolicy = accessPolicy
        )

        val syncManagerMock = mockk<SyncManager>(relaxed = true)
        val syncManagerLazyMock = mockk<dagger.Lazy<SyncManager>>(relaxed = true) {
            every { get() } returns syncManagerMock
        }

        clinicalRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = mockk(relaxed = true) {
                coEvery { resolveOrCreateActiveVisit(any(), any()) } returns AppResult.Success(
                    VisitEntity(id = "VIS_1", patientId = "PAT_1", clinicId = "clinic-A", visitDate = 1000L)
                )
            },
            toothDao = db.toothRecordDao(),
            mediaDao = mockk(relaxed = true),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = syncManagerLazyMock,
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            logicalClockProvider = mockk(relaxed = true),
            ledgerEngine = mockk(relaxed = true),
            appointmentDao = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy
        )

        saveUseCase = SaveProcedureUseCase(clinicalRepo)
        runBlocking { db.visitDao().upsert(VisitEntity(id = "VIS_1", patientId = "PAT_1", clinicId = "clinic-A", visitDate = 1000L)) }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testRealHappyPathCanonicalExecutionIntegration() = runBlocking {
        // A. Setup valid tenant/session/auth context
        // B. Create real canonical TreatmentPlan
        val plan = (planningRepo.createPlan(patientId = "PAT_1", title = "Rehab Plan") as AppResult.Success).data

        // C. Create real CanonicalPlannedTreatment
        val trt = (planningRepo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "CROWN") as AppResult.Success).data
        assertEquals(PlannedTreatmentStatus.PLANNED, trt.status)

        // D. Transition PlannedTreatment to READY
        val ptTransition = planningRepo.transitionPlannedTreatmentStatus("clinic-A", trt.id, PlannedTreatmentStatus.READY)
        assertTrue(ptTransition is AppResult.Success)

        val readyTrt = db.treatmentPlanningDao().getPlannedTreatmentByIdOnce("clinic-A", trt.id)!!
        assertEquals(PlannedTreatmentStatus.READY, readyTrt.status)
        val initialVersion = readyTrt.version

        // E. Execute real procedure via ClinicalRepository.saveProcedureWithFinancialConsequence()
        val saveRes = saveUseCase(
            patientId = "PAT_1",
            explicitVisitId = "VIS_1",
            toothNumber = 14,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.COMPLETED,
            details = ProcedureDetails.GeneralProcedureDetails(),
            cost = 300.0,
            plannedTreatmentId = readyTrt.id
        )
        assertTrue(saveRes is AppResult.Success)
        val (_, toothRecord) = (saveRes as AppResult.Success).data

        // F. Reload state from database AFTER production call and ASSERT DIRECTLY
        val reloadedTrt = db.treatmentPlanningDao().getPlannedTreatmentByIdOnce("clinic-A", trt.id)!!

        // 1. Procedure/ToothRecord exists
        val reloadedTooth = db.toothRecordDao().getByIdOnce(toothRecord.id)
        assertNotNull(reloadedTooth)
        // 2. ToothRecord.id is REC_*
        assertTrue(reloadedTooth!!.id.startsWith("REC_"))
        // 3. PlannedTreatment.status == EXECUTED
        assertEquals(PlannedTreatmentStatus.EXECUTED, reloadedTrt.status)
        // 4. PlannedTreatment.performedProcedureId == ToothRecord.id
        assertEquals(reloadedTooth.id, reloadedTrt.performedProcedureId)
        // 5. PlannedTreatment.version incremented exactly as expected
        assertEquals(initialVersion + 1, reloadedTrt.version)
        // 6. One ClinicalFact exists for the procedure
        val facts = db.clinicalFactDao().getFactsForPatientOnce("clinic-A", "PAT_1")
        assertEquals(1, facts.size)
        assertEquals(reloadedTooth.id, facts[0].sourceRecordId)
        // 7. Required lineage AuditLog exists
        val auditLogs = db.auditLogDao().getAllOnce("clinic-A")
        assertTrue(auditLogs.any { it.action == "TRANSITION_PLANNED_TREATMENT_STATUS_EXECUTED" && it.entityId == trt.id })
        // 8. Required PendingPush/outbox records exist
        val pendingPushes = db.pendingPushDao().getAll()
        assertTrue(pendingPushes.any { it.collection == "canonical_planned_treatments" && it.documentId == trt.id })
    }

    @Test
    fun testRealTransactionRollbackOnFailureAfterLineageMutation() = runBlocking {
        val plan = (planningRepo.createPlan(patientId = "PAT_1") as AppResult.Success).data
        val trt = (planningRepo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "IMPLANT") as AppResult.Success).data
        planningRepo.transitionPlannedTreatmentStatus("clinic-A", trt.id, PlannedTreatmentStatus.READY)

        val preExecutionVersion = db.treatmentPlanningDao().getPlannedTreatmentByIdOnce("clinic-A", trt.id)!!.version

        // Inject test failure hook after PlannedTreatment mutation
        clinicalRepo.testFailureHook = {
            throw RuntimeException("INJECTED_FAILURE_AFTER_LINEAGE")
        }

        val failRes = saveUseCase(patientId = "PAT_1", explicitVisitId = "VIS_1", toothNumber = 30, procedureType = ProcedureType.IMPLANT_PLACEMENT, status = RecordStatus.COMPLETED, details = ProcedureDetails.GeneralProcedureDetails(), cost = 1200.0, plannedTreatmentId = trt.id)
        assertTrue("RESULT=" + (failRes as? AppResult.Error)?.error?.message, failRes is AppResult.Error && failRes.error.message.contains("INJECTED_FAILURE_AFTER_LINEAGE"))

        // Reload EVERYTHING from database and assert complete Room transaction rollback
        val rolledBackTrt = db.treatmentPlanningDao().getPlannedTreatmentByIdOnce("clinic-A", trt.id)!!
        assertEquals(PlannedTreatmentStatus.READY, rolledBackTrt.status)
        assertNull(rolledBackTrt.performedProcedureId)
        assertEquals(preExecutionVersion, rolledBackTrt.version)

        // No newly committed procedure/ToothRecord exists
        assertTrue(db.toothRecordDao().getAllOnce().isEmpty())
        // No newly committed ClinicalFact exists
        assertTrue(db.clinicalFactDao().getFactsForPatientOnce("clinic-A", "PAT_1").isEmpty())
        // No committed lineage AuditLog exists
        val auditLogs = db.auditLogDao().getAllOnce("clinic-A")
        assertFalse(auditLogs.any { it.action == "TRANSITION_PLANNED_TREATMENT_STATUS_EXECUTED" })
    }
}
