package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.PendingPushDao
import com.aoclinic.data.db.PendingPushEntity
import com.aoclinic.data.db.PendingPushStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SyncReviewViewModel(
    private val pendingPushDao: PendingPushDao,
    private val enqueueSync: () -> Unit
) : ViewModel() {

    val reviewableItems: StateFlow<List<PendingPushEntity>> = pendingPushDao.getReviewableFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
