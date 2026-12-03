package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.PendingPushDao
import com.aoclinic.data.db.PendingPushEntity
import com.aoclinic.data.db.PendingPushStatus
import com.aoclinic.data.db.SyncConflictDao
import com.aoclinic.data.db.SyncConflictEntity
import com.aoclinic.data.sync.SyncTables
import com.aoclinic.domain.ConflictResolver
import com.aoclinic.domain.ResolutionChoice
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
    private val conflictResolver: ConflictResolver? = null,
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

    val conflicts: StateFlow<List<SyncConflictEntity>> = if (conflictResolver != null && sessionManager != null) {
        sessionManager.session
            .flatMapLatest { session ->
                val clinicId = if (session.isAuthorized) session.activeClinicId else ""
                if (clinicId.isBlank()) flowOf(emptyList())
                else conflictResolver.unresolved(clinicId)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    } else {
        MutableStateFlow(emptyList())
    }

    private val _resolvingIds = MutableStateFlow<Set<String>>(emptySet())
    val resolvingIds: StateFlow<Set<String>> = _resolvingIds.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val deniedMessage: StateFlow<String?> = if (syncManager != null) {
        syncManager.deniedCollections
            .map { SyncTables.deniedMessage(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    } else {
        MutableStateFlow(null)
    }

    fun retry(id: String) {
        viewModelScope.launch {
            pendingPushDao.resetAttemptsAndStatus(id, PendingPushStatus.PENDING)
            enqueueSync()
        }
    }

    fun discard(id: String) {
        viewModelScope.launch {
            pendingPushDao.delete(id)
        }
    }

    fun resolve(conflictId: String, keep: ResolutionChoice) {
        if (conflictResolver == null) return
        if (_resolvingIds.value.contains(conflictId)) return
        _resolvingIds.update { it + conflictId }
        viewModelScope.launch {
            try {
                conflictResolver.resolve(conflictId, keep)
                _message.value = if (keep == ResolutionChoice.LOCAL) "Kept mine" else "Kept cloud version"
            } finally {
                _resolvingIds.update { it - conflictId }
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
