package com.aoclinic.system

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
}
