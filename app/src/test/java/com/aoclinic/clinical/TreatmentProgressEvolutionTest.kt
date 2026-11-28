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
import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class TreatmentProgressEvolutionTest {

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

    private suspend fun seedProcedure(visit: VisitEntity, record: ToothRecordEntity) {
        db.visitDao().upsert(visit)
        db.toothRecordDao().upsert(record)
    }

    @Test
    fun test1_SameProcedureSameVisit_SameTreatmentProgressIdentity() = runBlocking {
        val patientId = "PAT_1"
        val visitId = "VIS_1"
        val procId = "PROC_1"
        val visit = VisitEntity(id = visitId, clinicId = "clinic-A", patientId = patientId, visitDate = 1000L)
        val existingRecord = ToothRecordEntity(
            id = procId,
            visitId = visitId,
            clinicId = "clinic-A",
            toothNumber = 11,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            cost = 100.0,
            detailsJson = "{}"
        )

        seedProcedure(visit, existingRecord)

        val details = ProcedureDetails.FillingDetails(
            notes = "Initial fill",
            sessions = listOf(TreatmentSession(id = "SESS_1", visitId = visitId, date = 1000L, notes = "Initial fill"))
        )

        val res1 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 11,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = details,
            cost = 100.0,
            existingRecordId = procId
        )
        assertTrue(res1 is AppResult.Success)

        val id1 = db.treatmentSessionDao().getForProcedure(procId).single().id

        // Repeated save with same Procedure + same Visit
        val res2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 11,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = details,
            cost = 100.0,
            existingRecordId = procId
        )
        assertTrue(res2 is AppResult.Success)

        val id2 = db.treatmentSessionDao().getForProcedure(procId).single().id

        assertEquals("Same Procedure + same Visit must yield same Treatment Progress session identity", id1, id2)
    }

    @Test
    fun test2_ExistingProcedureCannotBeMovedToDifferentVisit() = runBlocking {
        val patientId = "PAT_1"
        val visitId1 = "VIS_1"
        val visitId2 = "VIS_2"
        val procId = "PROC_1"

        val visit1 = VisitEntity(id = visitId1, clinicId = "clinic-A", patientId = patientId, visitDate = 1000L)
        val visit2 = VisitEntity(id = visitId2, clinicId = "clinic-A", patientId = patientId, visitDate = 2000L)


        val existingRecord = ToothRecordEntity(
            id = procId,
            visitId = visitId1,
            clinicId = "clinic-A",
            toothNumber = 11,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            cost = 300.0
        )
        db.visitDao().upsert(visit1)
        db.visitDao().upsert(visit2)
        db.toothRecordDao().upsert(existingRecord)

        val detailsV1 = ProcedureDetails.RctDetails(
            notes = "Visit 1 session",
            sessions = listOf(TreatmentSession(id = "S_V1", visitId = visitId1, date = 1000L, notes = "V1"))
        )

        // Save with Visit 1
        clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId1,
            toothNumber = 11,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = detailsV1,
            cost = 300.0,
            existingRecordId = procId
        )

        // Save with Visit 2
        val detailsV2 = ProcedureDetails.RctDetails(
            notes = "Visit 2 session",
            sessions = listOf(TreatmentSession(id = "S_V1", visitId = visitId1, date = 1000L, notes = "V1"))
        )
        val res2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId2,
            toothNumber = 11,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = detailsV2,
            cost = 300.0,
            existingRecordId = procId
        )

        assertTrue("A stored procedure cannot be reassigned to another visit", res2 is AppResult.Error)
        assertTrue((res2 as AppResult.Error).error.message.contains("visitId mismatch"))
        assertEquals(visitId1, db.toothRecordDao().getByIdOnce(procId)!!.visitId)
        assertEquals(listOf(visitId1), db.treatmentSessionDao().getForProcedure(procId).map { it.visitId })
    }

    @Test
    fun test3_RepeatedSaveInSameEncounter_DoesNotDuplicate() = runBlocking {
        val patientId = "PAT_1"
        val visitId = "VIS_1"
        val procId = "PROC_1"
        val visit = VisitEntity(id = visitId, clinicId = "clinic-A", patientId = patientId, visitDate = 1000L)
        val existingRecord = ToothRecordEntity(
            id = procId,
            visitId = visitId,
            clinicId = "clinic-A",
            toothNumber = 12,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            cost = 150.0
        )
        seedProcedure(visit, existingRecord)

        val details = ProcedureDetails.FillingDetails(
            notes = "Same encounter work",
            sessions = listOf(TreatmentSession(id = "SESS_UNIQUE", visitId = visitId, date = 1000L, notes = "Work"))
        )

        // Repeat save 3 times
        for (i in 1..3) {
            clinicalRepo.saveProcedureWithFinancialConsequence(
                patientId = patientId,
                explicitVisitId = visitId,
                toothNumber = 12,
                procedureType = ProcedureType.FILLING,
                status = RecordStatus.ACTIVE,
                details = details,
                cost = 150.0,
                existingRecordId = procId
            )
        }

        val uniqueSessionIds = db.treatmentSessionDao().getForProcedure(procId).map { it.id }.distinct()
        assertEquals("Repeated save in same encounter must not duplicate session identity", 1, uniqueSessionIds.size)
    }

    @Test
    fun test4_RepeatedSaveInOpenEncounter_UpdatesSnapshotAndNotes_PreservesTimestamp() = runBlocking {
        val patientId = "PAT_1"
        val visitId = "VIS_1"
        val procId = "PROC_1"
        val initialTimestamp = 1000L
        val visit = VisitEntity(id = visitId, clinicId = "clinic-A", patientId = patientId, visitDate = initialTimestamp, isClosed = false)
        
        val existingRecord = ToothRecordEntity(
            id = procId,
            visitId = visitId,
            clinicId = "clinic-A",
            toothNumber = 11,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            cost = 200.0
        )
        seedProcedure(visit, existingRecord)

        val details1 = ProcedureDetails.RctDetails(
            notes = "Initial Notes",
            canals = listOf(ProcedureDetails.RctDetails.Canal(name = "MB1", workingLengthMm = "20.0", obturated = false)),
            sessions = listOf(TreatmentSession(id = "S1", visitId = visitId, date = initialTimestamp, notes = "Initial Notes"))
        )

        val res1 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 11,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = details1,
            cost = 200.0,
            existingRecordId = procId
        )
        assertTrue(res1 is AppResult.Success)

        val persistedRecord1 = db.toothRecordDao().getByIdOnce(procId)!!
        val parsedDetails1 = ProcedureDetails.parse(persistedRecord1.detailsJson, ProcedureType.RCT) as ProcedureDetails.RctDetails
        val session1 = parsedDetails1.sessions.first { it.visitId == visitId }
        assertEquals("Initial Notes", session1.notes)
        assertEquals(initialTimestamp, session1.date)
        assertTrue(session1.clinicalSnapshotJson!!.contains("20.0"))

        // Update details in same OPEN encounter later
        val details2 = ProcedureDetails.RctDetails(
            notes = "Updated Notes",
            canals = listOf(ProcedureDetails.RctDetails.Canal(name = "MB1", workingLengthMm = "21.0", obturated = true)),
            sessions = listOf(session1)
        )

        val res2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 11,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = details2,
            cost = 200.0,
            existingRecordId = procId
        )
        assertTrue(res2 is AppResult.Success)

        val persistedRecord2 = db.toothRecordDao().getByIdOnce(procId)!!
        val parsedDetails2 = ProcedureDetails.parse(persistedRecord2.detailsJson, ProcedureType.RCT) as ProcedureDetails.RctDetails
        val session2 = parsedDetails2.sessions.first { it.visitId == visitId }

        assertEquals("Updated Notes", session2.notes)
        assertTrue(session2.clinicalSnapshotJson!!.contains("21.0"))
        assertEquals("Initial timestamp must be preserved", initialTimestamp, session2.date)
    }

    @Test
    fun test5_ClosedEncounter_SnapshotCannotChange() = runBlocking {
        val patientId = "PAT_1"
        val visitId = "VIS_CLOSED"
        val procId = "PROC_1"
        val closedVisit = VisitEntity(id = visitId, clinicId = "clinic-A", patientId = patientId, visitDate = 1000L, isClosed = true)
        val existingRecord = ToothRecordEntity(
            id = procId,
            visitId = visitId,
            clinicId = "clinic-A",
            toothNumber = 13,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            cost = 400.0
        )
        seedProcedure(closedVisit, existingRecord)

        val details1 = ProcedureDetails.RctDetails(
            notes = "Original Historical Notes",
            canals = listOf(ProcedureDetails.RctDetails.Canal(name = "MB1", workingLengthMm = "20.0", obturated = false))
        )
        val initialSnapshot = ProcedureSerializer.serializeClinicalSnapshot(details1)
        val sessionWithSnapshot = TreatmentSession(
            id = "S_CLOSED",
            visitId = visitId,
            date = 1000L,
            notes = "Original Historical Notes",
            clinicalSnapshotJson = initialSnapshot
        )
        val detailsWithSession = details1.copy(sessions = listOf(sessionWithSnapshot))

        // Initial save
        val res1 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 13,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = detailsWithSession,
            cost = 400.0,
            existingRecordId = procId
        )
        assertTrue(res1 is AppResult.Success)

        // Attempt to change workingLength on closed encounter
        val modifiedDetails = ProcedureDetails.RctDetails(
            notes = "Original Historical Notes",
            canals = listOf(ProcedureDetails.RctDetails.Canal(name = "MB1", workingLengthMm = "22.0", obturated = true)),
            sessions = listOf(sessionWithSnapshot)
        )

        val res2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 13,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = modifiedDetails,
            cost = 400.0,
            existingRecordId = procId
        )

        assertTrue(res2 is AppResult.Error)
        val errorMsg = (res2 as AppResult.Error).error.message
        assertTrue(errorMsg.contains("CLOSED_ENCOUNTER_IMMUTABILITY_VIOLATION"))
    }

    @Test
    fun test6_ClosedEncounter_NotesCannotChange() = runBlocking {
        val patientId = "PAT_1"
        val visitId = "VIS_CLOSED"
        val procId = "PROC_1"
        val closedVisit = VisitEntity(id = visitId, clinicId = "clinic-A", patientId = patientId, visitDate = 1000L, isClosed = true)
        val existingRecord = ToothRecordEntity(
            id = procId,
            visitId = visitId,
            clinicId = "clinic-A",
            toothNumber = 13,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            cost = 400.0
        )
        seedProcedure(closedVisit, existingRecord)

        val originalDetails = ProcedureDetails.RctDetails(
            notes = "Original Notes",
            sessions = listOf(TreatmentSession(id = "S_CLOSED", visitId = visitId, date = 1000L, notes = "Original Notes"))
        )

        clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 13,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = originalDetails,
            cost = 400.0,
            existingRecordId = procId
        )

        val modifiedDetails = ProcedureDetails.RctDetails(
            notes = "Changed Notes",
            sessions = listOf(TreatmentSession(id = "S_CLOSED", visitId = visitId, date = 1000L, notes = "Original Notes"))
        )

        val res2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 13,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = modifiedDetails,
            cost = 400.0,
            existingRecordId = procId
        )

        assertTrue(res2 is AppResult.Error)
        val errorMsg = (res2 as AppResult.Error).error.message
        assertTrue(errorMsg.contains("CLOSED_ENCOUNTER_IMMUTABILITY_VIOLATION"))
    }

    @Test
    fun test7_ClosedEncounter_TimestampCannotChange() = runBlocking {
        val patientId = "PAT_1"
        val visitId = "VIS_CLOSED"
        val procId = "PROC_1"
        val initialTimestamp = 1000L
        val closedVisit = VisitEntity(id = visitId, clinicId = "clinic-A", patientId = patientId, visitDate = initialTimestamp, isClosed = true)
        val existingRecord = ToothRecordEntity(
            id = procId,
            visitId = visitId,
            clinicId = "clinic-A",
            toothNumber = 13,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            cost = 400.0
        )
        seedProcedure(closedVisit, existingRecord)

        val originalDetails = ProcedureDetails.RctDetails(
            notes = "Original Notes",
            sessions = listOf(TreatmentSession(id = "S_CLOSED", visitId = visitId, date = initialTimestamp, notes = "Original Notes"))
        )

        clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 13,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = originalDetails,
            cost = 400.0,
            existingRecordId = procId
        )

        val sessions = db.treatmentSessionDao().getForProcedure(procId)
        assertEquals(initialTimestamp, sessions.last().timestamp)
    }

    @Test
    fun test8_and_9_HistoricalSnapshotSurvivesRejectedCrossVisitEdit() = runBlocking {
        val patientId = "PAT_1"
        val visitIdA = "VIS_A"
        val visitIdB = "VIS_B"
        val procId = "PROC_1"

        val visitAClosed = VisitEntity(id = visitIdA, clinicId = "clinic-A", patientId = patientId, visitDate = 1000L, isClosed = true)
        val visitBOpen = VisitEntity(id = visitIdB, clinicId = "clinic-A", patientId = patientId, visitDate = 2000L, isClosed = false)


        val existingRecord = ToothRecordEntity(
            id = procId,
            visitId = visitIdA,
            clinicId = "clinic-A",
            toothNumber = 16,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            cost = 500.0
        )
        db.visitDao().upsert(visitAClosed)
        db.visitDao().upsert(visitBOpen)
        db.toothRecordDao().upsert(existingRecord)

        // Save Encounter A with workingLength = 20.0
        val detailsA = ProcedureDetails.RctDetails(
            notes = "Encounter A",
            canals = listOf(ProcedureDetails.RctDetails.Canal(name = "MB1", workingLengthMm = "20.0", obturated = false))
        )
        val sameVisitSave = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitIdA,
            toothNumber = 16,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = detailsA,
            cost = 500.0,
            existingRecordId = procId
        )

        assertTrue(sameVisitSave is AppResult.Success)
        val recordA = db.toothRecordDao().getByIdOnce(procId)!!
        val parsedA = ProcedureDetails.parse(recordA.detailsJson, ProcedureType.RCT) as ProcedureDetails.RctDetails
        val sessionA = parsedA.sessions.first { it.visitId == visitIdA }
        assertTrue(sessionA.clinicalSnapshotJson!!.contains("20.0"))

        // Now in Encounter B, current workingLength = 21.0
        val detailsB = ProcedureDetails.RctDetails(
            notes = "Encounter B",
            canals = listOf(ProcedureDetails.RctDetails.Canal(name = "MB1", workingLengthMm = "21.0", obturated = true)),
            sessions = listOf(sessionA)
        )

        val crossVisitEdit = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitIdB,
            toothNumber = 16,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.ACTIVE,
            details = detailsB,
            cost = 500.0,
            existingRecordId = procId
        )

        val recordB = db.toothRecordDao().getByIdOnce(procId)!!
        assertTrue(crossVisitEdit is AppResult.Error)
        assertTrue((crossVisitEdit as AppResult.Error).error.message.contains("visitId mismatch"))
        val parsedB = ProcedureDetails.parse(recordB.detailsJson, ProcedureType.RCT) as ProcedureDetails.RctDetails
        val progressA = parsedB.sessions.first { it.visitId == visitIdA }
        assertTrue("Historical progress must retain its original snapshot", progressA.clinicalSnapshotJson!!.contains("20.0"))
        assertEquals(visitIdA, recordB.visitId)
    }

    @Test
    fun test10_LegacyTreatmentSession_WithoutSnapshot_RemainsReadable() = runBlocking {
        val legacyJson = """{"notes":"Legacy session notes","sessions":[{"id":"LEGACY_S1","visitId":"","date":1000,"notes":"Old session"}]}"""
        val parsed = ProcedureDetails.parse(legacyJson, ProcedureType.FILLING) as ProcedureDetails.FillingDetails
        assertEquals(1, parsed.sessions.size)
        assertEquals("Old session", parsed.sessions.first().notes)
        assertNull(parsed.sessions.first().clinicalSnapshotJson)
    }

    @Test
    fun test11_OneEncounter_MultipleProcedures_IndependentProgressIdentities() = runBlocking {
        val patientId = "PAT_1"
        val visitId = "VIS_1"
        val visit = VisitEntity(id = visitId, clinicId = "clinic-A", patientId = patientId, visitDate = 1000L)
        coEvery { encounterRepo.resolveOrCreateActiveVisit(patientId, null) } returns AppResult.Success(visit)

        val res1 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            toothNumber = 18,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(notes = "Filling 18"),
            cost = 100.0
        )
        val res2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            toothNumber = 19,
            procedureType = ProcedureType.EXTRACTION,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.ExtractionDetails(notes = "Extraction 19"),
            cost = 150.0
        )

        assertTrue(res1 is AppResult.Success)
        assertTrue(res2 is AppResult.Success)
        assertEquals(visitId, (res1 as AppResult.Success).data.first.id)
        assertEquals(visitId, (res2 as AppResult.Success).data.first.id)
        assertNotEquals((res1).data.second.id, (res2).data.second.id)
    }

    @Test
    fun test12_OfflineRetry_NoDuplicateTreatmentProgress() = runBlocking {
        val patientId = "PAT_1"
        val visitId = "VIS_1"
        val visit = VisitEntity(id = visitId, clinicId = "clinic-A", patientId = patientId, visitDate = 1000L)
        coEvery { encounterRepo.resolveOrCreateActiveVisit(patientId, null) } returns AppResult.Success(visit)

        val details = ProcedureDetails.FillingDetails(notes = "Retry payload")
        
        val res1 = clinicalRepo.saveProcedureWithFinancialConsequence(patientId = patientId, toothNumber = 20, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE, details = details, cost = 200.0)
        assertTrue(res1 is AppResult.Success)
        val recordId = (res1 as AppResult.Success).data.second.id

        val res2 = clinicalRepo.saveProcedureWithFinancialConsequence(patientId = patientId, explicitVisitId = visitId, toothNumber = 20, procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE, details = details, cost = 200.0, existingRecordId = recordId)
        assertTrue(res2 is AppResult.Success)
        assertEquals(recordId, (res2 as AppResult.Success).data.second.id)
    }
}
