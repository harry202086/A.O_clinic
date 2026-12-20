package com.aoclinic.workspace

import com.aoclinic.data.db.*
import com.aoclinic.data.coordination.TransactionCoordinator
import com.aoclinic.data.coordination.CoordinationResult
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceVm
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureSerializer
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.domain.buildPrescriptionWhatsAppMessage
import com.aoclinic.domain.validateAndBuildWhatsAppNumber
import com.aoclinic.domain.handlePrescriptionSend
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.RefundReason
import com.aoclinic.system.PrescriptionPdfWriter
import com.aoclinic.system.PrescriptionPdfLabels
import com.aoclinic.system.buildPrescriptionPdfFileName
import com.aoclinic.system.SessionManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionState
import com.aoclinic.usecase.clinical.SaveProcedureUseCase
import com.aoclinic.ui.screens.calculateVisitProcedureCount
import com.aoclinic.ui.screens.prescription.PrescriptionVm
import com.aoclinic.ui.screens.workspace.components.resolveWorkspaceActionBarConfig
import com.aoclinic.ui.screens.workspace.components.cancelConfirmEnabled
import com.aoclinic.ui.screens.workspace.components.cancelEnabled
import com.aoclinic.ui.screens.prescription.PrescriptionCategories
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceUiState
import com.aoclinic.ui.theme.EnglishStrings
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import android.graphics.pdf.PdfDocument
import android.graphics.Bitmap
import android.graphics.Canvas
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.advanceUntilIdle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Implements(PdfDocument::class)
class ShadowPdfDocument {
    private var isClosed = false
    private val pageList = mutableListOf<PdfDocument.PageInfo>()

    @Implementation
    fun __constructor__() {}

    @Implementation
    fun startPage(pageInfo: PdfDocument.PageInfo): PdfDocument.Page {
        if (isClosed) throw IllegalStateException("document is closed!")
        pageList.add(pageInfo)
        val bitmap = Bitmap.createBitmap(pageInfo.pageWidth, pageInfo.pageHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val constructor = PdfDocument.Page::class.java.getDeclaredConstructor(Canvas::class.java, PdfDocument.PageInfo::class.java)
        constructor.isAccessible = true
        return constructor.newInstance(canvas, pageInfo)
    }

    @Implementation
    fun finishPage(page: PdfDocument.Page) {}

    @Implementation
    fun writeTo(out: java.io.OutputStream) {
        out.write("%PDF-1.4 header test content".toByteArray())
    }

    @Implementation
    fun close() {
        isClosed = true
    }

    @Implementation
    fun getPages(): List<PdfDocument.PageInfo> = pageList
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowPdfDocument::class])
class PrescriptionFeatureTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    @Test
    fun testProcedureCountExcludesDrugPrescription() {
        val records = listOf(
            ToothRecordEntity(id = "R1", clinicId = "C1", visitId = "V1", toothNumber = 16, procedureType = ProcedureType.FILLING),
            ToothRecordEntity(id = "R2", clinicId = "C1", visitId = "V1", toothNumber = 26, procedureType = ProcedureType.RCT),
            ToothRecordEntity(id = "R3", clinicId = "C1", visitId = "V1", toothNumber = 0, procedureType = ProcedureType.DRUG_PRESCRIPTION)
        )
        val procCount = calculateVisitProcedureCount(records, "V1")
        assertEquals(2, procCount)
    }

    @Test
    fun testLinkedProcedureIdRoundTrips() {
        val details = ProcedureDetails.PrescriptionDetails(
            drugs = listOf(ProcedureDetails.PrescriptionDetails.DrugEntry("Amoxil 500mg", "1 cap", "every 8 hours", "5 days")),
            notes = "Take after meals",
            linkedProcedureId = "REC_PROC_123"
        )
        val json = ProcedureSerializer.encode(details)
        val decoded = ProcedureSerializer.parse(json, ProcedureType.DRUG_PRESCRIPTION) as ProcedureDetails.PrescriptionDetails

        assertEquals("REC_PROC_123", decoded.linkedProcedureId)
        assertEquals("Take after meals", decoded.notes)
        assertEquals(1, decoded.drugs.size)

        val defaultDecoded = ProcedureSerializer.parse("{}", ProcedureType.DRUG_PRESCRIPTION) as ProcedureDetails.PrescriptionDetails
        assertEquals("", defaultDecoded.linkedProcedureId)
    }

    @Test
    fun testActionBarGatingForDrugPrescription() {
        val config = resolveWorkspaceActionBarConfig(
            procedureType = ProcedureType.DRUG_PRESCRIPTION,
            recordStatus = RecordStatus.ACTIVE,
            canCancelCompleted = false,
            saveActiveLabel = EnglishStrings.procedureGroup.save_active,
            savePrescriptionLabel = EnglishStrings.save_prescription
        )

        assertTrue(config.showSaveButton)
        assertFalse("Complete button must be hidden for DRUG_PRESCRIPTION", config.showCompleteButton)
        assertFalse("Cancel button must be hidden for DRUG_PRESCRIPTION", config.showCancelButton)
        assertEquals(EnglishStrings.save_prescription, config.saveLabel)
    }

    @Test
    fun testCompletedProcedureKeepsCompleteButtonVisibleAndDisabled() {
        val completedConfig = resolveWorkspaceActionBarConfig(
            procedureType = ProcedureType.FILLING,
            recordStatus = RecordStatus.COMPLETED,
            canCancelCompleted = false,
            saveActiveLabel = EnglishStrings.procedureGroup.save_active,
            savePrescriptionLabel = EnglishStrings.save_prescription
        )
        assertTrue("Complete button must be visible for completed non-prescription procedure", completedConfig.showCompleteButton)
        assertFalse("Complete button must be disabled for completed procedure", completedConfig.isCompleteEnabled)

        val prescriptionConfig = resolveWorkspaceActionBarConfig(
            procedureType = ProcedureType.DRUG_PRESCRIPTION,
            recordStatus = RecordStatus.COMPLETED,
            canCancelCompleted = false,
            saveActiveLabel = EnglishStrings.procedureGroup.save_active,
            savePrescriptionLabel = EnglishStrings.save_prescription
        )
        assertFalse("Complete button must be hidden for prescription procedure", prescriptionConfig.showCompleteButton)
    }

    @Test
    fun testPrescriptionWhatsAppMessageBuilder() {
        val dateMillis = 1797681600000L // 2026-12-19
        val headerPrefix = EnglishStrings.procedureGroup.whatsapp_msg_header
        val notesLabel = EnglishStrings.procedureGroup.whatsapp_notes_prefix

        val detailsTwoDrugs = ProcedureDetails.PrescriptionDetails(
            drugs = listOf(
                ProcedureDetails.PrescriptionDetails.DrugEntry("Amoxil 500mg", "1 cap", "every 8 hours", "5 days"),
                ProcedureDetails.PrescriptionDetails.DrugEntry("Paramol 500mg", "1 tab", "every 8 hours", "3 days")
            ),
            notes = ""
        )
        val msg1 = buildPrescriptionWhatsAppMessage(detailsTwoDrugs, dateMillis, headerPrefix, notesLabel)
        val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(dateMillis))
        val expectedMsg1 = "$headerPrefix $dateStr\n1. Amoxil 500mg — 1 cap / every 8 hours — 5 days\n2. Paramol 500mg — 1 tab / every 8 hours — 3 days"
        assertEquals(expectedMsg1, msg1)

        val detailsWithBlankDrug = ProcedureDetails.PrescriptionDetails(
            drugs = listOf(
                ProcedureDetails.PrescriptionDetails.DrugEntry("", "1 cap", "every 8 hours", "5 days"),
                ProcedureDetails.PrescriptionDetails.DrugEntry("Paramol 500mg", "1 tab", "every 8 hours", "3 days")
            ),
            notes = ""
        )
        val msg2 = buildPrescriptionWhatsAppMessage(detailsWithBlankDrug, dateMillis, headerPrefix, notesLabel)
        val expectedMsg2 = "$headerPrefix $dateStr\n1. Paramol 500mg — 1 tab / every 8 hours — 3 days"
        assertEquals(expectedMsg2, msg2)

        val detailsWithNotes = ProcedureDetails.PrescriptionDetails(
            drugs = listOf(
                ProcedureDetails.PrescriptionDetails.DrugEntry("Amoxil 500mg", "1 cap", "every 8 hours", "5 days")
            ),
            notes = "Take after meals"
        )
        val msg3 = buildPrescriptionWhatsAppMessage(detailsWithNotes, dateMillis, headerPrefix, notesLabel)
        val expectedMsg3 = "$headerPrefix $dateStr\n1. Amoxil 500mg — 1 cap / every 8 hours — 5 days\n\n$notesLabel Take after meals"
        assertEquals(expectedMsg3, msg3)
    }

    @Test
    fun testPrescriptionVersioningOnEdit() {
        val initialSent = ProcedureDetails.PrescriptionDetails(
            drugs = listOf(ProcedureDetails.PrescriptionDetails.DrugEntry("Amoxil 500mg", "1 cap", "every 8 hours", "5 days")),
            notes = "Take after meals",
            sentAt = "2026-12-19T10:00:00Z",
            sentText = "Initial Sent Text",
            previousSends = emptyList()
        )

        val editedOnce = initialSent.applyEdit(
            newDrugs = listOf(
                ProcedureDetails.PrescriptionDetails.DrugEntry("Amoxil 500mg", "1 cap", "every 8 hours", "5 days"),
                ProcedureDetails.PrescriptionDetails.DrugEntry("Paramol 500mg", "1 tab", "every 8 hours", "3 days")
            )
        )

        assertEquals("", editedOnce.sentAt)
        assertEquals("", editedOnce.sentText)
        assertEquals(1, editedOnce.previousSends.size)
        assertEquals("2026-12-19T10:00:00Z|Initial Sent Text", editedOnce.previousSends[0])

        val editedTwice = editedOnce.applyEdit(
            newNotes = "Take after meals with plenty of water"
        )

        assertEquals("", editedTwice.sentAt)
        assertEquals("", editedTwice.sentText)
        assertEquals(1, editedTwice.previousSends.size)
        assertEquals("2026-12-19T10:00:00Z|Initial Sent Text", editedTwice.previousSends[0])
    }

    @Test
    fun testPhoneNumberValidationAndLink() {
        val expected = "201005147104"
        assertEquals(expected, validateAndBuildWhatsAppNumber("01005147104"))
        assertEquals(expected, validateAndBuildWhatsAppNumber("0100 514 7104"))
        assertEquals(expected, validateAndBuildWhatsAppNumber("0100-514-7104"))
        assertEquals(null, validateAndBuildWhatsAppNumber("12345"))
        assertEquals(null, validateAndBuildWhatsAppNumber("0100514710"))
        assertEquals(null, validateAndBuildWhatsAppNumber("0201005147104"))
        assertEquals(null, validateAndBuildWhatsAppNumber(""))
        assertEquals(null, validateAndBuildWhatsAppNumber(null))
    }

    @Test
    fun testPrescriptionSendHandlerRule() {
        val details = ProcedureDetails.PrescriptionDetails(
            drugs = listOf(ProcedureDetails.PrescriptionDetails.DrugEntry("Amoxil", "1", "q12h", "5d")),
            notes = "Test"
        )
        val msg = "Test message"

        val successResult = handlePrescriptionSend(details, msg, success = true, timestamp = "2026-12-19T12:00:00Z")
        assertEquals("2026-12-19T12:00:00Z", successResult.sentAt)
        assertEquals(msg, successResult.sentText)

        val failureResult = handlePrescriptionSend(details, msg, success = false)
        assertEquals("", failureResult.sentAt)
        assertEquals("", failureResult.sentText)
    }

    @Test
    fun testRealPdfPaginationWith40Drugs() {
        val writer = PrescriptionPdfWriter()
        val drugs = (1..40).map { ProcedureDetails.PrescriptionDetails.DrugEntry("Medication Number $it", "1 tab", "every 8 hours", "5 days") }
        val details = ProcedureDetails.PrescriptionDetails(drugs = drugs, notes = "Detailed clinical notes for 40 medications prescription test.")
        val labels = PrescriptionPdfLabels(
            title = "Prescription",
            defaultClinic = "AO Clinic",
            patientLabel = "Patient:",
            visitDateLabel = "Visit Date:",
            doctorLabel = "Doctor:",
            colNo = "#",
            colDrug = "Medication",
            colDose = "Dose",
            colFreq = "Frequency",
            colDur = "Duration",
            notesLabel = "Notes:",
            isRtl = false
        )
        val doc = writer.generatePdf(details, "John Doe", System.currentTimeMillis(), "AO Clinic", "Dr. Smith", labels)
        assertTrue("40 drugs must produce more than one page", doc.pages.size > 1)
        doc.close()
    }

    @Test
    fun testPrescriptionPdfTextWrapping() {
        val writer = PrescriptionPdfWriter()
        val paint = android.graphics.Paint()
        val longName = "Amoxicillin and Clavulanate Potassium Extended Release 1000mg Film-Coated Tablet Extra Long Name"
        val lines = writer.wrapText(longName, 80f, paint)
        assertTrue("Long text must wrap into multiple lines", lines.size > 1)
        val reconstructed = lines.joinToString(" ")
        assertTrue("Must not truncate text", reconstructed.contains("Amoxicillin") && reconstructed.contains("Tablet"))
    }

    @Test
    fun testDeterministicPdfFileName() {
        val recordId = "REC_100"
        val name1 = buildPrescriptionPdfFileName(recordId, 1)
        val name2 = buildPrescriptionPdfFileName(recordId, 1)
        val name3 = buildPrescriptionPdfFileName(recordId, 2)

        assertEquals("prescription_REC_100_v1.pdf", name1)
        assertEquals("Same record and version must give same file name", name1, name2)
        assertEquals("prescription_REC_100_v2.pdf", name3)
        assertTrue("Version bump must produce a new file name", name1 != name3)
    }

    @Test
    fun testPrescriptionVmLoadWithRecordIdLoadsRecord() = runTest {
        val dbMock = mockk<AppDatabase>(relaxed = true)
        val toothRecordDao = mockk<ToothRecordDao>(relaxed = true)
        val visitDao = mockk<VisitDao>(relaxed = true)
        val patientDao = mockk<PatientDao>(relaxed = true)

        every { dbMock.toothRecordDao() } returns toothRecordDao
        every { dbMock.visitDao() } returns visitDao
        every { dbMock.patientDao() } returns patientDao

        val record = ToothRecordEntity(id = "REC_1", clinicId = "clinic-A", visitId = "VIS_1", procedureType = ProcedureType.DRUG_PRESCRIPTION, detailsJson = ProcedureSerializer.encode(ProcedureDetails.PrescriptionDetails(drugs = listOf(ProcedureDetails.PrescriptionDetails.DrugEntry("Amoxil", "1", "q12h", "5d")))))
        val visit = VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = "PAT_1", visitDate = 1000L)
        val patient = PatientEntity(id = "PAT_1", clinicId = "clinic-A", name = "John Doe")

        coEvery { toothRecordDao.getByIdOnce("REC_1") } returns record
        coEvery { visitDao.getByIdOnce("VIS_1") } returns visit
        coEvery { patientDao.getByIdOnce("clinic-A", "PAT_1") } returns patient
        coEvery { toothRecordDao.getByVisitIdOnce("VIS_1") } returns listOf(record)

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(ClinicSession(activeClinicId = "clinic-A", uid = "doc-1", sessionState = SessionState.SESSION_READY))

        val vm = PrescriptionVm(
            db = dbMock,
            saveProcedureUseCase = mockk(relaxed = true),
            encounterRepo = mockk(relaxed = true),
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager
        )

        vm.init("PAT_1", null, "REC_1")
        advanceUntilIdle()
        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.currentRecord)
        assertEquals("REC_1", state.currentRecord?.id)
        assertEquals(1, state.details.drugs.size)
        assertEquals("Amoxil", state.details.drugs[0].name)
    }

    @Test
    fun testPrescriptionVmLoadWithOnlyPatientIdResolvesPatientVisitOnly() = runTest {
        val dbMock = mockk<AppDatabase>(relaxed = true)
        val toothRecordDao = mockk<ToothRecordDao>(relaxed = true)
        val visitDao = mockk<VisitDao>(relaxed = true)
        val patientDao = mockk<PatientDao>(relaxed = true)

        every { dbMock.toothRecordDao() } returns toothRecordDao
        every { dbMock.visitDao() } returns visitDao
        every { dbMock.patientDao() } returns patientDao

        val patient = PatientEntity(id = "PAT_A", clinicId = "clinic-A", name = "Patient A")
        val visitA = VisitEntity(id = "VIS_A", clinicId = "clinic-A", patientId = "PAT_A", visitDate = 1000L)

        coEvery { patientDao.getByIdOnce("clinic-A", "PAT_A") } returns patient
        coEvery { visitDao.getByPatientIdOnce("clinic-A", "PAT_A") } returns listOf(visitA)
        coEvery { toothRecordDao.getByVisitIdOnce("VIS_A") } returns emptyList()

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(ClinicSession(activeClinicId = "clinic-A", uid = "doc-1", sessionState = SessionState.SESSION_READY))

        val vm = PrescriptionVm(
            db = dbMock,
            saveProcedureUseCase = mockk(relaxed = true),
            encounterRepo = mockk(relaxed = true),
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager
        )

        vm.init("PAT_A", "current", null)
        advanceUntilIdle()
        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.visit)
        assertEquals("VIS_A", state.visit?.id)
        assertEquals("PAT_A", state.visit?.patientId)
    }

    @Test
    fun testPrescriptionVmSavingTwiceInFlightPreventsDoubleSave() = runTest {
        val dbMock = mockk<AppDatabase>(relaxed = true)
        val toothRecordDao = mockk<ToothRecordDao>(relaxed = true)
        val visitDao = mockk<VisitDao>(relaxed = true)
        val patientDao = mockk<PatientDao>(relaxed = true)

        every { dbMock.toothRecordDao() } returns toothRecordDao
        every { dbMock.visitDao() } returns visitDao
        every { dbMock.patientDao() } returns patientDao

        val patient = PatientEntity(id = "PAT_A", clinicId = "clinic-A", name = "Patient A")
        val visitA = VisitEntity(id = "VIS_A", clinicId = "clinic-A", patientId = "PAT_A", visitDate = 1000L)

        coEvery { patientDao.getByIdOnce("clinic-A", "PAT_A") } returns patient
        coEvery { visitDao.getByPatientIdOnce("clinic-A", "PAT_A") } returns listOf(visitA)
        coEvery { toothRecordDao.getByVisitIdOnce("VIS_A") } returns emptyList()

        val saveUseCase = mockk<SaveProcedureUseCase>(relaxed = true)
        coEvery { saveUseCase.invoke(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            AppResult.Success(Pair(visitA, ToothRecordEntity(id = "REC_NEW", clinicId = "clinic-A", visitId = "VIS_A", procedureType = ProcedureType.DRUG_PRESCRIPTION)))

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(ClinicSession(activeClinicId = "clinic-A", uid = "doc-1", sessionState = SessionState.SESSION_READY))

        val vm = PrescriptionVm(
            db = dbMock,
            saveProcedureUseCase = saveUseCase,
            encounterRepo = mockk(relaxed = true),
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager
        )

        vm.init("PAT_A", "current", null)
        advanceUntilIdle()

        vm.savePrescription(onSuccess = {}, onError = {})
        vm.savePrescription(onSuccess = {}, onError = {})
        advanceUntilIdle()

        coVerify(exactly = 1) { saveUseCase.invoke(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun testPrescriptionVmVisitIdBelongingToAnotherPatientProducesValidationError() = runTest {
        val dbMock = mockk<AppDatabase>(relaxed = true)
        val visitDao = mockk<VisitDao>(relaxed = true)
        every { dbMock.visitDao() } returns visitDao

        val visitB = VisitEntity(id = "VIS_B", clinicId = "clinic-A", patientId = "PAT_B", visitDate = 1000L)
        coEvery { visitDao.getByIdOnce("VIS_B") } returns visitB

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(ClinicSession(activeClinicId = "clinic-A", uid = "doc-1", sessionState = SessionState.SESSION_READY))

        val vm = PrescriptionVm(
            db = dbMock,
            saveProcedureUseCase = mockk(relaxed = true),
            encounterRepo = mockk(relaxed = true),
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager
        )

        vm.init("PAT_A", "VIS_B", null)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertNotNull(state.validationErrorKey)
        assertEquals("rx_err_visit_mismatch", state.validationErrorKey)
    }

    @Test
    fun testPrescriptionVmOpeningClosedVisitSetsIsClosedVisitAndSavingKeepsVisitStatusUnchanged() = runTest {
        val dbMock = mockk<AppDatabase>(relaxed = true)
        val visitDao = mockk<VisitDao>(relaxed = true)
        val patientDao = mockk<PatientDao>(relaxed = true)
        val toothRecordDao = mockk<ToothRecordDao>(relaxed = true)

        every { dbMock.visitDao() } returns visitDao
        every { dbMock.patientDao() } returns patientDao
        every { dbMock.toothRecordDao() } returns toothRecordDao

        val patientA = PatientEntity(id = "PAT_A", clinicId = "clinic-A", name = "Patient A")
        val closedVisit = VisitEntity(id = "VIS_CLOSED", clinicId = "clinic-A", patientId = "PAT_A", visitDate = 1000L, isClosed = true)
        val existingRecord = ToothRecordEntity(id = "REC_EXISTING", clinicId = "clinic-A", visitId = "VIS_CLOSED", procedureType = ProcedureType.DRUG_PRESCRIPTION, status = RecordStatus.COMPLETED)

        coEvery { patientDao.getByIdOnce("clinic-A", "PAT_A") } returns patientA
        coEvery { visitDao.getByIdOnce("VIS_CLOSED") } returns closedVisit
        coEvery { toothRecordDao.getByIdOnce("REC_EXISTING") } returns existingRecord
        coEvery { toothRecordDao.getByVisitIdOnce("VIS_CLOSED") } returns listOf(existingRecord)

        val saveUseCase = mockk<SaveProcedureUseCase>(relaxed = true)
        val statusSlot = slot<RecordStatus>()
        coEvery { saveUseCase.invoke(any(), any(), any(), any(), any(), capture(statusSlot), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            AppResult.Success(Pair(closedVisit, existingRecord))

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(ClinicSession(activeClinicId = "clinic-A", uid = "doc-1", sessionState = SessionState.SESSION_READY))

        val vm = PrescriptionVm(
            db = dbMock,
            saveProcedureUseCase = saveUseCase,
            encounterRepo = mockk(relaxed = true),
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager
        )

        vm.init("PAT_A", "VIS_CLOSED", "REC_EXISTING")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isClosedVisit)

        var saved = false
        vm.savePrescription(onSuccess = { saved = true }, onError = {})
        advanceUntilIdle()

        assertTrue(saved)
        assertEquals(RecordStatus.COMPLETED, statusSlot.captured)
    }

    @Test
    fun testPrescriptionVmSentMarkerSurvivesSave() = runTest {
        val dbMock = mockk<AppDatabase>(relaxed = true)
        val visitDao = mockk<VisitDao>(relaxed = true)
        val patientDao = mockk<PatientDao>(relaxed = true)
        val toothRecordDao = mockk<ToothRecordDao>(relaxed = true)

        every { dbMock.visitDao() } returns visitDao
        every { dbMock.patientDao() } returns patientDao
        every { dbMock.toothRecordDao() } returns toothRecordDao

        val patientA = PatientEntity(id = "PAT_A", clinicId = "clinic-A", name = "Patient A")
        val visitA = VisitEntity(id = "VIS_A", clinicId = "clinic-A", patientId = "PAT_A", visitDate = 1000L)
        val detailsWithSend = ProcedureDetails.PrescriptionDetails(
            drugs = listOf(ProcedureDetails.PrescriptionDetails.DrugEntry("Amoxil", "1", "q12h", "5d")),
            sentAt = "2026-12-19T12:00:00Z",
            sentText = "Sent Text"
        )

        coEvery { patientDao.getByIdOnce("clinic-A", "PAT_A") } returns patientA
        coEvery { visitDao.getByPatientIdOnce("clinic-A", "PAT_A") } returns listOf(visitA)
        coEvery { toothRecordDao.getByVisitIdOnce("VIS_A") } returns emptyList()
        coEvery { visitDao.getByIdOnce("VIS_A") } returns visitA

        val saveUseCase = mockk<SaveProcedureUseCase>(relaxed = true)
        val detailsSlot = slot<ProcedureDetails>()
        coEvery { saveUseCase.invoke(any(), any(), any(), any(), any(), any(), capture(detailsSlot), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            AppResult.Success(Pair(visitA, ToothRecordEntity(id = "REC_SAVED", clinicId = "clinic-A", visitId = "VIS_A", procedureType = ProcedureType.DRUG_PRESCRIPTION)))

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(ClinicSession(activeClinicId = "clinic-A", uid = "doc-1", sessionState = SessionState.SESSION_READY))

        val vm = PrescriptionVm(
            db = dbMock,
            saveProcedureUseCase = saveUseCase,
            encounterRepo = mockk(relaxed = true),
            mediaRepo = mockk(relaxed = true),
            mediaStoreManager = mockk(relaxed = true),
            sessionManager = sessionManager
        )

        vm.init("PAT_A", "VIS_A", null)
        advanceUntilIdle()

        vm.updateDetails(detailsWithSend)
        vm.savePrescription(onSuccess = {}, onError = {})
        advanceUntilIdle()

        val capturedDetails = detailsSlot.captured as ProcedureDetails.PrescriptionDetails
        assertEquals("2026-12-19T12:00:00Z", capturedDetails.sentAt)
        assertEquals("Sent Text", capturedDetails.sentText)
    }

    @Test
    fun testWorkspaceActionBarCancelCompletedProcedureRequiresReason() {
        assertFalse(cancelConfirmEnabled(RecordStatus.COMPLETED, ""))
        assertTrue(cancelConfirmEnabled(RecordStatus.COMPLETED, "Valid note"))
        assertTrue(cancelConfirmEnabled(RecordStatus.ACTIVE, ""))
    }

    @Test
    fun testWorkspaceActionBarCancelActiveProcedurePassesRetainedAmount() = runTest {
        var passedRetained = -1.0
        var passedNote = ""
        val fakeCoordinator = object : TransactionCoordinator(mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true)) {
            override suspend fun cancelProcedure(
                operationId: String,
                procedureId: String,
                visitId: String,
                patientId: String,
                originalChargeAmount: Double,
                retainedAmount: Double,
                cancelCompleted: Boolean,
                reasonNote: String,
                reason: RefundReason?,
                refundAmount: Double,
                refundSource: TransactionSource?,
                doctorId: String,
                doctorIdActor: String,
                doctorNameActor: String
            ): CoordinationResult {
                passedRetained = retainedAmount
                passedNote = reasonNote
                return CoordinationResult.Success("tx-1")
            }
        }

        val activeRecord = ToothRecordEntity(
            id = "REC_ACT",
            clinicId = "clinic-A",
            visitId = "VIS_A",
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            cost = 100.0
        )

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(ClinicSession(activeClinicId = "clinic-A", uid = "doc-1", sessionState = SessionState.SESSION_READY))

        val vm = ProcedureWorkspaceVm(
            patientRepo = mockk(relaxed = true),
            clinicalRepo = mockk(relaxed = true),
            toothRecordRepo = mockk(relaxed = true),
            templateRepo = mockk(relaxed = true),
            priceRepo = mockk(relaxed = true),
            ledgerEngine = mockk(relaxed = true),
            saveProcedureUseCase = mockk(relaxed = true),
            deleteToothRecordUseCase = mockk(relaxed = true),
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true),
            labOrderRepository = mockk(relaxed = true),
            encounterRepo = mockk(relaxed = true),
            appointmentDao = mockk(relaxed = true),
            sessionManager = sessionManager,
            accessPolicy = mockk(relaxed = true),
            db = mockk(relaxed = true),
            transactionCoordinator = fakeCoordinator,
            diagnosisRepo = mockk(relaxed = true)
        )

        val field = ProcedureWorkspaceVm::class.java.getDeclaredField("_uiState").apply { isAccessible = true }
        val flow = field.get(vm) as MutableStateFlow<*>
        @Suppress("UNCHECKED_CAST")
        val stateFlow = flow as MutableStateFlow<ProcedureWorkspaceUiState>
        stateFlow.value = stateFlow.value.copy(currentRecord = activeRecord, patient = PatientEntity(id = "PAT_1", clinicId = "clinic-A", name = "Test"))

        vm.cancelProcedure(retainedAmount = 123.45, reasonNote = "Test retained note") {}
        advanceUntilIdle()

        assertEquals(123.45, passedRetained, 0.001)
        assertEquals("Test retained note", passedNote)
    }

    @Test
    fun testWorkspaceActionBarPermissionGatingDisablesCancelWhenCanDeleteIsFalse() {
        assertFalse(cancelEnabled(isLoading = false, canDelete = false))
        assertTrue(cancelEnabled(isLoading = false, canDelete = true))
        assertFalse(cancelEnabled(isLoading = true, canDelete = false))
        assertFalse(cancelEnabled(isLoading = true, canDelete = true))
    }

    @Test
    fun testPrescriptionCategories() {
        assertTrue(PrescriptionCategories.isCurrent("Prescription (Current)"))
        assertFalse(PrescriptionCategories.isCurrent("Current treatment"))
        assertEquals(3, PrescriptionCategories.olderVersion("Prescription (Older v3)"))
        assertEquals(null, PrescriptionCategories.olderVersion("Prescription (Older vX)"))
    }

    @Test
    fun testPrescriptionPdfWriter() {
        val writer = PrescriptionPdfWriter()

        val labels = PrescriptionPdfLabels(
            title = "Prescription",
            defaultClinic = "AO Clinic",
            patientLabel = "Patient:",
            visitDateLabel = "Visit Date:",
            doctorLabel = "Doctor:",
            colNo = "#",
            colDrug = "Medication",
            colDose = "Dose",
            colFreq = "Frequency",
            colDur = "Duration",
            notesLabel = "Notes:",
            isRtl = false
        )

        val detailsWithDrugs = ProcedureDetails.PrescriptionDetails(
            drugs = listOf(
                ProcedureDetails.PrescriptionDetails.DrugEntry("Amoxil", "1", "q12h", "5d"),
                ProcedureDetails.PrescriptionDetails.DrugEntry("Paramol", "1", "prn", "3d")
            ),
            notes = "Take with food"
        )
        val doc1 = writer.generatePdf(detailsWithDrugs, "John Doe", System.currentTimeMillis(), "AO Clinic", "Dr. Smith", labels)
        assertEquals(1, doc1.pages.size)
        val baos1 = java.io.ByteArrayOutputStream()
        doc1.writeTo(baos1)
        assertTrue(baos1.size() > 0)
        doc1.close()

        val detailsNoDrugs = ProcedureDetails.PrescriptionDetails(
            drugs = emptyList(),
            notes = ""
        )
        val doc2 = writer.generatePdf(detailsNoDrugs, "Jane Doe", System.currentTimeMillis(), "AO Clinic", "Dr. Smith", labels)
        assertEquals(1, doc2.pages.size)
        val baos2 = java.io.ByteArrayOutputStream()
        doc2.writeTo(baos2)
        assertTrue(baos2.size() > 0)
        doc2.close()
    }
}
