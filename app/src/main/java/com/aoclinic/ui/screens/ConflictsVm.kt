package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.SyncConflictEntity
import com.aoclinic.domain.ConflictResolver
import com.aoclinic.domain.ResolutionChoice
import com.aoclinic.system.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ConflictsVm @Inject constructor(
    private val conflictResolver: ConflictResolver,
    private val sessionManager: SessionManager
) : ViewModel() {

    val conflicts: StateFlow<List<SyncConflictEntity>> = sessionManager.session
        .flatMapLatest { session ->
            val clinicId = if (session.isAuthorized) session.activeClinicId else ""
            if (clinicId.isBlank()) flowOf(emptyList())
            else conflictResolver.unresolved(clinicId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _resolvingIds = MutableStateFlow<Set<String>>(emptySet())
    val resolvingIds: StateFlow<Set<String>> = _resolvingIds.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun resolve(conflictId: String, keep: ResolutionChoice) {
        if (_resolvingIds.value.contains(conflictId)) return
        _resolvingIds.update { it + conflictId }
        viewModelScope.launch {
            try {
                conflictResolver.resolve(conflictId, keep)
                _message.value = if (keep == ResolutionChoice.LOCAL) "تم الحفاظ على نسخة هذا الهاتف" else "تم الحفاظ على نسخة الهاتف الآخر"
            } finally {
                _resolvingIds.update { it - conflictId }
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
