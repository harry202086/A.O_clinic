package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.AuditActions
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.LedgerEngine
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
class ClosedVisitLateEditTest {

    private lateinit var db: AppDatabase
    private lateinit var clinicalRepo: ClinicalRepository
    private lateinit var encounterRepo: EncounterRepository
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val session = ClinicSession(
            uid = "doc-1",
            email = "doc@clinic.com",
            activeClinicId = "clinic-A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY,
            displayName = "Dr. Alice"
        )
        every { sessionManager.session } returns MutableStateFlow(session)
        every { accessPolicy.can(any(), any()) } returns true
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", clinicId = "clinic-A"))

        val syncManager = mockk<SyncManager>(relaxed = true)
        every { syncManager.deviceId } returns "dev-1"

        encounterRepo = EncounterRepository(
            db = db,
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            syncManagerLazy = dagger.Lazy { syncManager },
            accessPolicy = accessPolicy
        )

        val ledgerEngine = LedgerEngine(
            db = db,
            syncManagerLazy = dagger.Lazy { syncManager },
            authManager = authManager,
            sessionManager = sessionManager
        )

        clinicalRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = encounterRepo,
            toothDao = db.toothRecordDao(),
            mediaDao = db.mediaDao(),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = dagger.Lazy { syncManager },
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            ledgerEngine = ledgerEngine,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy
        )
    }

    @After
    fun tearDown() {
        db.close()
        unmockkAll()
    }

    @Test
    fun testClosedVisitExistingSessionChangedNotesAndSnapshotSavesWithEditAction() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_1", null)
        val visit = (visitRes as AppResult.Success).data

        val initialSave = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(shade = "A1"),
            cost = 100.0
        )
        assertTrue(initialSave is AppResult.Success)
        val (_, record) = (initialSave as AppResult.Success).data

        db.visitDao().upsert(visit.copy(isClosed = true))

        val editSave = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(shade = "A2"),
            cost = 100.0,
            existingRecordId = record.id
        )

        assertTrue("Late edit on closed visit with existing session must succeed", editSave is AppResult.Success)
        val (_, updatedRecord) = (editSave as AppResult.Success).data

        val parsedDetails = ProcedureDetails.parse(updatedRecord.detailsJson, ProcedureType.FILLING) as ProcedureDetails.FillingDetails
        assertEquals("A2", parsedDetails.shade)

        val auditLogs = db.auditLogDao().getAllOnce("clinic-A")
        val latestAudit = auditLogs.maxByOrNull { it.timestamp }
        assertNotNull(latestAudit)
        assertEquals(AuditActions.EDIT_PROCEDURE_AFTER_CLOSE, latestAudit!!.action)
        assertEquals(visit.id, latestAudit.oldValue)
    }

    @Test
    fun testClosedVisitNoExistingSessionThrowsImmutabilityViolation() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_1", null)
        val visit = (visitRes as AppResult.Success).data
        db.visitDao().upsert(visit.copy(isClosed = true))

        val result = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 100.0
        )

        assertTrue("Save on closed visit without existing session must return AppResult.Error", result is AppResult.Error)
        val errorMsg = (result as AppResult.Error).error.message
        assertTrue("Error message must contain CLOSED_ENCOUNTER_IMMUTABILITY_VIOLATION", errorMsg.contains("CLOSED_ENCOUNTER_IMMUTABILITY_VIOLATION"))
    }

    @Test
    fun testClosedVisitChangedCostThrowsFinancialImmutabilityViolation() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_1", null)
        val visit = (visitRes as AppResult.Success).data

        val initialSave = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 100.0
        )
        val (_, record) = (initialSave as AppResult.Success).data

        db.visitDao().upsert(visit.copy(isClosed = true))

        val result = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(shade = "A2"),
            cost = 150.0,
            existingRecordId = record.id
        )

        assertTrue("Cost change on closed visit must return AppResult.Error", result is AppResult.Error)
        val errorMsg = (result as AppResult.Error).error.message
        assertTrue("Error message must contain FINANCIAL_IMMUTABILITY_VIOLATION", errorMsg.contains("FINANCIAL_IMMUTABILITY_VIOLATION"))
    }

    @Test
    fun testOpenVisitUnchangedBehaviorSaveProcedureAuditAction() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_1", null)
        val visit = (visitRes as AppResult.Success).data

        val saveRes = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 100.0
        )
        assertTrue(saveRes is AppResult.Success)

        val auditLogs = db.auditLogDao().getAllOnce("clinic-A")
        val latestAudit = auditLogs.maxByOrNull { it.timestamp }
        assertNotNull(latestAudit)
        assertEquals(AuditActions.SAVE_PROCEDURE, latestAudit!!.action)
    }
}
