package com.aoclinic.data.db

enum class DatabaseDecision {
    OK, BELOW, ABOVE
}

object DatabaseGate {
    fun decide(onDiskVersion: Int, minSupported: Int, currentVersion: Int): DatabaseDecision {
        return when {
            onDiskVersion < minSupported -> DatabaseDecision.BELOW
            onDiskVersion > currentVersion -> DatabaseDecision.ABOVE
            else -> DatabaseDecision.OK
        }
    }
}
