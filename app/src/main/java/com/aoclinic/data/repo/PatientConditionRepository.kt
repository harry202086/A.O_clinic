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
class PatientConditionRepository @Inject constructor(
    private val db: AppDatabase,
    private val conditionDao: PatientConditionDao,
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
        auditLogToPush: AuditLogEntity?,
        entityId: String? = null
    ) {
        try {
            reevaluatePatientRisks?.invoke(patientId)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            Log.e("PatientConditionRepository", "Reevaluate risks failed: ${e.message}", e)
        }
        try {
            entityPush()
            if (entityId != null) {
                db.pendingPushDao().updateStatus(entityId, PendingPushStatus.SYNCED)
            }
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            Log.e("PatientConditionRepository", "Push condition failed: ${e.message}", e)
        }
        if (auditLogToPush != null) {
            try {
                syncManager.pushAuditLog(auditLogToPush)
                db.pendingPushDao().updateStatus(auditLogToPush.id, PendingPushStatus.SYNCED)
            } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
                Log.e("PatientConditionRepository", "Push audit log failed: ${e.message}", e)
            }
        }
    }

    fun getConditionsForPatient(clinicId: String, patientId: String): Flow<List<PatientConditionEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId == clinicId) {
            conditionDao.getConditionsForPatient(clinicId, patientId)
        } else {
            flowOf(emptyList())
        }
    }

    suspend fun getConditionsForPatientOnce(clinicId: String, patientId: String): List<PatientConditionEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId != clinicId) return emptyList()
        return conditionDao.getConditionsForPatientOnce(clinicId, patientId)
    }

    suspend fun createCondition(
        patientId: String,
        conditionName: String,
        clinicalStatus: String = "ACTIVE",
        verificationStatus: String = "UNVERIFIED",
        severity: String = "MODERATE",
        onsetDate: Long = 0L,
        dateSource: String? = null,
        notes: String = "",
        provenanceSource: String = "CLINICIAN_ENTERED",
        catalogKey: String? = null
    ): AppResult<PatientConditionEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }
            if (patientId.isBlank() || conditionName.isBlank()) {
                return AppResult.Error(AppError.ValidationError("Patient ID and condition name are required."))
            }
            val clinicId = session.activeClinicId
            db.patientDao().getByIdOnce(clinicId, patientId)
                ?: return AppResult.Error(AppError.DatabaseError("Patient $patientId not found in clinic $clinicId"))

            val now = clock.now()
            val conditionId = IdGenerator.generate("COND_")
            val revId = IdGenerator.generate("REV_")
            val entity = PatientConditionEntity(
                id = conditionId,
                clinicId = clinicId,
                patientId = patientId,
                conditionName = conditionName.trim(),
                normalizedName = conditionName.trim().lowercase(),
                clinicalStatus = clinicalStatus,
                verificationStatus = verificationStatus,
                severity = severity,
                onsetDate = onsetDate,
                dateSource = dateSource,
                abatementDate = if (clinicalStatus == "RESOLVED") now else null,
                notes = notes.trim(),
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
                syncStatus = "SYNCED",
                catalogKey = catalogKey
            )

            var auditLogToPush: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    conditionDao.upsert(entity)
                    val history = PatientConditionHistoryEntity(
                        id = "COND_HIST_${conditionId}_v1_${revId.take(6)}",
                        conditionId = conditionId,
                        clinicId = clinicId,
                        patientId = patientId,
                        eventType = "CREATED",
                        oldStatus = null,
                        newStatus = clinicalStatus,
                        oldVerificationState = null,
                        newVerificationState = verificationStatus,
                        provenanceSource = provenanceSource,
                        newValue = "Condition: $conditionName, Status: $clinicalStatus, Verification: $verificationStatus, Rev: $revId",
                        actorId = session.uid,
                        actorName = session.actorName,
                        timestamp = now,
                        notes = "Condition record created",
                        revisionId = revId,
                        parentRevisionId = null,
                        sourceDeviceId = syncManager.deviceId
                    )
                    conditionDao.upsertHistory(history)

                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = entity.id,
                            collection = "patient_conditions",
                            documentId = entity.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = history.id,
                            collection = "patient_condition_history",
                            documentId = history.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    val audit = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = patientId,
                        action = AuditActions.PATIENT_CONDITION_CREATED,
                        entityType = "PatientCondition",
                        entityId = conditionId,
                        newValue = "Condition: $conditionName",
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    auditLogToPush = audit
                }
                executePostCommitSync(
                    patientId = patientId,
                    entityPush = { syncManager.pushPatientCondition(entity) },
                    auditLogToPush = auditLogToPush,
                    entityId = entity.id
                )
            }

            AppResult.Success(entity)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            AppResult.Error(AppError.DatabaseError("Create condition failed: ${e.message}", e))
        }
    }

    suspend fun modifyCondition(
        conditionId: String,
        conditionName: String,
        severity: String,
        notes: String,
        onsetDate: Long,
        dateSource: String? = null,
        catalogKey: String? = null,
        clearDateSource: Boolean = false
    ): AppResult<PatientConditionEntity> {
        return transitionCondition(
            conditionId = conditionId,
            eventType = "MODIFIED",
            catalogKey = catalogKey,
            updateBlock = { existing ->
                existing.copy(
                    conditionName = conditionName.trim(),
                    normalizedName = conditionName.trim().lowercase(),
                    clinicalStatus = "ACTIVE",
                    severity = severity,
                    notes = notes.trim(),
                    onsetDate = onsetDate,
                    dateSource = if (clearDateSource) null else (dateSource ?: existing.dateSource)
                )
            },
            notes = "Condition modified"
        )
    }

    suspend fun inactivateCondition(conditionId: String, reason: String, catalogKey: String? = null): AppResult<PatientConditionEntity> {
        return transitionStatus(conditionId, newStatus = "INACTIVE", eventType = "INACTIVATED", notes = "Inactivated: $reason", catalogKey = catalogKey)
    }

    suspend fun resolveCondition(conditionId: String, reason: String, catalogKey: String? = null): AppResult<PatientConditionEntity> {
        return transitionStatus(conditionId, newStatus = "RESOLVED", eventType = "RESOLVED", notes = "Resolved: $reason", setAbatement = true, catalogKey = catalogKey)
    }

    suspend fun reactivateCondition(conditionId: String, catalogKey: String? = null): AppResult<PatientConditionEntity> {
        return transitionStatus(conditionId, newStatus = "ACTIVE", eventType = "REACTIVATED", notes = "Reactivated", clearAbatement = true, catalogKey = catalogKey)
    }

    suspend fun verifyCondition(conditionId: String): AppResult<PatientConditionEntity> {
        return transitionVerification(conditionId, newVerification = "CONFIRMED", eventType = "VERIFIED", notes = "Condition verified")
    }

    suspend fun refuteCondition(conditionId: String, reason: String): AppResult<PatientConditionEntity> {
        return transitionVerification(conditionId, newVerification = "REFUTED", eventType = "REFUTED", notes = "Condition refuted: $reason")
    }

    suspend fun correctCondition(conditionId: String, correctionNotes: String): AppResult<PatientConditionEntity> {
        return transitionCondition(conditionId, eventType = "CORRECTED", updateBlock = { it.copy(notes = correctionNotes) }, notes = "Corrected: $correctionNotes")
    }

    suspend fun enterConditionInError(conditionId: String, reason: String): AppResult<PatientConditionEntity> {
        return transitionVerification(conditionId, newVerification = "ENTERED_IN_ERROR", eventType = "ENTERED_IN_ERROR", notes = "Entered in error: $reason")
    }

    private suspend fun transitionStatus(
        conditionId: String,
        newStatus: String,
        eventType: String,
        notes: String,
        setAbatement: Boolean = false,
        clearAbatement: Boolean = false,
        catalogKey: String? = null
    ): AppResult<PatientConditionEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized) return AppResult.Error(AppError.DatabaseError("Unauthorized"))
        if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("Lacks edit capability"))
        }
        val clinicId = session.activeClinicId
        val existing = conditionDao.getByIdOnce(clinicId, conditionId)
            ?: return AppResult.Error(AppError.DatabaseError("Condition not found"))

        val currentStatus = existing.clinicalStatus
        val valid = when (currentStatus) {
            "ACTIVE" -> newStatus == "INACTIVE" || newStatus == "RESOLVED"
            "INACTIVE" -> newStatus == "ACTIVE"
            "RESOLVED" -> newStatus == "ACTIVE"
            else -> false
        }
        if (!valid && currentStatus != newStatus) {
            return AppResult.Error(AppError.ValidationError("Invalid status transition from $currentStatus to $newStatus"))
        }

        val now = clock.now()
        val revId = IdGenerator.generate("REV_")
        val updated = existing.copy(
            clinicalStatus = newStatus,
            abatementDate = if (setAbatement) now else if (clearAbatement) null else existing.abatementDate,
            catalogKey = catalogKey ?: existing.catalogKey,
            updatedAt = now,
            version = existing.version + 1,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            actorId = session.uid,
            actorName = session.actorName
        )

        val historyId = "COND_HIST_${conditionId}_v${updated.version}_${revId.take(6)}"
        val history = PatientConditionHistoryEntity(
            id = historyId,
            conditionId = conditionId,
            clinicId = clinicId,
            patientId = existing.patientId,
            eventType = eventType,
            oldStatus = currentStatus,
            newStatus = newStatus,
            oldVerificationState = existing.verificationStatus,
            newVerificationState = existing.verificationStatus,
            provenanceSource = existing.provenanceSource,
            oldValue = currentStatus,
            newValue = newStatus,
            actorId = session.uid,
            actorName = session.actorName,
            timestamp = now,
            notes = notes,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            sourceDeviceId = syncManager.deviceId
        )

        var auditLog: AuditLogEntity? = null
        try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val rowsUpdated = conditionDao.updateConditional(
                        id = conditionId,
                        clinicId = clinicId,
                        expectedVersion = existing.version,
                        conditionName = updated.conditionName,
                        normalizedName = updated.normalizedName,
                        clinicalStatus = updated.clinicalStatus,
                        verificationStatus = updated.verificationStatus,
                        severity = updated.severity,
                        onsetDate = updated.onsetDate,
                        dateSource = updated.dateSource,
                        abatementDate = updated.abatementDate,
                        notes = updated.notes,
                        provenanceSource = updated.provenanceSource,
                        updatedAt = updated.updatedAt,
                        newVersion = updated.version,
                        newRevisionId = updated.revisionId,
                        parentRevisionId = updated.parentRevisionId,
                        sourceDeviceId = updated.sourceDeviceId,
                        catalogKey = updated.catalogKey
                    )
                    if (rowsUpdated == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Condition record has been modified concurrently.")
                    }

                    conditionDao.upsertHistory(history)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "patient_conditions",
                            documentId = updated.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = history.id,
                            collection = "patient_condition_history",
                            documentId = history.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    auditLog = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = existing.patientId,
                        action = AuditActions.patientCondition(eventType),
                        entityType = "PatientCondition",
                        entityId = conditionId,
                        newValue = "Status changed to $newStatus",
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog!!)
                }
                executePostCommitSync(
                    patientId = existing.patientId,
                    entityPush = { syncManager.pushPatientCondition(updated) },
                    auditLogToPush = auditLog,
                    entityId = updated.id
                )
            }
            return AppResult.Success(updated)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            return if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Condition state transition failed: ${e.message}", e))
            }
        }
    }

    private suspend fun transitionVerification(
        conditionId: String,
        newVerification: String,
        eventType: String,
        notes: String
    ): AppResult<PatientConditionEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized) return AppResult.Error(AppError.DatabaseError("Unauthorized"))
        if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("Lacks edit capability"))
        }
        val clinicId = session.activeClinicId
        val existing = conditionDao.getByIdOnce(clinicId, conditionId)
            ?: return AppResult.Error(AppError.DatabaseError("Condition not found"))

        val now = clock.now()
        val revId = IdGenerator.generate("REV_")
        val updated = existing.copy(
            verificationStatus = newVerification,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            actorId = session.uid,
            actorName = session.actorName
        )

        val historyId = "COND_HIST_${conditionId}_v${updated.version}_${revId.take(6)}"
        val history = PatientConditionHistoryEntity(
            id = historyId,
            conditionId = conditionId,
            clinicId = clinicId,
            patientId = existing.patientId,
            eventType = eventType,
            oldStatus = existing.clinicalStatus,
            newStatus = existing.clinicalStatus,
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
            sourceDeviceId = syncManager.deviceId
        )

        var auditLog: AuditLogEntity? = null
        try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val rowsUpdated = conditionDao.updateConditional(
                        id = conditionId,
                        clinicId = clinicId,
                        expectedVersion = existing.version,
                        conditionName = updated.conditionName,
                        normalizedName = updated.normalizedName,
                        clinicalStatus = updated.clinicalStatus,
                        verificationStatus = updated.verificationStatus,
                        severity = updated.severity,
                        onsetDate = updated.onsetDate,
                        dateSource = updated.dateSource,
                        abatementDate = updated.abatementDate,
                        notes = updated.notes,
                        provenanceSource = updated.provenanceSource,
                        updatedAt = updated.updatedAt,
                        newVersion = updated.version,
                        newRevisionId = updated.revisionId,
                        parentRevisionId = updated.parentRevisionId,
                        sourceDeviceId = updated.sourceDeviceId,
                        catalogKey = updated.catalogKey
                    )
                    if (rowsUpdated == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Condition record has been modified concurrently.")
                    }

                    conditionDao.upsertHistory(history)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "patient_conditions",
                            documentId = updated.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = history.id,
                            collection = "patient_condition_history",
                            documentId = history.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    auditLog = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = existing.patientId,
                        action = AuditActions.patientCondition(eventType),
                        entityType = "PatientCondition",
                        entityId = conditionId,
                        newValue = "Verification changed to $newVerification",
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog!!)
                }
                executePostCommitSync(
                    patientId = existing.patientId,
                    entityPush = { syncManager.pushPatientCondition(updated) },
                    auditLogToPush = auditLog,
                    entityId = updated.id
                )
            }
            return AppResult.Success(updated)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            return if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Condition verification failed: ${e.message}", e))
            }
        }
    }

    private suspend fun transitionCondition(
        conditionId: String,
        eventType: String,
        updateBlock: (PatientConditionEntity) -> PatientConditionEntity,
        notes: String,
        catalogKey: String? = null
    ): AppResult<PatientConditionEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized) return AppResult.Error(AppError.DatabaseError("Unauthorized"))
        if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("Lacks edit capability"))
        }
        val clinicId = session.activeClinicId
        val existing = conditionDao.getByIdOnce(clinicId, conditionId)
            ?: return AppResult.Error(AppError.DatabaseError("Condition not found"))

        val now = clock.now()
        val revId = IdGenerator.generate("REV_")
        val modified = updateBlock(existing)
        val updated = modified.copy(
            catalogKey = catalogKey ?: existing.catalogKey,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            actorId = session.uid,
            actorName = session.actorName
        )

        val historyId = "COND_HIST_${conditionId}_v${updated.version}_${revId.take(6)}"
        val history = PatientConditionHistoryEntity(
            id = historyId,
            conditionId = conditionId,
            clinicId = clinicId,
            patientId = existing.patientId,
            eventType = eventType,
            oldStatus = existing.clinicalStatus,
            newStatus = updated.clinicalStatus,
            oldVerificationState = existing.verificationStatus,
            newVerificationState = updated.verificationStatus,
            provenanceSource = existing.provenanceSource,
            oldValue = existing.conditionName,
            newValue = updated.conditionName,
            actorId = session.uid,
            actorName = session.actorName,
            timestamp = now,
            notes = notes,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            sourceDeviceId = syncManager.deviceId
        )

        var auditLog: AuditLogEntity? = null
        try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val rowsUpdated = conditionDao.updateConditional(
                        id = conditionId,
                        clinicId = clinicId,
                        expectedVersion = existing.version,
                        conditionName = updated.conditionName,
                        normalizedName = updated.normalizedName,
                        clinicalStatus = updated.clinicalStatus,
                        verificationStatus = updated.verificationStatus,
                        severity = updated.severity,
                        onsetDate = updated.onsetDate,
                        dateSource = updated.dateSource,
                        abatementDate = updated.abatementDate,
                        notes = updated.notes,
                        provenanceSource = updated.provenanceSource,
                        updatedAt = updated.updatedAt,
                        newVersion = updated.version,
                        newRevisionId = updated.revisionId,
                        parentRevisionId = updated.parentRevisionId,
                        sourceDeviceId = updated.sourceDeviceId,
                        catalogKey = updated.catalogKey
                    )
                    if (rowsUpdated == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Condition record has been modified concurrently.")
                    }

                    conditionDao.upsertHistory(history)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "patient_conditions",
                            documentId = updated.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = history.id,
                            collection = "patient_condition_history",
                            documentId = history.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    auditLog = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = existing.patientId,
                        action = AuditActions.patientCondition(eventType),
                        entityType = "PatientCondition",
                        entityId = conditionId,
                        newValue = notes,
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog!!)
                }
                executePostCommitSync(
                    patientId = existing.patientId,
                    entityPush = { syncManager.pushPatientCondition(updated) },
                    auditLogToPush = auditLog,
                    entityId = updated.id
                )
            }
            return AppResult.Success(updated)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            return if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Condition modification failed: ${e.message}", e))
            }
        }
    }

    suspend fun resolveConflict(
        clinicId: String,
        conditionId: String,
        conflictId: String,
        winningEntity: PatientConditionEntity
    ): AppResult<PatientConditionEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId != clinicId) {
            return AppResult.Error(AppError.DatabaseError("Unauthorized"))
        }
        if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("Lacks edit capability"))
        }

        val conflict = conditionDao.getConflictByIdOnce(clinicId, conflictId)
            ?: return AppResult.Error(AppError.DatabaseError("Conflict not found"))
        if (conflict.conflictState != "PENDING") {
            return AppResult.Error(AppError.ValidationError("Conflict is not pending"))
        }
        val existing = conditionDao.getByIdOnce(clinicId, conditionId)
            ?: return AppResult.Error(AppError.DatabaseError("Condition not found"))

        val now = clock.now()
        val revId = IdGenerator.generate("REV_")
        val updated = winningEntity.copy(
            clinicId = clinicId,
            id = conditionId,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            actorId = session.uid,
            actorName = session.actorName
        )

        val historyId = "COND_HIST_${conditionId}_v${updated.version}_${revId.take(6)}"
        val history = PatientConditionHistoryEntity(
            id = historyId,
            conditionId = conditionId,
            clinicId = clinicId,
            patientId = updated.patientId,
            eventType = "CONFLICT_RESOLVED",
            oldStatus = updated.clinicalStatus,
            newStatus = updated.clinicalStatus,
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
            parentRevisionId = existing.revisionId,
            sourceDeviceId = syncManager.deviceId
        )

        val resolvedConflict = conflict.copy(
            conflictState = "RESOLVED",
            resolvedAt = now,
            resolvedBy = session.uid
        )

        val auditLog = AuditLogEntity(
            id = IdGenerator.audit(),
            clinicId = clinicId,
            doctorId = session.uid,
            doctorName = session.actorName,
            patientId = updated.patientId,
            action = AuditActions.PATIENT_CONDITION_CONFLICT_RESOLVED,
            entityType = "PatientCondition",
            entityId = conditionId,
            newValue = "Conflict resolved by ${session.uid}",
            timestamp = now
        )

        try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val rowsUpdated = conditionDao.updateConditional(
                        id = conditionId,
                        clinicId = clinicId,
                        expectedVersion = existing.version,
                        conditionName = updated.conditionName,
                        normalizedName = updated.normalizedName,
                        clinicalStatus = updated.clinicalStatus,
                        verificationStatus = updated.verificationStatus,
                        severity = updated.severity,
                        onsetDate = updated.onsetDate,
                        dateSource = updated.dateSource,
                        abatementDate = updated.abatementDate,
                        notes = updated.notes,
                        provenanceSource = updated.provenanceSource,
                        updatedAt = updated.updatedAt,
                        newVersion = updated.version,
                        newRevisionId = updated.revisionId,
                        parentRevisionId = updated.parentRevisionId,
                        sourceDeviceId = updated.sourceDeviceId,
                        catalogKey = updated.catalogKey
                    )
                    if (rowsUpdated == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Condition record has been modified concurrently.")
                    }

                    conditionDao.upsertHistory(history)
                    conditionDao.upsertConflict(resolvedConflict)
                    db.pendingPushDao().insert(PendingPushEntity(id = updated.id, collection = "patient_conditions", documentId = updated.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                    db.pendingPushDao().insert(PendingPushEntity(id = history.id, collection = "patient_condition_history", documentId = history.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                    db.auditLogDao().insert(auditLog)
                }
                executePostCommitSync(
                    patientId = updated.patientId,
                    entityPush = { syncManager.pushPatientCondition(updated) },
                    auditLogToPush = auditLog,
                    entityId = updated.id
                )
            }
            return AppResult.Success(updated)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            return if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Resolve condition conflict failed: ${e.message}", e))
            }
        }
    }
}
