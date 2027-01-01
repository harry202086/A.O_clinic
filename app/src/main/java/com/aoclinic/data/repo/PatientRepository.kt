package com.aoclinic.data.repo

import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.AppError
import com.aoclinic.system.SyncManager
import androidx.room.withTransaction
import com.aoclinic.system.ClockProvider
import com.aoclinic.data.repo.AuditActions
import com.aoclinic.data.repo.AuditRepository
import com.aoclinic.data.repo.NoOpAuditRepository
import dagger.Lazy
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

import com.aoclinic.system.SessionManager
import com.aoclinic.system.AccessPolicy
import com.aoclinic.system.Capability
import com.aoclinic.system.LogicalClockProvider
import kotlinx.coroutines.flow.flatMapLatest

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class PatientRepository @Inject constructor(
    private val db: AppDatabase,
    private val patientDao: PatientDao,
    private val medicalReportDao: MedicalReportDao,
    private val medicalHistoryDao: MedicalHistoryMemoryDao,
    private val mediaDao: MediaDao,
    private val visitDao: VisitDao,
    private val appointmentDao: AppointmentDao,
    private val labDao: LabOrderDao,
    private val syncManagerLazy: Lazy<SyncManager>,
    private val sessionManager: SessionManager,
    private val clock: ClockProvider,
    private val mediaRepoLazy: Lazy<ClinicalMediaRepository>,
    private val clinicalRepoLazy: Lazy<ClinicalRepository>,
    private val accessPolicy: AccessPolicy,
    private val auditRepo: AuditRepository = NoOpAuditRepository
) {
    private val encounterRepository: EncounterRepository by lazy {
        EncounterRepository(db, visitDao, appointmentDao, sessionManager, clock, LogicalClockProvider(db), syncManagerLazy, accessPolicy)
    }
    constructor(
        db: AppDatabase,
        patientDao: PatientDao,
        medicalReportDao: MedicalReportDao,
        medicalHistoryDao: MedicalHistoryMemoryDao,
        mediaDao: MediaDao,
        visitDao: VisitDao,
        appointmentDao: AppointmentDao,
        labDao: LabOrderDao,
        syncManagerLazy: Lazy<SyncManager>,
        sessionManager: SessionManager,
        clock: ClockProvider,
        mediaRepoLazy: Lazy<ClinicalMediaRepository>,
        clinicalRepoLazy: Lazy<ClinicalRepository>,
        accessPolicy: AccessPolicy
    ) : this(
        db, patientDao, medicalReportDao, medicalHistoryDao, mediaDao, visitDao, appointmentDao, labDao,
        syncManagerLazy, sessionManager, clock, mediaRepoLazy, clinicalRepoLazy, accessPolicy, NoOpAuditRepository
    )
    private val syncManager: SyncManager get() = syncManagerLazy.get()

    private fun getActiveClinicId(): String {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId.isBlank()) {
            throw IllegalStateException("SECURITY_VIOLATION: No active authorized ClinicSession found. Failing closed.")
        }
        return session.activeClinicId
    }

    fun patientsFlow(): Flow<List<PatientEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized) patientDao.all(session.activeClinicId)
        else flowOf(emptyList())
    }

    fun patientsFlow(clinicId: String): Flow<List<PatientEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId == clinicId) {
            patientDao.all(clinicId)
        } else if (!session.isAuthorized) {
            flowOf(emptyList())
        } else {
            throw IllegalStateException("SECURITY_VIOLATION: Requested clinicId $clinicId does not match active tenant ${session.activeClinicId}")
        }
    }

    fun getAllNamesFlow(): Flow<List<PatientNameProjection>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized) patientDao.getAllNamesFlow(session.activeClinicId)
        else flowOf(emptyList())
    }

    fun searchPatientsFlow(query: String): Flow<List<PatientEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized) patientDao.search(query, session.activeClinicId)
        else flowOf(emptyList())
    }

    fun searchPatientsFlow(query: String, clinicId: String): Flow<List<PatientEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId == clinicId) {
            patientDao.search(query, clinicId)
        } else if (!session.isAuthorized) {
            flowOf(emptyList())
        } else {
            throw IllegalStateException("SECURITY_VIOLATION: Requested clinicId $clinicId does not match active tenant ${session.activeClinicId}")
        }
    }

    fun patientFlow(id: String): Flow<PatientEntity?> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized) patientDao.get(session.activeClinicId, id)
        else flowOf(null)
    }

    fun familyMembersFlow(familyId: String): Flow<List<PatientEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized) patientDao.getFamilyMembers(session.activeClinicId, familyId)
        else flowOf(emptyList())
    }

    suspend fun upsertPatient(p: PatientEntity): AppResult<Unit> {
        return try {
            val activeClinicId = getActiveClinicId()
            val pClinicId = p.clinicId.ifBlank { activeClinicId }
            if (pClinicId != activeClinicId) {
                return AppResult.Error(AppError.DatabaseError("Security violation: Patient clinicId does not match active tenant", IllegalStateException()))
            }

            val session = sessionManager.session.value
            val hasClinicalEdit = accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)
            val existing = patientDao.getByIdOnce(activeClinicId, p.id)
            val isNew = existing == null

            val resolvedPatient = if (!hasClinicalEdit) {
                if (existing != null) {
                    p.copy(
                        medicalHistory = existing.medicalHistory,
                        chronicMeds = existing.chronicMeds,
                        forbiddenDrugs = existing.forbiddenDrugs,
                        hasHeartDisease = existing.hasHeartDisease,
                        hasDiabetes = existing.hasDiabetes,
                        hasAllergy = existing.hasAllergy,
                        isOnBloodThinners = existing.isOnBloodThinners,
                        hasHepatitis = existing.hasHepatitis,
                        hasPregnancy = existing.hasPregnancy,
                        otherChronicConditions = existing.otherChronicConditions,
                        surgicalHistory = existing.surgicalHistory
                    )
                } else {
                    p.copy(
                        medicalHistory = "",
                        chronicMeds = "",
                        forbiddenDrugs = "",
                        hasHeartDisease = false,
                        hasDiabetes = false,
                        hasAllergy = false,
                        isOnBloodThinners = false,
                        hasHepatitis = false,
                        hasPregnancy = false,
                        otherChronicConditions = "",
                        surgicalHistory = ""
                    )
                }
            } else {
                p
            }

            val now = clock.now()
            val updated = resolvedPatient.copy(
                clinicId = activeClinicId,
                lastModifiedBy = syncManager.deviceId,
                updatedAt = now,
                version = resolvedPatient.version + 1
            )
            withContext(NonCancellable) {
                db.withTransaction {
                    val rowId = patientDao.upsert(updated)
                    if (rowId != -1L) {
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = updated.id,
                                uid = syncManager.authManager.currentUid ?: "",
                                collection = "patients",
                                documentId = updated.id,
                                clinicId = activeClinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                        if (isNew) {
                            auditRepo.logAction(
                                action = AuditActions.PATIENT_CREATED,
                                entityType = "PATIENT",
                                entityId = updated.id,
                                patientId = updated.id
                            )
                        }
                    }
                }
            }
            if (updated.id.isNotBlank()) {
                try {
                    syncManager.pushPatient(updated)
                    db.pendingPushDao().updateStatus(updated.id, PendingPushStatus.SYNCED)
                } catch (_: Exception) {}
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Upsert patient failed", e))
        }
    }

    suspend fun upsertPatientLocallyOnly(p: PatientEntity): AppResult<Unit> {
        return try {
            val activeClinicId = getActiveClinicId()
            if (p.clinicId.isNotBlank() && p.clinicId != activeClinicId) {
                return AppResult.Error(AppError.DatabaseError("Security violation: Local upsert clinic mismatch", IllegalStateException()))
            }
            val updated = p.copy(clinicId = activeClinicId)
            patientDao.upsert(updated)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Local upsert patient failed", e))
        }
    }

    suspend fun deletePatient(id: String): AppResult<Unit> {
        val session = sessionManager.session.value
        if (!accessPolicy.can(Capability.PATIENT_ARCHIVE, session)) {
            return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: PATIENT_ARCHIVE"))
        }
        return try {
            val activeClinicId = getActiveClinicId()
            val patient = patientDao.getByIdOnce(activeClinicId, id) ?: return AppResult.Success(Unit)
            if (patient.clinicId != activeClinicId) {
                return AppResult.Error(AppError.DatabaseError("Security violation: Cannot delete patient from another tenant", IllegalStateException()))
            }
            val now = clock.now()
            val userId = syncManager.getCurrentUserUid()

            var ledgerEntries = emptyList<LedgerEntry>()
            var appointments = emptyList<AppointmentEntity>()
            var labOrders = emptyList<LabOrderEntity>()

            withContext(NonCancellable) {
                db.withTransaction {
                    visitDao.getByPatientIdOnce(id).forEach { visit ->
                        clinicalRepoLazy.get().deleteVisit(visit.id)
                    }

                    ledgerEntries = db.ledgerDao().forPatientOnce(activeClinicId, id)
                    appointments = appointmentDao.forPatientOnce(activeClinicId, id)
                    labOrders = labDao.forPatientOnce(id)

                    ledgerEntries.forEach { entry ->
                        val updated = entry.copy(
                            isDeleted = true,
                            deletedAt = now,
                            updatedAt = now,
                            version = entry.version + 1
                        )
                        db.ledgerDao().upsert(updated)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = entry.id,
                                collection = "ledger_entries",
                                documentId = entry.id,
                                clinicId = activeClinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }

                    appointments.forEach { appt ->
                        val updated = appt.copy(
                            isDeleted = true,
                            updatedAt = now,
                            version = appt.version + 1
                        )
                        appointmentDao.upsert(updated)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = appt.id,
                                collection = "appointments",
                                documentId = appt.id,
                                clinicId = activeClinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }

                    labOrders.forEach { lab ->
                        val updated = lab.copy(
                            isDeleted = true,
                            updatedAt = now,
                            version = lab.version + 1
                        )
                        labDao.upsert(updated)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = lab.id,
                                collection = "lab_orders",
                                documentId = lab.id,
                                clinicId = activeClinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }

                    val updatedPatient = patient.copy(
                        isDeleted = true,
                        deletedAt = now,
                        deletedBy = userId,
                        updatedAt = now,
                        version = patient.version + 1
                    )
                    patientDao.upsert(updatedPatient)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = patient.id,
                            collection = "patients",
                            documentId = patient.id,
                            clinicId = activeClinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    db.auditLogDao().insert(AuditLogEntity(
                        id = "AUD_${now}_${id}",
                        clinicId = activeClinicId,
                        doctorId = userId,
                        doctorName = "System Doctor",
                        patientId = id,
                        action = AuditActions.SOFT_DELETE_PATIENT,
                        entityType = "Patient",
                        entityId = id,
                        timestamp = now
                    ))
                }
            }

            try {
                ledgerEntries.forEach { entry ->
                    val updated = entry.copy(isDeleted = true, deletedAt = now, updatedAt = now, version = entry.version + 1)
                    syncManager.pushLedgerEntry(updated)
                    db.pendingPushDao().updateStatus(entry.id, PendingPushStatus.SYNCED)
                }
                appointments.forEach { appt ->
                    val updated = appt.copy(isDeleted = true, updatedAt = now, version = appt.version + 1)
                    syncManager.pushAppointment(updated)
                    db.pendingPushDao().updateStatus(appt.id, PendingPushStatus.SYNCED)
                }
                labOrders.forEach { lab ->
                    val updated = lab.copy(isDeleted = true, updatedAt = now, version = lab.version + 1)
                    syncManager.pushLabOrder(updated, null)
                    db.pendingPushDao().updateStatus(lab.id, PendingPushStatus.SYNCED)
                }
                val updatedPatient = patient.copy(
                    isDeleted = true,
                    deletedAt = now,
                    deletedBy = userId,
                    updatedAt = now,
                    version = patient.version + 1
                )
                syncManager.pushPatient(updatedPatient, null)
                db.pendingPushDao().updateStatus(updatedPatient.id, PendingPushStatus.SYNCED)
                syncManager.pushAuditLog(AuditLogEntity(
                    doctorId = userId,
                    patientId = id,
                    action = AuditActions.SOFT_DELETE_PATIENT,
                    entityType = "Patient",
                    entityId = id,
                    timestamp = now
                ))
            } catch (e: Exception) {
                android.util.Log.e("PatientRepo", "Background sync push deferred: ${e.message}", e)
            }

            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Soft delete patient failed", e))
        }
    }

    suspend fun deletePatientLocallyOnly(id: String): AppResult<Unit> {
        return try {
            patientDao.deleteById(getActiveClinicId(), id)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Local delete patient failed", e))
        }
    }

    fun getArchivedPatients(): Flow<List<PatientEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized) patientDao.archivedFlow(session.activeClinicId)
        else flowOf(emptyList())
    }

    suspend fun restorePatient(id: String): AppResult<Unit> {
        val session = sessionManager.session.value
        if (!accessPolicy.can(Capability.PATIENT_ARCHIVE, session)) {
            return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: PATIENT_ARCHIVE"))
        }
        return try {
            val activeClinicId = getActiveClinicId()
            val patient = patientDao.getAnyByIdOnce(activeClinicId, id) ?: return AppResult.Success(Unit)
            if (!patient.isDeleted || patient.clinicId != activeClinicId) {
                return AppResult.Success(Unit)
            }

            val now = clock.now()
            val userId = syncManager.getCurrentUserUid()
            val T = patient.deletedAt ?: patient.updatedAt
            val windowStart = T - 1000L
            val windowEnd = T + 60000L

            val candidateVisits = visitDao.getByPatientIdAnyOnce(activeClinicId, id)
                .filter { it.isDeleted && (it.deletedAt ?: it.updatedAt) in windowStart..windowEnd }

            val candidateToothRecords = db.toothRecordDao().forPatientAnyOnce(activeClinicId, id)
                .filter { it.isDeleted && (it.deletedAt ?: it.updatedAt) in windowStart..windowEnd }

            val restoredToothRecordIds = candidateToothRecords.map { it.id }.toSet()

            val candidateMedia = mediaDao.getByPatientIdAnyOnce(activeClinicId, id)
                .filter { it.isDeleted && (it.deletedAt ?: it.updatedAt) in windowStart..windowEnd }

            val revToSkip = restoredToothRecordIds.flatMap { listOf("REV_CHG_$it", "REV_DSC_$it") }.toSet()

            val candidateLedger = db.ledgerDao().forPatientIncludingDeletedOnce(activeClinicId, id)
                .filter { it.isDeleted && (it.deletedAt ?: it.updatedAt) in windowStart..windowEnd }
                .filterNot { it.id in revToSkip }

            val candidateAppointments = appointmentDao.forPatientAnyOnce(activeClinicId, id)
                .filter { it.isDeleted && it.updatedAt in windowStart..windowEnd }

            val candidateLabOrders = labDao.forPatientAnyOnce(id)
                .filter { it.isDeleted && it.updatedAt in windowStart..windowEnd }

            var restoredVisits = emptyList<VisitEntity>()
            var restoredTooth = emptyList<ToothRecordEntity>()
            var restoredMed = emptyList<MediaEntity>()
            var restoredLedger = emptyList<LedgerEntry>()
            var restoredAppts = emptyList<AppointmentEntity>()
            var restoredLabs = emptyList<LabOrderEntity>()
            var restoredPatientObj: PatientEntity? = null

            withContext(NonCancellable) {
                db.withTransaction {
                    restoredVisits = candidateVisits.map { v ->
                        v.copy(isDeleted = false, deletedAt = null, version = v.version + 1, updatedAt = now)
                    }
                    restoredVisits.forEach { v ->
                        encounterRepository.upsertVisit(v)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = v.id,
                                collection = "visits",
                                documentId = v.id,
                                clinicId = activeClinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }

                    restoredTooth = candidateToothRecords.map { t ->
                        t.copy(isDeleted = false, deletedAt = null, version = t.version + 1, updatedAt = now)
                    }
                    restoredTooth.forEach { t ->
                        db.toothRecordDao().upsert(t)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = t.id,
                                collection = "tooth_records",
                                documentId = t.id,
                                clinicId = activeClinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }

                    restoredMed = candidateMedia.map { m ->
                        m.copy(isDeleted = false, deletedAt = null, version = m.version + 1, updatedAt = now)
                    }
                    restoredMed.forEach { m ->
                        mediaDao.upsert(m)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = m.id,
                                collection = "media",
                                documentId = m.id,
                                clinicId = activeClinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }

                    restoredLedger = candidateLedger.map { l ->
                        l.copy(isDeleted = false, deletedAt = null, version = l.version + 1, updatedAt = now)
                    }
                    restoredLedger.forEach { l ->
                        db.ledgerDao().upsert(l)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = l.id,
                                collection = "ledger_entries",
                                documentId = l.id,
                                clinicId = activeClinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }

                    restoredAppts = candidateAppointments.map { a ->
                        a.copy(isDeleted = false, version = a.version + 1, updatedAt = now)
                    }
                    restoredAppts.forEach { a ->
                        appointmentDao.upsert(a)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = a.id,
                                collection = "appointments",
                                documentId = a.id,
                                clinicId = activeClinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }

                    restoredLabs = candidateLabOrders.map { l ->
                        l.copy(isDeleted = false, version = l.version + 1, updatedAt = now)
                    }
                    restoredLabs.forEach { l ->
                        labDao.upsert(l)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = l.id,
                                collection = "lab_orders",
                                documentId = l.id,
                                clinicId = activeClinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }

                    val restoredPatient = patient.copy(
                        isDeleted = false,
                        deletedAt = null,
                        deletedBy = null,
                        version = patient.version + 1,
                        updatedAt = now
                    )
                    patientDao.upsert(restoredPatient)
                    restoredPatientObj = restoredPatient
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = patient.id,
                            collection = "patients",
                            documentId = patient.id,
                            clinicId = activeClinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    db.auditLogDao().insert(
                        AuditLogEntity(
                            id = "AUD_${now}_${id}",
                            clinicId = activeClinicId,
                            doctorId = userId,
                            doctorName = "System Doctor",
                            patientId = id,
                            action = AuditActions.RESTORE_PATIENT,
                            entityType = "Patient",
                            entityId = id,
                            timestamp = now
                        )
                    )
                }
            }

            try {
                restoredLedger.forEach {
                    syncManager.pushLedgerEntry(it)
                    db.pendingPushDao().updateStatus(it.id, PendingPushStatus.SYNCED)
                }
                restoredAppts.forEach {
                    syncManager.pushAppointment(it)
                    db.pendingPushDao().updateStatus(it.id, PendingPushStatus.SYNCED)
                }
                restoredLabs.forEach {
                    syncManager.pushLabOrder(it, null)
                    db.pendingPushDao().updateStatus(it.id, PendingPushStatus.SYNCED)
                }
                restoredPatientObj?.let {
                    syncManager.pushPatient(it, null)
                    db.pendingPushDao().updateStatus(it.id, PendingPushStatus.SYNCED)
                }
                syncManager.pushAuditLog(
                    AuditLogEntity(
                        doctorId = userId,
                        patientId = id,
                        action = AuditActions.RESTORE_PATIENT,
                        entityType = "Patient",
                        entityId = id,
                        timestamp = now
                    )
                )
            } catch (e: Exception) {
                android.util.Log.e("PatientRepo", "Restore background sync push deferred: ${e.message}", e)
            }

            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Restore patient failed", e))
        }
    }

    suspend fun getAllPatientsOnce(): List<PatientEntity> = patientDao.getAllOnce(getActiveClinicId())

    suspend fun getPatientOnce(id: String): PatientEntity? = patientDao.getByIdOnce(getActiveClinicId(), id)

    suspend fun getPatientByIdOnce(id: String): PatientEntity? = patientDao.getByIdOnce(getActiveClinicId(), id)

    fun medicalReportsFlow(patientId: String): Flow<List<MedicalReportEntity>> =
        sessionManager.session.flatMapLatest { session ->
            if (session.isAuthorized) medicalReportDao.forPatient(session.activeClinicId, patientId)
            else flowOf(emptyList())
        }

    suspend fun upsertMedicalReport(report: MedicalReportEntity): AppResult<Unit> {
        return try {
            val activeClinicId = getActiveClinicId()
            val rClinicId = report.clinicId.ifBlank { activeClinicId }
            if (rClinicId != activeClinicId) {
                return AppResult.Error(AppError.DatabaseError("Security violation: Medical report clinicId does not match active tenant", IllegalStateException()))
            }
            val now = clock.now()
            val updated = report.copy(
                clinicId = activeClinicId,
                updatedAt = now,
                version = report.version + 1
            )
            medicalReportDao.upsert(updated)
            db.pendingPushDao().insert(
                PendingPushEntity(
                    id = updated.id,
                    uid = syncManager.authManager.currentUid ?: "",
                    collection = "medical_reports",
                    documentId = updated.id,
                    clinicId = activeClinicId,
                    dataJson = "",
                    createdAt = now,
                    isDelete = false
                )
            )
            syncManager.pushMedicalReport(updated)
            db.pendingPushDao().updateStatus(updated.id, PendingPushStatus.SYNCED)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Upsert medical report failed", e))
        }
    }

    suspend fun deleteMedicalReport(id: String): AppResult<Unit> {
        return try {
            val activeClinicId = getActiveClinicId()
            val report = medicalReportDao.getByIdOnce(activeClinicId, id) ?: return AppResult.Success(Unit)
            if (report.clinicId != activeClinicId) {
                return AppResult.Error(AppError.DatabaseError("Security violation: Cannot delete medical report from another tenant", IllegalStateException()))
            }
            val now = clock.now()
            val updated = report.copy(isDeleted = true, deletedAt = now, updatedAt = now, version = report.version + 1)
            medicalReportDao.upsert(updated)
            db.pendingPushDao().insert(
                PendingPushEntity(
                    id = updated.id,
                    uid = syncManager.authManager.currentUid ?: "",
                    collection = "medical_reports",
                    documentId = updated.id,
                    clinicId = activeClinicId,
                    dataJson = "",
                    createdAt = now,
                    isDelete = true
                )
            )
            syncManager.pushMedicalReport(updated, null)
            db.pendingPushDao().updateStatus(updated.id, PendingPushStatus.SYNCED)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Soft delete medical report failed", e))
        }
    }

    suspend fun upsertMedicalReportLocallyOnly(report: MedicalReportEntity): AppResult<Unit> {
        return try {
            val activeClinicId = getActiveClinicId()
            if (report.clinicId.isNotBlank() && report.clinicId != activeClinicId) {
                return AppResult.Error(AppError.DatabaseError("Security violation: Local upsert clinic mismatch", IllegalStateException()))
            }
            val updated = report.copy(clinicId = activeClinicId)
            medicalReportDao.upsert(updated)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Local upsert medical report failed", e))
        }
    }

    suspend fun deleteMedicalReportLocallyOnly(id: String): AppResult<Unit> {
        return try {
            medicalReportDao.delete(getActiveClinicId(), id)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Local delete medical report failed", e))
        }
    }

    suspend fun getMedicalReportByIdOnce(id: String): MedicalReportEntity? =
        medicalReportDao.getByIdOnce(getActiveClinicId(), id)

    fun allMedicalHistoryFlow(): Flow<List<MedicalHistoryMemoryEntity>> = medicalHistoryDao.all()

    suspend fun upsertMedicalHistory(history: MedicalHistoryMemoryEntity): AppResult<Unit> {
        return try {
            val updated = if (history.lastUsed == 0L) history.copy(lastUsed = clock.now()) else history
            medicalHistoryDao.upsert(updated)
            medicalHistoryDao.updateLastUsed(updated.condition, updated.lastUsed)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Upsert medical history failed", e))
        }
    }

    fun allMediaForPatientFlow(patientId: String): Flow<List<MediaEntity>> =
        mediaRepoLazy.get().allMediaForPatientFlow(patientId)

    suspend fun getAllMediaOnce(): List<MediaEntity> = mediaRepoLazy.get().getAllMediaOnce()
    suspend fun getAllMedicalReportsOnce(): List<MedicalReportEntity> =
        medicalReportDao.getAllOnce(getActiveClinicId())
}
