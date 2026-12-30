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
class PatientMedicationRepository @Inject constructor(
    private val db: AppDatabase,
    private val medicationDao: PatientMedicationDao,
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
            Log.e("PatientMedicationRepository", "Reevaluate risks failed: ${e.message}", e)
        }
        try {
            entityPush()
            if (entityId != null) {
                db.pendingPushDao().updateStatus(entityId, PendingPushStatus.SYNCED)
            }
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            Log.e("PatientMedicationRepository", "Push medication failed: ${e.message}", e)
        }
        if (auditLogToPush != null) {
            try {
                syncManager.pushAuditLog(auditLogToPush)
                db.pendingPushDao().updateStatus(auditLogToPush.id, PendingPushStatus.SYNCED)
            } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
                Log.e("PatientMedicationRepository", "Push audit log failed: ${e.message}", e)
            }
        }
    }

    fun getMedicationsForPatient(clinicId: String, patientId: String): Flow<List<PatientMedicationEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId == clinicId) {
            medicationDao.getMedicationsForPatient(clinicId, patientId)
        } else {
            flowOf(emptyList())
        }
    }

    suspend fun getMedicationsForPatientOnce(clinicId: String, patientId: String): List<PatientMedicationEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId != clinicId) return emptyList()
        return medicationDao.getMedicationsForPatientOnce(clinicId, patientId)
    }

    suspend fun createMedication(
        patientId: String,
        medicationName: String,
        dose: String = "",
        unit: String = "",
        route: String = "",
        frequency: String = "",
        indication: String = "",
        startDate: Long = 0L,
        stopDate: Long? = null,
        status: String = "ACTIVE",
        notes: String = "",
        provenanceSource: String = "CLINICIAN_ENTERED",
        catalogKey: String? = null
    ): AppResult<PatientMedicationEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }
            if (patientId.isBlank() || medicationName.isBlank()) {
                return AppResult.Error(AppError.ValidationError("Patient ID and medication name are required."))
            }
            val clinicId = session.activeClinicId
            db.patientDao().getByIdOnce(clinicId, patientId)
                ?: return AppResult.Error(AppError.DatabaseError("Patient $patientId not found in clinic $clinicId"))

            val now = clock.now()
            val medicationId = IdGenerator.generate("MED_")
            val revId = IdGenerator.generate("REV_")
            val entity = PatientMedicationEntity(
                id = medicationId,
                clinicId = clinicId,
                patientId = patientId,
                medicationName = medicationName.trim(),
                dose = dose.trim(),
                unit = unit.trim(),
                route = route.trim(),
                frequency = frequency.trim(),
                indication = indication.trim(),
                startDate = startDate,
                stopDate = stopDate,
                status = status,
                verificationState = "UNVERIFIED",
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
                    medicationDao.upsert(entity)
                    val history = PatientMedicationHistoryEntity(
                        id = "MED_HIST_${medicationId}_v1_${revId.take(6)}",
                        medicationId = medicationId,
                        clinicId = clinicId,
                        patientId = patientId,
                        eventType = "CREATED",
                        oldStatus = null,
                        newStatus = "ACTIVE",
                        oldVerificationState = null,
                        newVerificationState = "UNVERIFIED",
                        provenanceSource = provenanceSource,
                        newValue = "Medication: $medicationName, Status: ACTIVE, Verification: UNVERIFIED, Rev: $revId",
                        actorId = session.uid,
                        actorName = session.actorName,
                        timestamp = now,
                        notes = "Medication record created",
                        revisionId = revId,
                        parentRevisionId = null,
                        sourceDeviceId = syncManager.deviceId
                    )
                    medicationDao.upsertHistory(history)

                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = entity.id,
                            collection = "patient_medications",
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
                            collection = "patient_medication_history",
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
                        action = AuditActions.PATIENT_MEDICATION_CREATED,
                        entityType = "PatientMedication",
                        entityId = medicationId,
                        newValue = "Medication: $medicationName",
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    auditLogToPush = audit
                }
                executePostCommitSync(
                    patientId = patientId,
                    entityPush = { syncManager.pushPatientMedication(entity) },
                    auditLogToPush = auditLogToPush,
                    entityId = entity.id
                )
            }

            AppResult.Success(entity)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            AppResult.Error(AppError.DatabaseError("Create medication failed: ${e.message}", e))
        }
    }

    suspend fun updateMedicationDetails(
        medicationId: String,
        medicationName: String,
        dose: String,
        unit: String,
        route: String,
        frequency: String,
        indication: String,
        startDate: Long,
        stopDate: Long?,
        status: String,
        notes: String
    ): AppResult<PatientMedicationEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }
            if (medicationName.isBlank()) {
                return AppResult.Error(AppError.ValidationError("Medication name is required."))
            }

            val clinicId = session.activeClinicId
            val existing = medicationDao.getByIdOnce(clinicId, medicationId)
                ?: return AppResult.Error(AppError.DatabaseError("Medication $medicationId not found in clinic $clinicId"))

            if (status != existing.status && !isValidTransition(existing.status, status)) {
                return AppResult.Error(AppError.ValidationError("INVALID_LIFECYCLE_TRANSITION: Cannot transition medication from ${existing.status} to $status"))
            }

            val now = clock.now()
            val statusChanged = status != existing.status
            val resolvedStopDate = if (statusChanged) {
                if (status == "STOPPED" || status == "COMPLETED") now else null
            } else {
                stopDate
            }
            val eventType = if (statusChanged) {
                when (status) {
                    "STOPPED" -> "STOPPED"
                    "ON_HOLD" -> "ON_HOLD"
                    "COMPLETED" -> "COMPLETED"
                    "ACTIVE" -> "RESUMED"
                    else -> "MODIFIED"
                }
            } else {
                "MODIFIED"
            }

            val historyNotes = if (statusChanged) {
                when (status) {
                    "STOPPED" -> "Medication stopped"
                    "ON_HOLD" -> "Medication put on hold"
                    "COMPLETED" -> "Medication course completed"
                    "ACTIVE" -> "Medication resumed"
                    else -> "Medication details updated"
                }
            } else {
                "Medication details updated"
            }

            val auditNewValue = if (statusChanged) {
                "Status changed to $status"
            } else {
                "Medication details updated: $medicationName"
            }

            val newRevId = IdGenerator.generate("REV_")
            val newVersion = existing.version + 1
            val updated = existing.copy(
                medicationName = medicationName.trim(),
                dose = dose.trim(),
                unit = unit.trim(),
                route = route.trim(),
                frequency = frequency.trim(),
                indication = indication.trim(),
                startDate = startDate,
                stopDate = resolvedStopDate,
                status = status,
                notes = notes.trim(),
                updatedAt = now,
                version = newVersion,
                revisionId = newRevId,
                parentRevisionId = existing.revisionId,
                sourceDeviceId = syncManager.deviceId
            )

            val historyId = "MED_HIST_${medicationId}_v${updated.version}_${newRevId.take(6)}"
            val history = PatientMedicationHistoryEntity(
                id = historyId,
                medicationId = medicationId,
                clinicId = clinicId,
                patientId = existing.patientId,
                eventType = eventType,
                oldStatus = existing.status,
                newStatus = status,
                oldVerificationState = existing.verificationState,
                newVerificationState = existing.verificationState,
                provenanceSource = existing.provenanceSource,
                oldValue = if (statusChanged) existing.status else existing.medicationName,
                newValue = if (statusChanged) status else updated.medicationName,
                actorId = session.uid,
                actorName = session.actorName,
                timestamp = now,
                notes = historyNotes,
                revisionId = newRevId,
                parentRevisionId = existing.revisionId,
                sourceDeviceId = syncManager.deviceId
            )

            var auditLog: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    val rowsUpdated = medicationDao.updateConditional(
                        id = medicationId,
                        clinicId = clinicId,
                        expectedVersion = existing.version,
                        medicationName = updated.medicationName,
                        dose = updated.dose,
                        unit = updated.unit,
                        route = updated.route,
                        frequency = updated.frequency,
                        indication = updated.indication,
                        startDate = updated.startDate,
                        stopDate = updated.stopDate,
                        status = updated.status,
                        verificationState = updated.verificationState,
                        notes = updated.notes,
                        provenanceSource = updated.provenanceSource,
                        updatedAt = updated.updatedAt,
                        newVersion = newVersion,
                        newRevisionId = newRevId,
                        parentRevisionId = existing.revisionId,
                        sourceDeviceId = updated.sourceDeviceId,
                        catalogKey = updated.catalogKey
                    )
                    if (rowsUpdated == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Medication record has been modified concurrently.")
                    }

                    medicationDao.upsertHistory(history)
                    db.pendingPushDao().insert(PendingPushEntity(id = updated.id, collection = "patient_medications", documentId = updated.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                    db.pendingPushDao().insert(PendingPushEntity(id = history.id, collection = "patient_medication_history", documentId = history.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))

                    val eventTypeLocal = eventType
                    auditLog = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = existing.patientId,
                        action = AuditActions.patientMedication(eventTypeLocal),
                        entityType = "PatientMedication",
                        entityId = medicationId,
                        newValue = auditNewValue,
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog!!)
                }
                executePostCommitSync(
                    patientId = existing.patientId,
                    entityPush = { syncManager.pushPatientMedication(updated) },
                    auditLogToPush = auditLog,
                    entityId = updated.id
                )
            }

            AppResult.Success(updated)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            AppResult.Error(AppError.DatabaseError("Update medication failed: ${e.message}", e))
        }
    }

    suspend fun verifyMedication(medicationId: String): AppResult<PatientMedicationEntity> {
        return transitionMedicationVerification(medicationId, newVerificationState = "VERIFIED", eventType = "VERIFIED", notes = "Medication clinically verified")
    }

    suspend fun refuteMedication(medicationId: String, reason: String): AppResult<PatientMedicationEntity> {
        return transitionMedicationVerification(medicationId, newVerificationState = "REFUTED", eventType = "REFUTED", notes = "Medication refuted: $reason")
    }

    suspend fun stopMedication(medicationId: String, reason: String, catalogKey: String? = null): AppResult<PatientMedicationEntity> {
        return transitionMedicationStatus(medicationId, newStatus = "STOPPED", eventType = "STOPPED", notes = "Medication stopped: $reason", catalogKey = catalogKey)
    }

    suspend fun holdMedication(medicationId: String, reason: String, catalogKey: String? = null): AppResult<PatientMedicationEntity> {
        return transitionMedicationStatus(medicationId, newStatus = "ON_HOLD", eventType = "ON_HOLD", notes = "Medication put on hold: $reason", catalogKey = catalogKey)
    }

    suspend fun completeMedication(medicationId: String, catalogKey: String? = null): AppResult<PatientMedicationEntity> {
        return transitionMedicationStatus(medicationId, newStatus = "COMPLETED", eventType = "COMPLETED", notes = "Medication course completed", catalogKey = catalogKey)
    }

    suspend fun resumeMedication(medicationId: String, catalogKey: String? = null): AppResult<PatientMedicationEntity> {
        return transitionMedicationStatus(medicationId, newStatus = "ACTIVE", eventType = "RESUMED", notes = "Medication resumed", catalogKey = catalogKey)
    }

    suspend fun resolveConflict(medicationId: String, conflictId: String, chosenName: String, chosenStatus: String): AppResult<PatientMedicationEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }

            val clinicId = session.activeClinicId
            val existing = medicationDao.getByIdOnce(clinicId, medicationId)
                ?: return AppResult.Error(AppError.DatabaseError("Medication $medicationId not found"))
            val conflict = medicationDao.getConflictByIdOnce(clinicId, conflictId)
                ?: return AppResult.Error(AppError.DatabaseError("Conflict $conflictId not found"))

            val now = clock.now()
            val newRevId = IdGenerator.generate("REV_")
            val newVersion = existing.version + 1
            val updated = existing.copy(
                medicationName = chosenName,
                status = chosenStatus,
                stopDate = if (chosenStatus == "STOPPED" || chosenStatus == "COMPLETED") now else null,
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
                    val rowsUpdated = medicationDao.updateConditional(
                        id = medicationId,
                        clinicId = clinicId,
                        expectedVersion = existing.version,
                        medicationName = updated.medicationName,
                        dose = updated.dose,
                        unit = updated.unit,
                        route = updated.route,
                        frequency = updated.frequency,
                        indication = updated.indication,
                        startDate = updated.startDate,
                        stopDate = updated.stopDate,
                        status = updated.status,
                        verificationState = updated.verificationState,
                        notes = updated.notes,
                        provenanceSource = updated.provenanceSource,
                        updatedAt = updated.updatedAt,
                        newVersion = newVersion,
                        newRevisionId = newRevId,
                        parentRevisionId = existing.revisionId,
                        sourceDeviceId = updated.sourceDeviceId,
                        catalogKey = updated.catalogKey
                    )
                    if (rowsUpdated == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Medication record has been modified concurrently.")
                    }

                    medicationDao.upsertHistory(
                        PatientMedicationHistoryEntity(
                            id = "MED_HIST_${medicationId}_v${newVersion}_${newRevId.take(6)}",
                            medicationId = medicationId,
                            clinicId = clinicId,
                            patientId = existing.patientId,
                            eventType = "CONFLICT_RESOLVED",
                            oldStatus = existing.status,
                            newStatus = updated.status,
                            oldVerificationState = existing.verificationState,
                            newVerificationState = updated.verificationState,
                            provenanceSource = existing.provenanceSource,
                            oldValue = existing.medicationName,
                            newValue = updated.medicationName,
                            actorId = session.uid,
                            actorName = session.actorName,
                            timestamp = now,
                            notes = "Resolved conflict ID $conflictId",
                            revisionId = newRevId,
                            parentRevisionId = existing.revisionId,
                            sourceDeviceId = syncManager.deviceId
                        )
                    )
                    medicationDao.upsertConflict(resolvedConflict)

                    db.pendingPushDao().insert(PendingPushEntity(id = updated.id, collection = "patient_medications", documentId = updated.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                    db.pendingPushDao().insert(PendingPushEntity(id = "MED_HIST_${medicationId}_v${newVersion}_${newRevId.take(6)}", collection = "patient_medication_history", documentId = "MED_HIST_${medicationId}_v${newVersion}_${newRevId.take(6)}", clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))

                    val audit = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = existing.patientId,
                        action = AuditActions.PATIENT_MEDICATION_CONFLICT_RESOLVED,
                        entityType = "PatientMedication",
                        entityId = medicationId,
                        newValue = "Conflict resolved",
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    auditLogToPush = audit
                }
                executePostCommitSync(
                    patientId = existing.patientId,
                    entityPush = { syncManager.pushPatientMedication(updated) },
                    auditLogToPush = auditLogToPush,
                    entityId = updated.id
                )
            }

            AppResult.Success(updated)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Conflict resolution failed: ${e.message}", e))
            }
        }
    }

    private suspend fun transitionMedicationStatus(
        medicationId: String,
        newStatus: String,
        eventType: String,
        notes: String,
        catalogKey: String? = null
    ): AppResult<PatientMedicationEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }

            val clinicId = session.activeClinicId
            val existing = medicationDao.getByIdOnce(clinicId, medicationId)
                ?: return AppResult.Error(AppError.DatabaseError("Medication $medicationId not found in clinic $clinicId"))

            if (!isValidTransition(existing.status, newStatus)) {
                return AppResult.Error(AppError.ValidationError("INVALID_LIFECYCLE_TRANSITION: Cannot transition medication from ${existing.status} to $newStatus"))
            }

            val now = clock.now()
            val newRevId = IdGenerator.generate("REV_")
            val newVersion = existing.version + 1
            val updated = existing.copy(
                status = newStatus,
                stopDate = if (newStatus == "STOPPED" || newStatus == "COMPLETED") now else null,
                catalogKey = catalogKey ?: existing.catalogKey,
                updatedAt = now,
                version = newVersion,
                revisionId = newRevId,
                parentRevisionId = existing.revisionId,
                sourceDeviceId = syncManager.deviceId
            )

            val historyId = "MED_HIST_${medicationId}_v${updated.version}_${newRevId.take(6)}"
            val history = PatientMedicationHistoryEntity(
                id = historyId,
                medicationId = medicationId,
                clinicId = clinicId,
                patientId = existing.patientId,
                eventType = eventType,
                oldStatus = existing.status,
                newStatus = newStatus,
                oldVerificationState = existing.verificationState,
                newVerificationState = existing.verificationState,
                provenanceSource = existing.provenanceSource,
                oldValue = existing.status,
                newValue = newStatus,
                actorId = session.uid,
                actorName = session.actorName,
                timestamp = now,
                notes = notes,
                revisionId = newRevId,
                parentRevisionId = existing.revisionId,
                sourceDeviceId = syncManager.deviceId
            )

            var auditLog: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    val rowsUpdated = medicationDao.updateConditional(
                        id = medicationId,
                        clinicId = clinicId,
                        expectedVersion = existing.version,
                        medicationName = updated.medicationName,
                        dose = updated.dose,
                        unit = updated.unit,
                        route = updated.route,
                        frequency = updated.frequency,
                        indication = updated.indication,
                        startDate = updated.startDate,
                        stopDate = updated.stopDate,
                        status = updated.status,
                        verificationState = updated.verificationState,
                        notes = updated.notes,
                        provenanceSource = updated.provenanceSource,
                        updatedAt = updated.updatedAt,
                        newVersion = newVersion,
                        newRevisionId = newRevId,
                        parentRevisionId = existing.revisionId,
                        sourceDeviceId = updated.sourceDeviceId,
                        catalogKey = updated.catalogKey
                    )
                    if (rowsUpdated == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Medication record has been modified concurrently.")
                    }

                    medicationDao.upsertHistory(history)
                    db.pendingPushDao().insert(PendingPushEntity(id = updated.id, collection = "patient_medications", documentId = updated.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                    db.pendingPushDao().insert(PendingPushEntity(id = history.id, collection = "patient_medication_history", documentId = history.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))

                    auditLog = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = existing.patientId,
                        action = AuditActions.patientMedication(eventType),
                        entityType = "PatientMedication",
                        entityId = medicationId,
                        newValue = "Status changed to $newStatus",
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog!!)
                }
                executePostCommitSync(
                    patientId = existing.patientId,
                    entityPush = { syncManager.pushPatientMedication(updated) },
                    auditLogToPush = auditLog,
                    entityId = updated.id
                )
            }

            AppResult.Success(updated)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Medication status transition failed: ${e.message}", e))
            }
        }
    }

    private suspend fun transitionMedicationVerification(
        medicationId: String,
        newVerificationState: String,
        eventType: String,
        notes: String
    ): AppResult<PatientMedicationEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }

            val clinicId = session.activeClinicId
            val existing = medicationDao.getByIdOnce(clinicId, medicationId)
                ?: return AppResult.Error(AppError.DatabaseError("Medication $medicationId not found in clinic $clinicId"))

            val now = clock.now()
            val newRevId = IdGenerator.generate("REV_")
            val newVersion = existing.version + 1
            val updated = existing.copy(
                verificationState = newVerificationState,
                updatedAt = now,
                version = newVersion,
                revisionId = newRevId,
                parentRevisionId = existing.revisionId,
                sourceDeviceId = syncManager.deviceId
            )

            val historyId = "MED_HIST_${medicationId}_v${updated.version}_${newRevId.take(6)}"
            val history = PatientMedicationHistoryEntity(
                id = historyId,
                medicationId = medicationId,
                clinicId = clinicId,
                patientId = existing.patientId,
                eventType = eventType,
                oldStatus = existing.status,
                newStatus = existing.status,
                oldVerificationState = existing.verificationState,
                newVerificationState = newVerificationState,
                provenanceSource = existing.provenanceSource,
                oldValue = existing.verificationState,
                newValue = newVerificationState,
                actorId = session.uid,
                actorName = session.actorName,
                timestamp = now,
                notes = notes,
                revisionId = newRevId,
                parentRevisionId = existing.revisionId,
                sourceDeviceId = syncManager.deviceId
            )

            var auditLog: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    val rowsUpdated = medicationDao.updateConditional(
                        id = medicationId,
                        clinicId = clinicId,
                        expectedVersion = existing.version,
                        medicationName = updated.medicationName,
                        dose = updated.dose,
                        unit = updated.unit,
                        route = updated.route,
                        frequency = updated.frequency,
                        indication = updated.indication,
                        startDate = updated.startDate,
                        stopDate = updated.stopDate,
                        status = updated.status,
                        verificationState = updated.verificationState,
                        notes = updated.notes,
                        provenanceSource = updated.provenanceSource,
                        updatedAt = updated.updatedAt,
                        newVersion = newVersion,
                        newRevisionId = newRevId,
                        parentRevisionId = existing.revisionId,
                        sourceDeviceId = updated.sourceDeviceId,
                        catalogKey = updated.catalogKey
                    )
                    if (rowsUpdated == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Medication record has been modified concurrently.")
                    }

                    medicationDao.upsertHistory(history)
                    db.pendingPushDao().insert(PendingPushEntity(id = updated.id, collection = "patient_medications", documentId = updated.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                    db.pendingPushDao().insert(PendingPushEntity(id = history.id, collection = "patient_medication_history", documentId = history.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))

                    auditLog = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = existing.patientId,
                        action = AuditActions.patientMedication(eventType),
                        entityType = "PatientMedication",
                        entityId = medicationId,
                        newValue = "Verification changed to $newVerificationState",
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog!!)
                }
                executePostCommitSync(
                    patientId = existing.patientId,
                    entityPush = { syncManager.pushPatientMedication(updated) },
                    auditLogToPush = auditLog,
                    entityId = updated.id
                )
            }

            AppResult.Success(updated)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Medication verification failed: ${e.message}", e))
            }
        }
    }
}
