package com.aoclinic.system

import com.aoclinic.data.db.PendingPushDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A singleton monitor that observes the pending push queue.
 * Provides a reactive count of actions waiting to be synced to the cloud.
 */
@Singleton
class PendingSyncMonitor @Inject constructor(
    private val pendingPushDao: PendingPushDao
) {
    // Isolated scope that lives as long as the Application
    private val monitorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Observable count of pending actions.
     * Starts with 0 and updates whenever the database table changes.
     */
    val pendingActionsCount: StateFlow<Int> = pendingPushDao.countFlow()
        .distinctUntilChanged()
        .stateIn(
            scope = monitorScope,
            started = SharingStarted.Eagerly,
            initialValue = 0
        )
}
