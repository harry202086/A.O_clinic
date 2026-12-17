package com.aoclinic.ui.screens

import android.app.Application
import android.database.Cursor
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.DatabaseRecoveryManager
import com.aoclinic.data.RecoverySummary
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.sync.SyncTables
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class TableHealthInfo(
    val tableName: String,
    val friendlyName: String,
    val localRowCount: Long,
    val outboxWaitingCount: Int,
    val localOnlyCount: Long,
    val lastPushTimestamp: Long?
)

data class SyncHealthUiState(
    val dbVersion: Int = 141,
    val corruptedFile: File? = null,
    val corruptedFileTimestamp: Long? = null,
    val isImported: Boolean = false,
    val tableMetrics: List<TableHealthInfo> = emptyList(),
    val recoverySummary: RecoverySummary? = null,
    val isLoading: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class SyncHealthViewModel @Inject constructor(
    application: Application,
    private val db: AppDatabase
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(SyncHealthUiState())
    val uiState: StateFlow<SyncHealthUiState> = _uiState.asStateFlow()

    init {
        refreshHealth()
    }

    fun refreshHealth() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val context = getApplication<Application>()
                val corruptedFile = DatabaseRecoveryManager.findCorruptedDatabase(context)
                val isImported = corruptedFile?.let { DatabaseRecoveryManager.isImported(context, it.name) } ?: false
                val corruptedTimestamp = corruptedFile?.lastModified()

                val supportDb = db.openHelper.readableDatabase
                val actualDbVersion = supportDb.version
                val pendingPushes = db.pendingPushDao().getAll()
                val syncPrefs = context.getSharedPreferences("ao_clinic_sync_meta", android.content.Context.MODE_PRIVATE)
                val metrics = mutableListOf<TableHealthInfo>()

                for (col in SyncTables.COLLECTIONS) {
                    var rowCount = -1L
                    var queryError = false
                    try {
                        val cursor: Cursor = supportDb.query("SELECT COUNT(*) FROM $col")
                        if (cursor.moveToFirst()) {
                            rowCount = cursor.getLong(0)
                        }
                        cursor.close()
                    } catch (_: Exception) {
                        queryError = true
                    }

                    val outboxCount = pendingPushes.count { it.collection == col && it.status.name != "SYNCED" }

                    var localOnlyCount = 0L
                    if (!queryError && rowCount > 0) {
                        try {
                            val syncStatusCursor = supportDb.query("SELECT COUNT(*) FROM $col WHERE syncStatus != 'SYNCED' AND syncStatus != 'COPIED'")
                            if (syncStatusCursor.moveToFirst()) {
                                localOnlyCount = syncStatusCursor.getLong(0)
                            }
                            syncStatusCursor.close()
                        } catch (_: Exception) {
                            localOnlyCount = outboxCount.toLong()
                        }
                    }

                    val lastPushTs = syncPrefs.getLong("last_push_$col", -1L).takeIf { it > 0 }

                    metrics.add(
                        TableHealthInfo(
                            tableName = col,
                            friendlyName = SyncTables.friendlyName(col),
                            localRowCount = rowCount,
                            outboxWaitingCount = outboxCount,
                            localOnlyCount = localOnlyCount,
                            lastPushTimestamp = lastPushTs
                        )
                    )
                }

                _uiState.update {
                    it.copy(
                        dbVersion = actualDbVersion,
                        corruptedFile = corruptedFile,
                        corruptedFileTimestamp = corruptedTimestamp,
                        isImported = isImported,
                        tableMetrics = metrics,
                        isLoading = false,
                        error = null
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = "${e.javaClass.simpleName}: ${e.message}") }
            }
        }
    }

    fun recoverCorruptedDatabase() {
        viewModelScope.launch(Dispatchers.IO) {
            val file = _uiState.value.corruptedFile ?: return@launch
            try {
                val context = getApplication<Application>()
                val summary = DatabaseRecoveryManager.recoverData(context, file, db)
                _uiState.update {
                    it.copy(
                        recoverySummary = summary,
                        corruptedFile = null,
                        isImported = true,
                        error = null
                    )
                }
                refreshHealth()
            } catch (e: Exception) {
                val errorMsg = "${e.javaClass.simpleName}: ${e.message}"
                Log.e("SyncHealthViewModel", "Recovery failed with exception", e)
                _uiState.update { it.copy(error = errorMsg) }
            }
        }
    }
}
