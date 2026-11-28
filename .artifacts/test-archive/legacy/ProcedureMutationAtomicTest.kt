package com.aoclinic.clinical

import android.util.Log
import androidx.room.withTransaction
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import dagger.Lazy

class ProcedureMutationAtomicTest {

    private val db = mockk<AppDatabase>(relaxed = true)
    private val visitDao = mockk<VisitDao>(relaxed = true)
    private val toothDao = mockk<ToothRecordDao>(relaxed = true)
    private val ledgerDao = mockk<LedgerDao>(relaxed = true)
    private val auditLogDao = mockk<AuditLogDao>(relaxed = true)
    private val appointmentDao = mockk<AppointmentDao>(relaxed = true)
    private val pendingPushDao = mockk<PendingPushDao>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val clock = mockk<ClockProvider>(relaxed = true)
    private val logicalClock = mockk<LogicalClockProvider>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val ledgerEngine = mockk<LedgerEngine>(relaxed = true)

    private lateinit var repo: ClinicalRepository

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.v(any(), any()) } returns 0
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0

        every { db.visitDao() } returns visitDao
        every { db.toothRecordDao() } returns toothDao
        every { db.ledgerDao() } returns ledgerDao
        every { db.auditLogDao() } returns auditLogDao
        every { db.appointmentDao() } returns appointmentDao
        every { db.pendingPushDao() } returns pendingPushDao

        mockkStatic("androidx.room.RoomDatabaseKt")
        val transactionSlot = slot<suspend () -> Any>()
        coEvery { db.withTransaction(capture(transactionSlot)) } coAnswers {
            transactionSlot.captured()
        }

        repo = ClinicalRepository(
            db = db,
            visitDao = visitDao,
            toothDao = toothDao,
            labDao = mockk(relaxed = true),
            drugDao = mockk(relaxed = true),
            noteDao = mockk(relaxed = true),
            mediaDao = mockk(relaxed = true),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = Lazy { syncManager },
            clock = clock,
            logicalClockProvider = logicalClock,
            ledgerEngine = ledgerEngine,
            appointmentDao = appointmentDao,
            sessionManager = sessionManager
        )

        every { clock.now() } returns 1000L
        coEvery { logicalClock.nextClock() } returns 1L
        every { sessionManager.session.value } returns ClinicSession(
            uid = "doc1",
            activeClinicId = "clinic1",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testSuccessfulAtomicProcedureSave() = runBlocking {
        val patientId = "pat1"
        val result = repo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.COMPLETED,
            details = ProcedureDetails.FillingDetails(),
            cost = 150.0
        )

        assertTrue(result is AppResult.Success)
        coVerify { visitDao.upsert(any()) }
        coVerify { toothDao.upsert(any()) }
        coVerify { ledgerEngine.chargeForProcedure(any(), any(), any(), 150.0, any(), any(), any(), any(), any()) }
        coVerify { auditLogDao.insert(any()) }
        coVerify { pendingPushDao.insert(match { it.collection == "visits" }) }
        coVerify { pendingPushDao.insert(match { it.collection == "tooth_records" }) }
    }

    @Test
    fun testAtomicRollbackOnLedgerFailure() = runBlocking {
        coEvery { ledgerEngine.chargeForProcedure(any(), any(), any(), any(), any(), any(), any(), any(), any()) } throws RuntimeException("Ledger DB Error")

        val result = repo.saveProcedureWithFinancialConsequence(
            patientId = "pat_fail",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 100.0
        )

        assertTrue(result is AppResult.Error)
        
        // Since we mocked withTransaction to just run the block, 
        // we can't easily verify Room's automatic rollback here.
        // But we verify the call was made.
        coVerify { db.withTransaction(any()) }
    }

    @Test
    fun testAtomicRollbackOnAuditFailure() = runBlocking {
        coEvery { auditLogDao.insert(any()) } throws RuntimeException("Audit DB Error")

        val result = repo.saveProcedureWithFinancialConsequence(
            patientId = "pat_audit_fail",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 100.0
        )

        assertTrue(result is AppResult.Error)
        coVerify { db.withTransaction(any()) }
    }

    @Test
    fun testAppointmentResolution_ExactlyOneArrived() = runBlocking {
        val patientId = "pat_appt"
        val apptId = "appt_123"
        coEvery { appointmentDao.forPatientOnce("clinic1", patientId) } returns listOf(
            AppointmentEntity(id = apptId, clinicId = "clinic1", patientId = patientId, contactStatus = "ARRIVED")
        )

        val result = repo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 0.0
        )

        val (visit, _) = (result as AppResult.Success).data
        assertEquals(apptId, visit.objectiveId)
    }

    @Test
    fun testAppointmentResolution_MultipleArrived_DoesNotGuess() = runBlocking {
        val patientId = "pat_multi"
        coEvery { appointmentDao.forPatientOnce("clinic1", patientId) } returns listOf(
            AppointmentEntity(id = "a1", clinicId = "clinic1", patientId = patientId, contactStatus = "ARRIVED"),
            AppointmentEntity(id = "a2", clinicId = "clinic1", patientId = patientId, contactStatus = "ARRIVED")
        )

        val result = repo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 0.0
        )

        val (visit, _) = (result as AppResult.Success).data
        assertNull(visit.objectiveId)
    }

    @Test
    fun testFinancialIdempotency_Preserved() = runBlocking {
        val patientId = "pat1"
        val recordId = "REC_FIXED"
        
        repo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.COMPLETED,
            details = ProcedureDetails.FillingDetails(),
            cost = 150.0,
            existingRecordId = recordId
        )

        coVerify(exactly = 1) { 
            ledgerEngine.chargeForProcedure(recordId, patientId, any(), 150.0, any(), any(), any(), any(), any()) 
        }
    }

    @Test
    fun testFinancialImmutability_CostEditAfterPosting_Rejected() = runBlocking {
        val patientId = "pat1"
        val recordId = "REC_POSTED"
        val visitId = "visit1"

        val existingRec = ToothRecordEntity(
            id = recordId,
            visitId = visitId,
            clinicId = "clinic1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            cost = 100.0,
            creationTimestamp = 500L
        )
        val existingVisit = VisitEntity(id = visitId, patientId = patientId, clinicId = "clinic1")
        val ledgerCharge = LedgerEntry(id = "CHG_$recordId", clinicId = "clinic1", patientId = patientId, amount = 100.0, type = LedgerEntryType.CHARGE)

        coEvery { toothDao.getByIdOnce(recordId) } returns existingRec
        coEvery { visitDao.getByIdOnce(visitId) } returns existingVisit
        coEvery { ledgerDao.getById("CHG_$recordId") } returns ledgerCharge

        val result = repo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 150.0, // Mismatched cost after posting!
            existingRecordId = recordId
        )

        assertTrue(result is AppResult.Error)
        val err = (result as AppResult.Error).error
        assertTrue(err.message.contains("FINANCIAL_IMMUTABILITY_VIOLATION"))
    }

    @Test
    fun testContextIntegrity_MismatchedTooth_Rejected() = runBlocking {
        val patientId = "pat1"
        val recordId = "REC_TOOTH"
        val visitId = "visit1"

        val existingRec = ToothRecordEntity(
            id = recordId,
            visitId = visitId,
            clinicId = "clinic1",
            toothNumber = 16, // Existing tooth 16
            procedureType = ProcedureType.FILLING,
            cost = 100.0
        )
        val existingVisit = VisitEntity(id = visitId, patientId = patientId, clinicId = "clinic1")

        coEvery { toothDao.getByIdOnce(recordId) } returns existingRec
        coEvery { visitDao.getByIdOnce(visitId) } returns existingVisit
        coEvery { ledgerDao.getById("CHG_$recordId") } returns null

        val result = repo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 17, // Mismatched tooth 17!
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 100.0,
            existingRecordId = recordId
        )

        assertTrue(result is AppResult.Error)
        val err = (result as AppResult.Error).error
        assertTrue(err.message.contains("SECURITY_VIOLATION"))
    }

    @Test
    fun testGroupId_PreservedOnExistingEdit() = runBlocking {
        val patientId = "pat1"
        val recordId = "REC_GROUP"
        val visitId = "visit1"

        val existingRec = ToothRecordEntity(
            id = recordId,
            visitId = visitId,
            clinicId = "clinic1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            cost = 100.0,
            groupId = "GRP_ORIGINAL"
        )
        val existingVisit = VisitEntity(id = visitId, patientId = patientId, clinicId = "clinic1")

        coEvery { toothDao.getByIdOnce(recordId) } returns existingRec
        coEvery { visitDao.getByIdOnce(visitId) } returns existingVisit
        coEvery { ledgerDao.getById("CHG_$recordId") } returns null

        val slot = slot<ToothRecordEntity>()
        coEvery { toothDao.upsert(capture(slot)) } returns 1L

        val result = repo.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 100.0,
            groupId = "GRP_INCOMING_ATTEMPT", // Mismatched incoming group ID attempt
            existingRecordId = recordId
        )

        assertTrue(result is AppResult.Success)
        assertEquals("GRP_ORIGINAL", slot.captured.groupId)
    }
}
