package com.aoclinic.data.coordination

import androidx.room.withTransaction
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.domain.Piastres
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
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
class TransactionCoordinator @Inject constructor(
    private val db: AppDatabase,
    private val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val ledgerEngine: LedgerEngine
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

        val existingProc = db.clinicalProcedureDao().getByIdOnce(procedureId)
        if (existingProc != null) {
            val updatedProc = existingProc.copy(
                lifecycle = ProcedureLifecycle.ACTIVE,
                updatedAt = System.currentTimeMillis()
            )
            db.clinicalProcedureDao().upsert(updatedProc)
        } else {
            db.clinicalProcedureDao().upsert(
                ClinicalProcedureEntity(
                    id = procedureId,
                    visitId = visitId,
                    toothNumber = 0,
                    procedureType = ProcedureType.FILLING,
                    lifecycle = ProcedureLifecycle.ACTIVE,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }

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
                doctorId = doctorIdActor,
                doctorName = doctorNameActor,
                patientId = patientId,
                action = "ACTIVATE_PROCEDURE",
                entityType = "CLINICAL_PROCEDURE",
                entityId = procedureId,
                newValue = "ACTIVE",
                timestamp = timestamp
            )
        )

        val currentUid = authManager.currentUid ?: ""

        val payload = mapOf("procedureId" to procedureId, "visitId" to visitId, "cost" to cost.toString(), "operationId" to operationId)
        db.pendingPushDao().insert(
            PendingPushEntity(
                id = "PUSH_$operationId",
                uid = currentUid,
                collection = "clinical_procedures",
                documentId = procedureId,
                dataJson = json.encodeToString(payload),
                clinicId = activeClinicId,
                createdAt = timestamp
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

        val existingProc = db.clinicalProcedureDao().getByIdOnce(procedureId)
        if (existingProc != null) {
            if (existingProc.lifecycle == ProcedureLifecycle.CANCELLED) {
                return@transactionRunner CoordinationResult.Error("Cannot complete a cancelled procedure.")
            }
            val updatedProc = existingProc.copy(
                lifecycle = ProcedureLifecycle.COMPLETED,
                updatedAt = System.currentTimeMillis()
            )
            db.clinicalProcedureDao().upsert(updatedProc)
        } else {
            db.clinicalProcedureDao().upsert(
                ClinicalProcedureEntity(
                    id = procedureId,
                    visitId = visitId,
                    toothNumber = 0,
                    procedureType = ProcedureType.FILLING,
                    lifecycle = ProcedureLifecycle.COMPLETED,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }

        val timestamp = System.currentTimeMillis()
        db.auditLogDao().insert(
            AuditLogEntity(
                id = operationId,
                doctorId = doctorIdActor,
                doctorName = doctorNameActor,
                patientId = patientId,
                action = "COMPLETE_PROCEDURE",
                entityType = "CLINICAL_PROCEDURE",
                entityId = procedureId,
                newValue = "COMPLETED",
                timestamp = timestamp
            )
        )

        val currentUid = authManager.currentUid ?: ""

        val payload = mapOf("procedureId" to procedureId, "lifecycle" to "COMPLETED", "operationId" to operationId)
        db.pendingPushDao().insert(
            PendingPushEntity(
                id = "PUSH_$operationId",
                uid = currentUid,
                collection = "clinical_procedures",
                documentId = procedureId,
                dataJson = json.encodeToString(payload),
                clinicId = activeClinicId,
                createdAt = timestamp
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
                            doctorId = doctorIdActor,
                            doctorName = doctorNameActor,
                            patientId = patientId,
                            action = "CANCEL_PROCEDURE",
                            entityType = "CLINICAL_PROCEDURE",
                            entityId = procId,
                            newValue = if (reasonNote.isBlank()) targetLifecycle.name else targetLifecycle.name + ": " + reasonNote,
                            timestamp = timestamp
                        )
                    )

                    val currentUid = authManager.currentUid ?: ""
                    val payload = mapOf("procedureId" to procId, "lifecycle" to targetLifecycle.name, "operationId" to operationId)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = "PUSH_${operationId}_$procId",
                            uid = currentUid,
                            collection = "clinical_procedures",
                            documentId = procId,
                            dataJson = json.encodeToString(payload),
                            clinicId = activeClinicId,
                            createdAt = timestamp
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

    suspend fun cancelProcedure(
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

        db.auditLogDao().insert(
            AuditLogEntity(
                id = operationId,
                doctorId = doctorIdActor,
                doctorName = doctorNameActor,
                patientId = patientId,
                action = "REACTIVATE_PROCEDURE",
                entityType = "CLINICAL_PROCEDURE",
                entityId = procedureId,
                newValue = "ACTIVE",
                timestamp = timestamp
            )
        )

        val currentUid = authManager.currentUid ?: ""
        val payload = mapOf("procedureId" to procedureId, "lifecycle" to "ACTIVE", "operationId" to operationId)
        db.pendingPushDao().insert(
            PendingPushEntity(
                id = "PUSH_$operationId",
                uid = currentUid,
                collection = "clinical_procedures",
                documentId = procedureId,
                dataJson = json.encodeToString(payload),
                clinicId = activeClinicId,
                createdAt = timestamp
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
        if (Piastres.fromPounds(amount) > 0) {
            ledgerEngine.recordPayment(
                paymentId = paymentId,
                patientId = patientId,
                visitId = visitId,
                amount = amount,
                source = source,
                note = note
            )
        }

        db.auditLogDao().insert(
            AuditLogEntity(
                id = operationId,
                doctorId = doctorIdActor,
                doctorName = doctorNameActor,
                patientId = patientId,
                action = "RECORD_PAYMENT",
                entityType = "LEDGER",
                entityId = paymentId,
                newValue = amount.toString(),
                timestamp = timestamp
            )
        )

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
