package com.aoclinic.workspace

import android.util.Log
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.data.coordination.TransactionCoordinator
import com.aoclinic.domain.*
import com.aoclinic.domain.workspace.CanonicalProcedureWorkspaceContext
import com.aoclinic.domain.workspace.ProcedureModuleRegistry
import com.aoclinic.system.*
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceVm
import com.aoclinic.usecase.clinical.DeleteToothRecordUseCase
import com.aoclinic.usecase.clinical.SaveProcedureUseCase
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProcedureWorkspaceContractTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private val patientRepo = mockk<PatientRepository>(relaxed = true)
    private val clinicalRepo = mockk<ClinicalRepository>(relaxed = true)
    private val toothRecordRepo = mockk<ToothRecordRepository>(relaxed = true)
    private val templateRepo = mockk<ClinicalTemplateRepository>(relaxed = true)
    private val priceRepo = mockk<PriceListRepository>(relaxed = true)
    private val ledgerEngine = mockk<LedgerEngine>(relaxed = true)
    private val saveProcedureUseCase = mockk<SaveProcedureUseCase>(relaxed = true)
    private val deleteToothRecordUseCase = mockk<DeleteToothRecordUseCase>(relaxed = true)
    private val labOrderRepository = mockk<LabOrderRepository>(relaxed = true)
    private val encounterRepo = mockk<EncounterRepository>(relaxed = true)
    private val appointmentDao = mockk<AppointmentDao>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private val db = mockk<AppDatabase>(relaxed = true)
    private val ledgerDao = mockk<LedgerDao>(relaxed = true)
    private val transactionCoordinator = mockk<TransactionCoordinator>(relaxed = true)
    private val diagnosisRepo = mockk<DiagnosisRepository>(relaxed = true)

    private val activeSession = ClinicSession(
        uid = "doc-1",
        activeClinicId = "clinic-A",
        role = UserRole.SPECIALIST,
        membershipStatus = MembershipStatus.ACTIVE,
        sessionState = SessionState.SESSION_READY
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0

        every { sessionManager.session } returns MutableStateFlow(activeSession)
        every { accessPolicy.can(Capability.PROCEDURE_VIEW, activeSession) } returns true
        every { accessPolicy.can(Capability.PROCEDURE_CREATE, activeSession) } returns true
        every { accessPolicy.can(Capability.PROCEDURE_EDIT, activeSession) } returns true

        every { db.ledgerDao() } returns ledgerDao
        coEvery { templateRepo.allNoteTemplatesFlow() } returns flowOf(emptyList())
        coEvery { labOrderRepository.labOrdersForPatient(any(), any()) } returns flowOf(emptyList())
        coEvery { toothRecordRepo.getLatestForPatientToothAndType(any(), any(), any()) } returns null
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    @Test(expected = IllegalArgumentException::class)
    fun testWorkspaceContextRejectsBlankPatientId() {
        CanonicalProcedureWorkspaceContext.resolve(
            session = activeSession,
            patientId = "",
            visitId = "visit-123",
            procedureType = ProcedureType.FILLING,
            toothNumber = 16
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun testWorkspaceContextRejectsCurrentSentinelVisitId() {
        CanonicalProcedureWorkspaceContext.resolve(
            session = activeSession,
            patientId = "pat-123",
            visitId = "current",
            procedureType = ProcedureType.FILLING,
            toothNumber = 16
        )
    }

    @Test
    fun testWorkspaceContextPreservesCanonicalValues() {
        val context = CanonicalProcedureWorkspaceContext.resolve(
            session = activeSession,
            patientId = "pat-100",
            visitId = "visit-200",
            procedureType = ProcedureType.RCT,
            toothNumber = 21,
            existingRecordId = "rec-300"
        )

        assertEquals("clinic-A", context.clinicId)
        assertEquals("pat-100", context.patientId)
        assertEquals("visit-200", context.visitId)
        assertEquals(ProcedureType.RCT, context.procedureType)
        assertEquals(21, context.toothNumber)
        assertEquals("rec-300", context.existingRecordId)
    }

    @Test
    fun testProcedureModuleRegistryMapsAllSupportedTypes() {
        ProcedureType.entries.forEach { type ->
            val module = ProcedureModuleRegistry.resolve(type)
            assertNotNull(module)
            assertNotNull(module.domainName)
        }
    }

    @Test
    fun testMultipleArrivedAppointmentsSurfacesConflictErrorWithoutCreatingUnlinkedVisit() = runBlocking {
        val patientId = "pat-multi"
        val patientObj = PatientEntity(id = patientId, clinicId = "clinic-A", name = "Test Patient")
        coEvery { patientRepo.patientFlow(patientId) } returns flowOf(patientObj)

        val arrivedList = listOf(
            AppointmentEntity(id = "appt-1", clinicId = "clinic-A", patientId = patientId, contactStatus = "ARRIVED"),
            AppointmentEntity(id = "appt-2", clinicId = "clinic-A", patientId = patientId, contactStatus = "ARRIVED")
        )
        coEvery { appointmentDao.forPatientOnce("clinic-A", patientId) } returns arrivedList

        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = toothRecordRepo,
            templateRepo = templateRepo,
            priceRepo = priceRepo,
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = saveProcedureUseCase,
            deleteToothRecordUseCase = deleteToothRecordUseCase,
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = labOrderRepository,
            encounterRepo = encounterRepo,
            appointmentDao = appointmentDao,
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = transactionCoordinator,
            diagnosisRepo = diagnosisRepo
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = null,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING
        )

        val state = vm.uiState.value
        assertNotNull(state.encounterConflict)
        assertEquals(2, state.encounterConflict?.candidateAppointments?.size)
        // Verify resolveOrCreateActiveVisit was NOT called because DO NOT GUESS rule triggered!
        coVerify(exactly = 0) { encounterRepo.resolveOrCreateActiveVisit(any(), any()) }
    }

    @Test
    fun testCompletedProcedureCannotBeCancelledInWorkspace() = runBlocking {
        val patientId = "pat-comp"
        val recordId = "rec-completed"
        val visitId = "visit-comp"

        val completedRecord = ToothRecordEntity(
            id = recordId,
            visitId = visitId,
            clinicId = "clinic-A",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.COMPLETED,
            cost = 100.0
        )
        coEvery { toothRecordRepo.getToothRecordByIdOnce(recordId) } returns completedRecord
        coEvery { encounterRepo.getVisitById(visitId) } returns VisitEntity(id = visitId, patientId = patientId, clinicId = "clinic-A")
        coEvery { patientRepo.patientFlow(patientId) } returns flowOf(PatientEntity(id = patientId, clinicId = "clinic-A"))

        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = toothRecordRepo,
            templateRepo = templateRepo,
            priceRepo = priceRepo,
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = saveProcedureUseCase,
            deleteToothRecordUseCase = deleteToothRecordUseCase,
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = labOrderRepository,
            encounterRepo = encounterRepo,
            appointmentDao = appointmentDao,
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = transactionCoordinator,
            diagnosisRepo = diagnosisRepo
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            existingRecordId = recordId
        )

        vm.cancelProcedure()

        val state = vm.uiState.value
        assertNotNull(state.validationError)
        assertTrue(state.validationError!!.contains("A reason is required to cancel a completed procedure"))
        coVerify(exactly = 0) { transactionCoordinator.cancelProcedure(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun testPostedCostTreatedAsImmutable() = runBlocking {
        val patientId = "pat-posted"
        val recordId = "rec-posted"
        val visitId = "visit-posted"

        val postedRecord = ToothRecordEntity(
            id = recordId,
            visitId = visitId,
            clinicId = "clinic-A",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            cost = 150.0
        )
        coEvery { toothRecordRepo.getToothRecordByIdOnce(recordId) } returns postedRecord
        coEvery { encounterRepo.getVisitById(visitId) } returns VisitEntity(id = visitId, patientId = patientId, clinicId = "clinic-A")
        coEvery { patientRepo.patientFlow(patientId) } returns flowOf(PatientEntity(id = patientId, clinicId = "clinic-A"))
        coEvery { ledgerDao.getById("CHG_$recordId") } returns LedgerEntry(id = "CHG_$recordId", amount = 150.0, type = LedgerEntryType.CHARGE)

        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = toothRecordRepo,
            templateRepo = templateRepo,
            priceRepo = priceRepo,
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = saveProcedureUseCase,
            deleteToothRecordUseCase = deleteToothRecordUseCase,
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = labOrderRepository,
            encounterRepo = encounterRepo,
            appointmentDao = appointmentDao,
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = transactionCoordinator,
            diagnosisRepo = diagnosisRepo
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            existingRecordId = recordId
        )

        val state = vm.uiState.value
        assertEquals(150.0, state.resolvedCost, 0.01)
        assertNull(state.manualCostOverride)
    }

    @Test
    fun testLabFeeWithoutLabOrderIdRejected() = runBlocking {
        val patientId = "pat-lab"
        val visitId = "visit-lab"

        coEvery { encounterRepo.getVisitById(visitId) } returns VisitEntity(id = visitId, patientId = patientId, clinicId = "clinic-A")
        coEvery { patientRepo.patientFlow(patientId) } returns flowOf(PatientEntity(id = patientId, clinicId = "clinic-A"))

        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = toothRecordRepo,
            templateRepo = templateRepo,
            priceRepo = priceRepo,
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = saveProcedureUseCase,
            deleteToothRecordUseCase = deleteToothRecordUseCase,
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = labOrderRepository,
            encounterRepo = encounterRepo,
            appointmentDao = appointmentDao,
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = transactionCoordinator,
            diagnosisRepo = diagnosisRepo
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.CROWN
        )

        // Add a treatment session with labFee > 0.01
        val detailsWithLabFee = ProcedureDetails.ProsthodonticDetails(
            sessions = listOf(TreatmentSession(id = "sess-1", title = "Prep", labFee = 50.0))
        )
        vm.updateProcedureDetails(detailsWithLabFee)

        vm.saveActiveProcedure()

        val state = vm.uiState.value
        assertNotNull(state.validationError)
        assertTrue(state.validationError!!.contains("LAB_ORDER_REQUIRED"))
        coVerify(exactly = 0) { saveProcedureUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun testClinicalMaterialSelectionUpdatesCostForNewProcedure() = runBlocking {
        val patientId = "pat-new-mat"
        val visitId = "visit-new-mat"

        coEvery { encounterRepo.getVisitById(visitId) } returns VisitEntity(id = visitId, patientId = patientId, clinicId = "clinic-A")
        coEvery { toothRecordRepo.getToothRecordByIdOnce(any()) } returns null
        coEvery { toothRecordRepo.getToothRecordByVisitToothAndType(any(), any(), any()) } returns null
        coEvery { toothRecordRepo.getOngoingToothRecord(any(), any(), any(), any()) } returns null
        coEvery { toothRecordRepo.getLatestForPatientToothAndType(any(), any(), any()) } returns null
        coEvery { toothRecordRepo.getLatestForPatientToothAndType(any(), any(), any()) } returns null
        coEvery { patientRepo.patientFlow(patientId) } returns flowOf(PatientEntity(id = patientId, clinicId = "clinic-A"))
        coEvery { priceRepo.getPricesForProcedure("clinic-A", ProcedureType.FILLING) } returns listOf(
            PriceListEntity(id = "p-1", clinicId = "clinic-A", procedureType = ProcedureType.FILLING, variant = "COMPOSITE", price = 120.0),
            PriceListEntity(id = "p-2", clinicId = "clinic-A", procedureType = ProcedureType.FILLING, variant = "AMALGAM", price = 80.0)
        )

        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = toothRecordRepo,
            templateRepo = templateRepo,
            priceRepo = priceRepo,
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = saveProcedureUseCase,
            deleteToothRecordUseCase = deleteToothRecordUseCase,
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = labOrderRepository,
            encounterRepo = encounterRepo,
            appointmentDao = appointmentDao,
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = transactionCoordinator,
            diagnosisRepo = diagnosisRepo
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING
        )

        testDispatcher.scheduler.advanceUntilIdle()

        // Select Amalgam in Clinical Details
        vm.updateRestorativeMaterial(FillingMaterial.AMALGAM)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("AMALGAM", state.selectedVariant?.variant)
        assertEquals(80.0, state.resolvedCost, 0.01)
    }

    @Test
    fun testExistingPostedProcedure_ClinicalEditDoesNotChangePostedCost() = runBlocking {
        val patientId = "pat-edit-posted"
        val recordId = "rec-edit-posted"
        val visitId = "visit-edit-posted"

        val postedRecord = ToothRecordEntity(
            id = recordId,
            visitId = visitId,
            clinicId = "clinic-A",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            cost = 100.0
        )
        coEvery { toothRecordRepo.getToothRecordByIdOnce(recordId) } returns postedRecord
        coEvery { encounterRepo.getVisitById(visitId) } returns VisitEntity(id = visitId, patientId = patientId, clinicId = "clinic-A")
        coEvery { patientRepo.patientFlow(patientId) } returns flowOf(PatientEntity(id = patientId, clinicId = "clinic-A"))
        coEvery { ledgerDao.getById("CHG_$recordId") } returns LedgerEntry(id = "CHG_$recordId", amount = 100.0, type = LedgerEntryType.CHARGE)
        coEvery { priceRepo.getPricesForProcedure("clinic-A", ProcedureType.FILLING) } returns listOf(
            PriceListEntity(id = "p-1", clinicId = "clinic-A", procedureType = ProcedureType.FILLING, variant = "COMPOSITE", price = 250.0)
        )

        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = toothRecordRepo,
            templateRepo = templateRepo,
            priceRepo = priceRepo,
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = saveProcedureUseCase,
            deleteToothRecordUseCase = deleteToothRecordUseCase,
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = labOrderRepository,
            encounterRepo = encounterRepo,
            appointmentDao = appointmentDao,
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = transactionCoordinator,
            diagnosisRepo = diagnosisRepo
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            existingRecordId = recordId
        )

        testDispatcher.scheduler.advanceUntilIdle()

        // Clinical Details update (e.g. diagnostic notes or surfaces changed)
        val updatedDetails = ProcedureDetails.FillingDetails(notes = "New diagnostic notes added in clinical details")
        vm.updateProcedureDetails(updatedDetails)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("Resolved cost MUST remain equal to historical posted cost (100.0)", 100.0, state.resolvedCost, 0.01)
    }

    @Test
    fun testSaveEntryGuardRejectsConcurrentSaves() = runBlocking {
        val patientId = "pat-guard"
        val visitId = "visit-guard"

        coEvery { encounterRepo.getVisitById(visitId) } returns VisitEntity(id = visitId, patientId = patientId, clinicId = "clinic-A")
        coEvery { patientRepo.patientFlow(patientId) } returns flowOf(PatientEntity(id = patientId, clinicId = "clinic-A"))
        
        // Make saveProcedureUseCase suspend to simulate in-flight save
        coEvery { saveProcedureUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } coAnswers {
            delay(100)
            AppResult.Success(Pair(VisitEntity(id = visitId, clinicId = "clinic-A"), ToothRecordEntity(id = "rec-1", visitId = visitId, clinicId = "clinic-A")))
        }

        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = toothRecordRepo,
            templateRepo = templateRepo,
            priceRepo = priceRepo,
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = saveProcedureUseCase,
            deleteToothRecordUseCase = deleteToothRecordUseCase,
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = labOrderRepository,
            encounterRepo = encounterRepo,
            appointmentDao = appointmentDao,
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = transactionCoordinator,
            diagnosisRepo = diagnosisRepo
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING
        )

        testDispatcher.scheduler.advanceUntilIdle()

        // First save event
        vm.saveActiveProcedure()
        assertTrue(vm.uiState.value.isLoading)

        // Second save event while loading (should be rejected immediately)
        vm.completeProcedure()

        // Verify saveProcedureUseCase was called exactly ONCE due to synchronous entry guard
        coVerify(exactly = 1) { saveProcedureUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun testNewRestorativeProcedureInitializationMatchesClinicalMaterialPrice() = runBlocking {
        val patientId = "pat-init"
        val visitId = "visit-init"

        coEvery { encounterRepo.getVisitById(visitId) } returns VisitEntity(id = visitId, patientId = patientId, clinicId = "clinic-A")
        coEvery { patientRepo.patientFlow(patientId) } returns flowOf(PatientEntity(id = patientId, clinicId = "clinic-A"))
        coEvery { toothRecordRepo.getToothRecordByIdOnce(any()) } returns null
        coEvery { toothRecordRepo.getToothRecordByVisitToothAndType(any(), any(), any()) } returns null
        coEvery { toothRecordRepo.getOngoingToothRecord(any(), any(), any(), any()) } returns null
        coEvery { toothRecordRepo.getLatestForPatientToothAndType(any(), any(), any()) } returns null
        coEvery { toothRecordRepo.getLatestForPatientToothAndType(any(), any(), any()) } returns null
        
        val variants = listOf(
            PriceListEntity(id = "p1", clinicId = "clinic-A", procedureType = ProcedureType.FILLING, variant = "AMALGAM", price = 50.0),
            PriceListEntity(id = "p2", clinicId = "clinic-A", procedureType = ProcedureType.FILLING, variant = "COMPOSITE", price = 150.0)
        )
        coEvery { priceRepo.getPricesForProcedure("clinic-A", ProcedureType.FILLING) } returns variants

        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = toothRecordRepo,
            templateRepo = templateRepo,
            priceRepo = priceRepo,
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = saveProcedureUseCase,
            deleteToothRecordUseCase = deleteToothRecordUseCase,
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = labOrderRepository,
            encounterRepo = encounterRepo,
            appointmentDao = appointmentDao,
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = transactionCoordinator,
            diagnosisRepo = diagnosisRepo
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING
        )

        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("Default material must be COMPOSITE", FillingMaterial.COMPOSITE, (state.procedureDetails as ProcedureDetails.FillingDetails).material)
        assertEquals("Selected variant must match COMPOSITE variant", "COMPOSITE", state.selectedVariant?.variant)
        assertEquals("Resolved cost must be COMPOSITE price (150.0), not first variant Amalgam (50.0)", 150.0, state.resolvedCost, 0.01)
    }

    @Test
    fun testNewRestorativeProcedureNoMatchDoesNotSelectFirstVariant() = runBlocking {
        val patientId = "pat-nomatch"
        val visitId = "visit-nomatch"

        coEvery { encounterRepo.getVisitById(visitId) } returns VisitEntity(id = visitId, patientId = patientId, clinicId = "clinic-A")
        coEvery { patientRepo.patientFlow(patientId) } returns flowOf(PatientEntity(id = patientId, clinicId = "clinic-A"))
        coEvery { toothRecordRepo.getToothRecordByIdOnce(any()) } returns null
        coEvery { toothRecordRepo.getToothRecordByVisitToothAndType(any(), any(), any()) } returns null
        coEvery { toothRecordRepo.getOngoingToothRecord(any(), any(), any(), any()) } returns null
        coEvery { toothRecordRepo.getLatestForPatientToothAndType(any(), any(), any()) } returns null
        
        // Price list has ONLY Amalgam, but default material is COMPOSITE (no match for COMPOSITE)
        val variants = listOf(
            PriceListEntity(id = "p1", clinicId = "clinic-A", procedureType = ProcedureType.FILLING, variant = "AMALGAM", price = 50.0)
        )
        coEvery { priceRepo.getPricesForProcedure("clinic-A", ProcedureType.FILLING) } returns variants

        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = toothRecordRepo,
            templateRepo = templateRepo,
            priceRepo = priceRepo,
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = saveProcedureUseCase,
            deleteToothRecordUseCase = deleteToothRecordUseCase,
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = labOrderRepository,
            encounterRepo = encounterRepo,
            appointmentDao = appointmentDao,
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = transactionCoordinator,
            diagnosisRepo = diagnosisRepo
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING
        )

        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("Default material must be COMPOSITE", FillingMaterial.COMPOSITE, (state.procedureDetails as ProcedureDetails.FillingDetails).material)
        assertNull("Selected variant must be null when no matching price variant exists (must not fallback to first variant Amalgam)", state.selectedVariant)
        assertEquals("Resolved cost must be 0.0 when no matching price exists", 0.0, state.resolvedCost, 0.01)
    }

    @Test
    fun testWorkspaceLabOrderContextInheritanceAndFinancialIsolation() = runBlocking {
        val patientId = "pat-lab"
        val visitId = "visit-lab"
        val recordId = "rec-lab"

        coEvery { encounterRepo.getVisitById(visitId) } returns VisitEntity(id = visitId, patientId = patientId, clinicId = "clinic-A")
        coEvery { patientRepo.patientFlow(patientId) } returns flowOf(PatientEntity(id = patientId, clinicId = "clinic-A"))
        coEvery { toothRecordRepo.getToothRecordByIdOnce(recordId) } returns ToothRecordEntity(id = recordId, visitId = visitId, clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.CROWN)
        coEvery { toothRecordRepo.getToothRecordByVisitToothAndType(any(), any(), any()) } returns ToothRecordEntity(id = recordId, visitId = visitId, clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.CROWN)
        coEvery { toothRecordRepo.getOngoingToothRecord(any(), any(), any(), any()) } returns null
        
        coEvery { saveProcedureUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns AppResult.Success(
            Pair(VisitEntity(id = visitId, patientId = patientId, clinicId = "clinic-A"), ToothRecordEntity(id = recordId, visitId = visitId, clinicId = "clinic-A", toothNumber = 16, procedureType = ProcedureType.CROWN))
        )

        val createdOrder = LabOrderEntity(
            id = "lab-1",
            patientId = patientId,
            clinicId = "clinic-A",
            procedureId = recordId,
            visitId = visitId,
            workType = "Crown",
            toothNumbers = "16",
            cost = 0.0,
            remakeCount = 0
        )
        coEvery { labOrderRepository.createLabOrder(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns AppResult.Success(createdOrder)
        coEvery { labOrderRepository.updateLabFee("lab-1", 120.0, any()) } returns AppResult.Success(Unit)
        coEvery { labOrderRepository.resendRemake("lab-1", any(), any()) } returns AppResult.Success(createdOrder.copy(remakeCount = 1, status = "SENT"))
        coEvery { labOrderRepository.labOrdersForPatient("clinic-A", patientId) } returns flowOf(listOf(createdOrder))

        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = toothRecordRepo,
            templateRepo = templateRepo,
            priceRepo = priceRepo,
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = saveProcedureUseCase,
            deleteToothRecordUseCase = deleteToothRecordUseCase,
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = labOrderRepository,
            encounterRepo = encounterRepo,
            appointmentDao = appointmentDao,
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = transactionCoordinator,
            diagnosisRepo = diagnosisRepo
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visitId,
            toothNumber = 16,
            procedureType = ProcedureType.CROWN,
            existingRecordId = recordId
        )
        testDispatcher.scheduler.advanceUntilIdle()

        vm.createLabOrderFromWorkspace(workType = "Crown", initialCost = 0.0)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { labOrderRepository.createLabOrder(eq(patientId), eq(recordId), any(), any(), any(), any(), any(), any(), any()) }

        vm.updateLabOrderCost("lab-1", 120.0)
        testDispatcher.scheduler.advanceUntilIdle()
        coVerify { labOrderRepository.updateLabFee("lab-1", 120.0, "doc-1") }

        vm.requestLabOrderRemake("lab-1", createdOrder.version)
        testDispatcher.scheduler.advanceUntilIdle()
        coVerify { labOrderRepository.resendRemake("lab-1", 0L, createdOrder.version) }
    }

    @Test
    fun testProcedureTypeRoundTripAcrossAllEntries() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "pat-roundtrip"
        val visitId = "visit-roundtrip"

        for (type in ProcedureType.entries) {
            val defaultDetails = ProcedureSerializer.default(type)
            val encoded = ProcedureSerializer.encode(defaultDetails)
            val recordId = "rec_${type.name.lowercase()}"
            val record = ToothRecordEntity(
                id = recordId,
                visitId = visitId,
                clinicId = clinicId,
                toothNumber = 16,
                procedureType = type,
                status = RecordStatus.ACTIVE,
                detailsJson = encoded
            )
            coEvery { toothRecordRepo.getToothRecordByIdOnce(recordId) } returns record

            val readBack = toothRecordRepo.getToothRecordByIdOnce(recordId)
            assertNotNull(readBack)
            val parsed = ProcedureSerializer.parse(readBack!!.detailsJson, readBack.procedureType)
            assertNotNull(parsed)
            assertEquals("Failed for ProcedureType.$type: expected ${defaultDetails::class} but was ${parsed::class}", defaultDetails::class, parsed::class)
        }
    }

    @Test
    fun testCorruptDetailsJsonProducesVisibleError() = runBlocking {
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
        coEvery { toothRecordRepo.getToothRecordByIdOnce(recordId) } returns corruptRecord
        coEvery { encounterRepo.getVisitById(visitId) } returns VisitEntity(id = visitId, patientId = patientId, clinicId = clinicId)
        coEvery { patientRepo.patientFlow(patientId) } returns flowOf(PatientEntity(id = patientId, clinicId = clinicId))

        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = toothRecordRepo,
            templateRepo = templateRepo,
            priceRepo = priceRepo,
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = saveProcedureUseCase,
            deleteToothRecordUseCase = deleteToothRecordUseCase,
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = labOrderRepository,
            encounterRepo = encounterRepo,
            appointmentDao = appointmentDao,
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = transactionCoordinator,
            diagnosisRepo = diagnosisRepo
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
        assertNotNull(state.validationError)
        assertTrue(state.validationError!!.contains("Saved details could not be read"))
    }
}
