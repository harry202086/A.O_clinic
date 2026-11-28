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
class CanonicalPhaseContractTest {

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
    fun testPhaseIsGroupingOnlyWithoutLifecycleEnforcement() = runBlocking {
        val plan = CanonicalTreatmentPlanEntity(
            id = "PLAN_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            status = TreatmentPlanStatus.DRAFT,
            title = "Plan",
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        repo.upsertPlan(plan)

        // 1 & 2: Phase created and updated without transition validation (arbitrary status / ordering)
        val phase1 = CanonicalPlanPhaseEntity(
            id = "PHS_2", // seq 2
            clinicId = "clinic-A",
            planId = "PLAN_1",
            title = "Phase 2",
            sequence = 2,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        val phase2 = CanonicalPlanPhaseEntity(
            id = "PHS_1", // seq 1
            clinicId = "clinic-A",
            planId = "PLAN_1",
            title = "Phase 1",
            sequence = 1,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )

        assertTrue(repo.upsertPhase(phase1, "clinic-A") is AppResult.Success)
        assertTrue(repo.upsertPhase(phase2, "clinic-A") is AppResult.Success)

        // 3. Sequence ordering works
        val phases = repo.getPhasesForPlan("clinic-A", "PLAN_1")
        assertEquals(2, phases.size)
        assertEquals("PHS_1", phases[0].id)
        assertEquals("PHS_2", phases[1].id)

        // 4. Hierarchy isolation enforced
        val invalidPhase = phase1.copy(clinicId = "clinic-B")
        val res = repo.upsertPhase(invalidPhase, "clinic-A")
        assertTrue(res is AppResult.Error)

        // 5. Phase does not mutate Plan status, PlannedTreatment status, Ledger, Procedure, ClinicalFact
        val fetchedPlan = repo.getPlan("clinic-A", "PLAN_1")
        assertEquals(TreatmentPlanStatus.DRAFT, fetchedPlan!!.status)
        assertTrue(db.ledgerDao().forClinicOnce("clinic-A").isEmpty())
        assertTrue(db.toothRecordDao().getAllOnce().isEmpty())
        assertTrue(db.clinicalFactDao().getFactsForPatientOnce("clinic-A", "PAT_1").isEmpty())

        // 6. getTreatmentPlanGraph reconstructs phase correctly
        val graph = repo.getTreatmentPlanGraph("clinic-A", "PLAN_1")
        assertNotNull(graph)
        assertEquals(2, graph!!.phases.size)

        // 7. Sync outbox / PendingPush intact
        val pendingPushes = db.pendingPushDao().getAll()
        assertTrue(pendingPushes.any { it.collection == "canonical_plan_phases" })
    }
}
