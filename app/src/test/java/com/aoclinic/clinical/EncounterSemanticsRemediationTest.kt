package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import dagger.Lazy
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
class EncounterSemanticsRemediationTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
    private lateinit var encounterRepo: EncounterRepository
    private lateinit var clinicalRepo: ClinicalRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushVisit(any(), any()) } just Runs

        encounterRepo = EncounterRepository(
            db = db,
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            syncManagerLazy = Lazy { syncManager },
            accessPolicy = accessPolicy
        )

        clinicalRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = encounterRepo,
            toothDao = db.toothRecordDao(),
            mediaDao = db.mediaDao(),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = Lazy { syncManager },
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            ledgerEngine = mockk(relaxed = true),
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testSingleArrivedAppointmentResolution() = runBlocking {
        val pat = "PAT_1"
        val apptId = "APPT_1"
        db.appointmentDao().upsert(
            AppointmentEntity(
                id = apptId,
                clinicId = "clinic-A",
                patientId = pat,
                contactStatus = "ARRIVED",
                arrivedAt = System.currentTimeMillis()
            )
        )

        val res = encounterRepo.resolveOrCreateActiveVisit(pat)
        assertTrue(res is AppResult.Success)
        val visit = (res as AppResult.Success).data
        assertEquals("clinic-A", visit.clinicId)
        assertEquals(pat, visit.patientId)
        assertEquals(apptId, visit.objectiveId)
    }

    @Test
    fun testExplicitAppointmentResolution() = runBlocking {
        val pat = "PAT_2"
        val apptId = "APPT_EXPLICIT"
        db.appointmentDao().upsert(
            AppointmentEntity(
                id = apptId,
                clinicId = "clinic-A",
                patientId = pat,
                contactStatus = "PENDING"
            )
        )

        val res = encounterRepo.resolveOrCreateActiveVisit(pat, explicitAppointmentId = apptId)
        assertTrue(res is AppResult.Success)
        val visit = (res as AppResult.Success).data
        assertEquals(apptId, visit.objectiveId)
    }

    @Test
    fun testMultipleArrivedAppointmentsReturnsConflictErrorAndNoUnlinkedVisit() = runBlocking {
        val pat = "PAT_MULTI_ARRIVED"
        db.appointmentDao().upsert(
            AppointmentEntity(
                id = "APPT_A",
                clinicId = "clinic-A",
                patientId = pat,
                contactStatus = "ARRIVED",
                arrivedAt = System.currentTimeMillis()
            )
        )
        db.appointmentDao().upsert(
            AppointmentEntity(
                id = "APPT_B",
                clinicId = "clinic-A",
                patientId = pat,
                contactStatus = "ARRIVED",
                arrivedAt = System.currentTimeMillis() + 1000L
            )
        )

        val visitsBefore = db.visitDao().getAllOnce()
        assertTrue(visitsBefore.isEmpty())

        val res = encounterRepo.resolveOrCreateActiveVisit(pat)
        assertTrue("Multiple ARRIVED appointments must return ConflictError", res is AppResult.Error)
        val err = (res as AppResult.Error).error
        assertTrue("Error must be AppError.ConflictError", err is AppError.ConflictError)
        assertTrue("Error message must indicate ambiguity", err.message.contains("AMBIGUOUS_ARRIVED_APPOINTMENTS"))

        val visitsAfter = db.visitDao().getAllOnce()
        assertTrue("No unlinked VisitEntity must be created when resolution is ambiguous", visitsAfter.isEmpty())
    }

    @Test
    fun testZeroArrivedAppointmentsCreatesUnlinkedWalkInVisit() = runBlocking {
        val pat = "PAT_WALKIN"
        val res = encounterRepo.resolveOrCreateActiveVisit(pat)
        assertTrue(res is AppResult.Success)
        val visit = (res as AppResult.Success).data
        assertNull("Walk-in visit must have null objectiveId", visit.objectiveId)
    }

    @Test
    fun testExistingOpenVisitReused() = runBlocking {
        val pat = "PAT_REUSE"
        val res1 = encounterRepo.resolveOrCreateActiveVisit(pat)
        assertTrue(res1 is AppResult.Success)
        val visit1 = (res1 as AppResult.Success).data

        val res2 = encounterRepo.resolveOrCreateActiveVisit(pat)
        assertTrue(res2 is AppResult.Success)
        val visit2 = (res2 as AppResult.Success).data

        assertEquals("Same open Visit ID must be reused", visit1.id, visit2.id)
    }

    @Test
    fun testMultipleOpenVisitsResolutionAndConflict() = runBlocking {
        val pat = "PAT_MULTI"
        val clinicId = "clinic-A"
        val appt1 = AppointmentEntity(id = "APPT_1", clinicId = clinicId, patientId = pat, contactStatus = "PENDING", date = 1000L)
        val appt2 = AppointmentEntity(id = "APPT_2", clinicId = clinicId, patientId = pat, contactStatus = "PENDING", date = 2000L)
        db.appointmentDao().upsert(appt1)
        db.appointmentDao().upsert(appt2)

        val visit1 = VisitEntity(id = "VIS_1", clinicId = clinicId, patientId = pat, objectiveId = "APPT_1", visitDate = 1000L, status = EncounterStatus.OPEN)
        val visit2 = VisitEntity(id = "VIS_2", clinicId = clinicId, patientId = pat, objectiveId = "APPT_2", visitDate = 2000L, status = EncounterStatus.OPEN)
        db.visitDao().upsert(visit1)
        db.visitDao().upsert(visit2)

        // Resolving with second appointment returns visit2
        val resAppt2 = encounterRepo.resolveOrCreateActiveVisit(pat, explicitAppointmentId = "APPT_2")
        assertTrue(resAppt2 is AppResult.Success)
        assertEquals("VIS_2", (resAppt2 as AppResult.Success).data.id)

        // Resolving with no appointment fails with MULTIPLE_OPEN_VISITS (ConflictError)
        val resNone = encounterRepo.resolveOrCreateActiveVisit(pat)
        assertTrue(resNone is AppResult.Error)
        assertTrue((resNone as AppResult.Error).error is AppError.ConflictError)
        assertTrue(resNone.error.message.contains("MULTIPLE_OPEN_VISITS"))
    }

    @Test
    fun testClosedVisitTriggersNewVisitCreation() = runBlocking {
        val pat = "PAT_CLOSED"
        val res1 = encounterRepo.resolveOrCreateActiveVisit(pat)
        assertTrue(res1 is AppResult.Success)
        val visit1 = (res1 as AppResult.Success).data

        // Close the visit
        db.visitDao().upsert(visit1.copy(isClosed = true))

        val res2 = encounterRepo.resolveOrCreateActiveVisit(pat)
        assertTrue(res2 is AppResult.Success)
        val visit2 = (res2 as AppResult.Success).data

        assertNotEquals("Closed visit must not be reused", visit1.id, visit2.id)
    }

    @Test
    fun testVisitViewDeniedBlocksRead() = runBlocking {
        val customAccessPolicy = object : AccessPolicy {
            override fun can(capability: Capability, session: ClinicSession): Boolean {
                return capability != Capability.VISIT_VIEW
            }
        }
        val customRepo = EncounterRepository(
            db = db,
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            syncManagerLazy = Lazy { syncManager },
            accessPolicy = customAccessPolicy
        )

        db.visitDao().upsert(VisitEntity(id = "VIS_SECRET", clinicId = "clinic-A", patientId = "PAT_SEC"))

        val visit = customRepo.getVisitById("VIS_SECRET")
        assertNull("Read must be blocked when VISIT_VIEW is denied", visit)

        val patientVisits = customRepo.getVisitsByPatientOnce("PAT_SEC")
        assertTrue("Read must be empty when VISIT_VIEW is denied", patientVisits.isEmpty())
    }

    @Test
    fun testVisitCreateDeniedBlocksCreation() = runBlocking {
        val customAccessPolicy = object : AccessPolicy {
            override fun can(capability: Capability, session: ClinicSession): Boolean {
                return capability != Capability.VISIT_CREATE
            }
        }
        val customRepo = EncounterRepository(
            db = db,
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            syncManagerLazy = Lazy { syncManager },
            accessPolicy = customAccessPolicy
        )

        val res = customRepo.resolveOrCreateActiveVisit("PAT_NEW")
        assertTrue(res is AppResult.Error)
        assertTrue((res as AppResult.Error).error is AppError.AuthError)
    }

    @Test
    fun testVisitEditDeniedBlocksMutationAndDeletion() = runBlocking {
        val customAccessPolicy = object : AccessPolicy {
            override fun can(capability: Capability, session: ClinicSession): Boolean {
                return capability != Capability.VISIT_EDIT
            }
        }
        val customClinicalRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = encounterRepo,
            toothDao = db.toothRecordDao(),
            mediaDao = db.mediaDao(),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = Lazy { syncManager },
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            ledgerEngine = mockk(relaxed = true),
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            accessPolicy = customAccessPolicy
        )

        val visit = VisitEntity(id = "VIS_TO_EDIT", clinicId = "clinic-A", patientId = "PAT_EDIT")
        db.visitDao().upsert(visit)

        val upsertRes = customClinicalRepo.upsertVisit(visit.copy(notes = "Edited notes"))
        assertTrue(upsertRes is AppResult.Error)
        assertTrue((upsertRes as AppResult.Error).error is AppError.AuthError)

        val deleteRes = customClinicalRepo.deleteVisit("VIS_TO_EDIT")
        assertTrue(deleteRes is AppResult.Error)
        assertTrue((deleteRes as AppResult.Error).error is AppError.AuthError)
    }

    @Test
    fun testTenantIsolationForVisits() = runBlocking {
        db.visitDao().upsert(
            VisitEntity(id = "VIS_CLINIC_A", clinicId = "clinic-A", patientId = "PAT_A", visitDate = 1_000L)
        )
        db.visitDao().upsert(
            VisitEntity(id = "VIS_CLINIC_B", clinicId = "clinic-B", patientId = "PAT_A", visitDate = 2_000L)
        )

        assertEquals(listOf("VIS_CLINIC_A"), encounterRepo.getVisitsByPatientOnce("PAT_A").map { it.id })
        assertEquals(listOf("VIS_CLINIC_A"), encounterRepo.getAllVisitsOnce().map { it.id })
        assertEquals(listOf("VIS_CLINIC_A"), encounterRepo.getVisitsSinceOnce(0L).map { it.id })
        assertEquals("VIS_CLINIC_A", encounterRepo.getVisitById("VIS_CLINIC_A")?.id)
        assertNull(encounterRepo.getVisitById("VIS_CLINIC_B"))
        assertEquals(listOf("VIS_CLINIC_A"), encounterRepo.visitsFlow("PAT_A").first().map { it.id })
        assertNull(encounterRepo.visitFlow("VIS_CLINIC_B").first())
        assertEquals(
            listOf("VIS_CLINIC_A"),
            encounterRepo.visitsForDateFlow(0L, 3_000L).first().map { it.id }
        )
    }

    @Test
    fun testSentinelCurrentNotPersisted() = runBlocking {
        val res = clinicalRepo.upsertToothRecord(
            ToothRecordEntity(
                id = "REC_SENTINEL",
                visitId = "current",
                clinicId = "clinic-A",
                toothNumber = 16
            )
        )
        assertTrue("Attempt to persist tooth record with visitId='current' must be rejected", res is AppResult.Error)
    }

    @Test
    fun testResolvedVisitIdIsCanonicalAndNotSentinelCurrent() = runBlocking {
        val res = encounterRepo.resolveOrCreateActiveVisit("PAT_CANONICAL_TEST")
        assertTrue(res is AppResult.Success)
        val visit = (res as AppResult.Success).data
        val visitId = visit.id
        assertNotEquals("Resolved visit ID must never be 'current'", "current", visitId)
        assertTrue("Resolved visit ID must be non-blank", visitId.isNotBlank())
        assertTrue("Resolved visit ID must use the canonical VIS_ prefix", visitId.startsWith(IdGenerator.PREFIX_VISIT))
        assertEquals(EncounterStatus.OPEN, visit.status)
        assertNull(visit.attendingProviderId)
    }

    @Test
    fun testFinalizeVisitCanonicalContract() = runBlocking {
        val res = encounterRepo.resolveOrCreateActiveVisit("PAT_FINALIZE_TEST")
        assertTrue(res is AppResult.Success)
        val visit = (res as AppResult.Success).data

        val finalized = visit.copy(
            status = EncounterStatus.COMPLETED,
            isClosed = true,
            updatedAt = System.currentTimeMillis()
        )
        clinicalRepo.upsertVisit(finalized)

        val fetched = clinicalRepo.getVisitById(visit.id)
        assertNotNull(fetched)
        assertEquals(EncounterStatus.COMPLETED, fetched!!.status)
        assertTrue(fetched.isClosed)
    }

    @Test
    fun testProviderIdentitySeparation() = runBlocking {
        val visit = VisitEntity(
            id = "VIS_MULTI_PROV",
            clinicId = "clinic-A",
            patientId = "PAT_PROV",
            status = EncounterStatus.OPEN,
            attendingProviderId = "DOC_ATTENDING"
        )
        db.visitDao().upsert(visit)

        val procRecord = ToothRecordEntity(
            id = "REC_PROV",
            visitId = "VIS_MULTI_PROV",
            clinicId = "clinic-A",
            toothNumber = 16,
            doctorId = "DOC_PERFORMER_SPECIALIST"
        )

        assertEquals("DOC_ATTENDING", visit.attendingProviderId)
        assertEquals("DOC_PERFORMER_SPECIALIST", procRecord.doctorId)
        assertNotEquals(visit.attendingProviderId, procRecord.doctorId)
    }
}
