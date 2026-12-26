package com.aoclinic.ui.screens.payments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.AuditLogEntity
import com.aoclinic.data.db.LedgerEntry
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.PatientFinance
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.system.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class PatientPaymentsVm @Inject constructor(
    private val ledgerEngine: LedgerEngine,
    private val patientRepo: PatientRepository,
    private val sessionManager: SessionManager,
    private val db: AppDatabase
) : ViewModel() {

    private val _patientId = MutableStateFlow("")

    fun init(patientId: String) {
        _patientId.value = patientId
    }

    private val activeClinicIdFlow = sessionManager.session
        .map { session ->
            if (session.isAuthorized && session.activeClinicId.isNotBlank()) session.activeClinicId else ""
        }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val patient: StateFlow<PatientEntity?> = _patientId.flatMapLatest { pid ->
        if (pid.isBlank()) flowOf(null)
        else patientRepo.patientFlow(pid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val finance: StateFlow<PatientFinance> = _patientId.flatMapLatest { pid ->
        if (pid.isBlank()) flowOf(PatientFinance())
        else ledgerEngine.patientFinanceFlow(pid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PatientFinance())

    @OptIn(ExperimentalCoroutinesApi::class)
    val entries: StateFlow<List<LedgerEntry>> = _patientId.flatMapLatest { pid ->
        if (pid.isBlank()) flowOf(emptyList())
        else ledgerEngine.patientEntriesFlow(pid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val auditLogs: StateFlow<List<AuditLogEntity>> = combine(activeClinicIdFlow, _patientId) { cid, pid ->
        cid to pid
    }.flatMapLatest { (cid, pid) ->
        if (cid.isBlank() || pid.isBlank()) flowOf(emptyList())
        else db.auditLogDao().forPatient(cid, pid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rows: StateFlow<List<PaymentRow>> = combine(entries, auditLogs) { eList, aList ->
        mapPaymentRows(eList, aList)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val summary: StateFlow<PaymentSummary> = rows.map {
        summarizePayments(it)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PaymentSummary(0, 0.0, 0.0))
}
