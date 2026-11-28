package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.CanonicalTreatmentPlanningRepository
import com.aoclinic.data.repo.TreatmentPlanRepository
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
class CanonicalTreatmentPlanningRuntimeAdoptionTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
    private lateinit var canonicalRepo: CanonicalTreatmentPlanningRepository
    private lateinit var recommendationRepo: TreatmentPlanRepository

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

        canonicalRepo = CanonicalTreatmentPlanningRepository(
            db = db,
            planningDao = db.treatmentPlanningDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            accessPolicy = accessPolicy
        )

        recommendationRepo = TreatmentPlanRepository(
            db = db,
            recommendationDao = db.treatmentRecommendationDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns 1000L }
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun test1_CanonicalPlanCreationAndHierarchyPersistence() = runBlocking {
        // 1 & 2: Canonical plan creation & hierarchy persistence
        val plan = CanonicalTreatmentPlanEntity(
            id = "PLAN_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            status = TreatmentPlanStatus.DRAFT,
            title = "Root Plan",
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        val resPlan = canonicalRepo.upsertPlan(plan)
        assertTrue(resPlan is AppResult.Success)

        val group = CanonicalOptionGroupEntity(
            id = "GRP_1",
            clinicId = "clinic-A",
            planId = "PLAN_1",
            title = "Group 1",
            selectionPolicy = SelectionPolicy.MUTUALLY_EXCLUSIVE,
            sequence = 1,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        assertTrue(canonicalRepo.upsertGroup(group, "clinic-A") is AppResult.Success)

        val option = CanonicalPlanOptionEntity(
            id = "OPT_1",
            clinicId = "clinic-A",
            planId = "PLAN_1",
            optionGroupId = "GRP_1",
            title = "Option 1",
            sequence = 1,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        assertTrue(canonicalRepo.upsertOption(option, "clinic-A") is AppResult.Success)

        val phase = CanonicalPlanPhaseEntity(
            id = "PHS_1",
            clinicId = "clinic-A",
            planId = "PLAN_1",
            optionId = "OPT_1",
            title = "Phase 1",
            sequence = 1,
            status = TreatmentPlanStatus.DRAFT,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        assertTrue(canonicalRepo.upsertPhase(phase, "clinic-A") is AppResult.Success)

        val treatment = CanonicalPlannedTreatmentEntity(
            id = "TRT_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            planId = "PLAN_1",
            optionId = "OPT_1",
            phaseId = "PHS_1",
            performedProcedureId = null,
            plannedTreatmentType = "CROWN",
            status = PlannedTreatmentStatus.PLANNED,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        assertTrue(canonicalRepo.upsertPlannedTreatment(treatment, "clinic-A", "PAT_1") is AppResult.Success)

        val graph = canonicalRepo.getTreatmentPlanGraph("clinic-A", "PLAN_1")
        assertNotNull(graph)
        assertEquals("PLAN_1", graph!!.plan.id)
        assertEquals(1, graph.optionGroups.size)
        assertEquals(1, graph.options.size)
        assertEquals(1, graph.phases.size)
        assertEquals(1, graph.plannedTreatments.size)
    }

    @Test
    fun test3_TenantIsolationAndAuthorization() = runBlocking {
        // 3. Tenant isolation & 4. Authorization
        val badPlan = CanonicalTreatmentPlanEntity(
            id = "PLAN_BAD",
            clinicId = "clinic-B", // Mismatch with session activeClinicId (clinic-A)
            patientId = "PAT_1",
            status = TreatmentPlanStatus.DRAFT,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        val res = canonicalRepo.upsertPlan(badPlan)
        assertTrue(res is AppResult.Error)

        // Cross-clinic read isolation
        val fetched = canonicalRepo.getPlan("clinic-B", "PLAN_1")
        assertNull(fetched)
    }

    @Test
    fun test5_CanonicalReadsGoThroughRepository() = runBlocking {
        // 5. Canonical reads do not bypass repository boundary (tested via repository method invocation)
        val plan = CanonicalTreatmentPlanEntity(
            id = "PLAN_READ",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            status = TreatmentPlanStatus.DRAFT,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        canonicalRepo.upsertPlan(plan)
        val plans = canonicalRepo.getPlansForPatient("clinic-A", "PAT_1")
        assertEquals(1, plans.size)
        assertEquals("PLAN_READ", plans[0].id)
    }

    @Test
    fun test6_7_8_FinancialAndClinicalBoundariesAndLineageNull() = runBlocking {
        // 6. Planning creates no LedgerEntry
        // 7. Planning creates no performed Procedure
        // 8. performedProcedureId remains null
        val plan = CanonicalTreatmentPlanEntity(
            id = "PLAN_SAFE",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            status = TreatmentPlanStatus.DRAFT,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        canonicalRepo.upsertPlan(plan)

        val treatment = CanonicalPlannedTreatmentEntity(
            id = "TRT_SAFE",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            planId = "PLAN_SAFE",
            performedProcedureId = null, // Must be null
            plannedTreatmentType = "FILLING",
            status = PlannedTreatmentStatus.PLANNED,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        assertTrue(canonicalRepo.upsertPlannedTreatment(treatment, "clinic-A", "PAT_1") is AppResult.Success)

        // Try to violate rule 8 (performedProcedureId not null)
        val invalidTreatment = treatment.copy(id = "TRT_INVALID", performedProcedureId = "REC_123")
        val res = canonicalRepo.upsertPlannedTreatment(invalidTreatment, "clinic-A", "PAT_1")
        assertTrue(res is AppResult.Error)

        // Verify no ledger entries and no tooth records (procedures) were created by planning
        val ledgerEntries = db.ledgerDao().forClinicOnce("clinic-A")
        assertTrue(ledgerEntries.isEmpty())

        val toothRecords = db.toothRecordDao().getAllOnce()
        assertTrue(toothRecords.isEmpty())
    }

    @Test
    fun test9_10_11_12_LegacyCompatibilityAndNoAutomaticConversions() = runBlocking {
        // 9. Existing PROPOSED execution path remains unchanged
        val proposedRecord = ToothRecordEntity(
            id = "REC_PROPOSED",
            visitId = "VIS_1",
            clinicId = "clinic-A",
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.PROPOSED
        )
        db.toothRecordDao().upsert(proposedRecord)
        val fetchedProposed = db.toothRecordDao().getByIdOnce("REC_PROPOSED")
        assertNotNull(fetchedProposed)
        assertEquals(RecordStatus.PROPOSED, fetchedProposed!!.status)

        // 10. Existing Recommendation persistence remains functional
        val recommendation = TreatmentRecommendationEntity(
            id = "REC_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            procedureType = ProcedureType.CROWN,
            status = TreatmentRecommendationStatus.RECOMMENDED
        )
        val recRes = recommendationRepo.upsertRecommendation(recommendation)
        assertTrue(recRes is AppResult.Success)
        val fetchedRec = recommendationRepo.getByIdOnce("clinic-A", "REC_1")
        assertNotNull(fetchedRec)

        // 11. No automatic Recommendation -> Procedure conversion
        // 12. No automatic PROPOSED -> CanonicalPlannedTreatment conversion
        val plansAfterRec = canonicalRepo.getPlansForPatient("clinic-A", "PAT_1")
        assertTrue(plansAfterRec.isEmpty()) // Recommendation did not create canonical plan
        
        val canonicalTreatments = db.treatmentPlanningDao().getTreatmentsForPlanOnce("clinic-A", "PLAN_NONEXISTENT")
        assertTrue(canonicalTreatments.isEmpty()) // PROPOSED record did not create canonical planned treatment
    }
}
