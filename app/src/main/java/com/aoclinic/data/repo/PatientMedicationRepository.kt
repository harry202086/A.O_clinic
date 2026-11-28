package com.aoclinic.data.repo

import androidx.room.withTransaction
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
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
    private val syncManagerLazy: Lazy<SyncManager>
) {
    private val syncManager: SyncManager get() = syncManagerLazy.get()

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
        notes: String = "",
        provenanceSource: String = "CLINICIAN_ENTERED"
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
                startDate = if (startDate == 0L) now else startDate,
                stopDate = null,
                status = "ACTIVE",
                verificationState = "UNVERIFIED",
                notes = notes.trim(),
                provenanceSource = provenanceSource,
                actorId = session.uid,
                actorName = session.email.ifBlank { "Doctor" },
                createdAt = now,
                updatedAt = now,
                version = 1L,
                revisionId = revId,
                parentRevisionId = null,
                sourceDeviceId = syncManager.deviceId,
                isDeleted = false,
                syncStatus = "SYNCED"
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
                        actorName = session.email.ifBlank { "Doctor" },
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
                        doctorName = session.email.ifBlank { "Doctor" },
                        patientId = patientId,
                        action = "PATIENT_MEDICATION_CREATED",
                        entityType = "PatientMedication",
                        entityId = medicationId,
                        newValue = "Medication: $medicationName",
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    auditLogToPush = audit
                }
            }

            syncManager.pushPatientMedication(entity)
            auditLogToPush?.let { syncManager.pushAuditLog(it) }

            AppResult.Success(entity)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Create medication failed: ${e.message}", e))
        }
    }

    suspend fun verifyMedication(medicationId: String): AppResult<PatientMedicationEntity> {
        return transitionMedicationVerification(medicationId, newVerificationState = "VERIFIED", eventType = "VERIFIED", notes = "Medication clinically verified")
    }

    suspend fun refuteMedication(medicationId: String, reason: String): AppResult<PatientMedicationEntity> {
        return transitionMedicationVerification(medicationId, newVerificationState = "REFUTED", eventType = "REFUTED", notes = "Medication refuted: $reason")
    }

    suspend fun stopMedication(medicationId: String, reason: String): AppResult<PatientMedicationEntity> {
        return transitionMedicationStatus(medicationId, newStatus = "STOPPED", eventType = "STOPPED", notes = "Medication stopped: $reason")
    }

    suspend fun holdMedication(medicationId: String, reason: String): AppResult<PatientMedicationEntity> {
        return transitionMedicationStatus(medicationId, newStatus = "ON_HOLD", eventType = "ON_HOLD", notes = "Medication put on hold: $reason")
    }

    suspend fun completeMedication(medicationId: String): AppResult<PatientMedicationEntity> {
        return transitionMedicationStatus(medicationId, newStatus = "COMPLETED", eventType = "COMPLETED", notes = "Medication course completed")
    }

    suspend fun resumeMedication(medicationId: String): AppResult<PatientMedicationEntity> {
        return transitionMedicationStatus(medicationId, newStatus = "ACTIVE", eventType = "RESUMED", notes = "Medication resumed")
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
                        sourceDeviceId = updated.sourceDeviceId
                    )
                    if (rowsUpdated == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Medication record has been modified concurrently.")
                    }

                    medicationDao.upsertConflict(resolvedConflict)
                    val history = PatientMedicationHistoryEntity(
                        id = "MED_HIST_${medicationId}_v${updated.version}_${newRevId.take(6)}",
                        medicationId = medicationId,
                        clinicId = clinicId,
                        patientId = existing.patientId,
                        eventType = "CONFLICT_RESOLVED",
                        oldStatus = existing.status,
                        newStatus = updated.status,
                        oldVerificationState = existing.verificationState,
                        newVerificationState = updated.verificationState,
                        provenanceSource = existing.provenanceSource,
                        oldValue = "Conflict resolved from ${conflict.id}",
                        newValue = "Resolved Medication: $chosenName, Status: $chosenStatus, Rev: $newRevId",
                        actorId = session.uid,
                        actorName = session.email.ifBlank { "Doctor" },
                        timestamp = now,
                        notes = "Conflict resolved by clinician",
                        revisionId = newRevId,
                        parentRevisionId = existing.revisionId,
                        sourceDeviceId = syncManager.deviceId
                    )
                    medicationDao.upsertHistory(history)

                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "patient_medications",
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
                        doctorName = session.email.ifBlank { "Doctor" },
                        patientId = existing.patientId,
                        action = "PATIENT_MEDICATION_CONFLICT_RESOLVED",
                        entityType = "PatientMedication",
                        entityId = medicationId,
                        newValue = "Resolved to $chosenName ($chosenStatus)",
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    auditLogToPush = audit
                }
            }

            syncManager.pushPatientMedication(updated)
            auditLogToPush?.let { syncManager.pushAuditLog(it) }

            AppResult.Success(updated)
        } catch (e: Exception) {
            if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Conflict resolution failed: ${e.message}", e))
            }
        }
    }

    private fun isValidTransition(current: String, target: String): Boolean {
        if (current == target) return true
        return when (current) {
            "ACTIVE" -> target == "ON_HOLD" || target == "STOPPED" || target == "COMPLETED"
            "ON_HOLD" -> target == "ACTIVE" || target == "STOPPED" || target == "COMPLETED"
            "STOPPED" -> target == "ACTIVE"
            "COMPLETED" -> false
            else -> false
        }
    }

    private suspend fun transitionMedicationStatus(
        medicationId: String,
        newStatus: String,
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

            if (!isValidTransition(existing.status, newStatus)) {
                return AppResult.Error(AppError.ValidationError("INVALID_LIFECYCLE_TRANSITION: Cannot transition medication from ${existing.status} to $newStatus"))
            }

            val now = clock.now()
            val newRevId = IdGenerator.generate("REV_")
            val newVersion = existing.version + 1
            val updated = existing.copy(
                status = newStatus,
                stopDate = if (newStatus == "STOPPED" || newStatus == "COMPLETED") now else null,
                updatedAt = now,
                version = newVersion,
                revisionId = newRevId,
                parentRevisionId = existing.revisionId,
                sourceDeviceId = syncManager.deviceId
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
                        sourceDeviceId = updated.sourceDeviceId
                    )
                    if (rowsUpdated == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Medication record has been modified concurrently.")
                    }

                    val history = PatientMedicationHistoryEntity(
                        id = "MED_HIST_${medicationId}_v${updated.version}_${newRevId.take(6)}",
                        medicationId = medicationId,
                        clinicId = clinicId,
                        patientId = existing.patientId,
                        eventType = eventType,
                        oldStatus = existing.status,
                        newStatus = updated.status,
                        oldVerificationState = existing.verificationState,
                        newVerificationState = updated.verificationState,
                        provenanceSource = existing.provenanceSource,
                        oldValue = "Status: ${existing.status}, Rev: ${existing.revisionId}",
                        newValue = "Status: ${updated.status}, Rev: $newRevId",
                        actorId = session.uid,
                        actorName = session.email.ifBlank { "Doctor" },
                        timestamp = now,
                        notes = notes,
                        revisionId = newRevId,
                        parentRevisionId = existing.revisionId,
                        sourceDeviceId = syncManager.deviceId
                    )
                    medicationDao.upsertHistory(history)

                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "patient_medications",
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
                        doctorName = session.email.ifBlank { "Doctor" },
                        patientId = existing.patientId,
                        action = "PATIENT_MEDICATION_$eventType",
                        entityType = "PatientMedication",
                        entityId = medicationId,
                        oldValue = existing.status,
                        newValue = updated.status,
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    auditLogToPush = audit
                }
            }

            syncManager.pushPatientMedication(updated)
            auditLogToPush?.let { syncManager.pushAuditLog(it) }

            AppResult.Success(updated)
        } catch (e: Exception) {
            if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Medication state transition failed: ${e.message}", e))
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
                        sourceDeviceId = updated.sourceDeviceId
                    )
                    if (rowsUpdated == 0) {
                        throw IllegalStateException("CONFLICT_STALE_UPDATE: Medication record has been modified concurrently.")
                    }

                    val history = PatientMedicationHistoryEntity(
                        id = "MED_HIST_${medicationId}_v${updated.version}_${newRevId.take(6)}",
                        medicationId = medicationId,
                        clinicId = clinicId,
                        patientId = existing.patientId,
                        eventType = eventType,
                        oldStatus = existing.status,
                        newStatus = updated.status,
                        oldVerificationState = existing.verificationState,
                        newVerificationState = updated.verificationState,
                        provenanceSource = existing.provenanceSource,
                        oldValue = "Verification: ${existing.verificationState}, Rev: ${existing.revisionId}",
                        newValue = "Verification: ${updated.verificationState}, Rev: $newRevId",
                        actorId = session.uid,
                        actorName = session.email.ifBlank { "Doctor" },
                        timestamp = now,
                        notes = notes,
                        revisionId = newRevId,
                        parentRevisionId = existing.revisionId,
                        sourceDeviceId = syncManager.deviceId
                    )
                    medicationDao.upsertHistory(history)

                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "patient_medications",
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
                        doctorName = session.email.ifBlank { "Doctor" },
                        patientId = existing.patientId,
                        action = "PATIENT_MEDICATION_$eventType",
                        entityType = "PatientMedication",
                        entityId = medicationId,
                        oldValue = existing.verificationState,
                        newValue = updated.verificationState,
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    auditLogToPush = audit
                }
            }

            syncManager.pushPatientMedication(updated)
            auditLogToPush?.let { syncManager.pushAuditLog(it) }

            AppResult.Success(updated)
        } catch (e: Exception) {
            if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Medication verification transition failed: ${e.message}", e))
            }
        }
    }
}
