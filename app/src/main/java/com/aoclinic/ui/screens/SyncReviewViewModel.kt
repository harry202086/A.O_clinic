package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.PendingPushDao
import com.aoclinic.data.db.PendingPushEntity
import com.aoclinic.data.db.PendingPushStatus
import com.aoclinic.data.db.SyncConflictDao
import com.aoclinic.data.sync.SyncTables
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SyncManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class SyncReviewViewModel(
    private val pendingPushDao: PendingPushDao,
    private val syncConflictDao: SyncConflictDao? = null,
    private val sessionManager: SessionManager? = null,
    private val syncManager: SyncManager? = null,
    private val enqueueSync: () -> Unit
) : ViewModel() {

    val reviewableItems: StateFlow<List<PendingPushEntity>> = pendingPushDao.getReviewableFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unresolvedConflictsCount: StateFlow<Int> = if (syncConflictDao != null && sessionManager != null) {
        sessionManager.session
            .flatMapLatest { session ->
                val clinicId = if (session.isAuthorized) session.activeClinicId else ""
                if (clinicId.isBlank()) flowOf(0)
                else syncConflictDao.unresolvedCount(clinicId)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    } else {
        MutableStateFlow(0)
    }

    val deniedMessage: StateFlow<String?> = if (syncManager != null) {
        syncManager.deniedCollections
            .map { SyncTables.deniedMessage(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    } else {
        MutableStateFlow(null)
    }

    fun retry(id: String) {
        viewModelScope.launch {
            pendingPushDao.updateStatus(id, PendingPushStatus.PENDING)
            enqueueSync()
        }
    }

    fun discard(id: String) {
        viewModelScope.launch {
            pendingPushDao.delete(id)
        }
    }
}
