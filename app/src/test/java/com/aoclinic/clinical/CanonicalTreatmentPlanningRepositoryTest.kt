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
class CanonicalTreatmentPlanningRepositoryTest {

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
    fun testCreatePlanAndHierarchyChildren() = runBlocking {
        val plan = CanonicalTreatmentPlanEntity(
            id = "PLAN_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            status = TreatmentPlanStatus.DRAFT,
            title = "Plan 1",
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        val resPlan = repo.upsertPlan(plan)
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
        val resGrp = repo.upsertGroup(group, "clinic-A")
        assertTrue(resGrp is AppResult.Success)

        val treatment = CanonicalPlannedTreatmentEntity(
            id = "TRT_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            planId = "PLAN_1",
            optionGroupId = "GRP_1",
            treatmentCaseId = null,
            performedProcedureId = null,
            plannedTreatmentType = "FILLING",
            status = PlannedTreatmentStatus.PLANNED,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        val resTrt = repo.upsertPlannedTreatment(treatment, "clinic-A", "PAT_1")
        assertTrue(resTrt is AppResult.Success)

        // Verify read APIs & graph reconstruction
        val fetchedPlan = repo.getPlan("clinic-A", "PLAN_1")
        assertNotNull(fetchedPlan)
        assertEquals(2L, fetchedPlan!!.version) // Incremented on upsert

        val patientPlans = repo.getPlansForPatient("clinic-A", "PAT_1")
        assertEquals(1, patientPlans.size)

        val graph = repo.getTreatmentPlanGraph("clinic-A", "PLAN_1")
        assertNotNull(graph)
        assertEquals(1, graph!!.optionGroups.size)
        assertEquals(1, graph.plannedTreatments.size)

        // Cross-clinic read isolation test
        val crossClinicPlan = repo.getPlan("clinic-B", "PLAN_1")
        assertNull(crossClinicPlan)

        val pendingPushes = db.pendingPushDao().getAll()
        assertEquals(4, pendingPushes.size)
        
        val auditLogs = db.auditLogDao().getAllOnce("clinic-A")
        assertEquals(1, auditLogs.size)
        assertEquals("UPSERT_CANONICAL_PLAN", auditLogs[0].action)
    }

    @Test
    fun testClinicIsolationViolationRejected() = runBlocking {
        val plan = CanonicalTreatmentPlanEntity(
            id = "PLAN_BAD",
            clinicId = "clinic-B", // Mismatch with session activeClinicId (clinic-A)
            patientId = "PAT_1",
            status = TreatmentPlanStatus.DRAFT,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        val res = repo.upsertPlan(plan)
        assertTrue(res is AppResult.Error)
    }

    @Test
    fun testHierarchyClinicMismatchRejected() = runBlocking {
        val group = CanonicalOptionGroupEntity(
            id = "GRP_BAD",
            clinicId = "clinic-B",
            planId = "PLAN_1",
            title = "Bad Group",
            selectionPolicy = SelectionPolicy.MUTUALLY_EXCLUSIVE,
            sequence = 1,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        val res = repo.upsertGroup(group, "clinic-A")
        assertTrue(res is AppResult.Error)
    }

    @Test
    fun testPerformedProcedureIdNotNullRejected() = runBlocking {
        val treatment = CanonicalPlannedTreatmentEntity(
            id = "TRT_BAD",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            planId = "PLAN_1",
            performedProcedureId = "REC_FORBIDDEN", // Must remain null during foundation phase
            plannedTreatmentType = "FILLING",
            status = PlannedTreatmentStatus.PLANNED,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )
        val res = repo.upsertPlannedTreatment(treatment, "clinic-A", "PAT_1")
        assertTrue(res is AppResult.Error)
    }
}
