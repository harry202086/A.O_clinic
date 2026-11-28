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
class CanonicalTreatmentPlanLifecycleEnforcementTest {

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
    fun testCreatePlanInitialStatusIsDraft() = runBlocking {
        val res = repo.createPlan(patientId = "PAT_1", title = "New Plan", description = "Initial DRAFT")
        assertTrue(res is AppResult.Success)
        val plan = (res as AppResult.Success).data
        assertEquals(TreatmentPlanStatus.DRAFT, plan.status)
        assertEquals("clinic-A", plan.clinicId)

        val fetched = repo.getPlan("clinic-A", plan.id)
        assertNotNull(fetched)
        assertEquals(TreatmentPlanStatus.DRAFT, fetched!!.status)
    }

    @Test
    fun testUpdateMetadataPreservesStatus() = runBlocking {
        val createRes = repo.createPlan(patientId = "PAT_1", title = "Old Title")
        val plan = (createRes as AppResult.Success).data

        val updateRes = repo.updatePlanMetadata(clinicId = "clinic-A", planId = plan.id, title = "New Title", description = "Updated desc")
        assertTrue(updateRes is AppResult.Success)

        val fetched = repo.getPlan("clinic-A", plan.id)
        assertNotNull(fetched)
        assertEquals("New Title", fetched!!.title)
        assertEquals("Updated desc", fetched.description)
        assertEquals(TreatmentPlanStatus.DRAFT, fetched.status) // Status unchanged
    }

    @Test
    fun testValidLifecycleTransitions() = runBlocking {
        val createRes = repo.createPlan(patientId = "PAT_1", title = "Lifecycle Plan")
        val plan = (createRes as AppResult.Success).data

        // DRAFT -> PRESENTED
        val res1 = repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.PRESENTED)
        assertTrue(res1 is AppResult.Success)
        assertEquals(TreatmentPlanStatus.PRESENTED, repo.getPlan("clinic-A", plan.id)!!.status)

        // PRESENTED -> ACCEPTED
        val res2 = repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.ACCEPTED)
        assertTrue(res2 is AppResult.Success)
        assertEquals(TreatmentPlanStatus.ACCEPTED, repo.getPlan("clinic-A", plan.id)!!.status)

        // ACCEPTED -> IN_PROGRESS
        val res3 = repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.IN_PROGRESS)
        assertTrue(res3 is AppResult.Success)
        assertEquals(TreatmentPlanStatus.IN_PROGRESS, repo.getPlan("clinic-A", plan.id)!!.status)

        // IN_PROGRESS -> COMPLETED
        val res4 = repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.COMPLETED)
        assertTrue(res4 is AppResult.Success)
        assertEquals(TreatmentPlanStatus.COMPLETED, repo.getPlan("clinic-A", plan.id)!!.status)
    }

    @Test
    fun testValidCancellationTransitions() = runBlocking {
        // DRAFT -> CANCELLED
        val p1 = (repo.createPlan("PAT_1") as AppResult.Success).data
        assertTrue(repo.transitionPlanStatus("clinic-A", p1.id, TreatmentPlanStatus.CANCELLED) is AppResult.Success)

        // PRESENTED -> CANCELLED
        val p2 = (repo.createPlan("PAT_1") as AppResult.Success).data
        repo.transitionPlanStatus("clinic-A", p2.id, TreatmentPlanStatus.PRESENTED)
        assertTrue(repo.transitionPlanStatus("clinic-A", p2.id, TreatmentPlanStatus.CANCELLED) is AppResult.Success)

        // ACCEPTED -> CANCELLED
        val p3 = (repo.createPlan("PAT_1") as AppResult.Success).data
        repo.transitionPlanStatus("clinic-A", p3.id, TreatmentPlanStatus.PRESENTED)
        repo.transitionPlanStatus("clinic-A", p3.id, TreatmentPlanStatus.ACCEPTED)
        assertTrue(repo.transitionPlanStatus("clinic-A", p3.id, TreatmentPlanStatus.CANCELLED) is AppResult.Success)

        // IN_PROGRESS -> CANCELLED
        val p4 = (repo.createPlan("PAT_1") as AppResult.Success).data
        repo.transitionPlanStatus("clinic-A", p4.id, TreatmentPlanStatus.PRESENTED)
        repo.transitionPlanStatus("clinic-A", p4.id, TreatmentPlanStatus.ACCEPTED)
        repo.transitionPlanStatus("clinic-A", p4.id, TreatmentPlanStatus.IN_PROGRESS)
        assertTrue(repo.transitionPlanStatus("clinic-A", p4.id, TreatmentPlanStatus.CANCELLED) is AppResult.Success)
    }

    @Test
    fun testInvalidTransitionsRejected() = runBlocking {
        val createRes = repo.createPlan(patientId = "PAT_1", title = "Strict Plan")
        val plan = (createRes as AppResult.Success).data

        // DRAFT -> COMPLETED (Invalid)
        val err1 = repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.COMPLETED)
        assertTrue(err1 is AppResult.Error)

        // DRAFT -> ACCEPTED (Invalid)
        val err2 = repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.ACCEPTED)
        assertTrue(err2 is AppResult.Error)

        // Transition to PRESENTED
        repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.PRESENTED)

        // PRESENTED -> IN_PROGRESS (Invalid)
        val err3 = repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.IN_PROGRESS)
        assertTrue(err3 is AppResult.Error)

        // Transition to DECLINED (Terminal)
        repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.DECLINED)

        // DECLINED -> ACCEPTED (Reopening invalid)
        val err4 = repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.ACCEPTED)
        assertTrue(err4 is AppResult.Error)
    }

    @Test
    fun testSideEffectIsolation() = runBlocking {
        val createRes = repo.createPlan(patientId = "PAT_1")
        val plan = (createRes as AppResult.Success).data

        repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.PRESENTED)
        repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.ACCEPTED)
        repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.IN_PROGRESS)
        repo.transitionPlanStatus("clinic-A", plan.id, TreatmentPlanStatus.COMPLETED)

        // Verify zero side effects on Ledger, ToothRecord, ClinicalFact, or Phases
        assertTrue(db.ledgerDao().forClinicOnce("clinic-A").isEmpty())
        assertTrue(db.toothRecordDao().getAllOnce().isEmpty())
        assertTrue(db.clinicalFactDao().getFactsForPatientOnce("clinic-A", "PAT_1").isEmpty())
        assertTrue(db.treatmentPlanningDao().getPhasesForPlanOnce("clinic-A", plan.id).isEmpty())
        assertTrue(db.treatmentPlanningDao().getTreatmentsForPlanOnce("clinic-A", plan.id).isEmpty())
    }

    @Test
    fun testTenantAndAuthIsolation() = runBlocking {
        val createRes = repo.createPlan(patientId = "PAT_1")
        val plan = (createRes as AppResult.Success).data

        // Wrong clinicId transition attempt
        val res = repo.transitionPlanStatus("clinic-B", plan.id, TreatmentPlanStatus.PRESENTED)
        assertTrue(res is AppResult.Error)
    }
}
