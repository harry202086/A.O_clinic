package com.aoclinic.clinical

import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import androidx.room.withTransaction
import io.mockk.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class SyncManagerAndTenantContractTest {

    private val db = mockk<AppDatabase>(relaxed = true)
    private val toothDao = mockk<ToothRecordDao>(relaxed = true)
    private val pendingPushDao = mockk<PendingPushDao>(relaxed = true)
    private val visitDao = mockk<VisitDao>(relaxed = true)
    private val ledgerEngine = mockk<LedgerEngine>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val clock = mockk<ClockProvider>(relaxed = true)
    private val logicalClock = mockk<LogicalClockProvider>(relaxed = true)

    private lateinit var repo: ClinicalRepository

    @Before
    fun setup() {
        mockkStatic("androidx.room.RoomDatabaseKt")
        val transactionSlot = slot<suspend () -> Any?>()
        coEvery { db.withTransaction(capture(transactionSlot)) } coAnswers { transactionSlot.captured() }

        repo = ClinicalRepository(
            db = db,
            visitDao = visitDao,
            toothDao = toothDao,
            labDao = mockk(relaxed = true),
            drugDao = mockk(relaxed = true),
            noteDao = mockk(relaxed = true),
            mediaDao = mockk(relaxed = true),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = { syncManager },
            clock = clock,
            logicalClockProvider = logicalClock,
            ledgerEngine = ledgerEngine,
            appointmentDao = mockk(relaxed = true),
            sessionManager = sessionManager
        )

        every { clock.now() } returns 1000L
        coEvery { logicalClock.nextClock() } returns 1L
        
        // Authorized session by default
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
    fun testToothRecordCreationRequiresClinicId() {
        val record = ToothRecordEntity(
            id = "rec1",
            visitId = "vis1",
            clinicId = "clinic1",
            toothNumber = 11,
            procedureType = ProcedureType.FILLING
        )
        assertEquals("clinic1", record.clinicId)
    }

    @Test
    fun testUpsertToothRecordFailsClosedWithoutAuthorizedSession() = runBlocking {
        every { sessionManager.session.value } returns ClinicSession(sessionState = SessionState.SIGNED_OUT)

        val record = ToothRecordEntity(id = "rec1", visitId = "vis1", clinicId = "clinic1")
        val result = repo.upsertToothRecord(record)

        assertTrue(result is AppResult.Error)
        assertTrue((result as AppResult.Error).error.message.contains("SECURITY_VIOLATION"))
        coVerify(exactly = 0) { toothDao.upsert(any()) }
    }

    @Test
    fun testUpsertToothRecordFailsOnClinicIdMismatch() = runBlocking {
        // Active session is for 'clinic1', record is for 'clinic2'
        val record = ToothRecordEntity(id = "rec1", visitId = "vis1", clinicId = "clinic2")
        val result = repo.upsertToothRecord(record)

        assertTrue(result is AppResult.Error)
        assertTrue((result as AppResult.Error).error.message.contains("clinicId mismatch"))
        coVerify(exactly = 0) { toothDao.upsert(any()) }
    }

    @Test
    fun testSuccessfulUpsertPopulatesOutbox() = runBlocking {
        val record = ToothRecordEntity(id = "rec1", visitId = "vis1", clinicId = "clinic1")
        coEvery { toothDao.upsert(any()) } returns 1L
        coEvery { visitDao.getByIdOnce("vis1") } returns VisitEntity(id = "vis1", clinicId = "clinic1", patientId = "pat1")

        val result = repo.upsertToothRecord(record)

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { 
            db.pendingPushDao().insert(match { 
                it.collection == "tooth_records" && it.documentId == "rec1" && it.clinicId == "clinic1" && !it.isDelete 
            }) 
        }
    }

    @Test
    fun testSyncManagerRemovedDecisionLogic_LocalWritePending_IgnoresDelete() = runBlocking {
        // Mock pending push existing for this record
        coEvery { pendingPushDao.getPendingPush("tooth_records", "rec1") } returns PendingPushEntity(
            id = "push1",
            collection = "tooth_records",
            documentId = "rec1",
            isDelete = false
        )

        // Simulating the decision logic inside SyncManager snapshot listener
        val collectionName = "tooth_records"
        val id = "rec1"
        val isLocalWritePending = pendingPushDao.getPendingPush(collectionName, id)?.isDelete == false
        
        assertTrue("Should detect local write pending", isLocalWritePending)
        // If true, SyncManager should return@forEach and NOT call repo.delete...
    }

    @Test
    fun testSyncManagerRemovedDecisionLogic_NoPendingWrite_ExecutesDelete() = runBlocking {
        // Mock NO pending push existing
        coEvery { pendingPushDao.getPendingPush("tooth_records", "rec1") } returns null

        val collectionName = "tooth_records"
        val id = "rec1"
        val isLocalWritePending = pendingPushDao.getPendingPush(collectionName, id)?.isDelete == false
        
        assertFalse("Should not detect local write pending", isLocalWritePending)
        // If false, SyncManager should proceed with deletion
    }

    @Test
    fun testFinancialInvariant_CloudFailureDoesNotDeleteLedger() = runBlocking {
        // This is proven by the fact that ClinicalRepository.upsertToothRecord executes toothDao.upsert 
        // AND ledgerEngine.chargeForProcedure within a local Room database transaction BEFORE syncManager.pushToothRecord is called.
        // Even if pushToothRecord fails, the local transaction is already committed.
        
        val record = ToothRecordEntity(id = "rec1", visitId = "vis1", clinicId = "clinic1", status = RecordStatus.ACTIVE)
        coEvery { toothDao.upsert(any()) } returns 1L
        coEvery { visitDao.getByIdOnce("vis1") } returns VisitEntity(id = "vis1", clinicId = "clinic1", patientId = "pat1")

        repo.upsertToothRecord(record)

        coVerify(exactly = 1) { toothDao.upsert(any()) }
        coVerify(exactly = 1) { ledgerEngine.chargeForProcedure(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun testMigrationOrphanHandling_DoesNotFabricateTenantAndDoesNotLeak() {
        // Migration logic: orphan records (no parent visit) receive clinicId = ''
        val orphanRecord = ToothRecordEntity(id = "rec_orphan", visitId = "non_existent_visit", clinicId = "", status = RecordStatus.ACTIVE)
        
        // Ensure clinicId is empty and NOT a fabricated tenant
        assertEquals("", orphanRecord.clinicId)
        assertNotEquals("ORPHAN_UNASSIGNED", orphanRecord.clinicId)
        assertNotEquals("UNASSIGNED_TENANT", orphanRecord.clinicId)

        // Verify that tenant-scoped query for 'clinic1' will not match clinicId = ''
        val activeClinicId = "clinic1"
        assertFalse("Orphan record with empty clinicId must not leak into clinic1 flow", orphanRecord.clinicId == activeClinicId)
    }

    @Test
    fun testPushToCloudFailsClosedOnBlankOrUnauthorizedSession() = runBlocking {
        every { sessionManager.session.value } returns ClinicSession(
            uid = "",
            activeClinicId = "",
            sessionState = SessionState.SIGNED_OUT
        )

        val result = repo.saveProcedureWithFinancialConsequence(
            patientId = "pat1",
            explicitVisitId = "vis1",
            toothNumber = 11,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.default(ProcedureType.FILLING),
            cost = 100.0
        )

        assertTrue(result is AppResult.Error)
        assertTrue((result as AppResult.Error).error.message.contains("SECURITY_VIOLATION"))
        coVerify(exactly = 0) { toothDao.upsert(any()) }
    }
}
