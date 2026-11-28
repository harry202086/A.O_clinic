package com.aoclinic.clinical

import androidx.compose.ui.graphics.Color
import androidx.room.withTransaction
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.aoclinic.ui.screens.ProcedureVm
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProcedureTypePropagationAndClassificationTest {

    private val testDispatcher = StandardTestDispatcher()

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
    private val clinicRepo = mockk<ClinicRepository>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)

    private lateinit var clinicalRepo: ClinicalRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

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

        clinicalRepo = ClinicalRepository(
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
        every { authManager.userProfile.value } returns UserProfile(uid = "doc1", clinicId = "clinic1", role = UserRole.OWNER)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // REQUIREMENT A & B: New procedure saves must require explicit procedureType and not default to FOLLOW_UP
    @Test(expected = IllegalArgumentException::class)
    fun testNewProcedureSave_FailsIfProcedureTypeNull() {
        val vm = ProcedureVm(
            repo = clinicRepo,
            patientRepo = mockk(relaxed = true),
            clinicalRepo = clinicalRepo,
            priceRepo = mockk(relaxed = true),
            ledgerEngine = mockk(relaxed = true),
            saveProcedureUseCase = mockk(relaxed = true),
            authManager = authManager,
            media = mockk(relaxed = true),
            deleteToothRecordUseCase = mockk(relaxed = true),
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true)
        )
        vm.initContext("patient_1", "visit_1", null)

        // Attempting to call requestSave with procedureType == null on a new record (currentRecord == null)
        vm.requestSave(
            status = RecordStatus.ACTIVE,
            procedureType = null
        )
    }

    // REQUIREMENT C, D & H: Test representative procedure types through mutation boundary
    @Test
    fun testRepresentativeProcedureTypes_PersistedExactlyAndChargedOnce() = runBlocking {
        val representativeTypes = listOf(
            ProcedureType.EXTRACTION,
            ProcedureType.RCT,
            ProcedureType.FILLING,
            ProcedureType.CROWN,
            ProcedureType.BRIDGE,
            ProcedureType.ENDO_REtreatment,
            ProcedureType.PULPOTOMY,
            ProcedureType.PULPECTOMY,
            ProcedureType.SCALING,
            ProcedureType.VENEER,
            ProcedureType.RPD,
            ProcedureType.SPACE_MAINTAINER,
            ProcedureType.FOLLOW_UP
        )

        for ((index, type) in representativeTypes.withIndex()) {
            val recordSlot = slot<ToothRecordEntity>()
            coEvery { toothDao.upsert(capture(recordSlot)) } returns 1L
            clearMocks(ledgerEngine)

            val result = clinicalRepo.saveProcedureWithFinancialConsequence(
                patientId = "pat_1",
                explicitVisitId = "vis_1",
                toothNumber = 11 + index,
                procedureType = type,
                status = RecordStatus.COMPLETED,
                details = ProcedureDetails.GeneralProcedureDetails("test"),
                cost = 100.0 + index
            )

            assertTrue("Save failed for $type", result is AppResult.Success)
            assertEquals("Persisted procedureType must match selected type for $type", type, recordSlot.captured.procedureType)

            // Requirement H: Financial charge occurs exactly once
            coVerify(exactly = 1) {
                ledgerEngine.chargeForProcedure(
                    recordId = recordSlot.captured.id,
                    patientId = "pat_1",
                    visitId = "vis_1",
                    cost = 100.0 + index,
                    discount = 0.0,
                    doctorId = any(),
                    doctorShare = any(),
                    labFee = any(),
                    date = any()
                )
            }
        }
    }

    // REQUIREMENT E: Re-selection by same tooth + same ProcedureType finds the saved record
    @Test
    fun testReselection_ByToothAndType_FindsSavedRecord() = runBlocking {
        val visitId = "vis_reselect"
        val toothNum = 16
        val procType = ProcedureType.EXTRACTION

        val savedRecord = ToothRecordEntity(
            id = "rec_ext_16",
            visitId = visitId,
            clinicId = "clinic1",
            toothNumber = toothNum,
            procedureType = procType,
            status = RecordStatus.ACTIVE,
            detailsJson = "{}"
        )

        coEvery { toothDao.getByVisitToothAndType(visitId, toothNum, procType) } returns savedRecord

        val found = clinicalRepo.getToothRecordByVisitToothAndType(visitId, toothNum, procType)
        assertNotNull("Re-selecting tooth with saved procedure type must find record", found)
        assertEquals("rec_ext_16", found?.id)
        assertEquals(ProcedureType.EXTRACTION, found?.procedureType)
    }

    // REQUIREMENT F: Dental Chart presentation classifier produces an intentional category for EVERY ProcedureType
    @Test
    fun testDentalChartCategory_CoversAllProcedureTypes() {
        for (type in ProcedureType.entries) {
            val category = type.toChartCategory()
            assertNotNull("Category must not be null for $type", category)
            val colors = category.getChartColors()
            assertNotNull("Colors pair must not be null for $category", colors)
            assertNotEquals("Category background color for $type must be non-zero alpha", 0f, colors.first.alpha)
        }
    }

    // REQUIREMENT G: record == null is distinguishable from valid record with procedure type
    @Test
    fun testRecordNull_DistinguishableFromValidRecord() {
        val nullRecordBg = Color.White.copy(0.04f)

        for (type in ProcedureType.entries) {
            val (bg, _) = type.toChartCategory().getChartColors()
            assertNotEquals("Valid record type $type must have background distinct from untreated/null background", nullRecordBg, bg)
        }
    }
}
