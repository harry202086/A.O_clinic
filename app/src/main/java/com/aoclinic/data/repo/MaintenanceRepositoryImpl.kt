package com.aoclinic.data.repo

import com.aoclinic.data.db.*
import com.aoclinic.domain.withEffectiveDuration
import com.aoclinic.system.AuthManager
import com.aoclinic.system.MediaStoreManager
import com.aoclinic.system.SyncManager
import com.aoclinic.data.repo.AuditActions
import androidx.room.withTransaction
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

fun shouldClear(pendingCount: Int): Boolean = pendingCount == 0

@Singleton
class MaintenanceRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val systemDb: SystemDatabase,
    private val patientDao: PatientDao,
    private val appointmentDao: AppointmentDao,
    private val visitDao: VisitDao,
    private val toothDao: ToothRecordDao,
    private val mediaDao: MediaDao,
    private val labDao: LabOrderDao,
    private val expenseDao: ExpenseDao,
    private val auditLogDao: AuditLogDao,
    private val memoDao: MemoDao,
    private val priceListDao: PriceListDao,
    private val medicalReportDao: MedicalReportDao,
    private val drugDao: DrugDao,
    private val noteDao: NoteTemplateDao,
    private val mediaManager: MediaStoreManager,
    private val mediaRepo: ClinicalMediaRepository,
    private val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val syncManagerLazy: dagger.Lazy<SyncManager>,
    private val auditRepo: AuditRepository,
    private val patientRepo: PatientRepository,
    private val clinicalRepo: ClinicalRepository,
    private val toothRecordRepo: ToothRecordRepository,
    private val labOrderRepo: LabOrderRepository,
    private val appointmentRepo: AppointmentRepository,
    private val encounterRepository: EncounterRepository = EncounterRepository(
        db, visitDao, appointmentDao, sessionManager, com.aoclinic.system.SystemClockProvider(), com.aoclinic.system.LogicalClockProvider(db), syncManagerLazy, com.aoclinic.system.DefaultAccessPolicy()
    )
) : MaintenanceRepository {

    private val syncManager get() = syncManagerLazy.get()

    override suspend fun performMaintenance(): Unit = withContext(Dispatchers.IO) {
        mediaManager.recoverOrphanedMedia(mediaDao, visitDao, sessionManager.session.value.activeClinicId)

        val allMedia = mediaRepo.getAllMediaOnce()
        allMedia.forEach { media ->
            val localFile = mediaManager.fileForVisit(media.visitId, media.fileName)
            if (!localFile.exists()) {
                auditRepo.logAction(
                    action = AuditActions.MEDIA_INTEGRITY_FAIL,
                    entityType = "MEDIA",
                    entityId = media.id,
                    patientId = null,
                    oldValue = localFile.absolutePath,
                    newValue = "FILE_MISSING"
                )
            }
        }
    }

    override suspend fun clearLocalData(): Unit = withContext(Dispatchers.IO) {
        val clinicId = (sessionManager.session.value as? ClinicSession)?.activeClinicId ?: ""
        if (clinicId.isBlank() || clinicId == "DEFAULT_CLINIC") {
            throw IllegalStateException("SECURITY_VIOLATION: No active authenticated clinicId found for clearLocalData. Failing closed.")
        }
        val nonDeleteCount = db.pendingPushDao().countNonDeleteForClinic(clinicId)
        if (!shouldClear(nonDeleteCount)) {
            android.util.Log.w("MaintenanceRepo", "Refusing to clear local data for clinic $clinicId because outbox has $nonDeleteCount unsent non-delete rows.")
            throw IllegalStateException("UNSENT_ROWS: refusing to clear local data while the outbox has rows")
        }
        db.withTransaction {
            patientDao.deleteAllForClinic(clinicId)
            medicalReportDao.deleteAllForClinic(clinicId)
            visitDao.deleteAllForClinic(clinicId)
            toothDao.deleteAllForClinic(clinicId)
            mediaDao.deleteAllForClinic(clinicId)
            appointmentDao.deleteAllForClinic(clinicId)
            labDao.deleteAllForClinic(clinicId)
            expenseDao.deleteAllForClinic(clinicId)
            auditLogDao.deleteAllForClinic(clinicId)
            memoDao.deleteAll() // Memos table lacks clinicId in schema, preserve or handle as needed
            db.ledgerDao().deleteAllForClinic(clinicId)
            priceListDao.deleteAllForClinic(clinicId)
        }
    }

    override suspend fun eraseAllClinicDataOnCloud(clinicId: String) {
        syncManager.eraseAllClinicData(clinicId)
    }

    override suspend fun forcePushAllLocalDataToFirebase(targetClinicId: String?): Unit = withContext(Dispatchers.IO) {
        val sm = syncManager
        for (it in patientRepo.getAllPatientsOnce()) { sm.pushPatient(it, targetClinicId); delay(50) }
        for (it in clinicalRepo.getAllVisitsOnce()) { sm.pushVisit(it, targetClinicId); delay(50) }
        for (it in toothRecordRepo.getAllToothRecordsOnce()) { sm.pushToothRecord(it, targetClinicId); delay(50) }
        for (it in appointmentRepo.getAllAppointmentsOnce()) { sm.pushAppointment(it, targetClinicId); delay(50) }
        for (it in expenseDao.getAllOnce()) { sm.pushExpense(it, targetClinicId); delay(50) }
        for (it in labOrderRepo.getAllLabOrdersOnce()) { sm.pushLabOrder(it, targetClinicId); delay(50) }
        val currentClinicId = sessionManager.session.value.activeClinicId.ifBlank { targetClinicId ?: "" }
        for (it in auditLogDao.getAllOnce(currentClinicId)) { sm.pushAuditLog(it, targetClinicId); delay(50) }
        for (it in db.ledgerDao().getAllOnce()) { sm.pushLedgerEntry(it, targetClinicId); delay(50) }
    }

    override suspend fun replaceAll(
        patients: List<PatientEntity>,
        visits: List<VisitEntity>,
        toothRecords: List<ToothRecordEntity>,
        media: List<MediaEntity>,
        appointments: List<AppointmentEntity>,
        drugs: List<DrugEntity>,
        labOrders: List<LabOrderEntity>,
        templates: List<NoteTemplateEntity>,
        expenses: List<ExpenseEntity>,
        auditLogs: List<AuditLogEntity>,
        prices: List<PriceListEntity>,
        ledgerEntries: List<LedgerEntry>
    ): Unit = withContext(Dispatchers.IO) {
        db.withTransaction {
            patients.map { it.clinicId }.filter { it.isNotBlank() }.distinct().forEach { patientDao.deleteAllForClinic(it) }
            patients.forEach { patientDao.upsert(it) }
            visitDao.deleteAll()
            visits.forEach { v ->
                if (!v.isClosed && v.status != com.aoclinic.domain.EncounterStatus.COMPLETED) {
                    val existingInDb = visitDao.getByIdOnce(v.clinicId, v.id)
                    if (existingInDb == null) {
                        val existingOpen = visitDao.getByPatientIdOnce(v.patientId).find {
                            it.clinicId == v.clinicId && !it.isClosed && it.status != com.aoclinic.domain.EncounterStatus.COMPLETED && it.status != com.aoclinic.domain.EncounterStatus.UNKNOWN && !it.isDeleted && it.id != v.id
                        }
                        if (existingOpen != null) {
                            return@forEach
                        }
                    }
                }
                encounterRepository.upsertVisit(v)
            }
            toothDao.deleteAll(); toothRecords.forEach { toothDao.upsert(it) }
            mediaDao.deleteAll(); media.forEach { mediaDao.upsert(it) }
            appointmentDao.deleteAll(); appointments.forEach { appointmentDao.upsert(it.withEffectiveDuration()) }
            labDao.deleteAll(); labOrders.forEach { labDao.upsert(it) }
            
            /* Legacy transactions restore removed */

            expenseDao.deleteAll(); expenses.forEach { expenseDao.upsert(it) }
            db.ledgerDao().deleteAll()
            ledgerEntries.forEach { db.ledgerDao().upsert(it) }
            priceListDao.getPriceListOnce(authManager.userProfile.value?.clinicId ?: "").forEach { priceListDao.delete(it.id) }
            prices.forEach { priceListDao.upsert(it) }
            auditLogs.forEach { auditLogDao.insert(it) }
        }

        systemDb.withTransaction {
            drugDao.deleteAll(); drugs.forEach { drugDao.upsert(it) }
            noteDao.deleteAll(); templates.forEach { noteDao.upsert(it) }
        }
    }
}
