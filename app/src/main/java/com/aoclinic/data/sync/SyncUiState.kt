package com.aoclinic.data.sync

import com.aoclinic.system.SyncStatus

data class SyncUiState(
    val status: SyncStatus,
    val pendingCount: Int
)
