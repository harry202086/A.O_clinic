package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.AuditLogEntity
import com.aoclinic.data.repo.AuditRepository
import com.aoclinic.system.AccessPolicy
import com.aoclinic.system.Capability
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import javax.inject.Inject

@HiltViewModel
class AuditVm @Inject constructor(
    private val auditRepository: AuditRepository,
    private val sessionManager: SessionManager,
    private val accessPolicy: AccessPolicy
) : ViewModel() {

    val session: StateFlow<ClinicSession> get() = sessionManager.session

    val canViewAudit: StateFlow<Boolean> = sessionManager.session.map {
        accessPolicy.can(Capability.AUDIT_VIEW, it)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    val logs: StateFlow<List<AuditLogEntity>> = combine(
        auditRepository.allAuditLogsFlow(),
        _searchQuery
    ) { allLogs, query ->
        if (query.isBlank()) {
            allLogs.sortedByDescending { it.timestamp }
        } else {
            allLogs.filter {
                it.action.contains(query, ignoreCase = true) ||
                it.entityType.contains(query, ignoreCase = true) ||
                (it.patientId?.contains(query, ignoreCase = true) ?: false)
            }.sortedByDescending { it.timestamp }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }
}
