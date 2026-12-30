package com.aoclinic.data.repo

import android.util.Log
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

import com.aoclinic.usecase.patient.ReevaluatePatientRisksUseCase

@Singleton
class PatientRiskRepository @Inject constructor(
    private val db: AppDatabase,
    private val riskDao: PatientRiskDao,
    private val sessionManager: SessionManager,
    private val clock: ClockProvider,
    private val accessPolicy: AccessPolicy,
    private val syncManagerLazy: Lazy<SyncManager>,
    private val reevaluatePatientRisks: ReevaluatePatientRisksUseCase? = null
) {
    private val syncManager: SyncManager get() = syncManagerLazy.get()

    private suspend fun executePostCommitSync(
        patientId: String,
        shouldReevaluate: Boolean,
        entityPush: suspend () -> Unit,
        auditLogToPush: AuditLogEntity?,
        entityId: String
    ) {
        if (shouldReevaluate) {
            try {
                reevaluatePatientRisks?.invoke(patientId)
            } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
                Log.e("PatientRiskRepository", "Reevaluate risks failed: ${e.message}", e)
            }
        }
        try {
            entityPush()
            db.pendingPushDao().updateStatus(entityId, PendingPushStatus.SYNCED)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            Log.e("PatientRiskRepository", "Push risk failed: ${e.message}", e)
        }
        if (auditLogToPush != null) {
            try {
                syncManager.pushAuditLog(auditLogToPush)
                db.pendingPushDao().updateStatus(auditLogToPush.id, PendingPushStatus.SYNCED)
            } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
                Log.e("PatientRiskRepository", "Push audit log failed: ${e.message}", e)
            }
        }
    }

    fun getRisksForPatient(clinicId: String, patientId: String): Flow<List<PatientRiskEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId == clinicId) {
            riskDao.getRisksForPatient(clinicId, patientId)
        } else {
            flowOf(emptyList())
        }
    }

    suspend fun getRisksForPatientOnce(clinicId: String, patientId: String): List<PatientRiskEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId != clinicId) return emptyList()
        return riskDao.getRisksForPatientOnce(clinicId, patientId)
    }

    private suspend fun performConditionalUpdate(
        existing: PatientRiskEntity,
        updated: PatientRiskEntity,
        history: PatientRiskHistoryEntity,
        auditLog: AuditLogEntity? = null,
        conflict: PatientRiskConflictEntity? = null,
        retryCount: Int = 0
    ): AppResult<PatientRiskEntity> {
        val now = clock.now()
        val clinicId = existing.clinicId
        val riskId = existing.id
        val newVersion = existing.version + 1
        val finalUpdated = updated.copy(
            version = newVersion,
            updatedAt = now
        )
        return try {
            withContext(NonCancellable) {
                var rowsUpdated = 0
                db.withTransaction {
                    rowsUpdated = riskDao.updateConditional(
                        id = riskId,
                        clinicId = clinicId,
                        expectedVersion = existing.version,
                        riskName = finalUpdated.riskName,
                        normalizedName = finalUpdated.normalizedName,
                        riskCategory = finalUpdated.riskCategory,
                        clinicalStatus = finalUpdated.clinicalStatus,
                        verificationStatus = finalUpdated.verificationStatus,
                        severity = finalUpdated.severity,
                        onsetDate = finalUpdated.onsetDate,
                        clearanceDate = finalUpdated.clearanceDate,
                        notes = finalUpdated.notes,
                        provenanceSource = finalUpdated.provenanceSource,
                        updatedAt = finalUpdated.updatedAt,
                        newVersion = newVersion,
                        newRevisionId = finalUpdated.revisionId,
                        parentRevisionId = finalUpdated.parentRevisionId,
                        sourceDeviceId = finalUpdated.sourceDeviceId,
                        basisFactReferencesJson = finalUpdated.basisFactReferencesJson,
                        ruleId = finalUpdated.ruleId,
                        ruleVersion = finalUpdated.ruleVersion,
                        evaluatedAt = finalUpdated.evaluatedAt,
                        reviewedByActorId = finalUpdated.reviewedByActorId,
                        reviewedByActorName = finalUpdated.reviewedByActorName,
                        reviewedAt = finalUpdated.reviewedAt,
                        isSuppressed = finalUpdated.isSuppressed,
                        suppressionReason = finalUpdated.suppressionReason
                    )
                    if (rowsUpdated > 0) {
                        val historyRow = riskDao.upsertHistory(history)
                        if (historyRow == -1L) {
                            Log.w("PatientRiskRepo", "History record IGNORED due to ID conflict: ${history.id}")
                        }
                        conflict?.let {
                            val conflictRow = riskDao.upsertConflict(it)
                            if (conflictRow == -1L) {
                                Log.w("PatientRiskRepo", "Conflict record IGNORED due to ID conflict: ${it.id}")
                            }
                        }

                        db.pendingPushDao().insert(PendingPushEntity(id = finalUpdated.id, collection = "patient_risks", documentId = finalUpdated.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                        db.pendingPushDao().insert(PendingPushEntity(id = history.id, collection = "patient_risk_history", documentId = history.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                        auditLog?.let { db.auditLogDao().insert(it) }
                    }
                }

                if (rowsUpdated == 0) {
                    if (retryCount == 0) {
                        val freshCurrent = riskDao.getByIdOnce(clinicId, riskId)
                        if (freshCurrent != null) {
                            val freshUpdated = updated.copy(parentRevisionId = freshCurrent.revisionId)
                            val freshHistory = history.copy(parentRevisionId = freshCurrent.revisionId)
                            return@withContext performConditionalUpdate(freshCurrent, freshUpdated, freshHistory, auditLog, conflict, retryCount = 1)
                        }
                    }
                    throw IllegalStateException("CONFLICT_STALE_UPDATE: Risk record has been modified concurrently.")
                }

                try {
                    executePostCommitSync(
                        patientId = finalUpdated.patientId,
                        shouldReevaluate = finalUpdated.actorId != "SYSTEM_EVALUATOR",
                        entityPush = { syncManager.pushPatientRisk(finalUpdated) },
                        auditLogToPush = auditLog,
                        entityId = finalUpdated.id
                    )
                } catch (syncEx: Exception) {
                    if (syncEx is kotlin.coroutines.cancellation.CancellationException) throw syncEx
                    Log.e("PatientRiskRepo", "Post commit sync failed after risk update: ${syncEx.message}", syncEx)
                }
            }
            AppResult.Success(finalUpdated)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Risk operation failed: ${e.message}", e))
            }
        }
    }

    suspend fun createRisk(
        patientId: String,
        riskName: String,
        riskCategory: String = "GENERAL",
        clinicalStatus: String = "ACTIVE",
        verificationStatus: String = "UNVERIFIED",
        severity: String = "MODERATE",
        onsetDate: Long = 0L,
        notes: String = "",
        provenanceSource: String = "CLINICIAN_ENTERED"
    ): AppResult<PatientRiskEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }
            if (patientId.isBlank() || riskName.isBlank()) {
                return AppResult.Error(AppError.ValidationError("Patient ID and risk name are required."))
            }
            val clinicId = session.activeClinicId
            db.patientDao().getByIdOnce(clinicId, patientId)
                ?: return AppResult.Error(AppError.DatabaseError("Patient $patientId not found in clinic $clinicId"))

            val now = clock.now()
            val riskId = IdGenerator.generate("RISK_")
            val revId = IdGenerator.generate("REV_")
            val entity = PatientRiskEntity(
                id = riskId,
                clinicId = clinicId,
                patientId = patientId,
                riskName = riskName.trim(),
                normalizedName = riskName.trim().lowercase(),
                riskCategory = riskCategory,
                clinicalStatus = clinicalStatus,
                verificationStatus = verificationStatus,
                severity = severity,
                onsetDate = onsetDate,
                clearanceDate = if (clinicalStatus == "CLEARED") now else null,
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
                syncStatus = "SYNCED"
            )

            var auditLogToPush: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    riskDao.upsert(entity)
                    val history = PatientRiskHistoryEntity(
                        id = "RISK_HIST_${riskId}_v1_$revId",
                        riskId = riskId,
                        clinicId = clinicId,
                        patientId = patientId,
                        eventType = "CREATED",
                        oldStatus = null,
                        newStatus = clinicalStatus,
                        oldVerificationState = null,
                        newVerificationState = verificationStatus,
                        provenanceSource = provenanceSource,
                        newValue = "Risk: $riskName, Status: $clinicalStatus, Verification: $verificationStatus, Rev: $revId",
                        actorId = session.uid,
                        actorName = session.actorName,
                        timestamp = now,
                        notes = "Risk record created",
                        revisionId = revId,
                        parentRevisionId = null,
                        sourceDeviceId = syncManager.deviceId
                    )
                    val historyRow = riskDao.upsertHistory(history)
                    if (historyRow == -1L) {
                        Log.w("PatientRiskRepo", "History record IGNORED due to ID conflict: ${history.id}")
                    }

                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = entity.id,
                            collection = "patient_risks",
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
                            collection = "patient_risk_history",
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
                        action = AuditActions.PATIENT_RISK_CREATED,
                        entityType = "PatientRisk",
                        entityId = riskId,
                        newValue = "Risk: $riskName",
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    auditLogToPush = audit
                }
                executePostCommitSync(
                    patientId = patientId,
                    shouldReevaluate = entity.actorId != "SYSTEM_EVALUATOR",
                    entityPush = { syncManager.pushPatientRisk(entity) },
                    auditLogToPush = auditLogToPush,
                    entityId = entity.id
                )
            }

            AppResult.Success(entity)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            AppResult.Error(AppError.DatabaseError("Create risk failed: ${e.message}", e))
        }
    }

    suspend fun upsertSystemDerivedRisk(
        patientId: String,
        rule: RiskRule,
        evalResult: RuleEvaluationResult
    ): AppResult<PatientRiskEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }
            val clinicId = session.activeClinicId
            val now = clock.now()

            val existing = riskDao.getDerivedRiskByRuleIdOnce(clinicId, patientId, rule.ruleId)
            val basisJson = evalResult.basisFactReferences.sorted().joinToString(",", "[", "]") { "\"$it\"" }

            if (existing != null) {
                // Idempotency check: if ruleVersion, basis, severity match, status ACTIVE and not suppressed, no-op
                if (existing.ruleVersion == rule.ruleVersion &&
                    existing.basisFactReferencesJson == basisJson &&
                    existing.severity == evalResult.severity &&
                    existing.clinicalStatus == "ACTIVE" &&
                    !existing.isSuppressed
                ) {
                    return AppResult.Success(existing)
                }

                // If suppressed, check if basis or rule version materially changed
                if (existing.isSuppressed) {
                    if (existing.ruleVersion == rule.ruleVersion && existing.basisFactReferencesJson == basisJson) {
                        // Derivation is materially unchanged and suppression remains active
                        return AppResult.Success(existing)
                    }
                }

                val revId = IdGenerator.generate("REV_")
                val updated = existing.copy(
                    riskName = evalResult.riskName,
                    normalizedName = evalResult.riskName.trim().lowercase(),
                    riskCategory = evalResult.riskCategory,
                    severity = evalResult.severity,
                    clinicalStatus = "ACTIVE",
                    isSuppressed = false,
                    basisFactReferencesJson = basisJson,
                    ruleVersion = rule.ruleVersion,
                    evaluatedAt = now,
                    revisionId = revId,
                    parentRevisionId = existing.revisionId,
                    actorId = "SYSTEM_EVALUATOR",
                    actorName = "System Risk Evaluator"
                )

                val historyId = "RISK_HIST_${existing.id}_v${updated.version}_$revId"
                val history = PatientRiskHistoryEntity(
                    id = historyId,
                    riskId = existing.id,
                    clinicId = clinicId,
                    patientId = patientId,
                    eventType = "SYSTEM_DERIVED_UPDATED",
                    oldStatus = existing.clinicalStatus,
                    newStatus = "ACTIVE",
                    oldVerificationState = existing.verificationStatus,
                    newVerificationState = existing.verificationStatus,
                    provenanceSource = "SYSTEM_DERIVED",
                    oldValue = existing.basisFactReferencesJson,
                    newValue = basisJson,
                    actorId = "SYSTEM_EVALUATOR",
                    actorName = "System Risk Evaluator",
                    timestamp = now,
                    notes = "Derived risk updated by rule ${rule.ruleId} v${rule.ruleVersion}",
                    revisionId = revId,
                    parentRevisionId = existing.revisionId,
                    sourceDeviceId = syncManager.deviceId,
                    basisFactReferencesJson = basisJson,
                    ruleId = rule.ruleId,
                    ruleVersion = rule.ruleVersion
                )

                performConditionalUpdate(existing, updated, history)
            } else {
                val riskId = IdGenerator.generate("RISK_")
                val revId = IdGenerator.generate("REV_")
                val entity = PatientRiskEntity(
                    id = riskId,
                    clinicId = clinicId,
                    patientId = patientId,
                    riskName = evalResult.riskName,
                    normalizedName = evalResult.riskName.trim().lowercase(),
                    riskCategory = evalResult.riskCategory,
                    clinicalStatus = "ACTIVE",
                    verificationStatus = "UNVERIFIED",
                    severity = evalResult.severity,
                    onsetDate = now,
                    clearanceDate = null,
                    notes = "Automatically derived from clinical facts by rule ${rule.ruleId}",
                    provenanceSource = "SYSTEM_DERIVED",
                    actorId = "SYSTEM_EVALUATOR",
                    actorName = "System Risk Evaluator",
                    createdAt = now,
                    updatedAt = now,
                    version = 1L,
                    revisionId = revId,
                    parentRevisionId = null,
                    sourceDeviceId = syncManager.deviceId,
                    isDeleted = false,
                    syncStatus = "SYNCED",
                    basisFactReferencesJson = basisJson,
                    ruleId = rule.ruleId,
                    ruleVersion = rule.ruleVersion,
                    evaluatedAt = now
                )

                val historyId = "RISK_HIST_${riskId}_v1_$revId"
                val history = PatientRiskHistoryEntity(
                    id = historyId,
                    riskId = riskId,
                    clinicId = clinicId,
                    patientId = patientId,
                    eventType = "SYSTEM_DERIVED_CREATED",
                    oldStatus = null,
                    newStatus = "ACTIVE",
                    oldVerificationState = null,
                    newVerificationState = "UNVERIFIED",
                    provenanceSource = "SYSTEM_DERIVED",
                    newValue = "System derived risk ${rule.ruleId}",
                    actorId = "SYSTEM_EVALUATOR",
                    actorName = "System Risk Evaluator",
                    timestamp = now,
                    notes = "Derived risk created by rule ${rule.ruleId} v${rule.ruleVersion}",
                    revisionId = revId,
                    parentRevisionId = null,
                    sourceDeviceId = syncManager.deviceId,
                    basisFactReferencesJson = basisJson,
                    ruleId = rule.ruleId,
                    ruleVersion = rule.ruleVersion
                )

                db.withTransaction {
                    riskDao.upsert(entity)
                    val historyRow = riskDao.upsertHistory(history)
                    if (historyRow == -1L) {
                        Log.w("PatientRiskRepo", "History record IGNORED due to ID conflict: ${history.id}")
                    }
                    db.pendingPushDao().insert(PendingPushEntity(id = entity.id, collection = "patient_risks", documentId = entity.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                    db.pendingPushDao().insert(PendingPushEntity(id = history.id, collection = "patient_risk_history", documentId = history.id, clinicId = clinicId, dataJson = "", createdAt = now, isDelete = false))
                }
                try {
                    syncManager.pushPatientRisk(entity)
                    db.pendingPushDao().updateStatus(entity.id, PendingPushStatus.SYNCED)
                } catch (_: Exception) {}
                AppResult.Success(entity)
            }
        } catch (e: Exception) {
            if (e.message?.contains("CONFLICT_STALE_UPDATE") == true) {
                AppResult.Error(AppError.ConflictError(e.message ?: "Concurrent modification conflict"))
            } else {
                AppResult.Error(AppError.DatabaseError("Upsert system derived risk failed: ${e.message}", e))
            }
        }
    }

    suspend fun reevaluateRisksForPatient(
        patientId: String,
        evaluator: DeterministicRiskEvaluator = DeterministicRiskEvaluator()
    ): AppResult<List<PatientRiskEntity>> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
            }
            if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("RBAC_VIOLATION: User lacks Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT."))
            }
            val clinicId = session.activeClinicId
            val now = clock.now()

            val conditions = db.patientConditionDao().getConditionsForPatientOnce(clinicId, patientId)
            val medications = db.patientMedicationDao().getMedicationsForPatientOnce(clinicId, patientId)
            val allergies = db.patientAllergyDao().getAllergiesForPatientOnce(clinicId, patientId)

            val evaluationResults = evaluator.evaluate(conditions, medications, allergies)
            val updatedRisks = mutableListOf<PatientRiskEntity>()

            val evaluatedRuleIds = evaluationResults.map { it.first.ruleId }.toSet()

            for ((rule, evalResult) in evaluationResults) {
                val res = upsertSystemDerivedRisk(patientId, rule, evalResult)
                if (res is AppResult.Success) {
                    updatedRisks.add(res.data)
                }
            }

            // Check existing system-derived risks that were NOT triggered by evaluation
            val existingRisks = riskDao.getRisksForPatientOnce(clinicId, patientId)
            val systemDerivedRisks = existingRisks.filter { it.provenanceSource == "SYSTEM_DERIVED" && !it.ruleId.isNullOrBlank() }

            for (derivedRisk in systemDerivedRisks) {
                if (derivedRisk.ruleId !in evaluatedRuleIds && derivedRisk.clinicalStatus != "CLEARED") {
                    // Source facts no longer apply -> transition derived risk to CLEARED
                    val revId = IdGenerator.generate("REV_")
                    val clearedRisk = derivedRisk.copy(
                        clinicalStatus = "CLEARED",
                        clearanceDate = now,
                        evaluatedAt = now,
                        revisionId = revId,
                        parentRevisionId = derivedRisk.revisionId,
                        actorId = "SYSTEM_EVALUATOR",
                        actorName = "System Risk Evaluator"
                    )

                    val historyId = "RISK_HIST_${derivedRisk.id}_v${clearedRisk.version}_$revId"
                    val history = PatientRiskHistoryEntity(
                        id = historyId,
                        riskId = derivedRisk.id,
                        clinicId = clinicId,
                        patientId = patientId,
                        eventType = "SYSTEM_DERIVED_CLEARED",
                        oldStatus = derivedRisk.clinicalStatus,
                        newStatus = "CLEARED",
                        oldVerificationState = derivedRisk.verificationStatus,
                        newVerificationState = derivedRisk.verificationStatus,
                        provenanceSource = "SYSTEM_DERIVED",
                        oldValue = derivedRisk.clinicalStatus,
                        newValue = "CLEARED",
                        actorId = "SYSTEM_EVALUATOR",
                        actorName = "System Risk Evaluator",
                        timestamp = now,
                        notes = "Source facts no longer applicable for rule ${derivedRisk.ruleId}",
                        revisionId = revId,
                        parentRevisionId = derivedRisk.revisionId,
                        sourceDeviceId = syncManager.deviceId,
                        basisFactReferencesJson = derivedRisk.basisFactReferencesJson,
                        ruleId = derivedRisk.ruleId,
                        ruleVersion = derivedRisk.ruleVersion
                    )

                    val res = performConditionalUpdate(derivedRisk, clearedRisk, history)
                    if (res is AppResult.Success) {
                        updatedRisks.add(res.data)
                    }
                }
            }

            AppResult.Success(updatedRisks)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Reevaluate risks failed: ${e.message}", e))
        }
    }

    suspend fun suppressRisk(riskId: String, reason: String): AppResult<PatientRiskEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized) return AppResult.Error(AppError.DatabaseError("Unauthorized"))
        if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("Lacks edit capability"))
        }
        val clinicId = session.activeClinicId
        val existing = riskDao.getByIdOnce(clinicId, riskId)
            ?: return AppResult.Error(AppError.DatabaseError("Risk not found"))

        val now = clock.now()
        val revId = IdGenerator.generate("REV_")
        val updated = existing.copy(
            isSuppressed = true,
            suppressionReason = reason.trim(),
            clinicalStatus = "CLEARED",
            clearanceDate = now,
            reviewedByActorId = session.uid,
            reviewedByActorName = session.actorName,
            reviewedAt = now,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            actorId = session.uid,
            actorName = session.actorName
        )

        val historyId = "RISK_HIST_${riskId}_v${updated.version}_$revId"
        val history = PatientRiskHistoryEntity(
            id = historyId,
            riskId = riskId,
            clinicId = clinicId,
            patientId = existing.patientId,
            eventType = "CLINICIAN_SUPPRESSED",
            oldStatus = existing.clinicalStatus,
            newStatus = "CLEARED",
            oldVerificationState = existing.verificationStatus,
            newVerificationState = existing.verificationStatus,
            provenanceSource = existing.provenanceSource,
            oldValue = "Active derived risk",
            newValue = "Suppressed: $reason",
            actorId = session.uid,
            actorName = session.actorName,
            timestamp = now,
            notes = "Clinician suppressed risk: $reason",
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            sourceDeviceId = syncManager.deviceId,
            basisFactReferencesJson = existing.basisFactReferencesJson,
            ruleId = existing.ruleId,
            ruleVersion = existing.ruleVersion
        )

        val auditLog = AuditLogEntity(
            id = IdGenerator.audit(),
            clinicId = clinicId,
            doctorId = session.uid,
            doctorName = session.actorName,
            patientId = existing.patientId,
            action = AuditActions.PATIENT_RISK_CLINICIAN_SUPPRESSED,
            entityType = "PatientRisk",
            entityId = riskId,
            newValue = "Suppressed: $reason",
            timestamp = now
        )

        return performConditionalUpdate(existing, updated, history, auditLog)
    }

    suspend fun confirmRisk(riskId: String): AppResult<PatientRiskEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized) return AppResult.Error(AppError.DatabaseError("Unauthorized"))
        if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("Lacks edit capability"))
        }
        val clinicId = session.activeClinicId
        val existing = riskDao.getByIdOnce(clinicId, riskId)
            ?: return AppResult.Error(AppError.DatabaseError("Risk not found"))

        val now = clock.now()
        val revId = IdGenerator.generate("REV_")
        val updated = existing.copy(
            verificationStatus = "CONFIRMED",
            reviewedByActorId = session.uid,
            reviewedByActorName = session.actorName,
            reviewedAt = now,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            actorId = session.uid,
            actorName = session.actorName
        )

        val historyId = "RISK_HIST_${riskId}_v${updated.version}_$revId"
        val history = PatientRiskHistoryEntity(
            id = historyId,
            riskId = riskId,
            clinicId = clinicId,
            patientId = existing.patientId,
            eventType = "VERIFIED",
            oldStatus = existing.clinicalStatus,
            newStatus = existing.clinicalStatus,
            oldVerificationState = existing.verificationStatus,
            newVerificationState = "CONFIRMED",
            provenanceSource = existing.provenanceSource,
            oldValue = existing.verificationStatus,
            newValue = "CONFIRMED",
            actorId = session.uid,
            actorName = session.actorName,
            timestamp = now,
            notes = "Clinician confirmed risk",
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            sourceDeviceId = syncManager.deviceId,
            basisFactReferencesJson = existing.basisFactReferencesJson,
            ruleId = existing.ruleId,
            ruleVersion = existing.ruleVersion
        )

        val auditLog = AuditLogEntity(
            id = IdGenerator.audit(),
            clinicId = clinicId,
            doctorId = session.uid,
            doctorName = session.actorName,
            patientId = existing.patientId,
            action = AuditActions.PATIENT_RISK_VERIFIED,
            entityType = "PatientRisk",
            entityId = riskId,
            newValue = "Verification changed to CONFIRMED",
            timestamp = now
        )

        return performConditionalUpdate(existing, updated, history, auditLog)
    }

    suspend fun modifyRisk(
        riskId: String,
        riskName: String,
        severity: String,
        riskCategory: String,
        notes: String
    ): AppResult<PatientRiskEntity> {
        return transitionRisk(
            riskId = riskId,
            eventType = "MODIFIED",
            updateBlock = { existing ->
                existing.copy(
                    riskName = riskName.trim(),
                    normalizedName = riskName.trim().lowercase(),
                    severity = severity,
                    riskCategory = riskCategory,
                    notes = notes.trim()
                )
            },
            notes = "Risk modified"
        )
    }

    suspend fun mitigateRisk(riskId: String, reason: String): AppResult<PatientRiskEntity> {
        return transitionStatus(riskId, newStatus = "MITIGATED", eventType = "MITIGATED", notes = "Mitigated: $reason")
    }

    suspend fun clearRisk(riskId: String, reason: String): AppResult<PatientRiskEntity> {
        return transitionStatus(riskId, newStatus = "CLEARED", eventType = "CLEARED", notes = "Cleared: $reason", setClearance = true)
    }

    suspend fun reactivateRisk(riskId: String): AppResult<PatientRiskEntity> {
        return transitionStatus(riskId, newStatus = "ACTIVE", eventType = "REACTIVATED", notes = "Reactivated", clearClearance = true)
    }

    suspend fun verifyRisk(riskId: String): AppResult<PatientRiskEntity> {
        return transitionVerification(riskId, newVerification = "CONFIRMED", eventType = "VERIFIED", notes = "Risk verified")
    }

    suspend fun refuteRisk(riskId: String, reason: String): AppResult<PatientRiskEntity> {
        return transitionVerification(riskId, newVerification = "REFUTED", eventType = "REFUTED", notes = "Risk refuted: $reason")
    }

    suspend fun correctRisk(riskId: String, correctionNotes: String): AppResult<PatientRiskEntity> {
        return transitionRisk(riskId, eventType = "CORRECTED", updateBlock = { it.copy(notes = correctionNotes) }, notes = "Corrected: $correctionNotes")
    }

    suspend fun enterRiskInError(riskId: String, reason: String): AppResult<PatientRiskEntity> {
        return transitionVerification(riskId, newVerification = "ENTERED_IN_ERROR", eventType = "ENTERED_IN_ERROR", notes = "Entered in error: $reason")
    }

    private suspend fun transitionStatus(
        riskId: String,
        newStatus: String,
        eventType: String,
        notes: String,
        setClearance: Boolean = false,
        clearClearance: Boolean = false
    ): AppResult<PatientRiskEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized) return AppResult.Error(AppError.DatabaseError("Unauthorized"))
        if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("Lacks edit capability"))
        }
        val clinicId = session.activeClinicId
        val existing = riskDao.getByIdOnce(clinicId, riskId)
            ?: return AppResult.Error(AppError.DatabaseError("Risk not found"))

        val currentStatus = existing.clinicalStatus
        val valid = when (currentStatus) {
            "ACTIVE" -> newStatus == "MITIGATED" || newStatus == "CLEARED"
            "MITIGATED" -> newStatus == "ACTIVE" || newStatus == "CLEARED"
            "CLEARED" -> newStatus == "ACTIVE" && eventType == "REACTIVATED"
            else -> false
        }
        if (!valid && currentStatus != newStatus) {
            return AppResult.Error(AppError.ValidationError("Invalid risk status transition from $currentStatus to $newStatus"))
        }

        val now = clock.now()
        val revId = IdGenerator.generate("REV_")
        val updated = existing.copy(
            clinicalStatus = newStatus,
            clearanceDate = if (setClearance) now else if (clearClearance) null else existing.clearanceDate,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            actorId = session.uid,
            actorName = session.actorName
        )

        val historyId = "RISK_HIST_${riskId}_v${updated.version}_$revId"
        val history = PatientRiskHistoryEntity(
            id = historyId,
            riskId = riskId,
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
            sourceDeviceId = syncManager.deviceId,
            basisFactReferencesJson = existing.basisFactReferencesJson,
            ruleId = existing.ruleId,
            ruleVersion = existing.ruleVersion
        )

        val auditLog = AuditLogEntity(
            id = IdGenerator.audit(),
            clinicId = clinicId,
            doctorId = session.uid,
            doctorName = session.actorName,
            patientId = existing.patientId,
            action = AuditActions.patientRisk(eventType),
            entityType = "PatientRisk",
            entityId = riskId,
            newValue = "Status changed to $newStatus",
            timestamp = now
        )

        return performConditionalUpdate(existing, updated, history, auditLog)
    }

    private suspend fun transitionVerification(
        riskId: String,
        newVerification: String,
        eventType: String,
        notes: String
    ): AppResult<PatientRiskEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized) return AppResult.Error(AppError.DatabaseError("Unauthorized"))
        if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("Lacks edit capability"))
        }
        val clinicId = session.activeClinicId
        val existing = riskDao.getByIdOnce(clinicId, riskId)
            ?: return AppResult.Error(AppError.DatabaseError("Risk not found"))

        val now = clock.now()
        val revId = IdGenerator.generate("REV_")
        val updated = existing.copy(
            verificationStatus = newVerification,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            actorId = session.uid,
            actorName = session.actorName
        )

        val historyId = "RISK_HIST_${riskId}_v${updated.version}_$revId"
        val history = PatientRiskHistoryEntity(
            id = historyId,
            riskId = riskId,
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
            sourceDeviceId = syncManager.deviceId,
            basisFactReferencesJson = existing.basisFactReferencesJson,
            ruleId = existing.ruleId,
            ruleVersion = existing.ruleVersion
        )

        val auditLog = AuditLogEntity(
            id = IdGenerator.audit(),
            clinicId = clinicId,
            doctorId = session.uid,
            doctorName = session.actorName,
            patientId = existing.patientId,
            action = AuditActions.patientRisk(eventType),
            entityType = "PatientRisk",
            entityId = riskId,
            newValue = "Verification changed to $newVerification",
            timestamp = now
        )

        return performConditionalUpdate(existing, updated, history, auditLog)
    }

    private suspend fun transitionRisk(
        riskId: String,
        eventType: String,
        updateBlock: (PatientRiskEntity) -> PatientRiskEntity,
        notes: String
    ): AppResult<PatientRiskEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized) return AppResult.Error(AppError.DatabaseError("Unauthorized"))
        if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("Lacks edit capability"))
        }
        val clinicId = session.activeClinicId
        val existing = riskDao.getByIdOnce(clinicId, riskId)
            ?: return AppResult.Error(AppError.DatabaseError("Risk not found"))

        val now = clock.now()
        val revId = IdGenerator.generate("REV_")
        val modified = updateBlock(existing)
        val updated = modified.copy(
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            actorId = session.uid,
            actorName = session.actorName
        )

        val historyId = "RISK_HIST_${riskId}_v${updated.version}_$revId"
        val history = PatientRiskHistoryEntity(
            id = historyId,
            riskId = riskId,
            clinicId = clinicId,
            patientId = existing.patientId,
            eventType = eventType,
            oldStatus = existing.clinicalStatus,
            newStatus = updated.clinicalStatus,
            oldVerificationState = existing.verificationStatus,
            newVerificationState = updated.verificationStatus,
            provenanceSource = existing.provenanceSource,
            oldValue = existing.riskName,
            newValue = updated.riskName,
            actorId = session.uid,
            actorName = session.actorName,
            timestamp = now,
            notes = notes,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            sourceDeviceId = syncManager.deviceId,
            basisFactReferencesJson = existing.basisFactReferencesJson,
            ruleId = existing.ruleId,
            ruleVersion = existing.ruleVersion
        )

        val auditLog = AuditLogEntity(
            id = IdGenerator.audit(),
            clinicId = clinicId,
            doctorId = session.uid,
            doctorName = session.actorName,
            patientId = existing.patientId,
            action = AuditActions.patientRisk(eventType),
            entityType = "PatientRisk",
            entityId = riskId,
            newValue = notes,
            timestamp = now
        )

        return performConditionalUpdate(existing, updated, history, auditLog)
    }

    suspend fun resolveConflict(
        clinicId: String,
        riskId: String,
        conflictId: String,
        winningEntity: PatientRiskEntity
    ): AppResult<PatientRiskEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId != clinicId) {
            return AppResult.Error(AppError.DatabaseError("Unauthorized"))
        }
        if (!accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("Lacks edit capability"))
        }

        val conflict = riskDao.getConflictByIdOnce(clinicId, conflictId)
            ?: return AppResult.Error(AppError.DatabaseError("Conflict not found"))
        if (conflict.conflictState != "PENDING") {
            return AppResult.Error(AppError.ValidationError("Conflict is not pending"))
        }
        val existing = riskDao.getByIdOnce(clinicId, riskId)
            ?: return AppResult.Error(AppError.DatabaseError("Risk not found"))

        val now = clock.now()
        val revId = IdGenerator.generate("REV_")
        val updated = winningEntity.copy(
            clinicId = clinicId,
            id = riskId,
            revisionId = revId,
            parentRevisionId = existing.revisionId,
            actorId = session.uid,
            actorName = session.actorName
        )

        val historyId = "RISK_HIST_${riskId}_v${updated.version}_$revId"
        val history = PatientRiskHistoryEntity(
            id = historyId,
            riskId = riskId,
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
            sourceDeviceId = syncManager.deviceId,
            basisFactReferencesJson = updated.basisFactReferencesJson,
            ruleId = updated.ruleId,
            ruleVersion = updated.ruleVersion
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
            action = AuditActions.PATIENT_RISK_CONFLICT_RESOLVED,
            entityType = "PatientRisk",
            entityId = riskId,
            newValue = "Conflict resolved by ${session.uid}",
            timestamp = now
        )

        return performConditionalUpdate(existing, updated, history, auditLog, resolvedConflict)
    }
}
