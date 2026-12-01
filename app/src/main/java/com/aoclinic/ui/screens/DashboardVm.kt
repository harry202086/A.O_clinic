package com.aoclinic.ui.screens

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.aoclinic.usecase.clinical.UpsertMediaUseCase
import com.aoclinic.usecase.finance.RecordPaymentUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

data class DebtorInfo(
    val patientId: String,
    val patientName: String,
    val debt: Double
)

data class DashboardUiState(
    val userProfile: UserProfile? = null,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val appointments: List<AppointmentEntity> = emptyList(),
    val todayAppts: List<AppointmentEntity> = emptyList(),
    val totalPatients: Int = 0,
    val labOrders: List<LabOrderEntity> = emptyList(),
    val financialSummary: FinancialSummary = FinancialSummary(),
    val todayTransactions: List<LedgerEntry> = emptyList(),
    val latestTransactions: List<LedgerEntry> = emptyList(),
    val activeVisits: List<VisitEntity> = emptyList(),
    val debtorsList: List<DebtorInfo> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<PatientEntity> = emptyList(),
    val revenueChangePct: Int = 0,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class DashboardVm @Inject constructor(
    private val auth: AuthManager,
    private val syncManager: SyncManager,
    private val sessionManager: SessionManager,
    private val errorManager: GlobalErrorManager,
    private val patientRepo: PatientRepository,
    private val appointmentRepo: AppointmentRepository,
    private val clinicalRepo: ClinicalRepository,
    private val labOrderRepo: LabOrderRepository,
    private val ledgerEngine: LedgerEngine,
    private val mediaManager: MediaStoreManager,
    private val recordPaymentUseCase: RecordPaymentUseCase,
    private val upsertMediaUseCase: UpsertMediaUseCase,
    private val security: SecurityManager,
    private val backupSecretStore: BackupSecretStore
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val userProfile: StateFlow<UserProfile?> = auth.userProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val lastBackupTime: StateFlow<Long> = security.lastBackupTimeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    fun hasBackupPassword(): Boolean = backupSecretStore.hasPassword()

    fun getBackupTreeUri(): String? = backupSecretStore.getTreeUri()

    val syncStatus: StateFlow<SyncStatus> = syncManager.syncStatus
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SyncStatus.SYNCED)

    private val activeClinicIdFlow = sessionManager.session
        .map { session ->
            if (session.isAuthorized && session.activeClinicId.isNotBlank()) session.activeClinicId else ""
        }
        .distinctUntilChanged()

    private val allPatients = activeClinicIdFlow
        .flatMapLatest { cid ->
            if (cid.isBlank()) flowOf(emptyList()) else patientRepo.patientsFlow(cid)
        }

    val debtorsList: StateFlow<List<DebtorInfo>> = activeClinicIdFlow
        .flatMapLatest { cid ->
            if (cid.isBlank()) flowOf(emptyList())
            else combine(ledgerEngine.clinicFinanceFlow(cid), allPatients) { financeMap, patients ->
                val pMap = patients.associateBy { it.id }
                financeMap.entries
                    .filter { it.value.debt > 0.01 }
                    .map { (pid, finance) ->
                        DebtorInfo(
                            patientId = pid,
                            patientName = pMap[pid]?.name ?: "Patient ${pid.take(4)}",
                            debt = finance.debt
                        )
                    }
                    .sortedByDescending { it.debt }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalPatients: StateFlow<Int> = allPatients.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val todayAppts: StateFlow<List<AppointmentEntity>> = appointmentRepo.allAppointmentsFlow()
        .map { all ->
            val nowCal = Calendar.getInstance()
            nowCal.set(Calendar.HOUR_OF_DAY, 0); nowCal.set(Calendar.MINUTE, 0); nowCal.set(Calendar.SECOND, 0); nowCal.set(Calendar.MILLISECOND, 0)
            val now = nowCal.timeInMillis
            val endOfToday = now + 86400000L
            all.filter { it.date in now until endOfToday }.sortedBy { it.date }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val financialSummary: StateFlow<FinancialSummary> = ledgerEngine.clinicEntriesFlow()
        .map { all ->
            val startOfToday = getCurrentStartOfToday()
            val dayMillis = 86400000L
            
            // Calculate daily data for last 7 days
            val dailyRevenue = (0..6).map { dayOffset ->
                val dayStart = startOfToday - (6 - dayOffset) * dayMillis
                val dayEnd = dayStart + dayMillis
                val dayPayments = all.filter { it.date in dayStart until dayEnd && it.type == LedgerEntryType.PAYMENT && it.source != TransactionSource.WALLET }.sumOf { it.amount }
                val dayRefunds = all.filter { it.date in dayStart until dayEnd && it.type == LedgerEntryType.REFUND }.sumOf { it.amount }
                (dayPayments - dayRefunds).coerceAtLeast(0.0)
            }

            val todayIncome = dailyRevenue.last()
            val yesterdayIncome = dailyRevenue.getOrNull(5) ?: 0.0
            val changePct = if (yesterdayIncome > 0) (((todayIncome - yesterdayIncome) / yesterdayIncome) * 100).toInt() else 0

            FinancialSummary(
                totalIncome = todayIncome,
                dailyData = dailyRevenue,
                totalPaid = all.filter { it.type == LedgerEntryType.PAYMENT }.sumOf { it.amount },
                totalRemaining = 0.0, // Calculated elsewhere if needed
                revenueChangePct = changePct
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FinancialSummary())

    val activeVisits: StateFlow<List<VisitEntity>> = auth.userProfile.map { it?.clinicId ?: "" }.distinctUntilChanged()
        .flatMapLatest { cid -> if (cid.isBlank()) flowOf(emptyList()) else clinicalRepo.allVisitsFlow(cid) }
        .map { visits -> 
            val startOfToday = getCurrentStartOfToday()
            visits.filter { it.visitDate >= startOfToday && !it.isClosed && it.status != EncounterStatus.COMPLETED && it.status != EncounterStatus.UNKNOWN }.sortedByDescending { it.visitDate }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val labOrders: StateFlow<List<LabOrderEntity>> = auth.userProfile.map { it?.clinicId ?: "" }
        .distinctUntilChanged()
        .flatMapLatest { cid -> if (cid.isBlank()) flowOf(emptyList()) else labOrderRepo.allLabOrdersFlowForClinic(cid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun getCurrentStartOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val todayTransactions: StateFlow<List<LedgerEntry>> = ledgerEngine.clinicEntriesFlow()
        .map { all -> 
            val start = getCurrentStartOfToday()
            all.filter { it.date >= start }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestTransactions: StateFlow<List<LedgerEntry>> = ledgerEngine.clinicEntriesFlow()
        .map { it.take(20) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchResults: StateFlow<List<PatientEntity>> = _searchQuery
        .debounce(300)
        .flatMapLatest { query ->
            if (query.length < 2) flowOf(emptyList()) else patientRepo.searchPatientsFlow(query)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val uiState: StateFlow<DashboardUiState> = combine(
        userProfile, syncStatus, todayAppts, totalPatients, 
        activeVisits, labOrders, debtorsList, _searchQuery, 
        searchResults, todayTransactions, latestTransactions, 
        financialSummary, _errorMessage
    ) { array ->
        val fin = array[11] as FinancialSummary
        @Suppress("UNCHECKED_CAST")
        DashboardUiState(
            userProfile = array[0] as? UserProfile,
            syncStatus = array[1] as SyncStatus,
            todayAppts = array[2] as List<AppointmentEntity>,
            totalPatients = array[3] as Int,
            activeVisits = array[4] as List<VisitEntity>,
            labOrders = array[5] as List<LabOrderEntity>,
            debtorsList = array[6] as List<DebtorInfo>,
            searchQuery = array[7] as String,
            searchResults = array[8] as List<PatientEntity>,
            todayTransactions = array[9] as List<LedgerEntry>,
            latestTransactions = array[10] as List<LedgerEntry>,
            financialSummary = fin,
            revenueChangePct = (fin as? FinancialSummary)?.revenueChangePct ?: 0,
            errorMessage = array[12] as? String
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardUiState(isLoading = true))

    init {
        viewModelScope.launch(Dispatchers.IO) {
            errorManager.errors.collect { error ->
                _errorMessage.value = error.message
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun deleteVisit(visitId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                clinicalRepo.deleteVisit(visitId)
            } catch (e: Exception) {
                errorManager.reportError(AppError.DatabaseError("Failed to delete visit", e))
            }
        }
    }

    fun handleCapturedImage(uri: Uri, visitId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val fileName = mediaManager.saveImageToVisit(visitId, uri)
                if (fileName.isNotEmpty()) {
                    val media = MediaEntity(
                        id = IdGenerator.media(),
                        visitId = visitId,
                        fileName = fileName,
                        category = "Clinical",
                        createdAt = System.currentTimeMillis()
                    )
                    upsertMediaUseCase(media)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    private val isRecordingQuick = AtomicBoolean(false)
    fun recordQuickPayment(patientId: String, amount: Double, discount: Double, source: TransactionSource) {
        if (!isRecordingQuick.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                recordPaymentUseCase(
                    patientId = patientId,
                    amount = amount,
                    discount = discount,
                    note = "Quick Payment",
                    doctorId = auth.userProfile.value?.uid ?: "",
                    source = source,
                    visitId = null
                )
            } finally {
                isRecordingQuick.set(false)
            }
        }
    }
}
