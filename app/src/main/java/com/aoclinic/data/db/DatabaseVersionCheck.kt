package com.aoclinic.data.db

enum class DatabaseVersionDecision {
    OK,
    BELOW,
    ABOVE
}

enum class CacheDecision {
    OK,
    CHECK,
    FRESH
}

object DatabaseVersionCheck {
    fun decide(onDiskVersion: Int, expected: Int): DatabaseVersionDecision {
        return when {
            onDiskVersion < expected -> DatabaseVersionDecision.BELOW
            onDiskVersion > expected -> DatabaseVersionDecision.ABOVE
            else -> DatabaseVersionDecision.OK
        }
    }

    fun decideFromCache(cachedVersion: Int?, fileExists: Boolean, expected: Int): CacheDecision {
        return when {
            cachedVersion == expected -> CacheDecision.OK
            !fileExists -> CacheDecision.FRESH
            else -> CacheDecision.CHECK
        }
    }
}
