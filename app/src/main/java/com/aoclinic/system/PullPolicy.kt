package com.aoclinic.system

import com.aoclinic.data.db.CanonicalPlannedTreatmentEntity
import com.aoclinic.domain.PlannedTreatmentStatus
import com.aoclinic.domain.PlannedTreatmentTransitionValidator
import com.aoclinic.domain.TransitionValidationResult

enum class PullAction {
    APPLY,
    SKIP
}

object PullPolicy {
    fun applyToothState(localUpdatedAt: Long?, remoteUpdatedAt: Long): Boolean {
        return localUpdatedAt == null || remoteUpdatedAt > localUpdatedAt
    }

    fun applyFact(localVersion: Long?, remoteVersion: Long): Boolean {
        return localVersion == null || remoteVersion > localVersion
    }

    fun plannedTreatmentAction(
        local: CanonicalPlannedTreatmentEntity?,
        remote: CanonicalPlannedTreatmentEntity
    ): PullAction {
        if (local == null) {
            return PullAction.APPLY
        }
        if (local.status == PlannedTreatmentStatus.EXECUTED) {
            return if (remote.version > local.version && remote.status == PlannedTreatmentStatus.EXECUTED) {
                PullAction.APPLY
            } else {
                PullAction.SKIP
            }
        }
        if (remote.version < local.version) {
            return PullAction.SKIP
        }
        if (local.status == remote.status) {
            return PullAction.APPLY
        }
        val validation = PlannedTreatmentTransitionValidator.validate(local.status, remote.status)
        return if (validation is TransitionValidationResult.Valid) {
            PullAction.APPLY
        } else {
            PullAction.SKIP
        }
    }
}
