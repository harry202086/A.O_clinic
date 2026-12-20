package com.aoclinic.data.coordination

import androidx.room.withTransaction
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.domain.Piastres
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SyncManager
import com.aoclinic.data.repo.AuditActions
import com.aoclinic.data.repo.LedgerEngine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

sealed class CoordinationResult {
    data class Success(val operationId: String) : CoordinationResult()
    data class IdempotentReplay(val operationId: String) : CoordinationResult()
    data class Error(val message: String) : CoordinationResult()
}

@Singleton
open class TransactionCoordinator @Inject constructor(
    private val db: AppDatabase,
    private val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val ledgerEngine: LedgerEngine,
    private val syncManager: SyncManager? = null
) {
    internal var transactionRunner: suspend (suspend () -> Any) -> Any = { block -> db.withTransaction(block) }
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun getActiveClinicIdOrThrow(): String {
        val session = try { sessionManager.session.value } catch (_: Exception) { null }
        if (session != null && session.isAuthorized && session.activeClinicId.isNotBlank()) {
            return session.activeClinicId
        }
        val fallback = authManager.userProfile.value?.clinicId
        if (!fallback.isNullOrBlank()) {
            return fallback
        }
        throw IllegalStateException("SECURITY_VIOLATION: No active authorized ClinicSession found in TransactionCoordinator. Failing closed.")
    }

    private fun resolveActor(passedId: String, passedName: String): Pair<String, String> {
        return AuditActor.resolve(sessionManager, authManager, passedId, passedName)
    }

    suspend fun activateProcedure(
        operationId: String,
        procedureId: String,
        visitId: String,
        patientId: String,
        cost: Double,
        discount: Double,
        doctorId: String,
        doctorShare: Double,
        labFee: Double,
        doctorIdActor: String = "SYSTEM",
        doctorNameActor: String = "System Actor"
    ): CoordinationResult = transactionRunner {
        val existingAudit = db.auditLogDao().getByIdOnce(operationId)
        if (existingAudit != null) {
            return@transactionRunner CoordinationResult.IdempotentReplay(operationId)
        }

        val activeClinicId = getActiveClinicIdOrThrow()
        val (auditActorId, auditActorName) = resolveActor(doctorIdActor, doctorNameActor)

        val existingProc = db.clinicalProcedureDao().getByIdOnce(procedureId)
        val procToPush: ClinicalProcedureEntity
        if (existingProc != null) {
            val updatedProc = existingProc.copy(
                lifecycle = ProcedureLifecycle.ACTIVE,
                updatedAt = System.currentTimeMillis()
            )
            db.clinicalProcedureDao().upsert(updatedProc)
            procToPush = updatedProc
        } else {
            val newProc = ClinicalProcedureEntity(
                id = procedureId,
                visitId = visitId,
                toothNumber = 0,
                procedureType = ProcedureType.FILLING,
                lifecycle = ProcedureLifecycle.ACTIVE,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            db.clinicalProcedureDao().upsert(newProc)
            procToPush = newProc
        }
        val now = System.currentTimeMillis()
        db.pendingPushDao().insert(
            PendingPushEntity(
                id = procToPush.id,
                collection = "clinical_procedures",
                documentId = procToPush.id,
                clinicId = activeClinicId,
                dataJson = "",
                createdAt = now,
                isDelete = false
            )
        )

        val timestamp = System.currentTimeMillis()
        if (Piastres.fromPounds(cost) > 0 || Piastres.fromPounds(discount) > 0) {
            ledgerEngine.chargeForProcedure(
                recordId = procedureId,
                patientId = patientId,
                visitId = visitId,
                cost = cost,
                discount = discount,
                doctorId = doctorId,
                labFee = labFee,
                date = timestamp
            )
        }

        db.auditLogDao().insert(
            AuditLogEntity(
                id = operationId,
                clinicId = activeClinicId,
                doctorId = auditActorId,
                doctorName = auditActorName,
                patientId = patientId,
                action = AuditActions.ACTIVATE_PROCEDURE,
                entityType = "CLINICAL_PROCEDURE",
                entityId = procedureId,
                newValue = "ACTIVE",
                timestamp = timestamp
            )
        )


        CoordinationResult.Success(operationId)
    } as CoordinationResult

    suspend fun completeProcedure(
        operationId: String,
        procedureId: String,
        visitId: String,
        patientId: String,
        doctorIdActor: String = "SYSTEM",
        doctorNameActor: String = "System Actor"
    ): CoordinationResult = transactionRunner {
        val existingAudit = db.auditLogDao().getByIdOnce(operationId)
        if (existingAudit != null) {
            return@transactionRunner CoordinationResult.IdempotentReplay(operationId)
        }

        val activeClinicId = getActiveClinicIdOrThrow()
        val (auditActorId, auditActorName) = resolveActor(doctorIdActor, doctorNameActor)

        val existingProc = db.clinicalProcedureDao().getByIdOnce(procedureId)
        val procToPush: ClinicalProcedureEntity
        if (existingProc != null) {
            if (existingProc.lifecycle == ProcedureLifecycle.CANCELLED) {
                return@transactionRunner CoordinationResult.Error("Cannot complete a cancelled procedure.")
            }
            val updatedProc = existingProc.copy(
                lifecycle = ProcedureLifecycle.COMPLETED,
                updatedAt = System.currentTimeMillis()
            )
            db.clinicalProcedureDao().upsert(updatedProc)
            procToPush = updatedProc
        } else {
            val newProc = ClinicalProcedureEntity(
                id = procedureId,
                visitId = visitId,
                toothNumber = 0,
                procedureType = ProcedureType.FILLING,
                lifecycle = ProcedureLifecycle.COMPLETED,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            db.clinicalProcedureDao().upsert(newProc)
            procToPush = newProc
        }
        val nowComplete = System.currentTimeMillis()
        db.pendingPushDao().insert(
            PendingPushEntity(
                id = procToPush.id,
                collection = "clinical_procedures",
                documentId = procToPush.id,
                clinicId = activeClinicId,
                dataJson = "",
                createdAt = nowComplete,
                isDelete = false
            )
        )

        val timestamp = System.currentTimeMillis()
        db.auditLogDao().insert(
            AuditLogEntity(
                id = operationId,
                clinicId = activeClinicId,
                doctorId = auditActorId,
                doctorName = auditActorName,
                patientId = patientId,
                action = AuditActions.COMPLETE_PROCEDURE,
                entityType = "CLINICAL_PROCEDURE",
                entityId = procedureId,
                newValue = "COMPLETED",
                timestamp = timestamp
            )
        )


        CoordinationResult.Success(operationId)
    } as CoordinationResult

    suspend fun cancelProceduresWithRefund(
        operationId: String,
        procedureIds: List<String>,
        patientId: String,
        refundAmount: Double,
        reason: RefundReason,
        originalChargeAmount: Double = 0.0,
        retainedAmount: Double = 0.0,
        cancelCompleted: Boolean = false,
        reasonNote: String = "",
        doctorId: String = "",
        doctorIdActor: String = "SYSTEM",
        doctorNameActor: String = "System Actor"
    ): CoordinationResult {
        return try {
            transactionRunner {
                val existingAudit = db.auditLogDao().getByIdOnce(operationId)
                if (existingAudit != null) {
                    return@transactionRunner CoordinationResult.IdempotentReplay(operationId)
                }

                val activeClinicId = getActiveClinicIdOrThrow()
                val (auditActorId, auditActorName) = resolveActor(doctorIdActor, doctorNameActor)
                val timestamp = System.currentTimeMillis()

                if (reason == RefundReason.TREATMENT_CANCELLED && procedureIds.isEmpty()) {
                    return@transactionRunner CoordinationResult.Error("Validation failure: TREATMENT_CANCELLED requires selecting at least one procedure.")
                }

                if (retainedAmount < 0.0) {
                    return@transactionRunner CoordinationResult.Error("Validation failure: retainedAmount cannot be negative")
                }

                if (cancelCompleted && reasonNote.isBlank()) {
                    return@transactionRunner CoordinationResult.Error("Validation failure: a reason note is required to cancel a completed procedure")
                }

                // PART C: Atomic validation of ALL selected procedure IDs BEFORE any financial mutation
                val resolvedToothRecords = mutableListOf<ToothRecordEntity>()
                for (procId in procedureIds) {
                    val toothRecord = db.toothRecordDao().getByIdOnce(procId)
                    if (toothRecord == null) {
                        return@transactionRunner CoordinationResult.Error("Validation failure: Canonical procedure record not found for ID $procId")
                    }
                    val visit = db.visitDao().getByIdOnce(toothRecord.visitId)
                    if (visit == null || visit.isDeleted) {
                        return@transactionRunner CoordinationResult.Error("Validation failure: Associated visit not found for procedure $procId")
                    }
                    resolvedToothRecords.add(toothRecord)
                }

                // 1. Patient-level refund (committed only after all clinical procedures are successfully validated)
                if (Piastres.fromPounds(refundAmount) > 0) {
                    ledgerEngine.recordRefund(
                        refundId = "REF_$operationId",
                        patientId = patientId,
                        visitId = null,
                        amount = refundAmount,
                        doctorId = doctorId,
                        note = "Patient-level refund for treatment cancellation"
                    )
                }

                // 2. Process each resolved clinical procedure
                var retainedLeft = retainedAmount
                for (toothRecord in resolvedToothRecords) {
                    val procId = toothRecord.id
                    val existingProc = db.clinicalProcedureDao().getByIdOnce(procId)
                    val targetLifecycle = if (!cancelCompleted && (existingProc?.lifecycle == ProcedureLifecycle.COMPLETED || toothRecord.status == RecordStatus.COMPLETED)) {
                        ProcedureLifecycle.COMPLETED
                    } else if (reason == RefundReason.TREATMENT_CANCELLED || cancelCompleted) {
                        ProcedureLifecycle.CANCELLED
                    } else {
                        existingProc?.lifecycle ?: ProcedureLifecycle.ACTIVE
                    }

                    val clinicalProcEntity = ClinicalProcedureEntity(
                        id = procId,
                        visitId = toothRecord.visitId,
                        toothNumber = toothRecord.toothNumber,
                        procedureType = toothRecord.procedureType,
                        lifecycle = targetLifecycle,
                        createdAt = existingProc?.createdAt ?: toothRecord.updatedAt,
                        updatedAt = timestamp
                    )
                    db.clinicalProcedureDao().upsert(clinicalProcEntity)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = clinicalProcEntity.id,
                            collection = "clinical_procedures",
                            documentId = clinicalProcEntity.id,
                            clinicId = activeClinicId,
                            dataJson = "",
                            createdAt = timestamp,
                            isDelete = false
                        )
                    )

                    val targetRecordStatus = if (toothRecord.status == RecordStatus.COMPLETED && !cancelCompleted) {
                        RecordStatus.COMPLETED
                    } else if (reason == RefundReason.TREATMENT_CANCELLED || cancelCompleted) {
                        RecordStatus.CANCELLED
                    } else {
                        toothRecord.status
                    }
                    db.toothRecordDao().upsert(
                        toothRecord.copy(
                            status = targetRecordStatus,
                            updatedAt = timestamp
                        )
                    )

                    val charges = ledgerEngine.getLedgerByRecordIdOnce(procId).filter { !it.isDeleted && it.type == LedgerEntryType.CHARGE }
                    val chargeAmt = if (charges.isNotEmpty()) charges.sumOf { it.amount } else originalChargeAmount

                    if (targetLifecycle == ProcedureLifecycle.CANCELLED && Piastres.fromPounds(chargeAmt) > 0) {
                        val keep = minOf(retainedLeft, chargeAmt)
                        retainedLeft -= keep
                        val reverseAmt = chargeAmt - keep
                        if (Piastres.fromPounds(reverseAmt) > 0) {
                            ledgerEngine.reverseProcedureCharge(
                                procedureId = procId,
                                patientId = patientId,
                                visitId = toothRecord.visitId,
                                amount = reverseAmt,
                                doctorId = doctorId
                            )
                        }
                    }

                    db.auditLogDao().insert(
                        AuditLogEntity(
                            id = "${operationId}_$procId",
                            clinicId = activeClinicId,
                            doctorId = auditActorId,
                            doctorName = auditActorName,
                            patientId = patientId,
                            action = AuditActions.CANCEL_PROCEDURE,
                            entityType = "CLINICAL_PROCEDURE",
                            entityId = procId,
                            newValue = if (reasonNote.isBlank()) targetLifecycle.name else targetLifecycle.name + ": " + reasonNote,
                            timestamp = timestamp
                        )
                    )

                }

                CoordinationResult.Success(operationId)
            } as CoordinationResult
        } catch (e: IllegalStateException) {
            CoordinationResult.Error(e.message ?: "Refund error")
        } catch (e: Exception) {
            CoordinationResult.Error(e.message ?: "Unknown error")
        }
    }

    open suspend fun cancelProcedure(
        operationId: String,
        procedureId: String,
        visitId: String,
        patientId: String,
        originalChargeAmount: Double,
        retainedAmount: Double = 0.0,
        cancelCompleted: Boolean = false,
        reasonNote: String = "",
        reason: RefundReason? = null,
        refundAmount: Double = 0.0,
        refundSource: TransactionSource? = null,
        doctorId: String = "",
        doctorIdActor: String = "SYSTEM",
        doctorNameActor: String = "System Actor"
    ): CoordinationResult = cancelProceduresWithRefund(
        operationId = operationId,
        procedureIds = listOf(procedureId),
        patientId = patientId,
        refundAmount = refundAmount,
        reason = reason ?: RefundReason.TREATMENT_CANCELLED,
        originalChargeAmount = originalChargeAmount,
        retainedAmount = retainedAmount,
        cancelCompleted = cancelCompleted,
        reasonNote = reasonNote,
        doctorId = doctorId,
        doctorIdActor = doctorIdActor,
        doctorNameActor = doctorNameActor
    )

    suspend fun reactivateProcedure(
        operationId: String,
        procedureId: String,
        visitId: String,
        patientId: String,
        originalChargeAmount: Double = 0.0,
        doctorId: String = "",
        doctorIdActor: String = "SYSTEM",
        doctorNameActor: String = "System Actor"
    ): CoordinationResult = transactionRunner {
        val existingAudit = db.auditLogDao().getByIdOnce(operationId)
        if (existingAudit != null) {
            return@transactionRunner CoordinationResult.IdempotentReplay(operationId)
        }

        val activeClinicId = getActiveClinicIdOrThrow()
        val (auditActorId, auditActorName) = resolveActor(doctorIdActor, doctorNameActor)
        val timestamp = System.currentTimeMillis()

        val existingProc = db.clinicalProcedureDao().getByIdOnce(procedureId)
            ?: return@transactionRunner CoordinationResult.Error("Procedure not found for reactivation.")

        if (existingProc.lifecycle != ProcedureLifecycle.CANCELLED) {
            return@transactionRunner CoordinationResult.Error("Procedure is not cancelled.")
        }

        val updatedProc = existingProc.copy(
            lifecycle = ProcedureLifecycle.ACTIVE,
            updatedAt = timestamp
        )
        db.clinicalProcedureDao().upsert(updatedProc)
        db.pendingPushDao().insert(
            PendingPushEntity(
                id = updatedProc.id,
                collection = "clinical_procedures",
                documentId = updatedProc.id,
                clinicId = activeClinicId,
                dataJson = "",
                createdAt = timestamp,
                isDelete = false
            )
        )

        val existingToothRecord = db.toothRecordDao().getByIdOnce(procedureId)
        if (existingToothRecord != null) {
            db.toothRecordDao().upsert(
                existingToothRecord.copy(
                    status = RecordStatus.ACTIVE,
                    updatedAt = timestamp
                )
            )
        } else {
            db.toothRecordDao().upsert(
                ToothRecordEntity(
                    id = procedureId,
                    visitId = visitId,
                    clinicId = activeClinicId,
                    procedureType = existingProc.procedureType,
                    toothNumber = existingProc.toothNumber,
                    status = RecordStatus.ACTIVE,
                    updatedAt = timestamp
                )
            )
        }

        val toothRecord = db.toothRecordDao().getByIdOnce(procedureId)
            ?: ToothRecordEntity(
                id = procedureId,
                visitId = visitId,
                clinicId = activeClinicId,
                procedureType = existingProc.procedureType,
                toothNumber = existingProc.toothNumber,
                status = RecordStatus.ACTIVE,
                updatedAt = timestamp
            )

        val targetVisitId = toothRecord.visitId.ifBlank { null }
        ledgerEngine.chargeForProcedure(
            recordId = procedureId,
            patientId = patientId,
            visitId = targetVisitId,
            cost = toothRecord.cost,
            discount = toothRecord.discount,
            doctorId = toothRecord.doctorId,
            labFee = 0.0,
            labOrderId = null,
            date = if (toothRecord.creationTimestamp > 0L) toothRecord.creationTimestamp else timestamp
        )

        db.auditLogDao().insert(
            AuditLogEntity(
                id = operationId,
                clinicId = activeClinicId,
                doctorId = auditActorId,
                doctorName = auditActorName,
                patientId = patientId,
                action = AuditActions.REACTIVATE_PROCEDURE,
                entityType = "CLINICAL_PROCEDURE",
                entityId = procedureId,
                newValue = "ACTIVE",
                timestamp = timestamp
            )
        )

        CoordinationResult.Success(operationId)
    } as CoordinationResult

    suspend fun recordPayment(
        operationId: String,
        paymentId: String,
        patientId: String,
        visitId: String?,
        amount: Double,
        discount: Double = 0.0,
        source: TransactionSource = TransactionSource.CASH,
        note: String = "Payment",
        doctorIdActor: String = "SYSTEM",
        doctorNameActor: String = "System Actor"
    ): CoordinationResult = transactionRunner {
        val existingAudit = db.auditLogDao().getByIdOnce(operationId)
        if (existingAudit != null) {
            return@transactionRunner CoordinationResult.IdempotentReplay(operationId)
        }

        val activeClinicId = getActiveClinicIdOrThrow()

        if (!visitId.isNullOrBlank()) {
            val visitProcs = try { db.clinicalProcedureDao().getAllOnce().filter { it.visitId == visitId } } catch (_: Exception) { emptyList() }
            if (visitProcs.any { it.lifecycle == ProcedureLifecycle.CANCELLED }) {
                return@transactionRunner CoordinationResult.Error("PROCEDURE_CANCELLED: Cannot accept payment for a cancelled procedure. Reactivate first.")
            }
        }

        val timestamp = System.currentTimeMillis()
        if (Piastres.fromPounds(amount) > 0 || Piastres.fromPounds(discount) > 0) {
            ledgerEngine.recordPayment(
                paymentId = paymentId,
                operationId = operationId,
                patientId = patientId,
                visitId = visitId,
                amount = amount,
                discount = discount,
                doctorId = doctorIdActor,
                doctorName = doctorNameActor,
                source = source,
                note = note
            )
        }

        val payload = mapOf("paymentId" to paymentId, "amount" to amount.toString(), "operationId" to operationId)
        db.pendingPushDao().insert(
            PendingPushEntity(
                id = "PUSH_$operationId",
                collection = "ledger_entries",
                documentId = "PAY_$paymentId",
                clinicId = activeClinicId,
                dataJson = json.encodeToString(payload),
                createdAt = timestamp
            )
        )

        CoordinationResult.Success(operationId)
    } as CoordinationResult
}
