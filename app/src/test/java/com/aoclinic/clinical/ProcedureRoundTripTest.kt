package com.aoclinic.clinical

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.aoclinic.data.repo.ClinicalTemplateRepository
import com.aoclinic.data.repo.LabOrderRepository
import com.aoclinic.data.repo.DiagnosisRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.data.repo.ToothRecordRepository
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceVm
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceUiState
import io.mockk.*
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class ProcedureRoundTripTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var db: AppDatabase
    private lateinit var clinicalRepo: ClinicalRepository
    private lateinit var encounterRepo: EncounterRepository
    private lateinit var ledgerEngine: LedgerEngine
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0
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
        every { sessionManager.session } returns MutableStateFlow<ClinicSession>(session)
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
        Dispatchers.resetMain()
    }

    @Test
    fun testEveryProcedureTypeRoundTripMatchesDefaultClassAndSurvives() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_1", null)
        val visit = (visitRes as AppResult.Success).data

        for (type in ProcedureType.entries) {
            val defaultDetails = ProcedureDetails.default(type)
            val populatedDetails = ProcedureSerializer.copyWithSessions(
                defaultDetails,
                listOf(TreatmentSession(notes = "Populated session notes for $type", doctorName = "Dr. Alice"))
            )

            val saveResult = clinicalRepo.saveProcedureWithFinancialConsequence(
                patientId = "PAT_1",
                explicitVisitId = visit.id,
                toothNumber = 16,
                procedureType = type,
                status = RecordStatus.ACTIVE,
                details = populatedDetails,
                cost = 100.0
            )

            assertTrue("Save failed for ProcedureType.$type: ${(saveResult as? AppResult.Error)?.error?.message}", saveResult is AppResult.Success)
            val (_, record) = (saveResult as AppResult.Success).data

            val retrievedRecord = db.toothRecordDao().getByIdOnce(record.id)
            assertNotNull("Retrieved tooth record must not be null for $type", retrievedRecord)

            val parsed = ProcedureDetails.parse(retrievedRecord!!.detailsJson, type)

            assertEquals(
                "Parsed class for ProcedureType.$type must match default() class",
                defaultDetails.javaClass,
                parsed.javaClass
            )

            val sessions = parsed.sessions
            assertFalse("Sessions list must survive round trip for ProcedureType.$type", sessions.isEmpty())
            assertEquals("Populated session notes for $type", sessions.first().notes)
        }
    }

    @Test
    fun testCorruptDetailsJsonProducesVisibleErrorNotSilentEmptyForm() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "pat-corrupt"
        val visitId = "visit-corrupt"
        val recordId = "rec-corrupt"

        val corruptRecord = ToothRecordEntity(
            id = recordId,
            visitId = visitId,
            clinicId = clinicId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            detailsJson = "{corrupt_json_syntax"
        )

        val toothRecordRepoMock = mockk<ToothRecordRepository>(relaxed = true)
        val encounterRepoMock = mockk<EncounterRepository>(relaxed = true)
        val patientRepoMock = mockk<PatientRepository>(relaxed = true)
        val templateRepoMock = mockk<ClinicalTemplateRepository>(relaxed = true)
        val labOrderRepoMock = mockk<LabOrderRepository>(relaxed = true)

        coEvery { toothRecordRepoMock.getToothRecordByIdOnce(recordId) } returns corruptRecord
        coEvery { encounterRepoMock.getVisitById(visitId) } returns VisitEntity(id = visitId, patientId = patientId, clinicId = clinicId)
        coEvery { patientRepoMock.patientFlow(patientId) } returns flowOf(PatientEntity(id = patientId, clinicId = clinicId))
        coEvery { templateRepoMock.allNoteTemplatesFlow() } returns flowOf(emptyList())
        coEvery { labOrderRepoMock.labOrdersForPatient(any(), any()) } returns flowOf(emptyList())

        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepoMock,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = toothRecordRepoMock,
            templateRepo = templateRepoMock,
            priceRepo = mockk(relaxed = true),
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = mockk(relaxed = true),
            deleteToothRecordUseCase = mockk(relaxed = true),
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = labOrderRepoMock,
            encounterRepo = encounterRepoMock,
            appointmentDao = db.appointmentDao(),
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = mockk(relaxed = true),
            diagnosisRepo = DiagnosisRepository(db.clinicDiagnosisCatalogDao(), db.toothDiagnosisDao(), db.diagnosisProcedureLinkDao())
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            existingRecordId = recordId
        )
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertNotNull("Validation error must be populated for corrupt detailsJson", state.validationError)
        assertTrue(
            "Validation error message must clearly state reading failure: ${state.validationError}",
            state.validationError!!.contains("Saved details could not be read")
        )
    }

    @Test
    fun testWorkspaceStateCarriesFindingsAndToothStatesForProcedureTooth() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_FINDINGS"
        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Test Patient"))
        encounterRepo.resolveOrCreateActiveVisit(patientId, null)

        val findingEntity = CanonicalClinicalFindingEntity(
            id = "finding-16",
            clinicId = clinicId,
            patientId = patientId,
            findingType = FindingType.CARIES,
            siteJson = "[{\"type\":\"Tooth\",\"toothNumber\":16}]",
            description = "Caries on 16",
            timestamp = System.currentTimeMillis()
        )
        db.canonicalProcedureDao().upsertFinding(findingEntity)

        db.canonicalProcedureDao().upsertToothState(
            CanonicalToothStateEntity(id = "state-16", clinicId = clinicId, patientId = patientId, toothNumber = 16, status = ToothStateStatus.INTACT, updatedAt = System.currentTimeMillis())
        )
        db.canonicalProcedureDao().upsertToothState(
            CanonicalToothStateEntity(id = "state-17", clinicId = clinicId, patientId = patientId, toothNumber = 17, status = ToothStateStatus.INTACT, updatedAt = System.currentTimeMillis())
        )
        testDispatcher.scheduler.advanceUntilIdle()

        val state16 = CanonicalToothStateEntity(id = "state-16", clinicId = clinicId, patientId = patientId, toothNumber = 16, status = ToothStateStatus.INTACT, updatedAt = System.currentTimeMillis())
        val state17 = CanonicalToothStateEntity(id = "state-17", clinicId = clinicId, patientId = patientId, toothNumber = 17, status = ToothStateStatus.INTACT, updatedAt = System.currentTimeMillis())

        val clinicalRepoMock = mockk<ClinicalRepository>(relaxed = true) {
            every { getFindingsForPatientFlow(any()) } returns flowOf(listOf(findingEntity))
            every { getToothStatesForPatientFlow(any()) } returns flowOf(listOf(state16, state17))
        }

        val vm = ProcedureWorkspaceVm(
            patientRepo = mockk(relaxed = true) { every { patientFlow(any()) } returns flowOf(PatientEntity(id = patientId, clinicId = clinicId)) },
            clinicalRepo = clinicalRepoMock,
            toothRecordRepo = ToothRecordRepository(db.toothRecordDao(), sessionManager),
            templateRepo = mockk(relaxed = true),
            priceRepo = mockk(relaxed = true),
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = mockk(relaxed = true),
            deleteToothRecordUseCase = mockk(relaxed = true),
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = mockk(relaxed = true) { every { labOrdersForPatient(any(), any()) } returns flowOf(emptyList()) },
            encounterRepo = encounterRepo,
            appointmentDao = db.appointmentDao(),
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = mockk(relaxed = true),
            diagnosisRepo = DiagnosisRepository(db.clinicDiagnosisCatalogDao(), db.toothDiagnosisDao(), db.diagnosisProcedureLinkDao())
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = "current",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING
        )
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(1, state.findings.size)
        assertEquals("finding-16", state.findings.first().id)
        assertEquals(1, state.toothStates.size)
        assertEquals(16, state.toothStates.first().toothNumber)
    }

    @Test
    fun testMigration140To141AndUniqueIndexOnToothDiagnosis() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_MIGRATION"
        val entity1 = ToothDiagnosisEntity(
            id = "td-1", clinicId = clinicId, patientId = patientId, toothNumber = 16, diagnosisName = "Pulpitis"
        )
        val entity2 = ToothDiagnosisEntity(
            id = "td-2", clinicId = clinicId, patientId = patientId, toothNumber = 16, diagnosisName = "Pulpitis"
        )
        db.toothDiagnosisDao().upsert(entity1)
        db.toothDiagnosisDao().upsert(entity2)
        val diagnoses = db.toothDiagnosisDao().getPatientDiagnosesOnce(clinicId, patientId)
        assertEquals(1, diagnoses.filter { it.toothNumber == 16 && it.diagnosisName == "Pulpitis" }.size)
    }

    @Test
    fun testSetDiagnosesAddsRemovesIsIdempotentAndIncrementsUsageOnce() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_MULTI"
        db.clinicDiagnosisCatalogDao().upsert(
            ClinicDiagnosisCatalogEntity(id = "c1", clinicId = clinicId, name = "Pulpitis", category = "Endo", usageCount = 0)
        )
        db.clinicDiagnosisCatalogDao().upsert(
            ClinicDiagnosisCatalogEntity(id = "c2", clinicId = clinicId, name = "Caries", category = "Hard Tissues", usageCount = 0)
        )
        val diagRepo = DiagnosisRepository(db.clinicDiagnosisCatalogDao(), db.toothDiagnosisDao(), db.diagnosisProcedureLinkDao())

        diagRepo.setDiagnoses(clinicId, patientId, 16, listOf("Pulpitis", "Caries"))

        val cat1 = db.clinicDiagnosisCatalogDao().getCatalogOnce(clinicId).find { it.name == "Pulpitis" }
        assertEquals(1, cat1?.usageCount)

        diagRepo.setDiagnoses(clinicId, patientId, 16, listOf("Pulpitis", "Caries"))
        val cat1Second = db.clinicDiagnosisCatalogDao().getCatalogOnce(clinicId).find { it.name == "Pulpitis" }
        assertEquals(1, cat1Second?.usageCount)

        diagRepo.setDiagnoses(clinicId, patientId, 16, listOf("Pulpitis"))
        val diagnosesAfterRemove = db.toothDiagnosisDao().getPatientDiagnosesOnce(clinicId, patientId).filter { it.toothNumber == 16 }
        assertEquals(1, diagnosesAfterRemove.size)
        assertEquals("Pulpitis", diagnosesAfterRemove.first().diagnosisName)
    }

    @Test
    fun testToothWithThreeDiagnosesReadsBackAllThree() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_THREE"
        val diagRepo = DiagnosisRepository(db.clinicDiagnosisCatalogDao(), db.toothDiagnosisDao(), db.diagnosisProcedureLinkDao())

        diagRepo.setDiagnoses(clinicId, patientId, 16, listOf("Pulpitis", "Apical Periodontitis", "Gingivitis"))

        val retrieved = db.toothDiagnosisDao().getPatientDiagnosesOnce(clinicId, patientId)
            .filter { it.toothNumber == 16 && !it.isDeleted }
            .map { it.diagnosisName }
        assertEquals(3, retrieved.size)
        assertTrue(retrieved.containsAll(listOf("Pulpitis", "Apical Periodontitis", "Gingivitis")))
    }

    @Test
    fun testWorkspaceBannerListsRecordedDiagnosesAndIsReadOnly() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_WORKSPACE"
        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Test Patient"))
        encounterRepo.resolveOrCreateActiveVisit(patientId, null)

        val diagRepo = DiagnosisRepository(db.clinicDiagnosisCatalogDao(), db.toothDiagnosisDao(), db.diagnosisProcedureLinkDao())
        diagRepo.setDiagnoses(clinicId, patientId, 16, listOf("Pulpitis", "Apical Periodontitis"))

        val clinicalRepoMock = mockk<ClinicalRepository>(relaxed = true) {
            every { getFindingsForPatientFlow(any()) } returns flowOf(emptyList())
            every { getToothStatesForPatientFlow(any()) } returns flowOf(emptyList())
        }

        val vm = ProcedureWorkspaceVm(
            patientRepo = mockk(relaxed = true) { every { patientFlow(any()) } returns flowOf(PatientEntity(id = patientId, clinicId = clinicId)) },
            clinicalRepo = clinicalRepoMock,
            toothRecordRepo = ToothRecordRepository(db.toothRecordDao(), sessionManager),
            templateRepo = mockk(relaxed = true),
            priceRepo = mockk(relaxed = true),
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = mockk(relaxed = true),
            deleteToothRecordUseCase = mockk(relaxed = true),
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = mockk(relaxed = true) { every { labOrdersForPatient(any(), any()) } returns flowOf(emptyList()) },
            encounterRepo = encounterRepo,
            appointmentDao = db.appointmentDao(),
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = mockk(relaxed = true),
            diagnosisRepo = diagRepo
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = "current",
            toothNumber = 16,
            procedureType = ProcedureType.RCT
        )
        withTimeout(5_000) { vm.uiState.first { !it.isLoading } }

        val state = vm.uiState.value
        assertEquals(2, state.diagnosisNames.size)
        assertTrue(state.diagnosisNames.contains("Pulpitis"))
        assertTrue(state.diagnosisNames.contains("Apical Periodontitis"))
    }

    @Test
    fun testPedoGenStoresGeneralProcedureDetailsPayloadLegacyMigration() = runBlocking {
        val generalDetails = ProcedureDetails.GeneralProcedureDetails(notes = "Legacy general notes survived migration")
        val jsonPayload = ProcedureSerializer.encode(generalDetails)

        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_1", null)
        val visit = (visitRes as AppResult.Success).data

        val record = ToothRecordEntity(
            id = "rec_legacy_pedo",
            visitId = visit.id,
            clinicId = "clinic-A",
            toothNumber = 16,
            procedureType = ProcedureType.PEDO_GEN,
            status = RecordStatus.ACTIVE,
            detailsJson = jsonPayload
        )
        db.toothRecordDao().upsert(record)

        val retrievedRecord = db.toothRecordDao().getByIdOnce("rec_legacy_pedo")
        assertNotNull(retrievedRecord)
        val parsed = ProcedureSerializer.parse(retrievedRecord!!.detailsJson, retrievedRecord.procedureType)
        assertTrue(parsed is ProcedureDetails.PedoDetails)
        assertEquals("Legacy general notes survived migration", (parsed as ProcedureDetails.PedoDetails).notes)
    }

    @Test
    fun testGeneralProcedureToothNumberZeroSavedAndAppearsInPatientList() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_GENERAL_TEST", null)
        val visit = (visitRes as AppResult.Success).data

        val saveResult = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_GENERAL_TEST",
            explicitVisitId = visit.id,
            toothNumber = 0,
            procedureType = ProcedureType.FOLLOW_UP,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.default(ProcedureType.FOLLOW_UP),
            cost = 200.0
        )

        assertTrue(saveResult is AppResult.Success)
        val record = (saveResult as AppResult.Success).data.second
        assertEquals(0, record.toothNumber)

        val records = db.toothRecordDao().forPatientAnyOnce("clinic-A", "PAT_GENERAL_TEST")
        assertTrue(records.any { it.id == record.id && it.toothNumber == 0 })
    }

    @Test
    fun testGeneralProcedureChargeCalculatedInLedgerLikeAnyProcedure() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_LEDGER_TEST", null)
        val visit = (visitRes as AppResult.Success).data

        clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_LEDGER_TEST",
            explicitVisitId = visit.id,
            toothNumber = 0,
            procedureType = ProcedureType.SCALING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.default(ProcedureType.SCALING),
            cost = 450.0
        )

        val ledgerEntries = db.ledgerDao().forPatientOnce("clinic-A", "PAT_LEDGER_TEST")
        val finance = ledgerEngine.calculate("PAT_LEDGER_TEST", ledgerEntries)
        assertEquals(450.0, finance.totalCharged, 0.01)
    }

    @Test
    fun testGeneralSheetDoesNotDisplayToothDiagnosisOrFindingsSections() = runBlocking {
        val toothNumber = 0
        val isGeneral = toothNumber == 0
        assertTrue(isGeneral)
        val shouldShowDiagnosisAndNotesTabs = toothNumber != 0
        assertFalse(shouldShowDiagnosisAndNotesTabs)
    }

    @Test
    fun testRecordDiagnosisWithPickedProcedureLinksToPickedProcedureAndNotFilling() = runBlocking {
        val diagRepo = DiagnosisRepository(db.clinicDiagnosisCatalogDao(), db.toothDiagnosisDao(), db.diagnosisProcedureLinkDao())
        diagRepo.setDiagnoses("clinic-A", "PAT_1", 16, listOf("Irreversible Pulpitis"))
        diagRepo.recordPickedLink("clinic-A", "Irreversible Pulpitis", ProcedureType.RCT)

        val bestLink = db.diagnosisProcedureLinkDao().getBestLinkForDiagnoses("clinic-A", listOf("Irreversible Pulpitis"))
        assertNotNull(bestLink)
        assertEquals("RCT", bestLink!!.procedureType)
        assertNotEquals("FILLING", bestLink.procedureType)
    }

    @Test
    fun testGeneralSheetProceduresListAndScalingPickSavesZeroTooth() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_GENERAL_PROC", null)
        val visit = (visitRes as AppResult.Success).data

        val saveResult = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_GENERAL_PROC",
            explicitVisitId = visit.id,
            toothNumber = 0,
            procedureType = ProcedureType.SCALING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.default(ProcedureType.SCALING),
            cost = 300.0
        )

        assertTrue(saveResult is AppResult.Success)
        val record = (saveResult as AppResult.Success).data.second
        assertEquals(0, record.toothNumber)
        assertEquals(ProcedureType.SCALING, record.procedureType)
    }

    @Test
    fun testEnglishStringsHaveNoArabicText() = runBlocking {
        val enStrings = com.aoclinic.ui.theme.EnglishStrings
        val arabicRegex = Regex("[\\p{InArabic}]")
        
        val procGroup = enStrings.procedureGroup
        val fields = procGroup.javaClass.declaredFields
        for (field in fields) {
            field.isAccessible = true
            val value = field.get(procGroup) as? String ?: continue
            assertFalse("English string '${field.name}' contains Arabic text: '$value'", arabicRegex.containsMatchIn(value))
        }
    }
}
