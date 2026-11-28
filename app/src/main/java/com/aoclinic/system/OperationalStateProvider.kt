package com.aoclinic.system

import com.aoclinic.data.db.AppDatabase
import com.aoclinic.domain.OperationalState
import com.aoclinic.domain.RecoveryUiMessage
import kotlinx.coroutines.flow.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * OPERATIONAL RESILIENCE UX.
 */
@Singleton
class OperationalStateProvider @Inject constructor(
    private val networkMonitor: NetworkMonitor,
    private val syncManager: SyncManager
) {

    val state: Flow<OperationalState> = combine(
        networkMonitor.isOnline,
        syncManager.isSynced
    ) { online, synced ->
        when {
            !online -> OperationalState.OFFLINE_SAFE
            !synced -> OperationalState.SYNCING
            else -> OperationalState.ONLINE
        }
    }.distinctUntilChanged()

    val recoveryMessages: Flow<List<RecoveryUiMessage>> = flowOf(emptyList())
}
