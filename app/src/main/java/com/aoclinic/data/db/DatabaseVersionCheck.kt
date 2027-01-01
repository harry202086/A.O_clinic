package com.aoclinic.data.db

enum class DatabaseVersionDecision {
    OK,
    BELOW,
    ABOVE
}

object DatabaseVersionCheck {
    fun decide(onDiskVersion: Int, expected: Int): DatabaseVersionDecision {
        return when {
            onDiskVersion < expected -> DatabaseVersionDecision.BELOW
            onDiskVersion > expected -> DatabaseVersionDecision.ABOVE
            else -> DatabaseVersionDecision.OK
        }
    }
}
