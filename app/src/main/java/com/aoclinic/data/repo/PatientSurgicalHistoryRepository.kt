package com.aoclinic.data.repo

import android.util.Log
import androidx.room.withTransaction
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.aoclinic.usecase.patient.ReevaluatePatientRisksUseCase
import dagger.Lazy
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PatientSurgicalHistoryRepository @Inject constructor(
    private val db: AppDatabase,
    private val surgicalHistoryDao: PatientSurgicalHistoryDao,
    private val sessionManager: SessionManager,
    private val clock: ClockProvider,
    private val accessPolicy: AccessPolicy,
    private val syncManagerLazy: Lazy<SyncManager>,
    private val reevaluatePatientRisks: ReevaluatePatientRisksUseCase? = null
) {
    private val syncManager: SyncManager get() = syncManagerLazy.get()

    private suspend fun executePostCommitSync(
        patientId: String,
        entityPush: suspend () -> Unit,
        entityId: String
    ) {
        try {
            reevaluatePatientRisks?.invoke(patientId)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            Log.e("PatientSurgicalHistoryRepository", "Reevaluate risks failed: ${e.message}", e)
        }
        try {
            entityPush()
            db.pendingPushDao().updateStatus(entityId, PendingPushStatus.SYNCED)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            Log.e("PatientSurgicalHistoryRepository", "Push surgical history failed: ${e.message}", e)
        }
    }

    fun getSurgicalHistoryForPatient(clinicId: String, patientId: String): Flow<List<PatientSurgicalHistoryEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId == clinicId) {
            surgicalHistoryDao.getSurgicalHistoryForPatient(clinicId, patientId)
        } else {
            flowOf(emptyList())
        }
    }

    suspend fun getSurgicalHistoryForPatientOnce(clinicId: String, patientId: String): List<PatientSurgicalHistoryEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId != clinicId) return emptyList()
        return surgicalHistoryDao.getSurgicalHistoryForPatientOnce(clinicId, patientId)
    }

    private fun validateAgeParameters(
        ageAtEvent: Int?,
        ageRangeStart: Int?,
        ageRangeEnd: Int?
    ): AppResult<Unit>? {
        if (ageAtEvent != null && ageAtEvent < 0) {
            return AppResult.Error(AppError.ValidationError("Invalid ageAtEvent: must be a non-negative integer."))
        }
        if (ageRangeStart != null && ageRangeStart < 0) {
            return AppResult.Error(AppError.ValidationError("Invalid ageRangeStart: must be a non-negative integer."))
        }
        if (ageRangeEnd != null && ageRangeEnd < 0) {
            return AppResult.Error(AppError.ValidationError("Invalid ageRangeEnd: must be a non-negative integer."))
        }
        if (ageAtEvent != null && (ageRangeStart != null || ageRangeEnd != null)) {
            return AppResult.Error(AppError.ValidationError("Conflict: cannot specify both exact ageAtEvent and an age range."))
        }
        if ((ageRangeStart != null && ageRangeEnd == null) || (ageRangeStart == null && ageRangeEnd != null)) {
            return AppResult.Error(AppError.ValidationError("Incomplete age range: both start and end must be specified."))
        }
        if (ageRangeStart != null && ageRangeEnd != null && ageRangeStart > ageRangeEnd) {
            return AppResult.Error(AppError.ValidationError("Invalid age range: start cannot be greater than end."))
        }
        return null
    }

    suspend fun createSurgicalHistory(
        patientId: String,
        procedureName: String,
        bodySite: String? = null,
        datePrecision: String = "UNKNOWN",
        eventDate: Long? = null,
        eventYear: Int? = null,
        approximateDateText: String? = null,
        ageAtEvent: Int? = null,
        ageRangeStart: Int? = null,
        ageRangeEnd: Int? = null,
        facilityName: String? = null,
        surgeonName: String? = null,
        indication: String? = null,
        outcome: String? = null,
        complications: String? = null,
        notes: String = "",
        verificationStatus: String = "UNVERIFIED",
        provenanceSource: String = "CLINICIAN_ENTERED"
    ): AppResult<PatientSurgicalHistoryEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }
            if (patientId.isBlank() || procedureName.isBlank()) {
                return AppResult.Error(AppError.ValidationError("Patient ID and procedure name are required."))
            }
            validateAgeParameters(ageAtEvent, ageRangeStart, ageRangeEnd)?.let { res ->
                return when (res) {
                    is AppResult.Error -> AppResult.Error(res.error)
                    else -> AppResult.Error(AppError.ValidationError("Invalid age parameters"))
                }
            }

            val clinicId = session.activeClinicId
            db.patientDao().getByIdOnce(clinicId, patientId)
                ?: return AppResult.Error(AppError.DatabaseError("Patient $patientId not found in clinic $clinicId"))

            val now = clock.now()
            val id = IdGenerator.generate("SURG_HIST_")
            val revId = IdGenerator.generate("REV_")
            val entity = PatientSurgicalHistoryEntity(
                id = id,
                clinicId = clinicId,
                patientId = patientId,
                procedureName = procedureName.trim(),
                normalizedName = procedureName.trim().lowercase(),
                bodySite = bodySite?.trim(),
                datePrecision = datePrecision,
                eventDate = eventDate,
                eventYear = eventYear,
                approximateDateText = approximateDateText?.trim(),
                ageAtEvent = ageAtEvent,
                ageRangeStart = ageRangeStart,
                ageRangeEnd = ageRangeEnd,
                facilityName = facilityName?.trim(),
                surgeonName = surgeonName?.trim(),
                indication = indication?.trim(),
                outcome = outcome?.trim(),
                complications = complications?.trim(),
                notes = notes.trim(),
                verificationStatus = verificationStatus,
                provenanceSource = provenanceSource,
                actorId = session.uid,
                actorName = session.actorName,
                createdAt = now,
                updatedAt = now,
                version = 1L,
                revisionId = revId,
                parentRevisionId = null,
                sourceDeviceId = syncManager.deviceId,
                isDeleted = false,
                syncStatus = "SYNCED"
            )

            withContext(NonCancellable) {
                db.withTransaction {
                    surgicalHistoryDao.upsert(entity)
                    val history = PatientSurgicalHistoryHistoryEntity(
                        id = "SURG_HIST_HIST_${id}_v1_${revId.take(6)}",
                        surgicalHistoryId = id,
                        clinicId = clinicId,
                        patientId = patientId,
                        eventType = "CREATED",
                        oldStatus = null,
                        newStatus = verificationStatus,
                        oldVerificationState = null,
                        newVerificationState = verificationStatus,
                        provenanceSource = provenanceSource,
                        newValue = "Procedure: $procedureName, Status: $verificationStatus, Rev: $revId",
                        actorId = session.uid,
                        actorName = session.actorName,
                        timestamp = now,
                        notes = "Surgical history record created",
                        revisionId = revId,
                        parentRevisionId = null,
                        sourceDeviceId = syncManager.deviceId,
                        ageAtEvent = ageAtEvent,
                        ageRangeStart = ageRangeStart,
                        ageRangeEnd = ageRangeEnd
                    )
                    surgicalHistoryDao.upsertHistory(history)

                    db.pendingPushDao().insert(PendingPushEntity(id = entity.id, collection = "patient_surgical_history", documentId = entity.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                    db.pendingPushDao().insert(PendingPushEntity(id = history.id, collection = "patient_surgical_history_history", documentId = history.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))

                    val audit = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = patientId,
                        action = AuditActions.PATIENT_SURGICAL_HISTORY_CREATED,
                        entityType = "PatientSurgicalHistory",
                        entityId = id,
                        newValue = "Procedure: $procedureName",
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    db.pendingPushDao().insert(PendingPushEntity(id = audit.id, collection = "audit_logs", documentId = audit.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                }
                executePostCommitSync(
                    patientId = patientId,
                    entityPush = { syncManager.pushPatientSurgicalHistory(entity) },
                    entityId = entity.id
                )
            }

            AppResult.Success(entity)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            AppResult.Error(AppError.DatabaseError("Create surgical history failed: ${e.message}", e))
        }
    }

    suspend fun modifySurgicalHistory(
        id: String,
        procedureName: String,
        bodySite: String? = null,
        datePrecision: String = "UNKNOWN",
        eventDate: Long? = null,
        eventYear: Int? = null,
        approximateDateText: String? = null,
        ageAtEvent: Int? = null,
        ageRangeStart: Int? = null,
        ageRangeEnd: Int? = null,
        facilityName: String? = null,
        surgeonName: String? = null,
        indication: String? = null,
        outcome: String? = null,
        complications: String? = null,
        notes: String = ""
    ): AppResult<PatientSurgicalHistoryEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized) return AppResult.Error(AppError.DatabaseError("Unauthorized"))
        if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("Lacks edit capability"))
        }
        if (procedureName.isBlank()) {
            return AppResult.Error(AppError.ValidationError("Procedure name is required."))
        }
        validateAgeParameters(ageAtEvent, ageRangeStart, ageRangeEnd)?.let { res ->
            return when (res) {
                is AppResult.Error -> AppResult.Error(res.error)
                else -> AppResult.Error(AppError.ValidationError("Invalid age parameters"))
            }
        }

        val clinicId = session.activeClinicId
        val existing = surgicalHistoryDao.getByIdOnce(clinicId, id)
            ?: return AppResult.Error(AppError.DatabaseError("Surgical history record not found"))

        val now = clock.now()
        val revId = IdGenerator.generate("REV_")
        val updated = existing.copy(
            procedureName = procedureName.trim(),
            normalizedName = procedureName.trim().lowercase(),
            bodySite = bodySite?.trim(),
            datePrecision = datePrecision,
            eventDate = eventDate,
            eventYear = eventYear,
            approximateDateText = approximateDateText?.trim(),
            ageAtEvent = ageAtEvent,
            ageRangeStart = ageRangeStart,
            ageRangeEnd = ageRangeEnd,
            facilityName = facilityName?.trim(),
            surgeonName = surgeonName?.trim(),
            indication = indication?.trim(),
            outcome = outcome?.trim(),
            complications = complications?.trim(),
            notes = notes.trim(),
            updatedAt = now,
            version = existing.version + 1,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            actorId = session.uid,
            actorName = session.actorName
        )

        val historyId = "SURG_HIST_HIST_${id}_v${updated.version}_${revId.take(6)}"
        val history = PatientSurgicalHistoryHistoryEntity(
            id = historyId,
            surgicalHistoryId = id,
            clinicId = clinicId,
            patientId = existing.patientId,
            eventType = "CORRECTED",
            oldStatus = existing.verificationStatus,
            newStatus = updated.verificationStatus,
            oldVerificationState = existing.verificationStatus,
            newVerificationState = updated.verificationStatus,
            provenanceSource = existing.provenanceSource,
            oldValue = existing.procedureName,
            newValue = procedureName,
            actorId = session.uid,
            actorName = session.actorName,
            timestamp = now,
            notes = "Corrected surgical history",
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            sourceDeviceId = syncManager.deviceId,
            ageAtEvent = ageAtEvent,
            ageRangeStart = ageRangeStart,
            ageRangeEnd = ageRangeEnd
        )

        var auditLog: AuditLogEntity? = null
        withContext(NonCancellable) {
            db.withTransaction {
                surgicalHistoryDao.upsert(updated)
                surgicalHistoryDao.upsertHistory(history)
                db.pendingPushDao().insert(PendingPushEntity(id = updated.id, collection = "patient_surgical_history", documentId = updated.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                db.pendingPushDao().insert(PendingPushEntity(id = history.id, collection = "patient_surgical_history_history", documentId = history.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                auditLog = AuditLogEntity(
                    id = IdGenerator.audit(),
                    clinicId = clinicId,
                    doctorId = session.uid,
                    doctorName = session.actorName,
                    patientId = existing.patientId,
                    action = AuditActions.PATIENT_SURGICAL_HISTORY_CORRECTED,
                    entityType = "PatientSurgicalHistory",
                    entityId = id,
                    newValue = "Procedure: ${updated.procedureName}",
                    timestamp = now
                )
                db.auditLogDao().insert(auditLog!!)
                db.pendingPushDao().insert(PendingPushEntity(id = auditLog!!.id, collection = "audit_logs", documentId = auditLog!!.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
            }
            executePostCommitSync(
                patientId = existing.patientId,
                entityPush = { syncManager.pushPatientSurgicalHistory(updated) },
                entityId = updated.id
            )
        }

        return AppResult.Success(updated)
    }

    suspend fun verifySurgicalHistory(id: String): AppResult<PatientSurgicalHistoryEntity> {
        return transitionVerification(id, newVerification = "CONFIRMED", eventType = "VERIFIED", notes = "Clinician confirmed surgical history")
    }

    suspend fun refuteSurgicalHistory(id: String, reason: String): AppResult<PatientSurgicalHistoryEntity> {
        return transitionVerification(id, newVerification = "REFUTED", eventType = "REFUTED", notes = "Refuted: $reason")
    }

    suspend fun markEnteredInError(id: String, reason: String): AppResult<PatientSurgicalHistoryEntity> {
        return transitionVerification(id, newVerification = "ENTERED_IN_ERROR", eventType = "ENTERED_IN_ERROR", notes = "Entered in error: $reason")
    }

    private suspend fun transitionVerification(
        id: String,
        newVerification: String,
        eventType: String,
        notes: String
    ): AppResult<PatientSurgicalHistoryEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized) return AppResult.Error(AppError.DatabaseError("Unauthorized"))
        if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("Lacks edit capability"))
        }
        val clinicId = session.activeClinicId
        val existing = surgicalHistoryDao.getByIdOnce(clinicId, id)
            ?: return AppResult.Error(AppError.DatabaseError("Surgical history record not found"))

        val now = clock.now()
        val revId = IdGenerator.generate("REV_")
        val updated = existing.copy(
            verificationStatus = newVerification,
            updatedAt = now,
            version = existing.version + 1,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            actorId = session.uid,
            actorName = session.actorName
        )

        val historyId = "SURG_HIST_HIST_${id}_v${updated.version}_${revId.take(6)}"
        val history = PatientSurgicalHistoryHistoryEntity(
            id = historyId,
            surgicalHistoryId = id,
            clinicId = clinicId,
            patientId = existing.patientId,
            eventType = eventType,
            oldStatus = existing.verificationStatus,
            newStatus = newVerification,
            oldVerificationState = existing.verificationStatus,
            newVerificationState = newVerification,
            provenanceSource = existing.provenanceSource,
            oldValue = existing.verificationStatus,
            newValue = newVerification,
            actorId = session.uid,
            actorName = session.actorName,
            timestamp = now,
            notes = notes,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            sourceDeviceId = syncManager.deviceId,
            ageAtEvent = existing.ageAtEvent,
            ageRangeStart = existing.ageRangeStart,
            ageRangeEnd = existing.ageRangeEnd
        )

        var auditLog: AuditLogEntity? = null
        withContext(NonCancellable) {
            db.withTransaction {
                surgicalHistoryDao.upsert(updated)
                surgicalHistoryDao.upsertHistory(history)
                db.pendingPushDao().insert(PendingPushEntity(id = updated.id, collection = "patient_surgical_history", documentId = updated.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                db.pendingPushDao().insert(PendingPushEntity(id = history.id, collection = "patient_surgical_history_history", documentId = history.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                auditLog = AuditLogEntity(
                    id = IdGenerator.audit(),
                    clinicId = clinicId,
                    doctorId = session.uid,
                    doctorName = session.actorName,
                    patientId = existing.patientId,
                    action = AuditActions.patientSurgicalHistory(eventType),
                    entityType = "PatientSurgicalHistory",
                    entityId = id,
                    newValue = "Verification: $newVerification",
                    timestamp = now
                )
                db.auditLogDao().insert(auditLog!!)
                db.pendingPushDao().insert(PendingPushEntity(id = auditLog!!.id, collection = "audit_logs", documentId = auditLog!!.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
            }
            executePostCommitSync(
                patientId = existing.patientId,
                entityPush = { syncManager.pushPatientSurgicalHistory(updated) },
                entityId = updated.id
            )
        }

        return AppResult.Success(updated)
    }

    suspend fun resolveConflict(
        clinicId: String,
        id: String,
        conflictId: String,
        winningEntity: PatientSurgicalHistoryEntity
    ): AppResult<PatientSurgicalHistoryEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId != clinicId) {
            return AppResult.Error(AppError.DatabaseError("Unauthorized"))
        }
        if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("Lacks edit capability"))
        }

        val conflict = surgicalHistoryDao.getConflictByIdOnce(clinicId, conflictId)
            ?: return AppResult.Error(AppError.DatabaseError("Conflict not found"))
        if (conflict.conflictState != "PENDING") {
            return AppResult.Error(AppError.ValidationError("Conflict is not pending"))
        }

        val now = clock.now()
        val revId = IdGenerator.generate("REV_")
        val updated = winningEntity.copy(
            clinicId = clinicId,
            id = id,
            updatedAt = now,
            version = winningEntity.version + 1,
            revisionId = revId,
            parentRevisionId = winningEntity.revisionId,
            actorId = session.uid,
            actorName = session.actorName
        )

        val historyId = "SURG_HIST_HIST_${id}_v${updated.version}_${revId.take(6)}"
        val history = PatientSurgicalHistoryHistoryEntity(
            id = historyId,
            surgicalHistoryId = id,
            clinicId = clinicId,
            patientId = updated.patientId,
            eventType = "CONFLICT_RESOLVED",
            oldStatus = updated.verificationStatus,
            newStatus = updated.verificationStatus,
            oldVerificationState = updated.verificationStatus,
            newVerificationState = updated.verificationStatus,
            provenanceSource = updated.provenanceSource,
            oldValue = "Conflict resolved",
            newValue = "Resolved via explicit conflict resolution",
            actorId = session.uid,
            actorName = session.actorName,
            timestamp = now,
            notes = "Resolved conflict ID $conflictId",
            revisionId = revId,
            parentRevisionId = updated.parentRevisionId,
            sourceDeviceId = syncManager.deviceId,
            ageAtEvent = updated.ageAtEvent,
            ageRangeStart = updated.ageRangeStart,
            ageRangeEnd = updated.ageRangeEnd
        )

        val resolvedConflict = conflict.copy(
            conflictState = "RESOLVED",
            resolvedAt = now,
            resolvedBy = session.uid
        )

        var auditLog: AuditLogEntity? = null
        withContext(NonCancellable) {
            db.withTransaction {
                surgicalHistoryDao.upsert(updated)
                surgicalHistoryDao.upsertHistory(history)
                surgicalHistoryDao.upsertConflict(resolvedConflict)
                db.pendingPushDao().insert(PendingPushEntity(id = updated.id, collection = "patient_surgical_history", documentId = updated.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                db.pendingPushDao().insert(PendingPushEntity(id = history.id, collection = "patient_surgical_history_history", documentId = history.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                auditLog = AuditLogEntity(
                    id = IdGenerator.audit(),
                    clinicId = clinicId,
                    doctorId = session.uid,
                    doctorName = session.actorName,
                    patientId = updated.patientId,
                    action = AuditActions.PATIENT_SURGICAL_HISTORY_CONFLICT_RESOLVED,
                    entityType = "PatientSurgicalHistory",
                    entityId = id,
                    newValue = "Conflict resolved by ${session.uid}",
                    timestamp = now
                )
                db.auditLogDao().insert(auditLog!!)
                db.pendingPushDao().insert(PendingPushEntity(id = auditLog!!.id, collection = "audit_logs", documentId = auditLog!!.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
            }
            executePostCommitSync(
                patientId = updated.patientId,
                entityPush = { syncManager.pushPatientSurgicalHistory(updated) },
                entityId = updated.id
            )
        }

        return AppResult.Success(updated)
    }
}
