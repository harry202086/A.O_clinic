package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.system.AccessPolicy
import com.aoclinic.system.AuthManager
import com.aoclinic.system.Capability
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DebtorEntry(
    val patientId: String,
    val patientName: String,
    val debt: Double,
    val wallet: Double
)

@HiltViewModel
class DebtDetailsVm @Inject constructor(
    private val authManager: AuthManager,
    private val ledgerEngine: LedgerEngine,
    private val patientRepository: PatientRepository,
    private val sessionManager: SessionManager,
    private val accessPolicy: AccessPolicy
) : ViewModel() {

    val session: StateFlow<ClinicSession> get() = sessionManager.session

    val canViewDebts: StateFlow<Boolean> = sessionManager.session.map {
        accessPolicy.can(Capability.LEDGER_VIEW, it)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val debtors: StateFlow<List<DebtorEntry>> = authManager.userProfile
        .map { it?.clinicId ?: "" }
        .distinctUntilChanged()
        .flatMapLatest { cid ->
            combine(
                ledgerEngine.clinicFinanceFlow(cid),
                patientRepository.getAllNamesFlow()
            ) { financeMap, names ->
                val nameLookup = names.associate { it.id to it.name }
                financeMap.entries
                    .filter { it.value.debt > 0.01 }
                    .map { (pid, finance) ->
                        DebtorEntry(
                            patientId = pid,
                            patientName = nameLookup[pid] ?: pid,
                            debt = finance.debt,
                            wallet = finance.walletBalance
                        )
                    }
                    .sortedByDescending { it.debt }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            _isRefreshing.value = true
            _isRefreshing.value = false
        }
    }

    fun getActiveClinicId(): String = authManager.userProfile.value?.clinicId ?: "DEFAULT_CLINIC"
}
