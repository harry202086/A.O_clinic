package com.aoclinic.system

import com.aoclinic.data.db.AppDatabase
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Simplified Logical Clock Provider.
 */
@Singleton
class LogicalClockProvider @Inject constructor(
    private val db: AppDatabase
) {
    private val mutex = Mutex()

    suspend fun nextClock(): Long = mutex.withLock {
        return System.currentTimeMillis()
    }

    suspend fun syncWithRemote(remoteClock: Long) = mutex.withLock {
        // No-op for simplified system
    }
}
