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
class TreatmentCaseRegressionTest {

    private lateinit var db: AppDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
    private lateinit var treatmentCaseRepo: TreatmentCaseRepository
    private lateinit var clinicalRepo: ClinicalRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doctor", clinicId = "clinic-A"))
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
        coEvery { syncManager.pushCase(any(), any()) } just Runs
        coEvery { syncManager.pushToothRecord(any(), any()) } just Runs
        coEvery { syncManager.pushVisit(any(), any()) } just Runs

        treatmentCaseRepo = TreatmentCaseRepository(db, db.treatmentCaseDao(), sessionManager, mockk(relaxed = true), accessPolicy)
        val encounterRepo = EncounterRepository(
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
    fun testCaseCreation() = runBlocking {
        val pat = "PAT_1"
        val caseId = IdGenerator.case()
        val caseEntity = TreatmentCaseEntity(
            id = caseId,
            clinicId = "clinic-A",
            patientId = pat,
            procedureType = ProcedureType.FILLING,
            status = TreatmentCaseStatus.IN_PROGRESS,
            startedAt = System.currentTimeMillis()
        )

        val result = treatmentCaseRepo.upsertCase(caseEntity)
        assertTrue(result is AppResult.Success)

        val persisted = treatmentCaseRepo.getByIdOnce("clinic-A", caseId)
        assertNotNull(persisted)
        assertEquals("clinic-A", persisted!!.clinicId)
        assertEquals(pat, persisted.patientId)
        assertEquals(TreatmentCaseStatus.IN_PROGRESS, persisted.status)

        val pendingPushes = db.pendingPushDao().getAll()
        assertTrue(pendingPushes.any { it.documentId == caseId && it.collection == "treatment_cases" })
    }

    @Test
    fun testLastProcedureAbandonment() = runBlocking {
        val pat = "PAT_2"
        val visitId = "VIS_1"
        val caseId = IdGenerator.case()
        db.visitDao().upsert(VisitEntity(id = visitId, clinicId = "clinic-A", patientId = pat))
        
        val caseEntity = TreatmentCaseEntity(
            id = caseId,
            clinicId = "clinic-A",
            patientId = pat,
            procedureType = ProcedureType.FILLING,
            status = TreatmentCaseStatus.IN_PROGRESS
        )
        treatmentCaseRepo.upsertCase(caseEntity)

        val p1 = ToothRecordEntity(id = "P1", visitId = visitId, caseId = caseId, clinicId = "clinic-A", toothNumber = 16, status = RecordStatus.ACTIVE)
        val p2 = ToothRecordEntity(id = "P2", visitId = visitId, caseId = caseId, clinicId = "clinic-A", toothNumber = 17, status = RecordStatus.ACTIVE)
        val p3 = ToothRecordEntity(id = "P3", visitId = visitId, caseId = caseId, clinicId = "clinic-A", toothNumber = 18, status = RecordStatus.ACTIVE)

        db.toothRecordDao().upsert(p1)
        db.toothRecordDao().upsert(p2)
        db.toothRecordDao().upsert(p3)

        // Delete procedure #1
        clinicalRepo.deleteToothRecord(p1.id)
        assertEquals(TreatmentCaseStatus.IN_PROGRESS, treatmentCaseRepo.getByIdOnce("clinic-A", caseId)?.status)

        // Delete procedure #2
        clinicalRepo.deleteToothRecord(p2.id)
        assertEquals(TreatmentCaseStatus.IN_PROGRESS, treatmentCaseRepo.getByIdOnce("clinic-A", caseId)?.status)

        // Delete procedure #3 (last)
        clinicalRepo.deleteToothRecord(p3.id)
        assertEquals(TreatmentCaseStatus.ABANDONED, treatmentCaseRepo.getByIdOnce("clinic-A", caseId)?.status)
    }

    @Test
    fun testCancelledVsDeleted() = runBlocking {
        val pat = "PAT_3"
        val visitId = "VIS_1"
        val caseId = IdGenerator.case()
        db.visitDao().upsert(VisitEntity(id = visitId, clinicId = "clinic-A", patientId = pat))

        val caseEntity = TreatmentCaseEntity(
            id = caseId,
            clinicId = "clinic-A",
            patientId = pat,
            procedureType = ProcedureType.FILLING,
            status = TreatmentCaseStatus.IN_PROGRESS
        )
        treatmentCaseRepo.upsertCase(caseEntity)

        val p1 = ToothRecordEntity(id = "P1", visitId = visitId, caseId = caseId, clinicId = "clinic-A", toothNumber = 16, status = RecordStatus.ACTIVE)
        db.toothRecordDao().upsert(p1)

        // Cancel procedure (not delete)
        db.toothRecordDao().upsert(p1.copy(status = RecordStatus.CANCELLED))

        assertEquals(RecordStatus.CANCELLED, db.toothRecordDao().getByIdOnce("P1")?.status)
        assertFalse(db.toothRecordDao().getByIdOnce("P1")!!.isDeleted)
        assertEquals(TreatmentCaseStatus.IN_PROGRESS, treatmentCaseRepo.getByIdOnce("clinic-A", caseId)?.status)
    }

    @Test
    fun testCompletedAndAbandonedCaseProtection() = runBlocking {
        val pat = "PAT_4"
        val visitId = "VIS_1"
        val compCaseId = IdGenerator.case()
        val abanCaseId = IdGenerator.case()
        db.visitDao().upsert(VisitEntity(id = visitId, clinicId = "clinic-A", patientId = pat))

        treatmentCaseRepo.upsertCase(TreatmentCaseEntity(id = compCaseId, clinicId = "clinic-A", patientId = pat, status = TreatmentCaseStatus.COMPLETED))
        treatmentCaseRepo.upsertCase(TreatmentCaseEntity(id = abanCaseId, clinicId = "clinic-A", patientId = pat, status = TreatmentCaseStatus.ABANDONED))

        // Attempt save procedure into COMPLETED case
        val resComp = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = pat,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 100.0,
            discount = 0.0,
            doctorId = "doc1",
            doctorShare = 0.0,
            labFee = 0.0,
            selectedCaseId = compCaseId
        )
        assertTrue(resComp is AppResult.Error)
        assertEquals(TreatmentCaseStatus.COMPLETED, treatmentCaseRepo.getByIdOnce("clinic-A", compCaseId)?.status)

        // Attempt save procedure into ABANDONED case
        val resAban = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = pat,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 100.0,
            discount = 0.0,
            doctorId = "doc1",
            doctorShare = 0.0,
            labFee = 0.0,
            selectedCaseId = abanCaseId
        )
        assertTrue(resAban is AppResult.Error)
        assertEquals(TreatmentCaseStatus.ABANDONED, treatmentCaseRepo.getByIdOnce("clinic-A", abanCaseId)?.status)
    }

    @Test
    fun testMultiProcedureMultiToothCase() = runBlocking {
        val pat = "PAT_5"
        val visitId1 = "VIS_1"
        val visitId2 = "VIS_2"
        val caseId = IdGenerator.case()
        db.visitDao().upsert(VisitEntity(id = visitId1, clinicId = "clinic-A", patientId = pat))
        db.visitDao().upsert(VisitEntity(id = visitId2, clinicId = "clinic-A", patientId = pat))

        treatmentCaseRepo.upsertCase(TreatmentCaseEntity(id = caseId, clinicId = "clinic-A", patientId = pat, status = TreatmentCaseStatus.IN_PROGRESS))

        val p1 = ToothRecordEntity(id = "P1", visitId = visitId1, caseId = caseId, clinicId = "clinic-A", toothNumber = 16, status = RecordStatus.ACTIVE)
        val p2 = ToothRecordEntity(id = "P2", visitId = visitId2, caseId = caseId, clinicId = "clinic-A", toothNumber = 26, status = RecordStatus.ACTIVE)
        db.toothRecordDao().upsert(p1)
        db.toothRecordDao().upsert(p2)

        assertEquals(caseId, db.toothRecordDao().getByIdOnce("P1")?.caseId)
        assertEquals(caseId, db.toothRecordDao().getByIdOnce("P2")?.caseId)
        assertEquals(TreatmentCaseStatus.IN_PROGRESS, treatmentCaseRepo.getByIdOnce("clinic-A", caseId)?.status)

        // Delete one procedure -> case remains IN_PROGRESS
        clinicalRepo.deleteToothRecord("P1")
        assertEquals(TreatmentCaseStatus.IN_PROGRESS, treatmentCaseRepo.getByIdOnce("clinic-A", caseId)?.status)
    }

    @Test
    fun testTenantIsolation() = runBlocking {
        val pat = "PAT_6"
        val caseId = IdGenerator.case()
        treatmentCaseRepo.upsertCase(TreatmentCaseEntity(id = caseId, clinicId = "clinic-A", patientId = pat, status = TreatmentCaseStatus.IN_PROGRESS))

        val activeCasesClinicB = treatmentCaseRepo.getActiveCasesForPatientOnce("clinic-B", pat)
        assertTrue(activeCasesClinicB.isEmpty())
    }

    @Test
    fun testNoReopenEntryPoint() {
        val methods = TreatmentCaseRepository::class.java.declaredMethods
        val reopenMethods = methods.filter { it.name.contains("reopen", ignoreCase = true) }
        assertTrue("No reopen entry point must exist in TreatmentCaseRepository", reopenMethods.isEmpty())
    }

    @Test
    fun testUnauthorizedRoleDeniedTreatmentCaseReadAndMutation() = runBlocking {
        val pat = "PAT_UNAUTH"
        val caseId = IdGenerator.case()

        // Switch session role to ASSISTANT
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "ASSISTANT_1",
                activeClinicId = "clinic-A",
                role = UserRole.ASSISTANT,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        // Read operations denied
        val activeCases = treatmentCaseRepo.getActiveCasesForPatientOnce("clinic-A", pat)
        assertTrue(activeCases.isEmpty())

        val caseById = treatmentCaseRepo.getByIdOnce("clinic-A", caseId)
        assertNull(caseById)

        // Mutation operation denied
        val caseEntity = TreatmentCaseEntity(
            id = caseId,
            clinicId = "clinic-A",
            patientId = pat,
            procedureType = ProcedureType.FILLING,
            status = TreatmentCaseStatus.IN_PROGRESS
        )
        val upsertRes = treatmentCaseRepo.upsertCase(caseEntity)
        assertTrue(upsertRes is AppResult.Error)
        assertTrue((upsertRes as AppResult.Error).error is AppError.AuthError)

        val deleteRes = treatmentCaseRepo.deleteCaseLocallyOnly("clinic-A", caseId)
        assertTrue(deleteRes is AppResult.Error)
        assertTrue((deleteRes as AppResult.Error).error is AppError.AuthError)

        val saveProcRes = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = pat,
            explicitVisitId = "VIS_1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 100.0,
            selectedCaseId = caseId
        )
        assertTrue(saveProcRes is AppResult.Error)
        assertTrue((saveProcRes as AppResult.Error).error is AppError.AuthError)
    }

    @Test
    fun testStandaloneProcedureCreateSucceedsWithoutTreatmentCaseEditCapability() = runBlocking {
        val customAccessPolicy = object : AccessPolicy {
            override fun can(capability: Capability, session: ClinicSession): Boolean {
                return when (capability) {
                    Capability.PROCEDURE_CREATE, Capability.PROCEDURE_EDIT, Capability.TREATMENT_CASE_VIEW -> true
                    Capability.TREATMENT_CASE_EDIT -> false
                    else -> false
                }
            }
        }
        val customRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = EncounterRepository(
                db = db,
                visitDao = db.visitDao(),
                appointmentDao = db.appointmentDao(),
                sessionManager = sessionManager,
                clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
                logicalClockProvider = mockk(relaxed = true),
                syncManagerLazy = Lazy { syncManager },
                accessPolicy = customAccessPolicy
            ),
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

        val pat = "PAT_STANDALONE"
        val visitId = "VIS_STANDALONE"
        val caseId = IdGenerator.case()
        db.visitDao().upsert(VisitEntity(id = visitId, clinicId = "clinic-A", patientId = pat))
        db.treatmentCaseDao().upsert(TreatmentCaseEntity(id = caseId, clinicId = "clinic-A", patientId = pat, toothNumber = 16, status = TreatmentCaseStatus.IN_PROGRESS))

        // Save procedure matching existing active case 16 (no new case creation or explicit selectedCaseId)
        val res = customRepo.saveProcedureWithFinancialConsequence(
            patientId = pat,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 100.0
        )
        assertTrue("Standalone procedure creation must succeed with PROCEDURE_CREATE even without TREATMENT_CASE_EDIT", res is AppResult.Success)
    }

    @Test
    fun testStandaloneProcedureEditSucceedsWithoutTreatmentCaseEditCapability() = runBlocking {
        val customAccessPolicy = object : AccessPolicy {
            override fun can(capability: Capability, session: ClinicSession): Boolean {
                return when (capability) {
                    Capability.PROCEDURE_CREATE, Capability.PROCEDURE_EDIT, Capability.TREATMENT_CASE_VIEW -> true
                    Capability.TREATMENT_CASE_EDIT -> false
                    else -> false
                }
            }
        }
        val customRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = EncounterRepository(
                db = db,
                visitDao = db.visitDao(),
                appointmentDao = db.appointmentDao(),
                sessionManager = sessionManager,
                clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
                logicalClockProvider = mockk(relaxed = true),
                syncManagerLazy = Lazy { syncManager },
                accessPolicy = customAccessPolicy
            ),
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

        val pat = "PAT_EDIT_STANDALONE"
        val visitId = "VIS_EDIT"
        val caseId = IdGenerator.case()
        db.visitDao().upsert(VisitEntity(id = visitId, clinicId = "clinic-A", patientId = pat))
        db.treatmentCaseDao().upsert(TreatmentCaseEntity(id = caseId, clinicId = "clinic-A", patientId = pat, toothNumber = 16, status = TreatmentCaseStatus.IN_PROGRESS))

        val existingRecId = "PROC_16"
        db.toothRecordDao().upsert(ToothRecordEntity(id = existingRecId, visitId = visitId, caseId = caseId, clinicId = "clinic-A", toothNumber = 16, status = RecordStatus.ACTIVE))

        // Edit procedure
        val res = customRepo.saveProcedureWithFinancialConsequence(
            patientId = pat,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 150.0,
            existingRecordId = existingRecId
        )
        assertTrue("Procedure edit must succeed with PROCEDURE_EDIT even without TREATMENT_CASE_EDIT", res is AppResult.Success)
    }

    @Test
    fun testProcedureCreateFailsWhenTreatmentCaseMutationRequiredButDenied() = runBlocking {
        val customAccessPolicy = object : AccessPolicy {
            override fun can(capability: Capability, session: ClinicSession): Boolean {
                return when (capability) {
                    Capability.PROCEDURE_CREATE, Capability.PROCEDURE_EDIT, Capability.TREATMENT_CASE_VIEW -> true
                    Capability.TREATMENT_CASE_EDIT -> false
                    else -> false
                }
            }
        }
        val customRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = EncounterRepository(
                db = db,
                visitDao = db.visitDao(),
                appointmentDao = db.appointmentDao(),
                sessionManager = sessionManager,
                clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
                logicalClockProvider = mockk(relaxed = true),
                syncManagerLazy = Lazy { syncManager },
                accessPolicy = customAccessPolicy
            ),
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

        val pat = "PAT_NEW_CASE_DENIED"
        val visitId = "VIS_NEW_CASE"
        db.visitDao().upsert(VisitEntity(id = visitId, clinicId = "clinic-A", patientId = pat))

        // Save procedure with forceNewCase = true (no active case exists)
        val res = customRepo.saveProcedureWithFinancialConsequence(
            patientId = pat,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 100.0,
            forceNewCase = true
        )
        assertTrue("Must fail when case creation requires TREATMENT_CASE_EDIT which is denied", res is AppResult.Error)
        assertTrue((res as AppResult.Error).error is AppError.AuthError)
    }
}
