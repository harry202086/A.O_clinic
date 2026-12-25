package com.aoclinic.clinical

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalMediaRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.aoclinic.ui.screens.prescription.PrescriptionVm
import com.aoclinic.usecase.clinical.SaveProcedureUseCase
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class PrescriptionVisitAndSendTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var db: AppDatabase
    private lateinit var clinicalRepo: ClinicalRepository
    private lateinit var encounterRepo: EncounterRepository
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val mediaRepo = mockk<ClinicalMediaRepository>(relaxed = true)
    private val mediaStoreManager = mockk<MediaStoreManager>(relaxed = true)

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0

        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(testDispatcher.asExecutor())
            .setTransactionExecutor(testDispatcher.asExecutor())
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
        Dispatchers.resetMain()
        db.close()
        unmockkAll()
    }

    private fun createVm(): PrescriptionVm {
        return PrescriptionVm(
            db = db,
            saveProcedureUseCase = SaveProcedureUseCase(clinicalRepo),
            encounterRepo = encounterRepo,
            mediaRepo = mediaRepo,
            mediaStoreManager = mediaStoreManager,
            sessionManager = sessionManager
        )
    }

    @Test
    fun testClosedVisitFallbackAndSelection() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_RX_VISIT"
        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Rx Patient"))

        // Create older visit 10 days ago (closed)
        val olderVisit = VisitEntity(
            id = "VIS_OLDER",
            clinicId = clinicId,
            patientId = patientId,
            visitDate = System.currentTimeMillis() - 10 * 86400000L,
            isClosed = true
        )
        db.visitDao().upsert(olderVisit)

        // Create closed visit yesterday (most recent closed)
        val closedVisit = VisitEntity(
            id = "VIS_CLOSED",
            clinicId = clinicId,
            patientId = patientId,
            visitDate = System.currentTimeMillis() - 86400000L,
            isClosed = true
        )
        db.visitDao().upsert(closedVisit)

        val vm = createVm()
        vm.init(patientId, visitId = null, recordId = null)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("VIS_CLOSED", state.visit?.id)
        assertTrue(state.isClosedVisit)
        assertEquals(2, state.recentVisits.size)
        assertEquals("VIS_CLOSED", state.recentVisits[0].id)

        // Save prescription on the closed visit
        val drug = ProcedureDetails.PrescriptionDetails.DrugEntry("Amoxil 500mg", "1 cap", "TDS", "5 days")
        vm.updateDetails(state.details.applyEdit(newDrugs = listOf(drug)))
        var savedSuccess = false
        vm.savePrescription(onSuccess = { savedSuccess = true }, onError = {})
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(savedSuccess)

        val savedRecords = db.toothRecordDao().getByVisitIdOnce("VIS_CLOSED")
        assertEquals(1, savedRecords.size)
        assertEquals(ProcedureType.DRUG_PRESCRIPTION, savedRecords[0].procedureType)
        assertEquals("VIS_CLOSED", savedRecords[0].visitId)

        // Select older visit
        vm.selectVisit("VIS_OLDER")
        testDispatcher.scheduler.advanceUntilIdle()

        val updatedState = vm.uiState.value
        assertEquals("VIS_OLDER", updatedState.visit?.id)
        assertTrue(updatedState.isClosedVisit)

        vm.updateDetails(updatedState.details.applyEdit(newDrugs = listOf(drug)))
        var savedOlderSuccess = false
        vm.savePrescription(onSuccess = { savedOlderSuccess = true }, onError = {})
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(savedOlderSuccess)

        val olderRecords = db.toothRecordDao().getByVisitIdOnce("VIS_OLDER")
        assertEquals(1, olderRecords.size)
        assertEquals("VIS_OLDER", olderRecords[0].visitId)
    }

    @Test
    fun testSendPathAndHistory() {
        val details = ProcedureDetails.PrescriptionDetails(
            drugs = listOf(ProcedureDetails.PrescriptionDetails.DrugEntry("Brufen 400mg", "1 tab", "TDS", "3 days"))
        )

        // Success send sets sentAt and sentText
        val sentDetails = handlePrescriptionSend(details, "Message body 1", success = true, timestamp = "2025-01-01T10:00:00.000Z")
        assertEquals("2025-01-01T10:00:00.000Z", sentDetails.sentAt)
        assertEquals("Message body 1", sentDetails.sentText)
        assertTrue(sentDetails.previousSends.isEmpty())

        // Failed send returns details untouched
        val failedDetails = handlePrescriptionSend(sentDetails, "Message body 2", success = false)
        assertEquals("2025-01-01T10:00:00.000Z", failedDetails.sentAt)

        // Edit after send moves old sentAt/sentText into previousSends
        val editedDetails = sentDetails.applyEdit(newNotes = "New note")
        assertEquals("", editedDetails.sentAt)
        assertEquals("", editedDetails.sentText)
        assertEquals(1, editedDetails.previousSends.size)
        assertEquals("2025-01-01T10:00:00.000Z|Message body 1", editedDetails.previousSends.first())
    }

    @Test
    fun testGetByPatientAndTypeOnceDaoQuery() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_DAO"
        val otherPatientId = "PAT_OTHER"
        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Dao Patient"))
        db.patientDao().upsert(PatientEntity(id = otherPatientId, clinicId = clinicId, name = "Other Patient"))

        val visit1 = VisitEntity(id = "V1", clinicId = clinicId, patientId = patientId, visitDate = 1000L)
        val visit2 = VisitEntity(id = "V2", clinicId = clinicId, patientId = patientId, visitDate = 2000L)
        db.visitDao().upsert(visit1)
        db.visitDao().upsert(visit2)

        val rx1 = ToothRecordEntity(id = "RX1", visitId = "V1", clinicId = clinicId, toothNumber = 0, procedureType = ProcedureType.DRUG_PRESCRIPTION, creationTimestamp = 1000L)
        val rx2 = ToothRecordEntity(id = "RX2", visitId = "V2", clinicId = clinicId, toothNumber = 0, procedureType = ProcedureType.DRUG_PRESCRIPTION, creationTimestamp = 2000L)
        val fill = ToothRecordEntity(id = "F1", visitId = "V2", clinicId = clinicId, toothNumber = 36, procedureType = ProcedureType.FILLING, creationTimestamp = 2050L)
        db.toothRecordDao().upsert(rx1)
        db.toothRecordDao().upsert(rx2)
        db.toothRecordDao().upsert(fill)

        val results = db.toothRecordDao().getByPatientAndTypeOnce(clinicId, patientId, ProcedureType.DRUG_PRESCRIPTION)
        assertEquals(2, results.size)
        assertEquals("RX2", results[0].id)
        assertEquals("RX1", results[1].id)

        val emptyResults = db.toothRecordDao().getByPatientAndTypeOnce(clinicId, otherPatientId, ProcedureType.DRUG_PRESCRIPTION)
        assertTrue(emptyResults.isEmpty())
    }

    @Test
    fun testLinkedRecordResolution() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_LINK"
        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Link Patient"))

        val olderVisit = VisitEntity(id = "V_OLD", clinicId = clinicId, patientId = patientId, visitDate = 1000L, isClosed = true)
        val currentVisit = VisitEntity(id = "V_CUR", clinicId = clinicId, patientId = patientId, visitDate = 2000L, isClosed = false)
        db.visitDao().upsert(olderVisit)
        db.visitDao().upsert(currentVisit)

        val olderProc = ToothRecordEntity(id = "PROC_OLD", visitId = "V_OLD", clinicId = clinicId, toothNumber = 16, procedureType = ProcedureType.RCT, creationTimestamp = 1000L)
        db.toothRecordDao().upsert(olderProc)

        val rxDetails = ProcedureDetails.PrescriptionDetails(linkedProcedureId = "PROC_OLD")
        val rxRecord = ToothRecordEntity(id = "RX_LINKED", visitId = "V_CUR", clinicId = clinicId, toothNumber = 0, procedureType = ProcedureType.DRUG_PRESCRIPTION, detailsJson = ProcedureSerializer.encode(rxDetails), creationTimestamp = 2000L)
        db.toothRecordDao().upsert(rxRecord)

        val vm = createVm()
        vm.init(patientId, visitId = "V_CUR", recordId = "RX_LINKED")
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertNotNull(state.linkedRecord)
        assertEquals("PROC_OLD", state.linkedRecord?.id)
        assertEquals(ProcedureType.RCT, state.linkedRecord?.procedureType)
    }

    @Test
    fun testRememberedDrugsDeduplication() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_REMEMBER"
        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Remember Patient"))
        val visit = VisitEntity(id = "V_REM", clinicId = clinicId, patientId = patientId, visitDate = 1000L)
        db.visitDao().upsert(visit)

        val det1 = ProcedureDetails.PrescriptionDetails(drugs = listOf(
            ProcedureDetails.PrescriptionDetails.DrugEntry("Augmentin 1g", "1 tab", "BD", "5 days"),
            ProcedureDetails.PrescriptionDetails.DrugEntry("Cataflam 50mg", "1 tab", "TDS", "3 days")
        ))
        val rx1 = ToothRecordEntity(id = "RX_REM1", visitId = "V_REM", clinicId = clinicId, toothNumber = 0, procedureType = ProcedureType.DRUG_PRESCRIPTION, detailsJson = ProcedureSerializer.encode(det1), creationTimestamp = 1000L)

        val det2 = ProcedureDetails.PrescriptionDetails(drugs = listOf(
            ProcedureDetails.PrescriptionDetails.DrugEntry("Cataflam 50mg", "1 tab", "TDS", "3 days"),
            ProcedureDetails.PrescriptionDetails.DrugEntry("Flagyl 500mg", "1 tab", "TDS", "5 days")
        ))
        val rx2 = ToothRecordEntity(id = "RX_REM2", visitId = "V_REM", clinicId = clinicId, toothNumber = 0, procedureType = ProcedureType.DRUG_PRESCRIPTION, detailsJson = ProcedureSerializer.encode(det2), creationTimestamp = 2000L)

        db.toothRecordDao().upsert(rx1)
        db.toothRecordDao().upsert(rx2)

        val vm = createVm()
        vm.init(patientId, visitId = "V_REM", recordId = null)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        val rememberedNames = state.rememberedDrugs.map { it.name }
        assertEquals(3, rememberedNames.size)
        // Order: Cataflam 50mg, Flagyl 500mg, Augmentin 1g (newest prescription first)
        assertEquals("Cataflam 50mg", rememberedNames[0])
        assertEquals("Flagyl 500mg", rememberedNames[1])
        assertEquals("Augmentin 1g", rememberedNames[2])
    }
}
