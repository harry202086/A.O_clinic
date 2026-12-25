package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.local.PrescriptionDraftStore
import com.aoclinic.data.repo.ClinicalMediaRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.*
import com.aoclinic.domain.workspace.PrescriptionVersions
import com.aoclinic.system.*
import com.aoclinic.ui.screens.prescription.PrescriptionVm
import com.aoclinic.usecase.clinical.SaveProcedureUseCase
import com.google.firebase.FirebaseApp
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config
class PrescriptionVersionHistoryTest {

    @Test
    fun testPrescriptionVersionsPureFunctions() {
        val drug1 = ProcedureDetails.PrescriptionDetails.DrugEntry("Augmentin", "1g", "BID", "5 days")
        val drug2 = ProcedureDetails.PrescriptionDetails.DrugEntry("Cataflam", "50mg", "TID", "3 days")

        val details1 = ProcedureDetails.PrescriptionDetails(drugs = listOf(drug1), notes = "Notes 1", sentAt = "2025-01-01T12:00:00Z", sentText = "Sent msg")
        val detailsSame = ProcedureDetails.PrescriptionDetails(drugs = listOf(drug1), notes = "Notes 1", sentAt = "2025-01-01T13:00:00Z", sentText = "Sent msg 2")
        val detailsChanged = ProcedureDetails.PrescriptionDetails(drugs = listOf(drug2), notes = "Notes 1")

        // contentChanged ignores sentAt-only change
        assertFalse(PrescriptionVersions.contentChanged(details1, detailsSame))
        // contentChanged is true when drugs differ
        assertTrue(PrescriptionVersions.contentChanged(details1, detailsChanged))

        // nextNumber and versionOf
        assertEquals(1, PrescriptionVersions.nextNumber(details1))
        val v1 = PrescriptionVersions.versionOf(details1)
        assertEquals(1, v1.versionNumber)
        assertEquals("2025-01-01T12:00:00Z", v1.sentAt)
        assertEquals(listOf(drug1), v1.drugs)

        val detailsWithV1 = details1.copy(versions = listOf(v1))
        assertEquals(2, PrescriptionVersions.nextNumber(detailsWithV1))

        // withVersionIfNeeded
        val noVersionResult = PrescriptionVersions.withVersionIfNeeded(null, details1)
        assertTrue(noVersionResult.versions.isEmpty())

        val unchangedResult = PrescriptionVersions.withVersionIfNeeded(details1, detailsSame)
        assertTrue(unchangedResult.versions.isEmpty())

        val changedResult = PrescriptionVersions.withVersionIfNeeded(details1, detailsChanged)
        assertEquals(1, changedResult.versions.size)
        assertEquals(1, changedResult.versions.first().versionNumber)
    }

    @Test
    fun testPdfFileNames() {
        val standardName = buildPrescriptionPdfFileName("REC123", 1)
        val versionName = buildPrescriptionVersionPdfFileName("REC123", 1)
        assertEquals("prescription_REC123_v1.pdf", standardName)
        assertEquals("prescription_REC123_ver1.pdf", versionName)
        assertNotEquals(standardName, versionName)
    }

    @Test
    fun testPrescriptionDraftStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = PrescriptionDraftStore(context)
        val details = ProcedureDetails.PrescriptionDetails(
            drugs = listOf(ProcedureDetails.PrescriptionDetails.DrugEntry("Brufen", "600mg", "BID", "3 days"))
        )

        store.save("PAT_99", "VIS_99", details)
        val loaded = store.load("PAT_99", "VIS_99")
        assertNotNull(loaded)
        assertEquals(1, loaded?.drugs?.size)
        assertEquals("Brufen", loaded?.drugs?.first()?.name)

        store.clear("PAT_99", "VIS_99")
        assertNull(store.load("PAT_99", "VIS_99"))

        // Corrupted value returns null
        val prefs = context.getSharedPreferences("rx_drafts", Context.MODE_PRIVATE)
        prefs.edit().putString("rx_draft_PAT_99_none", "invalid_json").apply()
        assertNull(store.load("PAT_99", null))
    }

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var db: AppDatabase
    private lateinit var clinicalRepo: ClinicalRepository
    private lateinit var encounterRepo: EncounterRepository
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val mediaRepo = mockk<ClinicalMediaRepository>(relaxed = true)
    private lateinit var mediaStoreManager: MediaStoreManager
    private lateinit var draftStore: PrescriptionDraftStore

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        mediaStoreManager = MediaStoreManager(context)
        draftStore = PrescriptionDraftStore(context)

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
            mediaManager = mediaStoreManager,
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
            sessionManager = sessionManager,
            draftStore = draftStore
        )
    }

    @Test
    fun testRepositoryVersionHistoryWorkflow() = runTest(testDispatcher) {
        val clinicId = "clinic-A"
        val patientId = "PAT_VER"
        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Version Patient"))
        val visit = VisitEntity(id = "VIS_V", clinicId = clinicId, patientId = patientId, visitDate = 1000L, isClosed = false)
        db.visitDao().upsert(visit)

        val vm = createVm()
        vm.init(patientId, "VIS_V", null)
        advanceUntilIdle()

        // 1. First save writes no version
        val drug1 = ProcedureDetails.PrescriptionDetails.DrugEntry("Augmentin", "1g", "BID", "5 days")
        vm.updateDetails(ProcedureDetails.PrescriptionDetails(drugs = listOf(drug1)))
        vm.savePrescription()
        advanceUntilIdle()

        var rec = db.toothRecordDao().getByVisitIdOnce("VIS_V").first { it.procedureType == ProcedureType.DRUG_PRESCRIPTION }
        var parsedDetails = ProcedureSerializer.parse(rec.detailsJson, ProcedureType.DRUG_PRESCRIPTION) as ProcedureDetails.PrescriptionDetails
        assertTrue(parsedDetails.versions.isEmpty())

        // 2. Send prescription (simulate successful WhatsApp send)
        val sentDetails = handlePrescriptionSend(parsedDetails, "Msg 1", success = true, timestamp = "2025-01-01T12:00:00.000Z")
        vm.updateDetails(sentDetails)
        vm.savePrescription(detailsOverride = sentDetails)
        advanceUntilIdle()

        rec = db.toothRecordDao().getByVisitIdOnce("VIS_V").first { it.procedureType == ProcedureType.DRUG_PRESCRIPTION }
        parsedDetails = ProcedureSerializer.parse(rec.detailsJson, ProcedureType.DRUG_PRESCRIPTION) as ProcedureDetails.PrescriptionDetails
        assertEquals("2025-01-01T12:00:00.000Z", parsedDetails.sentAt)

        // 3. Change a dose and save -> exactly one version holding pre-edit dose, versionNumber 1, record holds new dose
        val drug1Modified = ProcedureDetails.PrescriptionDetails.DrugEntry("Augmentin", "625mg", "BID", "5 days")
        vm.updateDetails(parsedDetails.copy(drugs = listOf(drug1Modified)))
        vm.savePrescription()
        advanceUntilIdle()

        rec = db.toothRecordDao().getByVisitIdOnce("VIS_V").first { it.procedureType == ProcedureType.DRUG_PRESCRIPTION }
        parsedDetails = ProcedureSerializer.parse(rec.detailsJson, ProcedureType.DRUG_PRESCRIPTION) as ProcedureDetails.PrescriptionDetails
        assertEquals(1, parsedDetails.versions.size)
        assertEquals(1, parsedDetails.versions.first().versionNumber)
        assertEquals("1g", parsedDetails.versions.first().drugs.first().dose) // pre-edit dose
        assertEquals("625mg", parsedDetails.drugs.first().dose) // new record dose

        // 4. Send again, then edit again and save -> two versions
        val sentDetails2 = handlePrescriptionSend(parsedDetails, "Msg 2", success = true, timestamp = "2025-01-01T14:00:00.000Z")
        vm.updateDetails(sentDetails2)
        vm.savePrescription(detailsOverride = sentDetails2)
        advanceUntilIdle()

        rec = db.toothRecordDao().getByVisitIdOnce("VIS_V").first { it.procedureType == ProcedureType.DRUG_PRESCRIPTION }
        parsedDetails = ProcedureSerializer.parse(rec.detailsJson, ProcedureType.DRUG_PRESCRIPTION) as ProcedureDetails.PrescriptionDetails

        val drug1Final = ProcedureDetails.PrescriptionDetails.DrugEntry("Augmentin", "375mg", "BID", "5 days")
        vm.updateDetails(parsedDetails.copy(drugs = listOf(drug1Final)))
        vm.savePrescription()
        advanceUntilIdle()

        rec = db.toothRecordDao().getByVisitIdOnce("VIS_V").first { it.procedureType == ProcedureType.DRUG_PRESCRIPTION }
        parsedDetails = ProcedureSerializer.parse(rec.detailsJson, ProcedureType.DRUG_PRESCRIPTION) as ProcedureDetails.PrescriptionDetails
        assertEquals(2, parsedDetails.versions.size)
        assertEquals(1, parsedDetails.versions[0].versionNumber)
        assertEquals(2, parsedDetails.versions[1].versionNumber)
        assertEquals("625mg", parsedDetails.versions[1].drugs.first().dose)

        // 5. Save with no content change after send writes nothing
        val countBefore = parsedDetails.versions.size
        vm.savePrescription()
        advanceUntilIdle()
        rec = db.toothRecordDao().getByVisitIdOnce("VIS_V").first { it.procedureType == ProcedureType.DRUG_PRESCRIPTION }
        parsedDetails = ProcedureSerializer.parse(rec.detailsJson, ProcedureType.DRUG_PRESCRIPTION) as ProcedureDetails.PrescriptionDetails
        assertEquals(countBefore, parsedDetails.versions.size)
    }

    @Test
    fun testDraftsOutliveVm() = runTest(testDispatcher) {
        val clinicId = "clinic-A"
        val patientId = "PAT_DRAFT_OUTLIVE"
        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Draft Patient"))
        val visit = VisitEntity(id = "VIS_D", clinicId = clinicId, patientId = patientId, visitDate = 1000L, isClosed = false)
        db.visitDao().upsert(visit)

        val vm1 = createVm()
        vm1.init(patientId, "VIS_D", null)
        advanceUntilIdle()
        val drugs = listOf(ProcedureDetails.PrescriptionDetails.DrugEntry("Flagyl", "500mg", "TID", "5 days"))
        vm1.updateDetails(ProcedureDetails.PrescriptionDetails(drugs = drugs))

        // Create a new VM instance over same store and DB
        val vm2 = createVm()
        vm2.init(patientId, "VIS_D", null)
        advanceUntilIdle()
        assertEquals(1, vm2.uiState.value.details.drugs.size)
        assertEquals("Flagyl", vm2.uiState.value.details.drugs.first().name)

        // Save successfully clears draft
        vm2.savePrescription()
        advanceUntilIdle()
        val vm3 = createVm()
        vm3.init(patientId, "VIS_D", null)
        advanceUntilIdle()
        assertTrue(vm3.uiState.value.isSaved)
        assertTrue(vm3.uiState.value.details.drugs.isEmpty())
    }
}
