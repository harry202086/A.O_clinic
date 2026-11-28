package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.data.repo.ToothRecordRepository
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.aoclinic.usecase.patient.UpsertPatientUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class DashboardStats(
    val totalPatients: Int = 0,
    val upcomingAppointments: Int = 0,
    val monthlyVisits: Int = 0
)

enum class PatientFormMode { ADD, EDIT }

data class PatientFormUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    val saveSuccessPatientId: String? = null,
    val initialPatient: PatientEntity? = null,
    val selectedRelative: PatientEntity? = null
)

data class PatientDisplayModel(
    val patient: PatientEntity,
    val totalDebt: Double,
    val walletBalance: Double,
    val lastVisitDate: Long,
    val hasActiveCase: Boolean
)

@HiltViewModel
@Suppress("DEPRECATION_ERROR")
class PatientsVm @Inject constructor(
    private val patientRepo: PatientRepository,
    private val clinicalRepo: ClinicalRepository,
    private val toothRecordRepo: ToothRecordRepository,
    private val appointmentRepo: AppointmentRepository,
    private val ledgerEngine: LedgerEngine,
    val authManager: AuthManager,
    private val upsertPatientUseCase: UpsertPatientUseCase,
    private val sessionManager: SessionManager,
    private val accessPolicy: AccessPolicy
) : ViewModel() {
    val query = MutableStateFlow("")
    val selectedSmartFilter = MutableStateFlow(PatientFilter.ALL)
    val sortMode = MutableStateFlow(SortMode.LAST_VISIT)
    val onlyWithWallets = MutableStateFlow(false)
    
    val userProfile = authManager.userProfile

    val canEditClinical: StateFlow<Boolean> = sessionManager.session
        .map { session -> accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val _allPatients = userProfile
        .flatMapLatest { profile ->
            val cid = profile?.clinicId ?: ""
            if (cid.isBlank()) flowOf(emptyList())
            else patientRepo.patientsFlow(cid)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _clinicDoctors = MutableStateFlow<List<UserProfile>>(emptyList())
    val clinicDoctors = _clinicDoctors.asStateFlow()

    fun loadClinicDoctors() {
        viewModelScope.launch(Dispatchers.IO) {
            val clinicId = authManager.sessionManager?.session?.value?.activeClinicId.takeIf { !it.isNullOrBlank() }
                ?: userProfile.value?.clinicId
                ?: return@launch
            _clinicDoctors.value = authManager.getClinicStaff(clinicId).filter { 
                it.role == UserRole.OWNER || it.role == UserRole.SPECIALIST 
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val patients: StateFlow<List<PatientDisplayModel>> = userProfile
        .distinctUntilChanged { old, new -> old?.clinicId == new?.clinicId }
        .flatMapLatest { profile ->
            val cid = profile?.clinicId ?: ""
            if (cid.isBlank()) return@flatMapLatest flowOf(emptyList())
            combine(
                _allPatients,
                ledgerEngine.clinicFinanceFlow(cid),
                toothRecordRepo.getActiveCasePatientIds(cid).onStart { emit(emptyList()) },
                clinicalRepo.getPatientLastVisits(cid).onStart { emit(emptyList()) },
                combine(query, selectedSmartFilter, sortMode) { q, f, s -> Triple(q, f, s) }
            ) { all, financeMap, activePatientIds, lastVisits, (q, filter, sort) ->
                val activeLookup = activePatientIds.toSet()
                val visitLookup = lastVisits.associate { it.patientId to it.lastVisitDate }

                all.map { p ->
                    val finance = financeMap[p.id] ?: PatientFinance(p.id)
                    PatientDisplayModel(
                        patient = p,
                        totalDebt = finance.debt,
                        walletBalance = finance.walletBalance,
                        lastVisitDate = maxOf(p.lastVisitDate, visitLookup[p.id] ?: 0L),
                        hasActiveCase = activeLookup.contains(p.id)
                    )
                }.filter { p ->
                    val matchesQuery = q.isBlank() ||
                        p.patient.name.contains(q, true) ||
                        p.patient.phone.contains(q, true)
                    val matchesFilter = when (filter) {
                        PatientFilter.ALL -> true
                        PatientFilter.WITH_DEBT -> p.totalDebt > 0.1
                        PatientFilter.WITH_WALLET -> p.walletBalance > 0.1
                        PatientFilter.ACTIVE -> p.hasActiveCase
                        PatientFilter.VIP -> p.patient.tags.contains("VIP", true)
                        PatientFilter.MEDICAL_ALERT -> p.patient.hasHeartDisease || p.patient.hasAllergy ||
                            p.patient.isOnBloodThinners || p.patient.hasDiabetes ||
                            p.patient.hasHepatitis || p.patient.hasPregnancy
                        PatientFilter.NO_VISIT_30 -> {
                            val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
                            p.lastVisitDate > 0 && p.lastVisitDate < thirtyDaysAgo
                        }
                    }
                    matchesQuery && matchesFilter
                }.sortedWith(when (sort) {
                    SortMode.NAME_AZ -> compareBy { it.patient.name }
                    SortMode.NAME_ZA -> compareByDescending { it.patient.name }
                    SortMode.LAST_VISIT -> compareByDescending { it.lastVisitDate }
                    SortMode.HIGHEST_DEBT -> compareByDescending { it.totalDebt }
                })
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val stats: StateFlow<DashboardStats> = combine(
        patients,
        appointmentRepo.allAppointmentsFlow()
    ) { pList, appts ->
        DashboardStats(
            totalPatients = pList.size,
            upcomingAppointments = appts.size,
            monthlyVisits = 0
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardStats())

    fun setQuery(newQuery: String) {
        query.value = newQuery
    }
    
    fun setSmartFilter(filter: PatientFilter) {
        selectedSmartFilter.value = filter
    }

    fun setSortMode(mode: SortMode) {
        sortMode.value = mode
    }

    // Patient Form State & Logic
    private val _navigateToVisitAfterSave = MutableStateFlow(false)
    val navigateToVisitAfterSave = _navigateToVisitAfterSave.asStateFlow()

    private val _formState = MutableStateFlow(PatientFormUiState())
    val formState = _formState.asStateFlow()

    fun loadPatient(patientId: String?) {
        if (patientId == null) {
            _formState.value = PatientFormUiState()
            return
        }
        viewModelScope.launch {
            _formState.value = _formState.value.copy(isLoading = true, error = null)
            try {
                val p = patientRepo.getPatientByIdOnce(patientId)
                _formState.value = _formState.value.copy(isLoading = false, initialPatient = p)
            } catch (e: Exception) {
                _formState.value = _formState.value.copy(isLoading = false, error = e.localizedMessage)
            }
        }
    }

    fun savePatient(
        mode: PatientFormMode,
        name: String,
        age: String,
        phone: String,
        address: String,
        gender: String,
        medicalHistory: String,
        chronicMeds: String,
        forbiddenDrugs: String,
        familyId: String? = null,
        hasHeartDisease: Boolean = false,
        hasDiabetes: Boolean = false,
        hasAllergy: Boolean = false,
        isOnBloodThinners: Boolean = false,
        hasHepatitis: Boolean = false,
        hasPregnancy: Boolean = false,
        startVisit: Boolean = false
    ) {
        _navigateToVisitAfterSave.value = startVisit
        val nameRes = AOValidator.validateName(name)
        val phoneRes = AOValidator.validatePhone(phone)
        if (!nameRes.isValid) {
            _formState.value = _formState.value.copy(error = nameRes.errorMessage ?: "Invalid name")
            return
        }
        if (!phoneRes.isValid) {
            _formState.value = _formState.value.copy(error = phoneRes.errorMessage ?: "Invalid phone")
            return
        }

        viewModelScope.launch {
            _formState.value = _formState.value.copy(isSaving = true, error = null)
            try {
                val clinicId = authManager.sessionManager?.session?.value?.activeClinicId.takeIf { !it.isNullOrBlank() }
                    ?: userProfile.value?.clinicId
                    ?: throw Exception("Clinic ID not found")
                val existing = _formState.value.initialPatient
                val selectedRelative = _formState.value.selectedRelative

                var finalFamilyId = familyId

                if (selectedRelative != null) {
                    if (selectedRelative.familyId != null) {
                        finalFamilyId = selectedRelative.familyId
                    } else {
                        // Generate new family ID and update relative
                        val newFamilyId = "FAM_${IdGenerator.patient().takeLast(6)}"
                        upsertPatientUseCase(selectedRelative.copy(familyId = newFamilyId))
                        finalFamilyId = newFamilyId
                    }
                }
                
                val patient = if (mode == PatientFormMode.ADD) {
                    PatientEntity(
                        id = IdGenerator.patient(),
                        clinicId = clinicId,
                        name = name.trim(),
                        age = age.toIntOrNull() ?: 0,
                        phone = phone.trim(),
                        address = address.trim(),
                        gender = gender,
                        medicalHistory = medicalHistory.trim(),
                        chronicMeds = chronicMeds.trim(),
                        forbiddenDrugs = forbiddenDrugs.trim(),
                        familyId = finalFamilyId,
                        hasHeartDisease = hasHeartDisease,
                        hasDiabetes = hasDiabetes,
                        hasAllergy = hasAllergy,
                        isOnBloodThinners = isOnBloodThinners,
                        hasHepatitis = hasHepatitis,
                        hasPregnancy = hasPregnancy,
                        createdAt = System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis()
                    )
                } else {
                    existing!!.copy(
                        name = name.trim(),
                        age = age.toIntOrNull() ?: 0,
                        phone = phone.trim(),
                        address = address.trim(),
                        gender = gender,
                        medicalHistory = medicalHistory.trim(),
                        chronicMeds = chronicMeds.trim(),
                        forbiddenDrugs = forbiddenDrugs.trim(),
                        familyId = finalFamilyId,
                        hasHeartDisease = hasHeartDisease,
                        hasDiabetes = hasDiabetes,
                        hasAllergy = hasAllergy,
                        isOnBloodThinners = isOnBloodThinners,
                        hasHepatitis = hasHepatitis,
                        hasPregnancy = hasPregnancy,
                        updatedAt = System.currentTimeMillis(),
                        version = existing.version + 1
                    )
                }
                upsertPatientUseCase(patient)
                _formState.value = _formState.value.copy(isSaving = false, saveSuccessPatientId = patient.id, selectedRelative = null)
            } catch (e: Exception) {
                _formState.value = _formState.value.copy(isSaving = false, error = e.localizedMessage)
            }
        }
    }

    fun clearFormError() {
        _formState.value = _formState.value.copy(error = null)
    }

    fun selectRelative(relative: PatientEntity?) {
        _formState.value = _formState.value.copy(selectedRelative = relative)
    }

    fun searchRelatives(query: String): Flow<List<PatientEntity>> {
        if (query.isBlank()) return flowOf(emptyList())
        return patientRepo.searchPatientsFlow(query)
    }

    fun resetNavigation() {
        _navigateToVisitAfterSave.value = false
    }

    fun resetFormSuccess() {
        _formState.value = _formState.value.copy(saveSuccessPatientId = null)
    }
}
