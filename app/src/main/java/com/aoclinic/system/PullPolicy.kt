package com.aoclinic.system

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

    fun canonicalProcedureDecision(localUpdatedAt: Long?, remoteUpdatedAt: Long, contentDiffers: Boolean, hasPendingLocalPush: Boolean): PullDecision {
        if (localUpdatedAt == null) {
            return PullDecision.APPLY
        }
        if (hasPendingLocalPush && contentDiffers) {
            // a CONFLICT row for this collection never surfaces, because ConflictResolver.unresolved keeps only appointments and patients and has no resolve branch for it, so the document would freeze with no way to fix it; SKIP lets the pending local write land.
            return PullDecision.SKIP
        }
        if (remoteUpdatedAt > localUpdatedAt) {
            return PullDecision.APPLY
        }
        if (remoteUpdatedAt < localUpdatedAt) {
            return PullDecision.SKIP
        }
        return if (contentDiffers) PullDecision.CONFLICT else PullDecision.SKIP
    }
}
