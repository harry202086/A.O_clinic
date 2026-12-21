@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.aoclinic.ui.screens.patient


import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.system.AccessPolicy
import com.aoclinic.system.Capability
import com.aoclinic.system.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MedicalHistoryUiState(
    val patient: PatientEntity? = null,
    val allergies: List<PatientAllergyEntity> = emptyList(),
    val conditions: List<PatientConditionEntity> = emptyList(),
    val medications: List<PatientMedicationEntity> = emptyList(),
    val canEdit: Boolean = false,
    val isLoading: Boolean = true,
    val error: AppError? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MedicalHistoryVm @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val db: AppDatabase,
    private val allergyRepo: PatientAllergyRepository,
    private val conditionRepo: PatientConditionRepository,
    private val medicationRepo: PatientMedicationRepository,
    private val sessionManager: SessionManager,
    private val accessPolicy: AccessPolicy
) : ViewModel() {

    val patientId: String = checkNotNull(savedStateHandle["patientId"])

    private val _error = MutableStateFlow<AppError?>(null)
    private val _isLoaded = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            sessionManager.session.flatMapLatest { session ->
                if (session.isAuthorized && session.activeClinicId.isNotBlank()) {
                    db.patientDao().get(session.activeClinicId, patientId)
                } else {
                    flowOf(null)
                }
            }.collect {
                _isLoaded.value = true
            }
        }
    }

    val canEdit: StateFlow<Boolean> = sessionManager.session
        .map { session -> accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val patientFlow: Flow<PatientEntity?> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId.isNotBlank()) {
            db.patientDao().get(session.activeClinicId, patientId)
        } else {
            flowOf(null)
        }
    }

    private val allergiesFlow: Flow<List<PatientAllergyEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId.isNotBlank()) {
            allergyRepo.getAllergiesForPatient(session.activeClinicId, patientId)
        } else {
            flowOf(emptyList())
        }
    }

    private val conditionsFlow: Flow<List<PatientConditionEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId.isNotBlank()) {
            conditionRepo.getConditionsForPatient(session.activeClinicId, patientId)
        } else {
            flowOf(emptyList())
        }
    }

    private val medicationsFlow: Flow<List<PatientMedicationEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId.isNotBlank()) {
            medicationRepo.getMedicationsForPatient(session.activeClinicId, patientId)
        } else {
            flowOf(emptyList())
        }
    }

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<MedicalHistoryUiState> = combine(
        patientFlow,
        allergiesFlow,
        conditionsFlow,
        medicationsFlow,
        canEdit,
        _error,
        _isLoaded
    ) { array: Array<Any?> ->
        val patient = array[0] as? PatientEntity
        val allergies = (array[1] as? List<PatientAllergyEntity>) ?: emptyList()
        val conditions = (array[2] as? List<PatientConditionEntity>) ?: emptyList()
        val medications = (array[3] as? List<PatientMedicationEntity>) ?: emptyList()
        val canEditVal = (array[4] as? Boolean) ?: false
        val err = array[5] as? AppError
        val loaded = (array[6] as? Boolean) ?: false

        MedicalHistoryUiState(
            patient = patient,
            allergies = allergies.filter { !it.isDeleted },
            conditions = conditions.filter { !it.isDeleted },
            medications = medications.filter { !it.isDeleted },
            canEdit = canEditVal,
            isLoading = !loaded,
            error = err
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MedicalHistoryUiState())

    fun dismissError() {
        _error.value = null
    }

    fun toggleAllergy(item: MedicalHistoryItem, enable: Boolean, existing: PatientAllergyEntity?) {
        viewModelScope.launch {
            _error.value = null
            if (enable) {
                if (existing != null) {
                    if (existing.lifecycleState != "ACTIVE") {
                        val res = allergyRepo.reactivateAllergy(existing.id, catalogKey = item.key)
                        if (res is AppResult.Error) _error.value = res.error
                    }
                } else {
                    val allergyTypeStr = (item.allergyType ?: MedicalHistoryAllergyType.DRUG).name
                    val res = allergyRepo.createAllergy(
                        patientId = patientId,
                        allergen = item.labelEn,
                        allergyType = allergyTypeStr,
                        severity = "UNKNOWN",
                        reactionDescription = "",
                        catalogKey = item.key
                    )
                    if (res is AppResult.Error) _error.value = res.error
                }
            } else {
                existing?.let { alg ->
                    val res = allergyRepo.deactivateAllergy(alg.id, "Toggled off in medical history", catalogKey = item.key)
                    if (res is AppResult.Error) _error.value = res.error
                }
            }
        }
    }

    fun toggleCondition(item: MedicalHistoryItem, enable: Boolean, existing: PatientConditionEntity?) {
        viewModelScope.launch {
            _error.value = null
            if (enable) {
                if (existing != null) {
                    if (existing.clinicalStatus != "ACTIVE") {
                        val res = conditionRepo.reactivateCondition(existing.id, catalogKey = item.key)
                        if (res is AppResult.Error) _error.value = res.error
                    }
                } else {
                    val res = conditionRepo.createCondition(
                        patientId = patientId,
                        conditionName = item.labelEn,
                        clinicalStatus = "ACTIVE",
                        severity = "MODERATE",
                        catalogKey = item.key
                    )
                    if (res is AppResult.Error) _error.value = res.error
                }
            } else {
                existing?.let { cond ->
                    val res = conditionRepo.inactivateCondition(cond.id, "Toggled off in medical history", catalogKey = item.key)
                    if (res is AppResult.Error) _error.value = res.error
                }
            }
        }
    }

    fun toggleMedication(item: MedicalHistoryItem, enable: Boolean, existing: PatientMedicationEntity?) {
        viewModelScope.launch {
            _error.value = null
            if (enable) {
                if (existing != null) {
                    if (!isMedicationCurrent(existing)) {
                        val res = medicationRepo.resumeMedication(existing.id, catalogKey = item.key)
                        if (res is AppResult.Error) _error.value = res.error
                    }
                } else {
                    val res = medicationRepo.createMedication(
                        patientId = patientId,
                        medicationName = item.labelEn,
                        catalogKey = item.key
                    )
                    if (res is AppResult.Error) _error.value = res.error
                }
            } else {
                existing?.let { med ->
                    val res = medicationRepo.stopMedication(med.id, "Toggled off in medical history", catalogKey = item.key)
                    if (res is AppResult.Error) _error.value = res.error
                }
            }
        }
    }

    fun addAllergy(allergen: String, type: String, severity: String, reaction: String) {
        viewModelScope.launch {
            _error.value = null
            val res = allergyRepo.createAllergy(
                patientId = patientId,
                allergen = allergen,
                allergyType = type,
                severity = severity,
                reactionDescription = reaction,
                catalogKey = null
            )
            if (res is AppResult.Error) _error.value = res.error
        }
    }

    fun addCondition(name: String, severity: String, notes: String) {
        viewModelScope.launch {
            _error.value = null
            val res = conditionRepo.createCondition(
                patientId = patientId,
                conditionName = name,
                severity = severity,
                notes = notes,
                catalogKey = null
            )
            if (res is AppResult.Error) _error.value = res.error
        }
    }

    fun addMedication(name: String, dose: String, frequency: String, indication: String) {
        viewModelScope.launch {
            _error.value = null
            val res = medicationRepo.createMedication(
                patientId = patientId,
                medicationName = name,
                dose = dose,
                frequency = frequency,
                indication = indication,
                catalogKey = null
            )
            if (res is AppResult.Error) _error.value = res.error
        }
    }

    private val _isAllergySubmitting = MutableStateFlow(false)
    val isAllergySubmitting: StateFlow<Boolean> = _isAllergySubmitting.asStateFlow()

    private val _isConditionSubmitting = MutableStateFlow(false)
    val isConditionSubmitting: StateFlow<Boolean> = _isConditionSubmitting.asStateFlow()

    private val _isMedicationSubmitting = MutableStateFlow(false)
    val isMedicationSubmitting: StateFlow<Boolean> = _isMedicationSubmitting.asStateFlow()

    suspend fun updateAllergy(id: String, allergen: String, type: String, severity: String, reaction: String): AppResult<PatientAllergyEntity> {
        if (_isAllergySubmitting.value) return AppResult.Error(AppError.ValidationError("Mutation in flight"))
        _isAllergySubmitting.value = true
        _error.value = null
        try {
            val res = allergyRepo.updateAllergyDetails(id, allergen, type, severity, reaction)
            if (res is AppResult.Error) _error.value = res.error
            return res
        } finally {
            _isAllergySubmitting.value = false
        }
    }

    suspend fun updateCondition(id: String, name: String, severity: String, notes: String, onsetDate: Long): AppResult<PatientConditionEntity> {
        if (_isConditionSubmitting.value) return AppResult.Error(AppError.ValidationError("Mutation in flight"))
        _isConditionSubmitting.value = true
        _error.value = null
        try {
            val res = conditionRepo.modifyCondition(id, name, severity, notes, onsetDate)
            if (res is AppResult.Error) _error.value = res.error
            return res
        } finally {
            _isConditionSubmitting.value = false
        }
    }

    suspend fun updateMedication(
        id: String,
        name: String,
        dose: String,
        unit: String,
        route: String,
        frequency: String,
        indication: String,
        startDate: Long,
        stopDate: Long?,
        status: String,
        notes: String
    ): AppResult<PatientMedicationEntity> {
        if (_isMedicationSubmitting.value) return AppResult.Error(AppError.ValidationError("Mutation in flight"))
        _isMedicationSubmitting.value = true
        _error.value = null
        try {
            val res = medicationRepo.updateMedicationDetails(id, name, dose, unit, route, frequency, indication, startDate, stopDate, status, notes)
            if (res is AppResult.Error) _error.value = res.error
            return res
        } finally {
            _isMedicationSubmitting.value = false
        }
    }
}
