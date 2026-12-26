package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.PatientFinance
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.system.AccessPolicy
import com.aoclinic.system.AuthManager
import com.aoclinic.system.Capability
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
import com.aoclinic.usecase.finance.RecordPaymentUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private val accessPolicy: AccessPolicy,
    private val recordPaymentUseCase: RecordPaymentUseCase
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

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun clearErrorMessage() {
        _errorMessage.value = null
    }

    fun patientFinanceFlow(patientId: String): Flow<PatientFinance> = ledgerEngine.patientFinanceFlow(patientId)

    private val isRecordingQuick = java.util.concurrent.atomic.AtomicBoolean(false)
    fun recordQuickPayment(
        patientId: String,
        amount: Double,
        note: String,
        onSuccess: () -> Unit
    ) {
        if (!isRecordingQuick.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                recordPaymentUseCase(
                    patientId = patientId,
                    amount = amount,
                    discount = 0.0,
                    note = note.ifBlank { "Quick Payment" },
                    doctorId = "",
                    source = TransactionSource.CASH,
                    visitId = null
                )
                withContext(Dispatchers.Main) {
                    _errorMessage.value = null
                    onSuccess()
                }
            } catch (e: Exception) {
                android.util.Log.e("DebtDetailsVm", "Failed to record payment: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    _errorMessage.value = e.message ?: "Failed to record payment"
                }
            } finally {
                isRecordingQuick.set(false)
            }
        }
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            _isRefreshing.value = true
            _isRefreshing.value = false
        }
    }

    fun getActiveClinicId(): String = authManager.userProfile.value?.clinicId ?: "DEFAULT_CLINIC"
}
