package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceVm
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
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
class ProcedureRoundTripTest {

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
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_1", null)
        val visit = (visitRes as AppResult.Success).data

        val saveResult = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(notes = "Original notes"),
            cost = 100.0
        )
        val (_, record) = (saveResult as AppResult.Success).data

        // Corrupt detailsJson in DB directly
        val corruptedRecord = record.copy(detailsJson = "{CORRUPTED_JSON_DETAILS_SYNTAX_ERROR}")
        db.toothRecordDao().upsert(corruptedRecord)

        val vm = ProcedureWorkspaceVm(
            patientRepo = mockk(relaxed = true) {
                coEvery { patientFlow(any()) } returns flowOf(PatientEntity(id = "PAT_1", clinicId = "clinic-A"))
            },
            clinicalRepo = clinicalRepo,
            toothRecordRepo = mockk(relaxed = true) {
                coEvery { getToothRecordByIdOnce(record.id) } returns corruptedRecord
            },
            templateRepo = mockk(relaxed = true),
            priceRepo = mockk(relaxed = true),
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = mockk(relaxed = true),
            deleteToothRecordUseCase = mockk(relaxed = true),
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = mockk(relaxed = true),
            encounterRepo = encounterRepo,
            appointmentDao = db.appointmentDao(),
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy,
            db = db,
            transactionCoordinator = mockk(relaxed = true)
        )

        vm.initWorkspace(
            patientId = "PAT_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            existingRecordId = record.id
        )

        val state = vm.uiState.value
        assertNotNull("Validation error must be populated for corrupt detailsJson", state.validationError)
        assertTrue(
            "Validation error message must clearly state reading failure: ${state.validationError}",
            state.validationError!!.contains("Saved details could not be read")
        )
    }
}
