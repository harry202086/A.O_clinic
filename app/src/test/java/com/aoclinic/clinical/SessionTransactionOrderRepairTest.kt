package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.room.Upsert
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import dagger.Lazy
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class SessionTransactionOrderRepairTest {

    private lateinit var db: AppDatabase
    
    private val encounterRepo = mockk<EncounterRepository>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val ledgerEngine = mockk<LedgerEngine>(relaxed = true)
    private val logicalClockProvider = mockk<LogicalClockProvider>(relaxed = true)
    private val accessPolicy = DefaultAccessPolicy()
    
    private lateinit var clinicalRepo: ClinicalRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        coEvery { logicalClockProvider.nextClock() } returns 1L

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                activeClinicId = "clinic-A",
                email = "doctor@aoclinic.com",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )
        every { syncManager.deviceId } returns "dev-1"

        clinicalRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = encounterRepo,
            toothDao = db.toothRecordDao(),
            mediaDao = mockk(relaxed = true),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = Lazy { syncManager },
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            logicalClockProvider = logicalClockProvider,
            ledgerEngine = ledgerEngine,
            appointmentDao = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testUpdatingToothRecordPreservesDependentTreatmentSessions() = runBlocking {
        val visitId = "VIS_UPSERT"
        val recordId = "REC_UPSERT"
        db.visitDao().upsert(VisitEntity(id = visitId, clinicId = "clinic-A", patientId = "PAT_UPSERT", visitDate = 1000L))
        val record = ToothRecordEntity(
            id = recordId,
            visitId = visitId,
            clinicId = "clinic-A",
            toothNumber = 11,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE
        )
        db.toothRecordDao().upsert(record)
        db.treatmentSessionDao().upsert(
            TreatmentSessionEntity(
                id = "SESSION_UPSERT",
                procedureId = recordId,
                visitId = visitId,
                timestamp = 1000L,
                notes = "Keep child row"
            )
        )

        db.toothRecordDao().upsert(record.copy(status = RecordStatus.COMPLETED))

        assertEquals(RecordStatus.COMPLETED, db.toothRecordDao().getByIdOnce(recordId)!!.status)
        assertEquals("SESSION_UPSERT", db.treatmentSessionDao().getForProcedure(recordId).single().id)
    }

    @Test
    fun testNewProcedure_ToothRecordPersistedBeforeSession_AndProcedureIdMatches() = runBlocking {
        val patientId = "PAT_NEW_1"
        val visitId = "VIS_1"
        val visit = VisitEntity(id = visitId, clinicId = "clinic-A", patientId = patientId, visitDate = 1000L)
        
        coEvery { encounterRepo.resolveOrCreateActiveVisit(patientId, null) } returns AppResult.Success(visit)

        val res = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(notes = "Composite filling"),
            cost = 100.0
        )

        assertTrue("New procedure save must succeed", res is AppResult.Success)
        val (_, toothRecord) = (res as AppResult.Success).data

        val persistedRecord = db.toothRecordDao().getByIdOnce(toothRecord.id)
        val persistedSessions = db.treatmentSessionDao().getForProcedure(toothRecord.id)
        assertNotNull("Parent ToothRecord must be persisted", persistedRecord)
        assertEquals("Session must reference the persisted ToothRecord", toothRecord.id, persistedSessions.single().procedureId)
        assertEquals("Session visitId must equal Visit ID", visitId, persistedSessions.single().visitId)
    }

    @Test
    fun testExistingProcedure_SaveSucceeds_AndPreservesSessions() = runBlocking {
        val patientId = "PAT_EXIST_1"
        val visitId = "VIS_1"
        val procId = "PROC_EXISTING_1"
        val visit = VisitEntity(id = visitId, clinicId = "clinic-A", patientId = patientId, visitDate = 1000L)
        val existingRecord = ToothRecordEntity(
            id = procId,
            visitId = visitId,
            clinicId = "clinic-A",
            toothNumber = 11,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            cost = 500.0,
            detailsJson = "{}"
        )

        db.visitDao().upsert(visit)
        db.toothRecordDao().upsert(existingRecord)

        val details = ProcedureDetails.RctDetails(
            notes = "Updated session notes",
            sessions = listOf(TreatmentSession(id = "SESS_1", visitId = visitId, date = 1000L, notes = "Prev notes"))
        )

        val res = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 11,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = details,
            cost = 500.0,
            existingRecordId = procId
        )

        assertTrue("Existing procedure save must succeed", res is AppResult.Success)

        val persistedRecord = db.toothRecordDao().getByIdOnce(procId)
        val persistedSessions = db.treatmentSessionDao().getForProcedure(procId)
        assertNotNull(persistedRecord)
        assertTrue(persistedSessions.any { it.id == "SESS_1" && it.procedureId == procId })
    }

    @Test
    fun testSameProcedure_SameVisit_UpdatesSession_DifferentVisit_AddsSession() = runBlocking {
        val patientId = "PAT_SESS_1"
        val visitId1 = "VIS_1"
        val visitId2 = "VIS_2"
        val procId = "PROC_SESS_1"

        val visit1 = VisitEntity(id = visitId1, clinicId = "clinic-A", patientId = patientId, visitDate = 1000L)
        val visit2 = VisitEntity(id = visitId2, clinicId = "clinic-A", patientId = patientId, visitDate = 2000L)

        db.visitDao().upsert(visit1)
        db.visitDao().upsert(visit2)

        // 1. Same Visit edit -> matchedSessionIndex >= 0, updates existing session
        val existingRecord1 = ToothRecordEntity(
            id = procId,
            visitId = visitId1,
            clinicId = "clinic-A",
            toothNumber = 21,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            cost = 300.0
        )
        db.toothRecordDao().upsert(existingRecord1)

        val detailsV1 = ProcedureDetails.RctDetails(
            notes = "V1 edit",
            sessions = listOf(TreatmentSession(id = "SESS_V1", visitId = visitId1, date = 1000L, notes = "Original"))
        )

        val resSameVisit = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId1,
            toothNumber = 21,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = detailsV1,
            cost = 300.0,
            existingRecordId = procId
        )
        assertTrue(resSameVisit is AppResult.Success)

        val sessionsSameVisit = db.treatmentSessionDao().getForProcedure(procId)
        assertEquals(1, sessionsSameVisit.size)
        assertEquals("SESS_V1", sessionsSameVisit.single().id)

        // 2. Different Visit edit -> adds a new session on the same record
        val detailsV2 = ProcedureDetails.RctDetails(
            notes = "V2 edit",
            sessions = listOf(
                TreatmentSession(id = "SESS_V1", visitId = visitId1, date = 1000L, notes = "Original"),
                TreatmentSession(id = "SESS_V2", visitId = visitId2, date = 2000L, notes = "New session")
            )
        )

        val resDiffVisit = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId2,
            toothNumber = 21,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = detailsV2,
            cost = 300.0,
            existingRecordId = procId
        )
        assertTrue(resDiffVisit is AppResult.Success)
        assertEquals(visitId1, db.toothRecordDao().getByIdOnce(procId)!!.visitId)
        assertEquals(2, db.treatmentSessionDao().getForProcedure(procId).size)
    }

    @Test
    fun testFinancialBehavior_NoClinicalProcedureCreated() = runBlocking {
        val patientId = "PAT_FIN_1"
        val visitId = "VIS_1"
        val visit = VisitEntity(id = visitId, clinicId = "clinic-A", patientId = patientId, visitDate = 1000L)

        coEvery { encounterRepo.resolveOrCreateActiveVisit(patientId, null) } returns AppResult.Success(visit)

        val res = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            toothNumber = 46,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(notes = "Filling"),
            cost = 250.0
        )

        assertTrue(res is AppResult.Success)
        val (_, toothRecord) = (res as AppResult.Success).data

        // Financial charge via LedgerEngine must be called
        coVerify(exactly = 1) {
            ledgerEngine.chargeForProcedure(
                recordId = toothRecord.id,
                patientId = patientId,
                visitId = visitId,
                cost = 250.0,
                discount = 0.0,
                doctorId = any(),
                labFee = 0.0,
                labOrderId = null,
                date = 1000L
            )
        }

        // ClinicalProcedureEntity MUST NOT be created
        assertTrue("Legacy save path must not create a ClinicalProcedureEntity", db.clinicalProcedureDao().getAllOnce().isEmpty())
    }
}
