package com.aoclinic.system

enum class PullAction {
    APPLY,
    SKIP
}

enum class PullDecision {
    APPLY,
    SKIP,
    CONFLICT
}

object PullPolicy {
    fun applyToothState(localUpdatedAt: Long?, remoteUpdatedAt: Long): Boolean {
        return localUpdatedAt == null || remoteUpdatedAt > localUpdatedAt
    }

    fun applyFact(localVersion: Long?, remoteVersion: Long): Boolean {
        return localVersion == null || remoteVersion > localVersion
    }

    fun canonicalProcedureDecision(localUpdatedAt: Long?, remoteUpdatedAt: Long, contentDiffers: Boolean): PullDecision {
        if (localUpdatedAt == null || remoteUpdatedAt > localUpdatedAt) {
            return PullDecision.APPLY
        }
        if (remoteUpdatedAt < localUpdatedAt) {
            return PullDecision.SKIP
        }
        return if (contentDiffers) PullDecision.CONFLICT else PullDecision.SKIP
    }
}
