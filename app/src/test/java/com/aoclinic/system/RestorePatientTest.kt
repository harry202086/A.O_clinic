package com.aoclinic.system

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.AppError
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.RecordStatus
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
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
class RestorePatientTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val clinicalRepo = mockk<com.aoclinic.data.repo.ClinicalRepository>(relaxed = true)

    private lateinit var patientRepo: PatientRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()

        coEvery { syncManager.getCurrentUserUid() } returns "doc-1"
        coEvery { clinicalRepo.deleteVisit(any()) } answers {
            val visitId = firstArg<String>()
            val now = System.currentTimeMillis()
            runBlocking {
                val v = db.visitDao().getByIdOnce(visitId)
                if (v != null) {
                    db.visitDao().upsert(v.copy(isDeleted = true, deletedAt = now, updatedAt = now, version = v.version + 1))
                }
                val teeth = db.toothRecordDao().getAllOnce().filter { it.visitId == visitId }
                teeth.forEach { t ->
                    db.toothRecordDao().upsert(t.copy(isDeleted = true, deletedAt = now, updatedAt = now, version = t.version + 1))
                    val existingChg = db.ledgerDao().getAnyByIdOnce("clinic-A", "CHG_${t.id}")
                    if (existingChg != null) {
                        db.ledgerDao().upsert(
                            LedgerEntry(
                                id = "REV_CHG_${t.id}",
                                clinicId = "clinic-A",
                                patientId = existingChg.patientId,
                                type = LedgerEntryType.CHARGE,
                                amount = -existingChg.amount,
                                isDeleted = false,
                                version = 1
                            )
                        )
                    }
                }
            }
            AppResult.Success(Unit)
        }
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "doc-1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )
        every { accessPolicy.can(Capability.PATIENT_ARCHIVE, any()) } returns true

        patientRepo = PatientRepository(
            db = db,
            patientDao = db.patientDao(),
            medicalReportDao = db.medicalReportDao(),
            medicalHistoryDao = mockk(relaxed = true),
            mediaDao = db.mediaDao(),
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            labDao = db.labOrderDao(),
            syncManagerLazy = dagger.Lazy { syncManager },
            sessionManager = sessionManager,
            clock = SystemClockProvider(),
            mediaRepoLazy = dagger.Lazy { mockk(relaxed = true) },
            clinicalRepoLazy = dagger.Lazy { clinicalRepo },
            accessPolicy = accessPolicy
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testRestoreBringsBackPatientLedgerApptLabVisitToothAndIncrementsVersion() = runBlocking {
        val patientId = "PAT_RESTORE_A"
        val patient = PatientEntity(id = patientId, clinicId = "clinic-A", name = "Patient A", isDeleted = false, version = 1)
        db.patientDao().upsert(patient)

        val chg = LedgerEntry(id = "CHG_1", clinicId = "clinic-A", patientId = patientId, type = LedgerEntryType.CHARGE, amount = 100.0, isDeleted = false, version = 1)
        db.ledgerDao().upsert(chg)

        val appt = AppointmentEntity(id = "APT_1", clinicId = "clinic-A", patientId = patientId, isDeleted = false, version = 1)
        db.appointmentDao().upsert(appt)

        val lab = LabOrderEntity(id = "LAB_1", clinicId = "clinic-A", patientId = patientId, isDeleted = false, version = 1)
        db.labOrderDao().upsert(lab)

        val visit = VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = patientId, isDeleted = false, version = 1)
        db.visitDao().upsert(visit)

        val tooth = ToothRecordEntity(id = "PROC_1", visitId = "VIS_1", clinicId = "clinic-A", toothNumber = 11, status = RecordStatus.ACTIVE, isDeleted = false, version = 1)
        db.toothRecordDao().upsert(tooth)

        val delResult = patientRepo.deletePatient(patientId)
        assertTrue(delResult is AppResult.Success)

        val resResult = patientRepo.restorePatient(patientId)
        assertTrue(resResult is AppResult.Success)

        val restoredPatient = db.patientDao().getAnyByIdOnce("clinic-A", patientId)
        assertNotNull(restoredPatient)
        assertFalse(restoredPatient!!.isDeleted)
        assertEquals(3, restoredPatient.version)

        val restoredLedger = db.ledgerDao().getAnyByIdOnce("clinic-A", "CHG_1")
        assertNotNull(restoredLedger)
        assertFalse(restoredLedger!!.isDeleted)
        assertEquals(3, restoredLedger.version)

        val restoredAppt = db.appointmentDao().getAnyByIdOnce("clinic-A", "APT_1")
        assertNotNull(restoredAppt)
        assertFalse(restoredAppt!!.isDeleted)
        assertEquals(3, restoredAppt.version)

        val restoredLab = db.labOrderDao().getAnyByIdOnce("clinic-A", "LAB_1")
        assertNotNull(restoredLab)
        assertFalse(restoredLab!!.isDeleted)
        assertEquals(3, restoredLab.version)

        val restoredVisit = db.visitDao().getByIdOnce("clinic-A", "VIS_1")
        assertNotNull(restoredVisit)
        assertFalse(restoredVisit!!.isDeleted)
        assertEquals(3, restoredVisit.version)

        val restoredTooth = db.toothRecordDao().forPatientAnyOnce("clinic-A", patientId).firstOrNull { it.id == "PROC_1" }
        assertNotNull(restoredTooth)
        assertFalse(restoredTooth!!.isDeleted)
        assertEquals(3, restoredTooth.version)

        assertNotNull(db.pendingPushDao().getPendingPush("patients", patientId))
        assertFalse(db.pendingPushDao().getPendingPush("patients", patientId)!!.isDelete)

        assertNotNull(db.pendingPushDao().getPendingPush("ledger_entries", "CHG_1"))
        assertFalse(db.pendingPushDao().getPendingPush("ledger_entries", "CHG_1")!!.isDelete)

        assertNotNull(db.pendingPushDao().getPendingPush("appointments", "APT_1"))
        assertFalse(db.pendingPushDao().getPendingPush("appointments", "APT_1")!!.isDelete)

        assertNotNull(db.pendingPushDao().getPendingPush("lab_orders", "LAB_1"))
        assertFalse(db.pendingPushDao().getPendingPush("lab_orders", "LAB_1")!!.isDelete)

        assertNotNull(db.pendingPushDao().getPendingPush("visits", "VIS_1"))
        assertFalse(db.pendingPushDao().getPendingPush("visits", "VIS_1")!!.isDelete)

        assertNotNull(db.pendingPushDao().getPendingPush("tooth_records", "PROC_1"))
        assertFalse(db.pendingPushDao().getPendingPush("tooth_records", "PROC_1")!!.isDelete)
    }

    @Test
    fun testRestoredToothRevRowsStayDeletedAndActiveLedgerSumEqualsPreArchiveSum() = runBlocking {
        val patientId = "PAT_RESTORE_B"
        val patient = PatientEntity(id = patientId, clinicId = "clinic-A", name = "Patient B", isDeleted = false)
        db.patientDao().upsert(patient)

        val chg = LedgerEntry(id = "CHG_PROC_1", clinicId = "clinic-A", patientId = patientId, type = LedgerEntryType.CHARGE, amount = 100.0, isDeleted = false)
        db.ledgerDao().upsert(chg)

        val visit = VisitEntity(id = "VIS_B", clinicId = "clinic-A", patientId = patientId, isDeleted = false)
        db.visitDao().upsert(visit)

        val tooth = ToothRecordEntity(id = "PROC_1", visitId = "VIS_B", clinicId = "clinic-A", toothNumber = 11, status = RecordStatus.ACTIVE, isDeleted = false)
        db.toothRecordDao().upsert(tooth)

        val preArchiveSum = db.ledgerDao().forPatientOnce("clinic-A", patientId).sumOf { it.amount }

        patientRepo.deletePatient(patientId)

        val resResult = patientRepo.restorePatient(patientId)
        assertTrue(resResult is AppResult.Success)

        val chgAfter = db.ledgerDao().getAnyByIdOnce("clinic-A", "CHG_PROC_1")
        assertNotNull(chgAfter)
        assertFalse(chgAfter!!.isDeleted)

        val revAfter = db.ledgerDao().getAnyByIdOnce("clinic-A", "REV_CHG_PROC_1")
        assertNotNull(revAfter)
        assertTrue(revAfter!!.isDeleted)

        val postRestoreSum = db.ledgerDao().forPatientOnce("clinic-A", patientId).sumOf { it.amount }
        assertEquals(preArchiveSum, postRestoreSum, 0.001)
    }

    @Test
    fun testRowDeletedOneDayBeforeArchiveStaysDeleted() = runBlocking {
        val patientId = "PAT_RESTORE_C"
        val now = System.currentTimeMillis()
        val oneDayAgo = now - 86400000L

        val patient = PatientEntity(id = patientId, clinicId = "clinic-A", name = "Patient C", isDeleted = false)
        db.patientDao().upsert(patient)

        val oldVisit = VisitEntity(id = "VIS_OLD", clinicId = "clinic-A", patientId = patientId, isDeleted = true, deletedAt = oneDayAgo, updatedAt = oneDayAgo)
        db.visitDao().upsert(oldVisit)

        val newVisit = VisitEntity(id = "VIS_NEW", clinicId = "clinic-A", patientId = patientId, isDeleted = false)
        db.visitDao().upsert(newVisit)

        patientRepo.deletePatient(patientId)

        val resResult = patientRepo.restorePatient(patientId)
        assertTrue(resResult is AppResult.Success)

        val oldVisitAfter = db.visitDao().getByPatientIdAnyOnce("clinic-A", patientId).firstOrNull { it.id == "VIS_OLD" }
        assertNotNull(oldVisitAfter)
        assertTrue(oldVisitAfter!!.isDeleted)

        val newVisitAfter = db.visitDao().getByIdOnce("clinic-A", "VIS_NEW")
        assertNotNull(newVisitAfter)
        assertFalse(newVisitAfter!!.isDeleted)
    }

    @Test
    fun testAssistantRestoreReturnsAuthErrorZeroChangesZeroOutbox() = runBlocking {
        val patientId = "PAT_RESTORE_D"
        val patient = PatientEntity(id = patientId, clinicId = "clinic-A", name = "Patient D", isDeleted = true, deletedAt = System.currentTimeMillis())
        db.patientDao().upsert(patient)

        db.pendingPushDao().getAll().forEach { db.pendingPushDao().delete(it.id) }

        val assistantSession = ClinicSession(
            uid = "asst-1",
            activeClinicId = "clinic-A",
            role = UserRole.ASSISTANT,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        every { sessionManager.session } returns MutableStateFlow(assistantSession)
        every { accessPolicy.can(Capability.PATIENT_ARCHIVE, assistantSession) } returns false

        val resResult = patientRepo.restorePatient(patientId)
        assertTrue(resResult is AppResult.Error)
        val err = (resResult as AppResult.Error).error
        assertTrue(err is AppError.AuthError)

        val patientAfter = db.patientDao().getAnyByIdOnce("clinic-A", patientId)
        assertNotNull(patientAfter)
        assertTrue(patientAfter!!.isDeleted)

        val pushesAfter = db.pendingPushDao().getAll()
        assertTrue(pushesAfter.isEmpty())
    }

    @Test
    fun testPushesThrowingIOExceptionReturnSuccessAndOutboxRowsRemain() = runBlocking {
        val patientId = "PAT_RESTORE_E"
        val patient = PatientEntity(id = patientId, clinicId = "clinic-A", name = "Patient E", isDeleted = false)
        db.patientDao().upsert(patient)

        patientRepo.deletePatient(patientId)

        coEvery { syncManager.pushPatient(any(), any()) } throws java.io.IOException("Network error")
        coEvery { syncManager.pushLedgerEntry(any(), any()) } throws java.io.IOException("Network error")

        val resResult = patientRepo.restorePatient(patientId)
        assertTrue(resResult is AppResult.Success)

        val patientPush = db.pendingPushDao().getPendingPush("patients", patientId)
        assertNotNull(patientPush)
        assertFalse(patientPush!!.isDelete)
    }

    @Test
    fun testRestoringNonArchivedPatientIsNoOp() = runBlocking {
        val patientId = "PAT_RESTORE_F"
        val patient = PatientEntity(id = patientId, clinicId = "clinic-A", name = "Patient F", isDeleted = false, version = 5)
        db.patientDao().upsert(patient)

        db.pendingPushDao().getAll().forEach { db.pendingPushDao().delete(it.id) }

        val resResult = patientRepo.restorePatient(patientId)
        assertTrue(resResult is AppResult.Success)

        val patientAfter = db.patientDao().getAnyByIdOnce("clinic-A", patientId)
        assertNotNull(patientAfter)
        assertFalse(patientAfter!!.isDeleted)
        assertEquals(5, patientAfter.version)

        val pushesAfter = db.pendingPushDao().getAll()
        assertTrue(pushesAfter.isEmpty())
    }
}
