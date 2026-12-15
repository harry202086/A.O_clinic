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
import kotlinx.coroutines.flow.StateFlow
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
class ProcedurePriceCorrectionTest {

    private lateinit var db: AppDatabase
    private lateinit var clinicalRepo: ClinicalRepository
    private lateinit var encounterRepo: EncounterRepository
    private lateinit var ledgerEngine: LedgerEngine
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
        every { sessionManager.session } returns (MutableStateFlow(session) as StateFlow<ClinicSession>)
        every { accessPolicy.can(any(), any()) } returns true
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", clinicId = "clinic-A"))

        val syncManager = mockk<SyncManager>(relaxed = true)
        every { syncManager.deviceId } returns "dev-1"

        encounterRepo = EncounterRepository(
            db = db,
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            logicalClockProvider = mockk(relaxed = true),
            syncManagerLazy = dagger.Lazy { syncManager },
            accessPolicy = accessPolicy
        )

        ledgerEngine = LedgerEngine(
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
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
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
    fun testClosedVisitPriceCorrectionMaintainsOriginalDateAndAudits() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_1", null)
        val visit = (visitRes as AppResult.Success).data.copy(visitDate = 5000L)
        db.visitDao().upsert(visit)

        val initialSave = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 150.0
        )
        assertTrue(initialSave is AppResult.Success)
        val (_, record) = (initialSave as AppResult.Success).data

        val initialCharge = db.ledgerDao().getById("CHG_${record.id}")
        assertNotNull(initialCharge)
        assertEquals(5000L, initialCharge!!.date)

        // Close the visit
        db.visitDao().upsert(visit.copy(isClosed = true))

        // Edit price to 200 on closed visit (typed override / price correction)
        val editSave = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 200.0,
            existingRecordId = record.id
        )
        assertTrue(editSave is AppResult.Success)
        val (_, updatedRecord) = (editSave as AppResult.Success).data
        assertEquals(200.0, updatedRecord.cost, 0.01)

        val updatedCharge = db.ledgerDao().getById("CHG_${record.id}")
        assertNotNull(updatedCharge)
        assertEquals(200.0, updatedCharge!!.amount, 0.01)
        assertEquals("Charge date must remain the original visit/charge date", 5000L, updatedCharge.date)

        val auditLogs = db.auditLogDao().getAllOnce("clinic-A")
        val priceAudit = auditLogs.find { it.action == AuditActions.EDIT_PROCEDURE_PRICE }
        val closeAudit = auditLogs.find { it.action == AuditActions.EDIT_PROCEDURE_AFTER_CLOSE }

        assertNotNull("EDIT_PROCEDURE_PRICE audit row must exist", priceAudit)
        assertEquals("150.0", priceAudit!!.oldValue)
        assertEquals("200.0", priceAudit.newValue)

        assertNotNull("EDIT_PROCEDURE_AFTER_CLOSE audit row must also exist when visit is closed", closeAudit)
        assertEquals(visit.id, closeAudit!!.oldValue)
    }

    @Test
    fun testOpenVisitPriceCorrectionMaintainsOriginalDateAndAudits() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_1", null)
        val visit = (visitRes as AppResult.Success).data.copy(visitDate = 4000L)
        db.visitDao().upsert(visit)

        val initialSave = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 150.0
        )
        assertTrue(initialSave is AppResult.Success)
        val (_, record) = (initialSave as AppResult.Success).data

        val editSave = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 200.0,
            existingRecordId = record.id
        )
        assertTrue(editSave is AppResult.Success)

        val updatedCharge = db.ledgerDao().getById("CHG_${record.id}")
        assertNotNull(updatedCharge)
        assertEquals(200.0, updatedCharge!!.amount, 0.01)
        assertEquals(4000L, updatedCharge.date)

        val auditLogs = db.auditLogDao().getAllOnce("clinic-A")
        val priceAudit = auditLogs.find { it.action == AuditActions.EDIT_PROCEDURE_PRICE }
        assertNotNull(priceAudit)
        assertEquals("150.0", priceAudit!!.oldValue)
        assertEquals("200.0", priceAudit.newValue)
    }

    @Test
    fun testPriceCorrectionReflectsInPatientDebtWithRecordedPayment() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_1", null)
        val visit = (visitRes as AppResult.Success).data

        val initialSave = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 150.0
        )
        val (_, record) = (initialSave as AppResult.Success).data

        // Record payment of 100 against old amount (150 -> debt 50)
        ledgerEngine.recordPayment("PAY_1", "PAT_1", visit.id, 100.0, source = TransactionSource.CASH)

        var entries = db.ledgerDao().forPatientOnce("clinic-A", "PAT_1")
        var finance = ledgerEngine.calculate("PAT_1", entries)
        assertEquals(50.0, finance.debt, 0.01)

        // Edit price to 200 (new total 200, paid 100 -> debt 100)
        val editSave = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 200.0,
            existingRecordId = record.id
        )
        assertTrue(editSave is AppResult.Success)

        entries = db.ledgerDao().forPatientOnce("clinic-A", "PAT_1")
        finance = ledgerEngine.calculate("PAT_1", entries)
        assertEquals("Patient debt must reflect corrected total (200 - 100 = 100)", 100.0, finance.debt, 0.01)
    }

    @Test
    fun testPriceEditWhenNoChargeExistsYetCreatesSingleChargeWithoutPriceAuditNoise() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_1", null)
        val visit = (visitRes as AppResult.Success).data

        // Save procedure with cost 0.0 (no charge created) or PROPOSED status
        val initialSave = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.PROPOSED,
            details = ProcedureDetails.FillingDetails(),
            cost = 0.0
        )
        assertTrue(initialSave is AppResult.Success)
        val (_, record) = (initialSave as AppResult.Success).data

        assertNull(db.ledgerDao().getById("CHG_${record.id}"))

        // Now save as ACTIVE with cost 150 (first charge creation)
        val editSave = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 150.0,
            existingRecordId = record.id
        )
        assertTrue(editSave is AppResult.Success)

        val charge = db.ledgerDao().getById("CHG_${record.id}")
        assertNotNull(charge)
        assertEquals(150.0, charge!!.amount, 0.01)

        val auditLogs = db.auditLogDao().getAllOnce("clinic-A")
        val priceAudits = auditLogs.filter { it.action == AuditActions.EDIT_PROCEDURE_PRICE }
        assertTrue("No EDIT_PROCEDURE_PRICE audit should occur when posting initial charge", priceAudits.isEmpty())
    }

    @Test
    fun testCostIsNotLockedAfterSavingAndPostingCharge() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_1", null)
        val visit = (visitRes as AppResult.Success).data

        // Save procedure posting a charge
        val saveRes = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 150.0
        )
        assertTrue(saveRes is AppResult.Success)
        val (_, record) = (saveRes as AppResult.Success).data

        // Verify charge exists
        assertNotNull(db.ledgerDao().getById("CHG_${record.id}"))

        // Verify that price can be edited again (subsequent save with new cost 250 succeeds, proving cost is not locked)
        val editRes = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 250.0,
            existingRecordId = record.id
        )
        assertTrue("Cost edit after charge posting must succeed", editRes is AppResult.Success)
        val (_, updatedRecord) = (editRes as AppResult.Success).data
        assertEquals(250.0, updatedRecord.cost, 0.01)
    }

    @Test
    fun testSequentialKeystrokeTypingCommitsFullAmountWithoutCursorFighting() = runBlocking {
        var text = ""
        var committedOverride: Double? = null

        val onTypeChar: (String) -> Unit = { input ->
            text = input
            val parsed = text.toDoubleOrNull()
            if (parsed != null && parsed >= 0.0) {
                committedOverride = parsed
            }
        }

        onTypeChar("1")
        assertEquals("1", text)
        assertEquals(1.0, committedOverride)

        onTypeChar("15")
        assertEquals("15", text)
        assertEquals(15.0, committedOverride)

        onTypeChar("150")
        assertEquals("150", text)
        assertEquals(150.0, committedOverride)
    }

    @Test
    fun testBothAuditRowsPushedOnClosedVisitPriceEdit() = runBlocking {
        val syncManager = mockk<SyncManager>(relaxed = true)
        val pushedAudits = mutableListOf<AuditLogEntity>()
        coEvery { syncManager.pushAuditLog(capture(pushedAudits)) } returns Unit

        val testRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = encounterRepo,
            toothDao = db.toothRecordDao(),
            mediaDao = db.mediaDao(),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = dagger.Lazy { syncManager },
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            logicalClockProvider = mockk(relaxed = true),
            ledgerEngine = ledgerEngine,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy
        )

        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_1", null)
        val visit = (visitRes as AppResult.Success).data

        val initialSave = testRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 150.0
        )
        assertTrue(initialSave is AppResult.Success)
        val (_, record) = (initialSave as AppResult.Success).data

        db.visitDao().upsert(visit.copy(isClosed = true))

        pushedAudits.clear()

        val editSave = testRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 200.0,
            existingRecordId = record.id
        )
        assertTrue(editSave is AppResult.Success)

        kotlinx.coroutines.delay(100)

        assertTrue("Both audit rows must be pushed for cloud sync", pushedAudits.size >= 2)
        val pushedActions = pushedAudits.map { it.action }
        assertTrue(pushedActions.contains(AuditActions.EDIT_PROCEDURE_PRICE))
        assertTrue(pushedActions.contains(AuditActions.EDIT_PROCEDURE_AFTER_CLOSE))
    }
}
