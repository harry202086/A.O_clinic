package com.aoclinic.domain

import kotlinx.serialization.Serializable

@Serializable
enum class TreatmentPlanStatus {
    DRAFT, PRESENTED, ACCEPTED, IN_PROGRESS, COMPLETED, DECLINED, CANCELLED, EXPIRED
}

@Serializable
enum class SelectionPolicy {
    MUTUALLY_EXCLUSIVE
}

@Serializable
enum class PlannedTreatmentStatus {
    PLANNED, READY, EXECUTED, DECLINED, CANCELLED, SUPERSEDED
}

@Serializable
enum class MigrationMappingStatus {
    MAPPED, AMBIGUOUS, UNMAPPED
}

@Serializable
data class MigrationLineage(
    val sourceEntityType: String? = null,
    val sourceEntityId: String? = null,
    val sourceVersion: Long? = null,
    val migrationRunId: String? = null,
    val mappingStatus: MigrationMappingStatus = MigrationMappingStatus.UNMAPPED
)

sealed class TransitionValidationResult {
    object Valid : TransitionValidationResult()
    data class Invalid(
        val lifecycleType: String,
        val fromStatus: String,
        val toStatus: String,
        val errorCode: String,
        val reason: String
    ) : TransitionValidationResult()
}

object TreatmentPlanTransitionValidator {
    fun validate(from: TreatmentPlanStatus, to: TreatmentPlanStatus): TransitionValidationResult {
        val allowed = when (from) {
            TreatmentPlanStatus.DRAFT -> setOf(TreatmentPlanStatus.PRESENTED, TreatmentPlanStatus.CANCELLED)
            TreatmentPlanStatus.PRESENTED -> setOf(TreatmentPlanStatus.ACCEPTED, TreatmentPlanStatus.DECLINED, TreatmentPlanStatus.CANCELLED)
            TreatmentPlanStatus.ACCEPTED -> setOf(TreatmentPlanStatus.IN_PROGRESS, TreatmentPlanStatus.CANCELLED)
            TreatmentPlanStatus.IN_PROGRESS -> setOf(TreatmentPlanStatus.COMPLETED, TreatmentPlanStatus.CANCELLED)
            TreatmentPlanStatus.COMPLETED,
            TreatmentPlanStatus.DECLINED,
            TreatmentPlanStatus.CANCELLED,
            TreatmentPlanStatus.EXPIRED -> emptySet()
        }

        return if (to in allowed) {
            TransitionValidationResult.Valid
        } else {
            TransitionValidationResult.Invalid(
                lifecycleType = "TreatmentPlan",
                fromStatus = from.name,
                toStatus = to.name,
                errorCode = "INVALID_TREATMENT_PLAN_TRANSITION",
                reason = "Transition from ${from.name} to ${to.name} is not allowed by canonical transition contract."
            )
        }
    }
}

object PlannedTreatmentTransitionValidator {
    fun validate(from: PlannedTreatmentStatus, to: PlannedTreatmentStatus): TransitionValidationResult {
        if (to == PlannedTreatmentStatus.EXECUTED || from == PlannedTreatmentStatus.EXECUTED) {
            return TransitionValidationResult.Invalid(
                lifecycleType = "PlannedTreatment",
                fromStatus = from.name,
                toStatus = to.name,
                errorCode = "EXECUTED_REQUIRES_PERFORMED_PROCEDURE_LINEAGE",
                reason = "Transitions involving EXECUTED require explicit performed procedure lineage which is not implemented in this phase."
            )
        }

        val allowed = when (from) {
            PlannedTreatmentStatus.PLANNED -> setOf(
                PlannedTreatmentStatus.READY,
                PlannedTreatmentStatus.DECLINED,
                PlannedTreatmentStatus.CANCELLED,
                PlannedTreatmentStatus.SUPERSEDED
            )
            PlannedTreatmentStatus.READY -> setOf(
                PlannedTreatmentStatus.CANCELLED,
                PlannedTreatmentStatus.SUPERSEDED
            )
            PlannedTreatmentStatus.EXECUTED -> emptySet()
            PlannedTreatmentStatus.DECLINED,
            PlannedTreatmentStatus.CANCELLED,
            PlannedTreatmentStatus.SUPERSEDED -> emptySet()
        }

        return if (to in allowed) {
            TransitionValidationResult.Valid
        } else {
            TransitionValidationResult.Invalid(
                lifecycleType = "PlannedTreatment",
                fromStatus = from.name,
                toStatus = to.name,
                errorCode = "INVALID_PLANNED_TREATMENT_TRANSITION",
                reason = "Transition from ${from.name} to ${to.name} is not allowed by canonical transition contract."
            )
        }
    }
}
