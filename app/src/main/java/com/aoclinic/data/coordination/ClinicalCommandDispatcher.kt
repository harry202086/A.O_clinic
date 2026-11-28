package com.aoclinic.data.coordination

import javax.inject.Inject
import javax.inject.Singleton

sealed class ClinicalCommandResult {
    data class Success(val operationId: String) : ClinicalCommandResult()
    data class IdempotentReplay(val operationId: String) : ClinicalCommandResult()
    data class Error(val message: String) : ClinicalCommandResult()
}

@Singleton
class ClinicalCommandDispatcher @Inject constructor(
    private val transactionCoordinator: TransactionCoordinator
) {

    /**
     * Authoritative product workflow: Saving a procedure automatically makes it ACTIVE
     * and generates the canonical CHARGE fact once (idempotently).
     * The clinician does not need to manually manage PROPOSED/ACTIVATION wizard steps.
     */
    suspend fun saveProcedure(
        procedureId: String,
        visitId: String,
        patientId: String,
        cost: Double,
        discount: Double,
        doctorId: String,
        doctorShare: Double,
        labFee: Double
    ): ClinicalCommandResult {
        val operationId = "OP_SAVE_$procedureId"
        val result = transactionCoordinator.activateProcedure(
            operationId = operationId,
            procedureId = procedureId,
            visitId = visitId,
            patientId = patientId,
            cost = cost,
            discount = discount,
            doctorId = doctorId,
            doctorShare = 0.0,
            labFee = labFee
        )

        return when (result) {
            is CoordinationResult.Success -> ClinicalCommandResult.Success(result.operationId)
            is CoordinationResult.IdempotentReplay -> ClinicalCommandResult.IdempotentReplay(result.operationId)
            is CoordinationResult.Error -> ClinicalCommandResult.Error(result.message)
        }
    }

    /**
     * Authoritative product workflow: ACTIVE → DONE (COMPLETED)
     * Completes the procedure without generating duplicate charges.
     */
    suspend fun markProcedureDone(
        procedureId: String,
        visitId: String,
        patientId: String
    ): ClinicalCommandResult {
        val operationId = "OP_DONE_$procedureId"
        val result = transactionCoordinator.completeProcedure(
            operationId = operationId,
            procedureId = procedureId,
            visitId = visitId,
            patientId = patientId
        )

        return when (result) {
            is CoordinationResult.Success -> ClinicalCommandResult.Success(result.operationId)
            is CoordinationResult.IdempotentReplay -> ClinicalCommandResult.IdempotentReplay(result.operationId)
            is CoordinationResult.Error -> ClinicalCommandResult.Error(result.message)
        }
    }

    /**
     * Authoritative product workflow: DELETE
     * Safely removes the procedure from the clinical view while generating an append-only
     * corrective ledger reversal entry if financially active, without mutating or deleting historical ledger facts.
     */
    suspend fun deleteProcedure(
        procedureId: String,
        visitId: String,
        patientId: String,
        originalChargeAmount: Double,
        doctorId: String = ""
    ): ClinicalCommandResult {
        val operationId = "OP_DEL_$procedureId"
        val result = transactionCoordinator.cancelProcedure(
            operationId = operationId,
            procedureId = procedureId,
            visitId = visitId,
            patientId = patientId,
            originalChargeAmount = originalChargeAmount,
            doctorId = doctorId
        )

        return when (result) {
            is CoordinationResult.Success -> ClinicalCommandResult.Success(result.operationId)
            is CoordinationResult.IdempotentReplay -> ClinicalCommandResult.IdempotentReplay(result.operationId)
            is CoordinationResult.Error -> ClinicalCommandResult.Error(result.message)
        }
    }
}
