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
class PatientAllergyRepository @Inject constructor(
    private val db: AppDatabase,
    private val allergyDao: PatientAllergyDao,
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
            Log.e("PatientAllergyRepository", "Reevaluate risks failed: ${e.message}", e)
        }
        try {
            entityPush()
            if (entityId != null) {
                db.pendingPushDao().updateStatus(entityId, PendingPushStatus.SYNCED)
            }
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            Log.e("PatientAllergyRepository", "Push allergy failed: ${e.message}", e)
        }
        if (auditLogToPush != null) {
            try {
                syncManager.pushAuditLog(auditLogToPush)
                db.pendingPushDao().updateStatus(auditLogToPush.id, PendingPushStatus.SYNCED)
            } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
                Log.e("PatientAllergyRepository", "Push audit log failed: ${e.message}", e)
            }
        }
    }

    fun getAllergiesForPatient(clinicId: String, patientId: String): Flow<List<PatientAllergyEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId == clinicId) {
            allergyDao.getAllergiesForPatient(clinicId, patientId)
        } else {
            flowOf(emptyList())
        }
    }

    suspend fun getAllergiesForPatientOnce(clinicId: String, patientId: String): List<PatientAllergyEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId != clinicId) return emptyList()
        return allergyDao.getAllergiesForPatientOnce(clinicId, patientId)
    }

    suspend fun createAllergy(
        patientId: String,
        allergen: String,
        allergyType: String = "DRUG",
        reactionDescription: String = "",
        severity: String = "MODERATE",
        onsetDate: Long = 0L,
        provenanceSource: String = "CLINICIAN_ENTERED",
        catalogKey: String? = null
    ): AppResult<PatientAllergyEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }
            if (patientId.isBlank() || allergen.isBlank()) {
                return AppResult.Error(AppError.ValidationError("Patient ID and allergen substance are required."))
            }
            val clinicId = session.activeClinicId
            db.patientDao().getByIdOnce(clinicId, patientId)
                ?: return AppResult.Error(AppError.DatabaseError("Patient $patientId not found in clinic $clinicId"))

            val now = clock.now()
            val allergyId = IdGenerator.generate("ALG_")
            val revId = IdGenerator.generate("REV_")
            val entity = PatientAllergyEntity(
                id = allergyId,
                clinicId = clinicId,
                patientId = patientId,
                allergen = allergen.trim(),
                allergyType = allergyType,
                reactionDescription = reactionDescription.trim(),
                severity = severity,
                onsetDate = onsetDate,
                verificationState = "UNVERIFIED",
                lifecycleState = "ACTIVE",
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
                    allergyDao.upsert(entity)
                    val history = PatientAllergyHistoryEntity(
                        id = "ALG_HIST_${allergyId}_v1_${revId.take(6)}",
                        allergyId = allergyId,
                        clinicId = clinicId,
                        patientId = patientId,
                        eventType = "CREATED",
                        newValue = "Allergen: $allergen, State: UNVERIFIED, Rev: $revId",
                        actorId = session.uid,
                        actorName = session.actorName,
                        timestamp = now,
                        notes = "Allergy record created"
                    )
                    allergyDao.upsertHistory(history)

                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = entity.id,
                            collection = "patient_allergies",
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
                            collection = "patient_allergy_history",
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
                        action = AuditActions.PATIENT_ALLERGY_CREATED,
                        entityType = "PatientAllergy",
                        entityId = allergyId,
                        newValue = "Allergen: $allergen",
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    auditLogToPush = audit
                }
                executePostCommitSync(
                    patientId = patientId,
                    entityPush = { syncManager.pushPatientAllergy(entity) },
                    auditLogToPush = auditLogToPush,
                    entityId = entity.id
                )
            }

            AppResult.Success(entity)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            AppResult.Error(AppError.DatabaseError("Create allergy failed: ${e.message}", e))
        }
    }

    suspend fun updateAllergyDetails(
        allergyId: String,
        allergen: String,
        allergyType: String,
        severity: String,
        reactionDescription: String,
        onsetDate: Long
    ): AppResult<PatientAllergyEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }
            if (allergen.isBlank()) {
                return AppResult.Error(AppError.ValidationError("Allergen substance is required."))
            }

            val clinicId = session.activeClinicId
            val existing = allergyDao.getByIdOnce(clinicId, allergyId)
                ?: return AppResult.Error(AppError.DatabaseError("Allergy $allergyId not found in clinic $clinicId"))

            val now = clock.now()
            val newRevId = IdGenerator.generate("REV_")
            val newVersion = existing.version + 1
            val updated = existing.copy(
                allergen = allergen.trim(),
                allergyType = allergyType,
                severity = severity,
                reactionDescription = reactionDescription.trim(),
                onsetDate = onsetDate,
                lifecycleState = "ACTIVE",
                updatedAt = now,
                version = newVersion,
                revisionId = newRevId,
                parentRevisionId = existing.revisionId,
                sourceDeviceId = syncManager.deviceId
            )

            var auditLogToPush: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    val updatedRows = allergyDao.updateConditional(
                        id = allergyId,
                        clinicId = clinicId,
                        expectedVersion = existing.version,
                        allergen = updated.allergen,
                        allergyType = updated.allergyType,
                        reactionDescription = updated.reactionDescription,
                        severity = updated.severity,
                        onsetDate = updated.onsetDate,
                        verificationState = updated.verificationState,
                        lifecycleState = updated.lifecycleState,
                        updatedAt = updated.updatedAt,
                        newVersion = newVersion,
                        newRevisionId = newRevId,
                        parentRevisionId = existing.revisionId,
                        sourceDeviceId = updated.sourceDeviceId,
                        catalogKey = updated.catalogKey
                    )
                    if (updatedRows == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Allergy record has been modified concurrently.")
                    }

                    val history = PatientAllergyHistoryEntity(
                        id = "ALG_HIST_${allergyId}_v${updated.version}_${newRevId.take(6)}",
                        allergyId = allergyId,
                        clinicId = clinicId,
                        patientId = existing.patientId,
                        eventType = "MODIFIED",
                        oldValue = "Allergen: ${existing.allergen}, Type: ${existing.allergyType}, Severity: ${existing.severity}, Rev: ${existing.revisionId}",
                        newValue = "Allergen: $allergen, Type: $allergyType, Severity: $severity, Rev: $newRevId",
                        actorId = session.uid,
                        actorName = session.actorName,
                        timestamp = now,
                        notes = "Allergy details updated"
                    )
                    allergyDao.upsertHistory(history)

                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "patient_allergies",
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
                            collection = "patient_allergy_history",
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
                        patientId = existing.patientId,
                        action = AuditActions.PATIENT_ALLERGY_MODIFIED,
                        entityType = "PatientAllergy",
                        entityId = allergyId,
                        oldValue = existing.allergen,
                        newValue = allergen,
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    auditLogToPush = audit
                }
                executePostCommitSync(
                    patientId = existing.patientId,
                    entityPush = { syncManager.pushPatientAllergy(updated) },
                    auditLogToPush = auditLogToPush,
                    entityId = updated.id
                )
            }

            AppResult.Success(updated)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Update allergy details failed: ${e.message}", e))
            }
        }
    }

    suspend fun verifyAllergy(allergyId: String): AppResult<PatientAllergyEntity> {
        return transitionAllergyState(allergyId, newVerificationState = "CONFIRMED", eventType = "VERIFIED", notes = "Allergy clinically verified")
    }

    suspend fun refuteAllergy(allergyId: String, reason: String): AppResult<PatientAllergyEntity> {
        return transitionAllergyState(allergyId, newVerificationState = "REFUTED", newLifecycleState = "REFUTED", eventType = "REFUTED", notes = "Allergy refuted: $reason")
    }

    suspend fun deactivateAllergy(allergyId: String, reason: String, catalogKey: String? = null): AppResult<PatientAllergyEntity> {
        return transitionAllergyState(allergyId, newLifecycleState = "INACTIVE", eventType = "DEACTIVATED", notes = "Allergy deactivated: $reason", catalogKey = catalogKey)
    }

    suspend fun reactivateAllergy(allergyId: String, catalogKey: String? = null): AppResult<PatientAllergyEntity> {
        return transitionAllergyState(allergyId, newLifecycleState = "ACTIVE", eventType = "REACTIVATED", notes = "Allergy reactivated", catalogKey = catalogKey)
    }

    suspend fun resolveConflict(allergyId: String, conflictId: String, chosenAllergen: String, chosenReaction: String): AppResult<PatientAllergyEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }

            val clinicId = session.activeClinicId
            val existing = allergyDao.getByIdOnce(clinicId, allergyId)
                ?: return AppResult.Error(AppError.DatabaseError("Allergy $allergyId not found"))
            val conflict = allergyDao.getConflictByIdOnce(clinicId, conflictId)
                ?: return AppResult.Error(AppError.DatabaseError("Conflict $conflictId not found"))

            val now = clock.now()
            val newRevId = IdGenerator.generate("REV_")
            val newVersion = existing.version + 1
            val updated = existing.copy(
                allergen = chosenAllergen,
                reactionDescription = chosenReaction,
                updatedAt = now,
                version = newVersion,
                revisionId = newRevId,
                parentRevisionId = existing.revisionId,
                sourceDeviceId = syncManager.deviceId
            )

            val resolvedConflict = conflict.copy(
                conflictState = "RESOLVED",
                resolvedAt = now,
                resolvedBy = session.uid
            )

            var auditLogToPush: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    val updatedRows = allergyDao.updateConditional(
                        id = allergyId,
                        clinicId = clinicId,
                        expectedVersion = existing.version,
                        allergen = updated.allergen,
                        allergyType = updated.allergyType,
                        reactionDescription = updated.reactionDescription,
                        severity = updated.severity,
                        onsetDate = updated.onsetDate,
                        verificationState = updated.verificationState,
                        lifecycleState = updated.lifecycleState,
                        updatedAt = updated.updatedAt,
                        newVersion = newVersion,
                        newRevisionId = newRevId,
                        parentRevisionId = existing.revisionId,
                        sourceDeviceId = updated.sourceDeviceId,
                        catalogKey = updated.catalogKey
                    )
                    if (updatedRows == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Allergy record has been modified concurrently.")
                    }

                    val history = PatientAllergyHistoryEntity(
                        id = "ALG_HIST_${allergyId}_v${updated.version}_${newRevId.take(6)}",
                        allergyId = allergyId,
                        clinicId = clinicId,
                        patientId = existing.patientId,
                        eventType = "CONFLICT_RESOLVED",
                        oldValue = "Allergen: ${existing.allergen}",
                        newValue = "Allergen: $chosenAllergen, Rev: $newRevId (Conflict resolved ID $conflictId)",
                        actorId = session.uid,
                        actorName = session.actorName,
                        timestamp = now,
                        notes = "Resolved conflict ID $conflictId"
                    )
                    allergyDao.upsertHistory(history)
                    allergyDao.upsertConflict(resolvedConflict)

                    db.pendingPushDao().insert(PendingPushEntity(id = updated.id, collection = "patient_allergies", documentId = updated.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                    db.pendingPushDao().insert(PendingPushEntity(id = history.id, collection = "patient_allergy_history", documentId = history.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))

                    val audit = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = existing.patientId,
                        action = AuditActions.PATIENT_ALLERGY_CONFLICT_RESOLVED,
                        entityType = "PatientAllergy",
                        entityId = allergyId,
                        newValue = "Allergen: $chosenAllergen (Conflict resolved)",
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    auditLogToPush = audit
                }
                executePostCommitSync(
                    patientId = existing.patientId,
                    entityPush = { syncManager.pushPatientAllergy(updated) },
                    auditLogToPush = auditLogToPush,
                    entityId = updated.id
                )
            }

            AppResult.Success(updated)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Resolve conflict failed: ${e.message}", e))
            }
        }
    }

    private suspend fun transitionAllergyState(
        allergyId: String,
        newVerificationState: String? = null,
        newLifecycleState: String? = null,
        eventType: String,
        notes: String,
        catalogKey: String? = null
    ): AppResult<PatientAllergyEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }

            val clinicId = session.activeClinicId
            val existing = allergyDao.getByIdOnce(clinicId, allergyId)
                ?: return AppResult.Error(AppError.DatabaseError("Allergy $allergyId not found in clinic $clinicId"))

            val now = clock.now()
            val newRevId = IdGenerator.generate("REV_")
            val newVersion = existing.version + 1
            val updated = existing.copy(
                verificationState = newVerificationState ?: existing.verificationState,
                lifecycleState = newLifecycleState ?: existing.lifecycleState,
                catalogKey = catalogKey ?: existing.catalogKey,
                updatedAt = now,
                version = newVersion,
                revisionId = newRevId,
                parentRevisionId = existing.revisionId,
                sourceDeviceId = syncManager.deviceId
            )

            var auditLogToPush: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    val updatedRows = allergyDao.updateConditional(
                        id = allergyId,
                        clinicId = clinicId,
                        expectedVersion = existing.version,
                        allergen = updated.allergen,
                        allergyType = updated.allergyType,
                        reactionDescription = updated.reactionDescription,
                        severity = updated.severity,
                        onsetDate = updated.onsetDate,
                        verificationState = updated.verificationState,
                        lifecycleState = updated.lifecycleState,
                        updatedAt = updated.updatedAt,
                        newVersion = newVersion,
                        newRevisionId = newRevId,
                        parentRevisionId = existing.revisionId,
                        sourceDeviceId = updated.sourceDeviceId,
                        catalogKey = updated.catalogKey
                    )
                    if (updatedRows == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Allergy record has been modified concurrently.")
                    }

                    val history = PatientAllergyHistoryEntity(
                        id = "ALG_HIST_${allergyId}_v${updated.version}_${newRevId.take(6)}",
                        allergyId = allergyId,
                        clinicId = clinicId,
                        patientId = existing.patientId,
                        eventType = eventType,
                        oldValue = "State: ${existing.verificationState}/${existing.lifecycleState}, Rev: ${existing.revisionId}",
                        newValue = "State: ${updated.verificationState}/${updated.lifecycleState}, Rev: $newRevId",
                        actorId = session.uid,
                        actorName = session.actorName,
                        timestamp = now,
                        notes = notes
                    )
                    allergyDao.upsertHistory(history)

                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "patient_allergies",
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
                            collection = "patient_allergy_history",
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
                        patientId = existing.patientId,
                        action = AuditActions.patientAllergy(eventType),
                        entityType = "PatientAllergy",
                        entityId = allergyId,
                        oldValue = existing.verificationState,
                        newValue = updated.verificationState,
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    auditLogToPush = audit
                }
                executePostCommitSync(
                    patientId = existing.patientId,
                    entityPush = { syncManager.pushPatientAllergy(updated) },
                    auditLogToPush = auditLogToPush,
                    entityId = updated.id
                )
            }

            AppResult.Success(updated)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Allergy state transition failed: ${e.message}", e))
            }
        }
    }
}
