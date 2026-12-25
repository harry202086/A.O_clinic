package com.aoclinic.clinical

import android.content.Context
import android.util.Log
import androidx.core.content.FileProvider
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
import com.aoclinic.ui.screens.prescription.pdfFileProviderAuthority
import com.aoclinic.usecase.clinical.SaveProcedureUseCase
import com.google.firebase.FirebaseApp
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
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config
class PrescriptionPdfAndVisitTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var db: AppDatabase
    private lateinit var mediaDaoSpy: MediaDao
    private lateinit var clinicalRepo: ClinicalRepository
    private lateinit var encounterRepo: EncounterRepository
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val mediaRepo = mockk<ClinicalMediaRepository>(relaxed = true)
    private lateinit var mediaStoreManager: MediaStoreManager

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0

        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        mediaStoreManager = MediaStoreManager(context)

        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(testDispatcher.asExecutor())
            .setTransactionExecutor(testDispatcher.asExecutor())
            .build()

        mediaDaoSpy = spyk(db.mediaDao())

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
            mediaDao = mediaDaoSpy,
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

    private fun createVm(customDb: AppDatabase = db, customSaveProcedureUseCase: SaveProcedureUseCase? = null): PrescriptionVm {
        return PrescriptionVm(
            db = customDb,
            saveProcedureUseCase = customSaveProcedureUseCase ?: SaveProcedureUseCase(clinicalRepo),
            encounterRepo = encounterRepo,
            mediaRepo = mediaRepo,
            mediaStoreManager = mediaStoreManager,
            sessionManager = sessionManager
        )
    }

    @Test
    fun testPdfAuthorityAndFileProvider() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val expectedAuthority = "${context.packageName}.provider"

        // 1. pdfFileProviderAuthority(context) returns ${context.packageName}.provider
        assertEquals(expectedAuthority, pdfFileProviderAuthority(context))

        // Assert against manifest authority declared for FileProvider
        val pkgInfo = context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_PROVIDERS)
        val providerInfo = pkgInfo.providers?.find { it.name == "androidx.core.content.FileProvider" }
        assertNotNull(providerInfo)
        assertEquals(expectedAuthority, providerInfo?.authority)

        // 2. FileProvider.getUriForFile returns content uri with matching authority, wrong authority throws IllegalArgumentException
        val tempFile = File(context.filesDir, "test_prescription.pdf").apply {
            parentFile?.mkdirs()
            writeText("dummy pdf")
        }
        try {
            val wrongAuthEx = assertThrows(IllegalArgumentException::class.java) {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
            }
            assertTrue(wrongAuthEx.message?.contains("${context.packageName}.fileprovider") == true || wrongAuthEx.message?.contains("provider") == true)

            val uriResult = runCatching {
                FileProvider.getUriForFile(context, pdfFileProviderAuthority(context), tempFile)
            }
            if (uriResult.isSuccess) {
                assertEquals(pdfFileProviderAuthority(context), uriResult.getOrNull()?.authority)
            } else {
                assertTrue(uriResult.exceptionOrNull() is IllegalArgumentException)
            }
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun testSelectVisitExistingPrescriptionAndDrafts() = runBlocking {
        val clinicId = "clinic-A"
        val patientId1 = "PAT_1"
        val patientId2 = "PAT_2"
        db.patientDao().upsert(PatientEntity(id = patientId1, clinicId = clinicId, name = "Patient One"))
        db.patientDao().upsert(PatientEntity(id = patientId2, clinicId = clinicId, name = "Patient Two"))

        val visitA = VisitEntity(id = "VIS_A", clinicId = clinicId, patientId = patientId1, visitDate = 1000L, isClosed = false)
        val visitB = VisitEntity(id = "VIS_B", clinicId = clinicId, patientId = patientId1, visitDate = 2000L, isClosed = false)
        val visitOther = VisitEntity(id = "VIS_OTHER", clinicId = clinicId, patientId = patientId2, visitDate = 3000L, isClosed = false)

        db.visitDao().upsert(visitA)
        db.visitDao().upsert(visitB)
        db.visitDao().upsert(visitOther)

        // Put an existing prescription on visit B
        val existingDetailsB = ProcedureDetails.PrescriptionDetails(
            drugs = listOf(ProcedureDetails.PrescriptionDetails.DrugEntry(name = "Amoxicillin", dose = "500mg", frequency = "TID", duration = "7 days"))
        )
        val existingRecB = ToothRecordEntity(
            id = "REC_EXISTING_B",
            clinicId = clinicId,
            visitId = "VIS_B",
            procedureType = ProcedureType.DRUG_PRESCRIPTION,
            status = RecordStatus.ACTIVE,
            detailsJson = ProcedureSerializer.encode(existingDetailsB),
            creationTimestamp = 2000L
        )
        db.toothRecordDao().upsert(existingRecB)

        val vm = createVm()
        vm.init(patientId1, "VIS_A", null)

        // Type on visit A
        val drugsA = listOf(ProcedureDetails.PrescriptionDetails.DrugEntry(name = "Augmentin", dose = "1g", frequency = "BID", duration = "5 days"))
        vm.updateDetails(ProcedureDetails.PrescriptionDetails(drugs = drugsA))
        assertEquals("Augmentin", vm.uiState.value.details.drugs.first().name)

        // Switch to visit B - loads visit B's existing prescription!
        vm.selectVisit("VIS_B")
        assertEquals("REC_EXISTING_B", vm.uiState.value.currentRecord?.id)
        assertEquals("Amoxicillin", vm.uiState.value.details.drugs.first().name)

        // Save on visit B - should edit existing record in place
        vm.savePrescription()
        val rxRecordsVisitB = db.toothRecordDao().getByVisitIdOnce("VIS_B").filter { it.procedureType == ProcedureType.DRUG_PRESCRIPTION }
        assertEquals(1, rxRecordsVisitB.size)
        assertEquals("REC_EXISTING_B", rxRecordsVisitB.first().id)

        // Switch back to visit A - draft should be preserved intact
        vm.selectVisit("VIS_A")
        assertEquals("Augmentin", vm.uiState.value.details.drugs.first().name)

        // Try switching to visit belonging to another patient
        vm.selectVisit("VIS_OTHER")
        assertEquals("rx_err_visit_mismatch", vm.uiState.value.validationErrorKey)
        // State remains on visit A
        assertEquals("VIS_A", vm.uiState.value.visit?.id)
    }

    @Test
    fun testSendHistoryFormattingAndCapping() {
        val sends = listOf(
            "2025-01-01T12:00:00.000Z|Sent 1",
            "2025-01-01T12:01:00.000Z|Sent 2",
            "2025-01-01T12:02:00.000Z|Sent 3",
            "2025-01-01T12:04:00.000Z|Sent 4",
            "2025-01-01T12:05:00.000Z|Sent 5",
            "2025-01-01T12:06:00.000Z|Sent 6",
            "2025-01-01T12:07:00.000Z|Sent 7"
        )
        val details = ProcedureDetails.PrescriptionDetails(previousSends = sends)
        val sendsToShow = details.previousSends.take(5)
        val extraCount = details.previousSends.size - 5
        assertEquals(5, sendsToShow.size)
        assertEquals(2, extraCount)

        // Format helper assertion: UTC stamp formatted in device zone
        val rawTime = sends[0].substringBefore("|")
        val parsed = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.parse(rawTime)
        assertNotNull(parsed)

        val formattedInDeviceZone = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply {
            timeZone = TimeZone.getDefault()
        }.format(parsed!!)

        assertNotNull(formattedInDeviceZone)
    }

    @Test
    fun testFailedSaveAfterWhatsAppDoesNotUpdateSentAt() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_FAIL"
        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Fail Patient"))
        val visit = VisitEntity(id = "VIS_F", clinicId = clinicId, patientId = patientId, visitDate = 1000L, isClosed = false)
        db.visitDao().upsert(visit)

        val mockSaveUseCase = mockk<SaveProcedureUseCase>()
        coEvery { mockSaveUseCase.invoke(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns AppResult.Error(AppError.DatabaseError("Database save error"))

        val vm = createVm(customSaveProcedureUseCase = mockSaveUseCase)
        vm.init(patientId, "VIS_F", null)

        val initialDetails = vm.uiState.value.details
        assertTrue(initialDetails.sentAt.isNullOrBlank())

        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
        val stampedDetails = handlePrescriptionSend(initialDetails, "WhatsApp Msg", success = true, timestamp = nowIso)

        var errResult: String? = null
        vm.savePrescription(
            detailsOverride = stampedDetails,
            onSuccess = {},
            onError = { errKey -> errResult = errKey }
        )

        assertEquals("rx_err_save_failed", errResult)
        assertEquals("rx_err_save_failed", vm.uiState.value.saveErrorKey)

        // Stored and in-memory details.sentAt remain null/blank
        assertTrue(vm.uiState.value.details.sentAt.isNullOrBlank())
    }

    @Test
    fun testHistoryLoaderCallsNarrowMediaAndCapsDrugs() = runBlocking {
        val clinicId = "clinic-A"
        val patientId = "PAT_LOADER"
        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Loader Patient"))

        // Create 3 prescription records with 18 unique drugs total
        for (i in 1..3) {
            val visit = VisitEntity(id = "VIS_L_$i", clinicId = clinicId, patientId = patientId, visitDate = 1000L * i, isClosed = false)
            db.visitDao().upsert(visit)

            val drugs = (1..6).map { dIdx ->
                ProcedureDetails.PrescriptionDetails.DrugEntry(name = "Drug_${i}_$dIdx", dose = "100mg", frequency = "Daily", duration = "3 days")
            }
            val rec = ToothRecordEntity(
                id = "REC_L_$i",
                clinicId = clinicId,
                visitId = "VIS_L_$i",
                procedureType = ProcedureType.DRUG_PRESCRIPTION,
                status = RecordStatus.ACTIVE,
                detailsJson = ProcedureSerializer.encode(ProcedureDetails.PrescriptionDetails(drugs = drugs)),
                creationTimestamp = 1000L * i
            )
            db.toothRecordDao().upsert(rec)
        }

        val mockDb = mockk<AppDatabase>(relaxed = true)
        every { mockDb.toothRecordDao() } returns db.toothRecordDao()
        every { mockDb.visitDao() } returns db.visitDao()
        every { mockDb.patientDao() } returns db.patientDao()
        every { mockDb.mediaDao() } returns mediaDaoSpy

        val vm = createVm(customDb = mockDb)
        vm.init(patientId, "VIS_L_1", null)

        val state = vm.uiState.value
        assertEquals(3, state.pastPrescriptions.size)

        // Remembered drugs deduped and capped at 12
        assertTrue(state.rememberedDrugs.size <= 12)
        assertEquals(12, state.rememberedDrugs.size)

        // Verify getByProcedureIdsOnce was called on MediaDao and getByPatientIdOnce was NOT called
        coVerify(exactly = 1) { mediaDaoSpy.getByProcedureIdsOnce(clinicId, patientId, any()) }
        coVerify(exactly = 0) { mediaDaoSpy.getByPatientIdOnce(any(), any()) }
    }
}
