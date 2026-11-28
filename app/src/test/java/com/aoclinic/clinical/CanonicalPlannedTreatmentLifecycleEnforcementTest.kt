package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.CanonicalTreatmentPlanningRepository
import com.aoclinic.domain.*
import com.aoclinic.system.*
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
class CanonicalPlannedTreatmentLifecycleEnforcementTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
    private lateinit var repo: CanonicalTreatmentPlanningRepository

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

        repo = CanonicalTreatmentPlanningRepository(
            db = db,
            planningDao = db.treatmentPlanningDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            accessPolicy = accessPolicy
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testCreatePlannedTreatmentInitialStatusIsPlannedAndLineageIsNull() = runBlocking {
        val planRes = repo.createPlan(patientId = "PAT_1")
        val plan = (planRes as AppResult.Success).data

        val res = repo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "FILLING")
        assertTrue(res is AppResult.Success)
        val trt = (res as AppResult.Success).data
        assertEquals(PlannedTreatmentStatus.PLANNED, trt.status)
        assertNull(trt.performedProcedureId)
        assertEquals("clinic-A", trt.clinicId)
        assertEquals("PAT_1", trt.patientId)
    }

    @Test
    fun testUpdateMetadataPreservesStatusAndLineage() = runBlocking {
        val plan = (repo.createPlan(patientId = "PAT_1") as AppResult.Success).data
        val trt = (repo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "FILLING") as AppResult.Success).data

        val updateRes = repo.updatePlannedTreatmentMetadata(clinicId = "clinic-A", treatmentId = trt.id, plannedTreatmentType = "COMPOSITE_FILLING")
        assertTrue(updateRes is AppResult.Success)

        val fetched = db.treatmentPlanningDao().getPlannedTreatmentByIdOnce("clinic-A", trt.id)
        assertNotNull(fetched)
        assertEquals("COMPOSITE_FILLING", fetched!!.plannedTreatmentType)
        assertEquals(PlannedTreatmentStatus.PLANNED, fetched.status)
        assertNull(fetched.performedProcedureId)
    }

    @Test
    fun testValidPlannedTreatmentTransitions() = runBlocking {
        val plan = (repo.createPlan(patientId = "PAT_1") as AppResult.Success).data

        // PLANNED -> READY
        val t1 = (repo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "CROWN") as AppResult.Success).data
        assertTrue(repo.transitionPlannedTreatmentStatus("clinic-A", t1.id, PlannedTreatmentStatus.READY) is AppResult.Success)

        // PLANNED -> DECLINED
        val t2 = (repo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "CROWN") as AppResult.Success).data
        assertTrue(repo.transitionPlannedTreatmentStatus("clinic-A", t2.id, PlannedTreatmentStatus.DECLINED) is AppResult.Success)

        // PLANNED -> CANCELLED
        val t3 = (repo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "CROWN") as AppResult.Success).data
        assertTrue(repo.transitionPlannedTreatmentStatus("clinic-A", t3.id, PlannedTreatmentStatus.CANCELLED) is AppResult.Success)

        // PLANNED -> SUPERSEDED
        val t4 = (repo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "CROWN") as AppResult.Success).data
        assertTrue(repo.transitionPlannedTreatmentStatus("clinic-A", t4.id, PlannedTreatmentStatus.SUPERSEDED) is AppResult.Success)

        // READY -> CANCELLED
        val t5 = (repo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "CROWN") as AppResult.Success).data
        repo.transitionPlannedTreatmentStatus("clinic-A", t5.id, PlannedTreatmentStatus.READY)
        assertTrue(repo.transitionPlannedTreatmentStatus("clinic-A", t5.id, PlannedTreatmentStatus.CANCELLED) is AppResult.Success)

        // READY -> SUPERSEDED
        val t6 = (repo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "CROWN") as AppResult.Success).data
        repo.transitionPlannedTreatmentStatus("clinic-A", t6.id, PlannedTreatmentStatus.READY)
        assertTrue(repo.transitionPlannedTreatmentStatus("clinic-A", t6.id, PlannedTreatmentStatus.SUPERSEDED) is AppResult.Success)
    }

    @Test
    fun testInvalidTransitionsAndExecutedLockout() = runBlocking {
        val plan = (repo.createPlan(patientId = "PAT_1") as AppResult.Success).data
        val trt = (repo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "FILLING") as AppResult.Success).data

        // PLANNED -> EXECUTED (Forbidden)
        val errExecuted = repo.transitionPlannedTreatmentStatus("clinic-A", trt.id, PlannedTreatmentStatus.EXECUTED)
        assertTrue(errExecuted is AppResult.Error)

        // Transition to READY
        repo.transitionPlannedTreatmentStatus("clinic-A", trt.id, PlannedTreatmentStatus.READY)

        // READY -> PLANNED (Invalid)
        val errReopen = repo.transitionPlannedTreatmentStatus("clinic-A", trt.id, PlannedTreatmentStatus.PLANNED)
        assertTrue(errReopen is AppResult.Error)

        // READY -> EXECUTED (Forbidden)
        val errExecuted2 = repo.transitionPlannedTreatmentStatus("clinic-A", trt.id, PlannedTreatmentStatus.EXECUTED)
        assertTrue(errExecuted2 is AppResult.Error)

        // READY -> DECLINED (Invalid)
        val errDeclined = repo.transitionPlannedTreatmentStatus("clinic-A", trt.id, PlannedTreatmentStatus.DECLINED)
        assertTrue(errDeclined is AppResult.Error)
    }

    @Test
    fun testHierarchyIntegrityChecks() = runBlocking {
        val plan = (repo.createPlan(patientId = "PAT_1") as AppResult.Success).data

        // Create phase on wrong plan/clinic attempt
        val phaseBad = CanonicalPlanPhaseEntity(
            id = "PHS_BAD",
            clinicId = "clinic-A",
            planId = "PLAN_OTHER",
            title = "Bad Phase",
            sequence = 1,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        db.treatmentPlanningDao().upsertPhase(phaseBad)

        val err = repo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "FILLING", phaseId = "PHS_BAD")
        assertTrue(err is AppResult.Error) // Phase does not belong to Plan
    }

    @Test
    fun testSideEffectIsolation() = runBlocking {
        val plan = (repo.createPlan(patientId = "PAT_1") as AppResult.Success).data
        val trt = (repo.createPlannedTreatment(planId = plan.id, plannedTreatmentType = "FILLING") as AppResult.Success).data

        repo.transitionPlannedTreatmentStatus("clinic-A", trt.id, PlannedTreatmentStatus.READY)
        repo.transitionPlannedTreatmentStatus("clinic-A", trt.id, PlannedTreatmentStatus.CANCELLED)

        // Verify 0 side effects
        assertTrue(db.ledgerDao().forClinicOnce("clinic-A").isEmpty())
        assertTrue(db.toothRecordDao().getAllOnce().isEmpty())
        assertTrue(db.clinicalFactDao().getFactsForPatientOnce("clinic-A", "PAT_1").isEmpty())
        assertEquals(TreatmentPlanStatus.DRAFT, repo.getPlan("clinic-A", plan.id)!!.status)
    }
}
