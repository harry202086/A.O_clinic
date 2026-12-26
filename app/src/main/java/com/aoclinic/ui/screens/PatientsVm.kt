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
import com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase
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

enum class PatientTabChip { ALL, BALANCE, NEW, CHILDREN }

enum class SpecialistScope { MY_PATIENTS, ALL_CLINIC }

fun normalizeArabic(input: String?): String {
    if (input.isNullOrBlank()) return ""
    return input.lowercase()
        .replace(Regex("[أإآا]"), "ا")
        .replace(Regex("[ةه]"), "ه")
        .replace(Regex("[ىي]"), "ي")
        .replace(Regex("[ـ\\p{P}\\p{S}]"), "")
}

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

data class PatientFilterState<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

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
    private val accessPolicy: AccessPolicy,
    private val createWalkinAppointmentUseCase: CreateWalkinAppointmentUseCase
) : ViewModel() {
    val query = MutableStateFlow("")
    val currentTabChip = MutableStateFlow(PatientTabChip.ALL)
    val specialistScope = MutableStateFlow(SpecialistScope.MY_PATIENTS)
    val extraFilter = MutableStateFlow<PatientFilter?>(null)
    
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
            val userId = profile?.uid ?: ""
            val isSpecialist = profile?.role == UserRole.SPECIALIST
            if (cid.isBlank()) return@flatMapLatest flowOf(emptyList())
            combine(
                _allPatients,
                ledgerEngine.clinicFinanceFlow(cid),
                toothRecordRepo.getActiveCasePatientIds(cid).onStart { emit(emptyList()) },
                clinicalRepo.getPatientLastVisits(cid).onStart { emit(emptyList()) },
                combine(query, currentTabChip, specialistScope, extraFilter) { q, tab, scope, extra ->
                    PatientFilterState(q, tab, scope, extra)
                }
            ) { all, financeMap, activePatientIds, lastVisits, (q, tab, scope, extra) ->
                val activeLookup = activePatientIds.toSet()
                val visitLookup = lastVisits.associate { it.patientId to it.lastVisitDate }
                val normQ = normalizeArabic(q)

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
                    val matchesSpecialistScope = if (isSpecialist && scope == SpecialistScope.MY_PATIENTS) {
                        p.patient.assignedDoctorId == userId || p.patient.assignedDoctorId.isBlank()
                    } else true

                    val matchesQuery = q.isBlank() ||
                        normalizeArabic(p.patient.name).contains(normQ) ||
                        p.patient.phone.filter { it.isDigit() }.let { patientPhone ->
                            val qDigits = q.filter { it.isDigit() }
                            qDigits.isNotBlank() && (patientPhone.contains(qDigits) || patientPhone.takeLast(4).contains(qDigits))
                        } ||
                        p.patient.id.contains(q, true) ||
                        p.patient.id.takeLast(6).contains(q, true)

                    val matchesTab = when (tab) {
                        PatientTabChip.ALL -> true
                        PatientTabChip.BALANCE -> p.totalDebt > 0.1 || p.walletBalance > 0.1
                        PatientTabChip.NEW -> System.currentTimeMillis() - p.patient.createdAt < 30L * 24 * 60 * 60 * 1000
                        PatientTabChip.CHILDREN -> p.patient.age <= com.aoclinic.domain.model.v2.CHILD_MAX_AGE_YEARS
                    }

                    val matchesExtra = if (extra != null) {
                        when (extra) {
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
                    } else true

                    matchesSpecialistScope && matchesQuery && matchesTab && matchesExtra
                }.sortedByDescending { it.patient.createdAt }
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
    
    fun setTabChip(chip: PatientTabChip) {
        currentTabChip.value = chip
    }

    fun setSpecialistScope(scope: SpecialistScope) {
        specialistScope.value = scope
    }

    fun setExtraFilter(filter: PatientFilter?) {
        extraFilter.value = filter
    }

    fun archivePatient(patientId: String, onDone: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            patientRepo.deletePatient(patientId)
            onDone()
        }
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

    suspend fun findDuplicatePhone(phone: String, excludePatientId: String?): PatientEntity? {
        val digits = phone.filter { it.isDigit() }
        if (digits.isBlank()) return null
        val all = patientRepo.getAllPatientsOnce()
        return all.find { p -> !p.isDeleted && p.id != excludePatientId && p.phone.filter { it.isDigit() } == digits }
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
        familyRole: String? = null,
        hasHeartDisease: Boolean = false,
        hasDiabetes: Boolean = false,
        hasAllergy: Boolean = false,
        isOnBloodThinners: Boolean = false,
        hasHepatitis: Boolean = false,
        hasPregnancy: Boolean = false,
        phone2: String? = null,
        phoneOwner: String = "PATIENT",
        notes: String? = null,
        ageMonths: Int? = null,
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
                        phone2 = phone2?.trim()?.takeIf { it.isNotBlank() },
                        phoneOwner = phoneOwner,
                        notes = notes?.trim()?.takeIf { it.isNotBlank() },
                        ageMonths = ageMonths,
                        address = address.trim(),
                        gender = gender,
                        medicalHistory = medicalHistory.trim(),
                        chronicMeds = chronicMeds.trim(),
                        forbiddenDrugs = forbiddenDrugs.trim(),
                        familyId = finalFamilyId,
                        familyRole = familyRole,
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
                        phone2 = phone2?.trim()?.takeIf { it.isNotBlank() },
                        phoneOwner = phoneOwner,
                        notes = notes?.trim()?.takeIf { it.isNotBlank() },
                        ageMonths = ageMonths,
                        address = address.trim(),
                        gender = gender,
                        medicalHistory = medicalHistory.trim(),
                        chronicMeds = chronicMeds.trim(),
                        forbiddenDrugs = forbiddenDrugs.trim(),
                        familyId = finalFamilyId,
                        familyRole = familyRole,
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
                when (val result = upsertPatientUseCase(patient)) {
                    is AppResult.Success -> {
                        if (mode == PatientFormMode.ADD) {
                            try {
                                createWalkinAppointmentUseCase(patient.id, patient.name)
                            } catch (e: Exception) {
                                android.util.Log.e("PatientsVm", "Failed to create walk-in appointment: ${e.message}", e)
                            }
                        }
                        _formState.value = _formState.value.copy(isSaving = false, saveSuccessPatientId = patient.id, selectedRelative = null)
                    }
                    is AppResult.Error -> {
                        _formState.value = _formState.value.copy(isSaving = false, error = result.error.message)
                    }
                }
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

    suspend fun getAddressSuggestions(query: String): List<String> {
        if (query.trim().length < 2) return emptyList()
        val all = patientRepo.getAllPatientsOnce()
        return all.map { it.address.trim() }
            .filter { it.isNotBlank() && it.contains(query, ignoreCase = true) }
            .distinct()
            .take(5)
    }

    suspend fun getActivePatients(): List<PatientEntity> {
        return patientRepo.getAllPatientsOnce().filter { !it.isDeleted }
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
