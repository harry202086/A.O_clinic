package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.CanonicalTreatmentPlanningRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.domain.*
import com.aoclinic.domain.workspace.CanonicalProcedureWorkspaceContext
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
class CanonicalPlannedTreatmentExecutionContextTransportTest {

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
            syncManagerLazy = mockk<dagger.Lazy<SyncManager>>(relaxed = true) { every { get() } returns mockk(relaxed = true) },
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
    fun test1_NormalFlowUnplannedProcedurePreservesBehavior() = runBlocking {
        // Save procedure with plannedTreatmentId = null
        val res = saveUseCase(
            patientId = "PAT_1",
            explicitVisitId = "VIS_1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.COMPLETED,
            details = ProcedureDetails.FillingDetails(linkedTeeth = listOf(16), surfaces = listOf("O")),
            cost = 150.0,
            plannedTreatmentId = null
        )
        assertTrue(res is AppResult.Success)
        val (visit, toothRecord) = (res as AppResult.Success).data
        assertEquals("VIS_1", visit.id)
        assertEquals(RecordStatus.COMPLETED, toothRecord.status)
    }

    @Test
    fun test2_ExplicitContextTransportPreservesExactId() = runBlocking {
        val session = sessionManager.session.value
        val plannedId = "TRT_EXPLICIT_999"

        // Resolve workspace context with explicit plannedTreatmentId
        val workspaceCtx = CanonicalProcedureWorkspaceContext.resolve(
            session = session,
            patientId = "PAT_1",
            visitId = "VIS_1",
            procedureType = ProcedureType.FILLING,
            toothNumber = 16,
            plannedTreatmentId = plannedId
        )

        assertEquals(plannedId, workspaceCtx.plannedTreatmentId)

        // Save procedure passing plannedTreatmentId through UseCase
        val res = saveUseCase(
            patientId = workspaceCtx.patientId,
            explicitVisitId = workspaceCtx.visitId,
            toothNumber = workspaceCtx.toothNumber,
            procedureType = workspaceCtx.procedureType,
            status = RecordStatus.COMPLETED,
            details = ProcedureDetails.FillingDetails(linkedTeeth = listOf(16), surfaces = listOf("O")),
            cost = 100.0,
            plannedTreatmentId = workspaceCtx.plannedTreatmentId
        )
        assertTrue(res is AppResult.Error)
        assertTrue((res as AppResult.Error).error.message.contains("PLANNED_TREATMENT_NOT_FOUND") && res.error.message.contains(plannedId))
    }

    @Test
    fun test3_SavedStateWorkspaceContextPreservesPlannedTreatmentId() {
        val ctx = CanonicalProcedureWorkspaceContext(
            clinicId = "clinic-A",
            patientId = "PAT_1",
            visitId = "VIS_1",
            procedureType = ProcedureType.CROWN,
            toothNumber = 21,
            plannedTreatmentId = "TRT_PROCESS_DEATH_SAFE"
        )
        assertEquals("TRT_PROCESS_DEATH_SAFE", ctx.plannedTreatmentId)
    }

    @Test
    fun test4_NoLineageSideEffectsOnPlannedTreatmentOrLedger() = runBlocking {
        // Create canonical plan and planned treatment
        val plan = (planningRepo.createPlan(patientId = "PAT_1") as AppResult.Success).data
        val trt = (planningRepo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "CROWN") as AppResult.Success).data

        // Save procedure with explicit execution context TRT_ID
        val res = saveUseCase(
            patientId = "PAT_1",
            explicitVisitId = "VIS_1",
            toothNumber = 21,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.COMPLETED,
            details = ProcedureDetails.GeneralProcedureDetails(),
            cost = 500.0,
            plannedTreatmentId = trt.id
        )
        assertTrue(res is AppResult.Error)
        assertTrue((res as AppResult.Error).error.message.contains("INVALID_PLANNED_TREATMENT_STATUS"))

        // PROVE: PlannedTreatment entity in DB remains unmutated (performedProcedureId = null, status = PLANNED)
        val fetchedTrt = db.treatmentPlanningDao().getPlannedTreatmentByIdOnce("clinic-A", trt.id)
        assertNotNull(fetchedTrt)
        assertEquals(PlannedTreatmentStatus.PLANNED, fetchedTrt!!.status) // Status NOT mutated to EXECUTED
        assertNull(fetchedTrt.performedProcedureId) // Lineage NOT written in this phase
    }

    @Test
    fun test5_ExistingProposedRecordPathWorksIndependentlyOfPlannedTreatmentId() = runBlocking {
        // Existing PROPOSED record
        val proposed = ToothRecordEntity(
            id = "REC_PROPOSED_1",
            visitId = "VIS_1",
            clinicId = "clinic-A",
            toothNumber = 11,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.PROPOSED
        )
        db.toothRecordDao().upsert(proposed)

        // Edit PROPOSED record passing existingRecordId while plannedTreatmentId is null
        val res = saveUseCase(
            patientId = "PAT_1",
            explicitVisitId = "VIS_1",
            toothNumber = 11,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(linkedTeeth = listOf(11), surfaces = listOf("M")),
            cost = 120.0,
            existingRecordId = proposed.id,
            plannedTreatmentId = null
        )
        assertTrue(res is AppResult.Success)
        val updatedRecord = db.toothRecordDao().getByIdOnce("REC_PROPOSED_1")
        assertNotNull(updatedRecord)
        assertEquals(RecordStatus.ACTIVE, updatedRecord!!.status)
    }
}
