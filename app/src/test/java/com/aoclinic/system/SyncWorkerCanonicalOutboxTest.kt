package com.aoclinic.system

import android.content.Context
import android.util.Log
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class SyncWorkerCanonicalOutboxTest {

    private val context = mockk<Context>(relaxed = true)
    private val params = mockk<WorkerParameters>(relaxed = true)
    private val patientRepo = mockk<PatientRepository>(relaxed = true)
    private val clinicalRepo = mockk<ClinicalRepository>(relaxed = true)
    private val toothRecordRepo = mockk<ToothRecordRepository>(relaxed = true)
    private val treatmentCaseRepo = mockk<TreatmentCaseRepository>(relaxed = true)
    private val treatmentPlanRepo = mockk<TreatmentPlanRepository>(relaxed = true)
    private val mediaRepo = mockk<ClinicalMediaRepository>(relaxed = true)
    private val labOrderRepo = mockk<LabOrderRepository>(relaxed = true)
    private val appointmentRepo = mockk<AppointmentRepository>(relaxed = true)
    private val expenseRepo = mockk<ExpenseRepository>(relaxed = true)
    private val memoRepo = mockk<MemoRepository>(relaxed = true)
    private val priceListRepo = mockk<PriceListRepository>(relaxed = true)
    private val pendingPushDao = mockk<PendingPushDao>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val dbInstance = mockk<AppDatabase>(relaxed = true)

    private val allergyDao = mockk<PatientAllergyDao>(relaxed = true)
    private val medicationDao = mockk<PatientMedicationDao>(relaxed = true)
    private val conditionDao = mockk<PatientConditionDao>(relaxed = true)
    private val riskDao = mockk<PatientRiskDao>(relaxed = true)
    private val surgicalHistoryDao = mockk<PatientSurgicalHistoryDao>(relaxed = true)

    private lateinit var syncWorker: SyncWorker

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "doc-1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        every { dbInstance.patientAllergyDao() } returns allergyDao
        every { dbInstance.patientMedicationDao() } returns medicationDao
        every { dbInstance.patientConditionDao() } returns conditionDao
        every { dbInstance.patientRiskDao() } returns riskDao
        every { dbInstance.patientSurgicalHistoryDao() } returns surgicalHistoryDao

        syncWorker = SyncWorker(
            context, params, patientRepo, clinicalRepo, toothRecordRepo,
            treatmentCaseRepo, treatmentPlanRepo, mediaRepo, labOrderRepo,
            appointmentRepo, expenseRepo, memoRepo, priceListRepo,
            pendingPushDao, syncManager, sessionManager, dbInstance
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testPatientAllergyOutboxPushDispatch() = runBlocking {
        val push = PendingPushEntity(id = "p-alg-1", uid = "doc-1", collection = "patient_allergies", documentId = "ALG_1", clinicId = "clinic-A")
        val entity = PatientAllergyEntity(id = "ALG_1", clinicId = "clinic-A", patientId = "PAT_1", allergen = "Penicillin")
        coEvery { pendingPushDao.getProcessablePushes() } returns listOf(push)
        coEvery { allergyDao.getByIdOnce("clinic-A", "ALG_1") } returns entity
        coEvery { syncManager.pushPatientAllergy(entity, "clinic-A") } just Runs

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { syncManager.pushPatientAllergy(entity, "clinic-A") }
        coVerify(exactly = 1) { pendingPushDao.delete("p-alg-1") }
    }

    @Test
    fun testPatientAllergyHistoryOutboxPushDispatch() = runBlocking {
        val push = PendingPushEntity(id = "p-alg-h1", uid = "doc-1", collection = "patient_allergy_history", documentId = "ALG_HIST_1", clinicId = "clinic-A")
        val entity = PatientAllergyHistoryEntity(id = "ALG_HIST_1", allergyId = "ALG_1", clinicId = "clinic-A", patientId = "PAT_1")
        coEvery { pendingPushDao.getProcessablePushes() } returns listOf(push)
        coEvery { allergyDao.getHistoryByIdOnce("clinic-A", "ALG_HIST_1") } returns entity
        coEvery { syncManager.pushPatientAllergyHistory(entity, "clinic-A") } just Runs

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { syncManager.pushPatientAllergyHistory(entity, "clinic-A") }
        coVerify(exactly = 1) { pendingPushDao.delete("p-alg-h1") }
    }

    @Test
    fun testPatientMedicationOutboxPushDispatch() = runBlocking {
        val push = PendingPushEntity(id = "p-med-1", uid = "doc-1", collection = "patient_medications", documentId = "MED_1", clinicId = "clinic-A")
        val entity = PatientMedicationEntity(id = "MED_1", clinicId = "clinic-A", patientId = "PAT_1", medicationName = "Amoxicillin")
        coEvery { pendingPushDao.getProcessablePushes() } returns listOf(push)
        coEvery { medicationDao.getByIdOnce("clinic-A", "MED_1") } returns entity
        coEvery { syncManager.pushPatientMedication(entity, "clinic-A") } just Runs

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { syncManager.pushPatientMedication(entity, "clinic-A") }
        coVerify(exactly = 1) { pendingPushDao.delete("p-med-1") }
    }

    @Test
    fun testPatientMedicationHistoryOutboxPushDispatch() = runBlocking {
        val push = PendingPushEntity(id = "p-med-h1", uid = "doc-1", collection = "patient_medication_history", documentId = "MED_HIST_1", clinicId = "clinic-A")
        val entity = PatientMedicationHistoryEntity(id = "MED_HIST_1", medicationId = "MED_1", clinicId = "clinic-A", patientId = "PAT_1")
        coEvery { pendingPushDao.getProcessablePushes() } returns listOf(push)
        coEvery { medicationDao.getHistoryByIdOnce("clinic-A", "MED_HIST_1") } returns entity
        coEvery { syncManager.pushPatientMedicationHistory(entity, "clinic-A") } just Runs

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { syncManager.pushPatientMedicationHistory(entity, "clinic-A") }
        coVerify(exactly = 1) { pendingPushDao.delete("p-med-h1") }
    }

    @Test
    fun testPatientConditionOutboxPushDispatch() = runBlocking {
        val push = PendingPushEntity(id = "p-cond-1", uid = "doc-1", collection = "patient_conditions", documentId = "COND_1", clinicId = "clinic-A")
        val entity = PatientConditionEntity(id = "COND_1", clinicId = "clinic-A", patientId = "PAT_1", conditionName = "Hypertension")
        coEvery { pendingPushDao.getProcessablePushes() } returns listOf(push)
        coEvery { conditionDao.getByIdOnce("clinic-A", "COND_1") } returns entity
        coEvery { syncManager.pushPatientCondition(entity, "clinic-A") } just Runs

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { syncManager.pushPatientCondition(entity, "clinic-A") }
        coVerify(exactly = 1) { pendingPushDao.delete("p-cond-1") }
    }

    @Test
    fun testPatientRiskOutboxPushDispatch() = runBlocking {
        val push = PendingPushEntity(id = "p-risk-1", uid = "doc-1", collection = "patient_risks", documentId = "RISK_1", clinicId = "clinic-A")
        val entity = PatientRiskEntity(id = "RISK_1", clinicId = "clinic-A", patientId = "PAT_1", riskName = "Bleeding Risk")
        coEvery { pendingPushDao.getProcessablePushes() } returns listOf(push)
        coEvery { riskDao.getByIdOnce("clinic-A", "RISK_1") } returns entity
        coEvery { syncManager.pushPatientRisk(entity, "clinic-A") } just Runs

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { syncManager.pushPatientRisk(entity, "clinic-A") }
        coVerify(exactly = 1) { pendingPushDao.delete("p-risk-1") }
    }

    @Test
    fun testPatientSurgicalHistoryOutboxPushDispatch() = runBlocking {
        val push = PendingPushEntity(id = "p-surg-1", uid = "doc-1", collection = "patient_surgical_history", documentId = "SURG_1", clinicId = "clinic-A")
        val entity = PatientSurgicalHistoryEntity(id = "SURG_1", clinicId = "clinic-A", patientId = "PAT_1", procedureName = "Appendectomy")
        coEvery { pendingPushDao.getProcessablePushes() } returns listOf(push)
        coEvery { surgicalHistoryDao.getByIdOnce("clinic-A", "SURG_1") } returns entity
        coEvery { syncManager.pushPatientSurgicalHistory(entity, "clinic-A") } just Runs

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { syncManager.pushPatientSurgicalHistory(entity, "clinic-A") }
        coVerify(exactly = 1) { pendingPushDao.delete("p-surg-1") }
    }

    @Test
    fun testPatientSurgicalHistoryHistoryOutboxPushDispatch() = runBlocking {
        val push = PendingPushEntity(id = "p-surg-h1", uid = "doc-1", collection = "patient_surgical_history_history", documentId = "SURG_HIST_1", clinicId = "clinic-A")
        val entity = PatientSurgicalHistoryHistoryEntity(id = "SURG_HIST_1", surgicalHistoryId = "SURG_1", clinicId = "clinic-A", patientId = "PAT_1")
        coEvery { pendingPushDao.getProcessablePushes() } returns listOf(push)
        coEvery { surgicalHistoryDao.getHistoryByIdOnce("clinic-A", "SURG_HIST_1") } returns entity
        coEvery { syncManager.pushPatientSurgicalHistoryHistory(entity, "clinic-A") } just Runs

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { syncManager.pushPatientSurgicalHistoryHistory(entity, "clinic-A") }
        coVerify(exactly = 1) { pendingPushDao.delete("p-surg-h1") }
    }

    @Test
    fun testUnknownCollectionBecomesPermanentFailure() = runBlocking {
        val push = PendingPushEntity(id = "p-unk-1", uid = "doc-1", collection = "unknown_collection", documentId = "UNK_1", clinicId = "clinic-A")
        coEvery { pendingPushDao.getProcessablePushes() } returns listOf(push)

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { pendingPushDao.updateStatus("p-unk-1", PendingPushStatus.PERMANENT_FAILURE) }
        coVerify(exactly = 0) { pendingPushDao.delete(any()) }
    }

    @Test
    fun testMissingEntityBecomesPermanentFailure() = runBlocking {
        val push = PendingPushEntity(id = "p-pat-1", uid = "doc-1", collection = "patients", documentId = "PAT_MISSING", clinicId = "clinic-A")
        coEvery { pendingPushDao.getProcessablePushes() } returns listOf(push)
        coEvery { dbInstance.patientDao().getAnyByIdOnce("clinic-A", "PAT_MISSING") } returns null

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { pendingPushDao.updateStatus("p-pat-1", PendingPushStatus.PERMANENT_FAILURE) }
        coVerify(exactly = 0) { pendingPushDao.delete(any()) }
    }
}
