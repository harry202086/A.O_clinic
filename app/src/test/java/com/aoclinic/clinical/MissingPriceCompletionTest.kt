package com.aoclinic.clinical

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceVm
import com.aoclinic.usecase.clinical.SaveProcedureUseCase
import com.aoclinic.usecase.clinical.DeleteToothRecordUseCase
import io.mockk.*
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.delay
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
class MissingPriceCompletionTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var db: AppDatabase
    private lateinit var clinicalRepo: ClinicalRepository
    private lateinit var encounterRepo: EncounterRepository
    private lateinit var priceRepo: PriceListRepositoryImpl
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)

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

        priceRepo = PriceListRepositoryImpl(
            db.priceListDao(),
            db.clinicDiagnosisCatalogDao(),
            db.pendingPushDao(),
            dagger.Lazy { syncManager }
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
        unmockkAll()
    }

    private fun createVm(): ProcedureWorkspaceVm {
        val patientRepoMock = mockk<PatientRepository>(relaxed = true)
        every { patientRepoMock.patientFlow(any()) } answers {
            flowOf(PatientEntity(id = firstArg(), clinicId = "clinic-A", name = "Test"))
        }

        return ProcedureWorkspaceVm(
            patientRepo = patientRepoMock,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = mockk(relaxed = true),
            templateRepo = mockk(relaxed = true),
            priceRepo = priceRepo,
            ledgerEngine = LedgerEngine(db = db, syncManagerLazy = dagger.Lazy { syncManager }, authManager = authManager, sessionManager = sessionManager),
            saveProcedureUseCase = SaveProcedureUseCase(clinicalRepo),
            deleteToothRecordUseCase = DeleteToothRecordUseCase(clinicalRepo),
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = mockk(relaxed = true),
            encounterRepo = encounterRepo,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = mockk(relaxed = true),
            diagnosisRepo = DiagnosisRepository(db.clinicDiagnosisCatalogDao(), db.toothDiagnosisDao(), db.diagnosisProcedureLinkDao())
        )
    }

    private suspend fun waitUntilSaved() {
        withTimeout(3000L) {
            while (db.toothRecordDao().getAllOnce().isEmpty()) {
                delay(10)
            }
        }
    }

    @Test
    fun testFillingMissingPriceBoxUnticked() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_FILL_1"
        val visit = (encounterRepo.resolveOrCreateActiveVisit(patientId, null) as AppResult.Success).data

        val vm = createVm()
        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visit.id,
            toothNumber = 36,
            procedureType = ProcedureType.FILLING
        )
        testDispatcher.scheduler.advanceUntilIdle()

        vm.updateProcedureDetails(ProcedureDetails.FillingDetails(material = "COMPOSITE", surfaces = listOf("O")))
        vm.completeWithMissingPrice(250.0, saveAsDefault = false, "Composite")
        waitUntilSaved()
        testDispatcher.scheduler.advanceUntilIdle()

        val records = db.toothRecordDao().getAllOnce()
        assertEquals(1, records.size)
        assertEquals(250.0, records[0].cost, 0.001)
        assertEquals(RecordStatus.COMPLETED, records[0].status)

        val prices = priceRepo.getPricesForProcedure(clinicId, ProcedureType.FILLING)
        assertTrue(prices.none { it.variant.equals("COMPOSITE", true) })
    }

    @Test
    fun testFillingMissingPriceBoxTicked() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_FILL_2"
        val visit = (encounterRepo.resolveOrCreateActiveVisit(patientId, null) as AppResult.Success).data

        val vm = createVm()
        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visit.id,
            toothNumber = 37,
            procedureType = ProcedureType.FILLING
        )
        testDispatcher.scheduler.advanceUntilIdle()

        vm.updateProcedureDetails(ProcedureDetails.FillingDetails(material = "COMPOSITE", surfaces = listOf("MO")))
        vm.completeWithMissingPrice(250.0, saveAsDefault = true, "Composite")
        waitUntilSaved()
        testDispatcher.scheduler.advanceUntilIdle()

        val records = db.toothRecordDao().getAllOnce()
        assertEquals(1, records.size)
        assertEquals(250.0, records[0].cost, 0.001)
        assertEquals(RecordStatus.COMPLETED, records[0].status)

        val fillingPrices = priceRepo.getPricesForProcedure(clinicId, ProcedureType.FILLING)
        val extractionPrices = priceRepo.getPricesForProcedure(clinicId, ProcedureType.EXTRACTION)

        val compRow = fillingPrices.find { it.variant.equals("COMPOSITE", true) }
        assertNotNull(compRow)
        assertEquals(250.0, compRow!!.price, 0.001)
        assertEquals("Composite", compRow.label)
        assertTrue(extractionPrices.none { it.variant.equals("COMPOSITE", true) })
    }

    @Test
    fun testFillingMissingPriceWriteThrows() = runBlocking {
        val patientId = "PAT_FILL_3"
        val visit = (encounterRepo.resolveOrCreateActiveVisit(patientId, null) as AppResult.Success).data

        val failingPriceRepo = mockk<PriceListRepositoryImpl>(relaxed = true)
        coEvery { failingPriceRepo.getPricesForProcedure(any(), any()) } returns emptyList()
        coEvery { failingPriceRepo.upsertPrice(any()) } throws RuntimeException("DB fail")

        val patientRepoMock = mockk<PatientRepository>(relaxed = true)
        every { patientRepoMock.patientFlow(any()) } answers {
            flowOf(PatientEntity(id = firstArg(), clinicId = "clinic-A", name = "Test"))
        }

        val vm = ProcedureWorkspaceVm(
            patientRepo = patientRepoMock,
            clinicalRepo = clinicalRepo,
            toothRecordRepo = mockk(relaxed = true),
            templateRepo = mockk(relaxed = true),
            priceRepo = failingPriceRepo,
            ledgerEngine = LedgerEngine(db = db, syncManagerLazy = dagger.Lazy { syncManager }, authManager = authManager, sessionManager = sessionManager),
            saveProcedureUseCase = SaveProcedureUseCase(clinicalRepo),
            deleteToothRecordUseCase = DeleteToothRecordUseCase(clinicalRepo),
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = mockk(relaxed = true),
            encounterRepo = encounterRepo,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = mockk(relaxed = true),
            diagnosisRepo = DiagnosisRepository(db.clinicDiagnosisCatalogDao(), db.toothDiagnosisDao(), db.diagnosisProcedureLinkDao())
        )

        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visit.id,
            toothNumber = 38,
            procedureType = ProcedureType.FILLING
        )
        testDispatcher.scheduler.advanceUntilIdle()

        vm.updateProcedureDetails(ProcedureDetails.FillingDetails(material = "COMPOSITE", surfaces = listOf("O")))
        vm.completeWithMissingPrice(250.0, saveAsDefault = true, "Composite")
        waitUntilSaved()
        testDispatcher.scheduler.advanceUntilIdle()

        val records = db.toothRecordDao().getAllOnce()
        assertEquals(1, records.size)
        assertEquals(250.0, records[0].cost, 0.001)
        assertEquals(RecordStatus.COMPLETED, records[0].status)
        assertTrue(vm.uiState.value.priceListWriteFailed)
    }

    @Test
    fun testExtractionMissingPriceBoxTicked() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_EXT_1"
        val visit = (encounterRepo.resolveOrCreateActiveVisit(patientId, null) as AppResult.Success).data

        val vm = createVm()
        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visit.id,
            toothNumber = 48,
            procedureType = ProcedureType.EXTRACTION
        )
        testDispatcher.scheduler.advanceUntilIdle()

        vm.updateProcedureDetails(ProcedureDetails.ExtractionDetails(extractionType = "SURGICAL"))
        vm.completeWithMissingPrice(375.0, saveAsDefault = true, "Surgical")
        waitUntilSaved()
        testDispatcher.scheduler.advanceUntilIdle()

        val records = db.toothRecordDao().getAllOnce()
        assertEquals(1, records.size)
        assertEquals(375.0, records[0].cost, 0.001)
        assertEquals(RecordStatus.COMPLETED, records[0].status)

        val extractionPrices = priceRepo.getPricesForProcedure(clinicId, ProcedureType.EXTRACTION)
        val surgicalRow = extractionPrices.find { it.variant.equals("SURGICAL", true) }
        assertNotNull(surgicalRow)
        assertEquals(375.0, surgicalRow!!.price, 0.001)
    }
}
