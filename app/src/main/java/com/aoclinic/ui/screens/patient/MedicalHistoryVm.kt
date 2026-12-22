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
    val risks: List<PatientRiskEntity> = emptyList(),
    val surgicalHistories: List<PatientSurgicalHistoryEntity> = emptyList(),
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
    private val riskRepo: PatientRiskRepository,
    private val surgicalHistoryRepo: PatientSurgicalHistoryRepository,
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

    private val risksFlow: Flow<List<PatientRiskEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId.isNotBlank()) {
            riskRepo.getRisksForPatient(session.activeClinicId, patientId)
        } else {
            flowOf(emptyList())
        }
    }

    private val surgicalFlow: Flow<List<PatientSurgicalHistoryEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId.isNotBlank()) {
            surgicalHistoryRepo.getSurgicalHistoryForPatient(session.activeClinicId, patientId)
        } else {
            flowOf(emptyList())
        }
    }

    val longitudinalSummary: StateFlow<PatientLongitudinalSummary> = sessionManager.session
        .map { it.activeClinicId }
        .distinctUntilChanged()
        .flatMapLatest { clinicId ->
            if (clinicId.isBlank() || patientId.isBlank()) {
                flowOf(PatientLongitudinalSummary())
            } else {
                combine(
                    allergyRepo.getAllergiesForPatient(clinicId, patientId),
                    medicationRepo.getMedicationsForPatient(clinicId, patientId),
                    conditionRepo.getConditionsForPatient(clinicId, patientId),
                    riskRepo.getRisksForPatient(clinicId, patientId),
                    surgicalHistoryRepo.getSurgicalHistoryForPatient(clinicId, patientId)
                ) { algs, meds, conds, risks, surgs ->
                    PatientLongitudinalSummary(
                        allergies = algs.filter { !it.isDeleted },
                        medications = meds.filter { !it.isDeleted },
                        conditions = conds.filter { !it.isDeleted },
                        risks = risks.filter { !it.isDeleted },
                        surgicalHistories = surgs.filter { !it.isDeleted }
                    )
                }.onStart { emit(PatientLongitudinalSummary()) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PatientLongitudinalSummary())

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<MedicalHistoryUiState> = combine(
        patientFlow,
        allergiesFlow,
        conditionsFlow,
        medicationsFlow,
        risksFlow,
        surgicalFlow,
        canEdit,
        _error,
        _isLoaded
    ) { array: Array<Any?> ->
        val patient = array[0] as? PatientEntity
        val allergies = (array[1] as? List<PatientAllergyEntity>) ?: emptyList()
        val conditions = (array[2] as? List<PatientConditionEntity>) ?: emptyList()
        val medications = (array[3] as? List<PatientMedicationEntity>) ?: emptyList()
        val risks = (array[4] as? List<PatientRiskEntity>) ?: emptyList()
        val surgicalHistories = (array[5] as? List<PatientSurgicalHistoryEntity>) ?: emptyList()
        val canEditVal = (array[6] as? Boolean) ?: false
        val err = array[7] as? AppError
        val loaded = (array[8] as? Boolean) ?: false

        MedicalHistoryUiState(
            patient = patient,
            allergies = allergies.filter { !it.isDeleted },
            conditions = conditions.filter { !it.isDeleted },
            medications = medications.filter { !it.isDeleted },
            risks = risks.filter { !it.isDeleted },
            surgicalHistories = surgicalHistories.filter { !it.isDeleted },
            canEdit = canEditVal,
            isLoading = !loaded,
            error = err
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MedicalHistoryUiState())

    fun dismissError() {
        _error.value = null
    }

    private val _isAllergySubmitting = MutableStateFlow(false)
    val isAllergySubmitting: StateFlow<Boolean> = _isAllergySubmitting.asStateFlow()

    private val _isConditionSubmitting = MutableStateFlow(false)
    val isConditionSubmitting: StateFlow<Boolean> = _isConditionSubmitting.asStateFlow()

    private val _isMedicationSubmitting = MutableStateFlow(false)
    val isMedicationSubmitting: StateFlow<Boolean> = _isMedicationSubmitting.asStateFlow()

    private val _isRiskSubmitting = MutableStateFlow(false)
    val isRiskSubmitting: StateFlow<Boolean> = _isRiskSubmitting.asStateFlow()

    private val _isSurgicalSubmitting = MutableStateFlow(false)
    val isSurgicalSubmitting: StateFlow<Boolean> = _isSurgicalSubmitting.asStateFlow()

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

    suspend fun addAllergy(
        allergen: String,
        type: String,
        severity: String,
        reaction: String,
        onsetDate: Long = 0L,
        catalogKey: String? = null
    ): AppResult<PatientAllergyEntity> {
        if (_isAllergySubmitting.value) return AppResult.Error(AppError.ValidationError("Mutation in flight"))
        _isAllergySubmitting.value = true
        _error.value = null
        try {
            val res = allergyRepo.createAllergy(
                patientId = patientId,
                allergen = allergen,
                allergyType = type,
                severity = severity,
                reactionDescription = reaction,
                onsetDate = onsetDate,
                catalogKey = catalogKey
            )
            if (res is AppResult.Error) _error.value = res.error
            return res
        } finally {
            _isAllergySubmitting.value = false
        }
    }

    suspend fun addCondition(
        name: String,
        severity: String,
        notes: String,
        onsetDate: Long = 0L,
        catalogKey: String? = null,
        dateSource: String? = null
    ): AppResult<PatientConditionEntity> {
        if (_isConditionSubmitting.value) return AppResult.Error(AppError.ValidationError("Mutation in flight"))
        _isConditionSubmitting.value = true
        _error.value = null
        try {
            val res = conditionRepo.createCondition(
                patientId = patientId,
                conditionName = name,
                severity = severity,
                notes = notes,
                onsetDate = onsetDate,
                catalogKey = catalogKey,
                dateSource = dateSource
            )
            if (res is AppResult.Error) _error.value = res.error
            return res
        } finally {
            _isConditionSubmitting.value = false
        }
    }

    suspend fun addMedication(
        name: String,
        dose: String = "",
        unit: String = "",
        route: String = "",
        frequency: String = "",
        indication: String = "",
        startDate: Long = 0L,
        stopDate: Long? = null,
        status: String = "ACTIVE",
        notes: String = "",
        catalogKey: String? = null
    ): AppResult<PatientMedicationEntity> {
        if (_isMedicationSubmitting.value) return AppResult.Error(AppError.ValidationError("Mutation in flight"))
        _isMedicationSubmitting.value = true
        _error.value = null
        try {
            val res = medicationRepo.createMedication(
                patientId = patientId,
                medicationName = name,
                dose = dose,
                unit = unit,
                route = route,
                frequency = frequency,
                indication = indication,
                startDate = startDate,
                stopDate = stopDate,
                status = status,
                notes = notes,
                catalogKey = catalogKey
            )
            if (res is AppResult.Error) _error.value = res.error
            return res
        } finally {
            _isMedicationSubmitting.value = false
        }
    }

    suspend fun addRisk(name: String, severity: String, notes: String): AppResult<PatientRiskEntity> {
        if (_isRiskSubmitting.value) return AppResult.Error(AppError.ValidationError("Mutation in flight"))
        _isRiskSubmitting.value = true
        _error.value = null
        try {
            val res = riskRepo.createRisk(patientId = patientId, riskName = name, severity = severity, notes = notes)
            if (res is AppResult.Error) _error.value = res.error
            return res
        } finally {
            _isRiskSubmitting.value = false
        }
    }

    suspend fun addSurgery(procedureName: String, ageAtEvent: Int?, facility: String, notes: String): AppResult<PatientSurgicalHistoryEntity> {
        if (_isSurgicalSubmitting.value) return AppResult.Error(AppError.ValidationError("Mutation in flight"))
        _isSurgicalSubmitting.value = true
        _error.value = null
        try {
            val res = surgicalHistoryRepo.createSurgicalHistory(patientId = patientId, procedureName = procedureName, ageAtEvent = ageAtEvent, facilityName = facility, notes = notes)
            if (res is AppResult.Error) _error.value = res.error
            return res
        } finally {
            _isSurgicalSubmitting.value = false
        }
    }

    suspend fun updateAllergy(id: String, allergen: String, type: String, severity: String, reaction: String, onsetDate: Long): AppResult<PatientAllergyEntity> {
        if (_isAllergySubmitting.value) return AppResult.Error(AppError.ValidationError("Mutation in flight"))
        _isAllergySubmitting.value = true
        _error.value = null
        try {
            val res = allergyRepo.updateAllergyDetails(id, allergen, type, severity, reaction, onsetDate)
            if (res is AppResult.Error) _error.value = res.error
            return res
        } finally {
            _isAllergySubmitting.value = false
        }
    }

    suspend fun updateCondition(id: String, name: String, severity: String, notes: String, onsetDate: Long, dateSource: String? = null, clearDateSource: Boolean = false): AppResult<PatientConditionEntity> {
        if (_isConditionSubmitting.value) return AppResult.Error(AppError.ValidationError("Mutation in flight"))
        _isConditionSubmitting.value = true
        _error.value = null
        try {
            val res = conditionRepo.modifyCondition(
                conditionId = id,
                conditionName = name,
                severity = severity,
                notes = notes,
                onsetDate = onsetDate,
                dateSource = dateSource,
                clearDateSource = clearDateSource
            )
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

    private fun launchAllergyMutation(block: suspend () -> AppResult<*>) {
        if (_isAllergySubmitting.value) return
        viewModelScope.launch {
            _isAllergySubmitting.value = true
            _error.value = null
            try {
                val result = block()
                when (result) {
                    is AppResult.Success -> { _error.value = null }
                    is AppResult.Error -> { _error.value = result.error }
                }
            } finally {
                _isAllergySubmitting.value = false
            }
        }
    }

    private fun launchConditionMutation(block: suspend () -> AppResult<*>) {
        if (_isConditionSubmitting.value) return
        viewModelScope.launch {
            _isConditionSubmitting.value = true
            _error.value = null
            try {
                val result = block()
                when (result) {
                    is AppResult.Success -> { _error.value = null }
                    is AppResult.Error -> { _error.value = result.error }
                }
            } finally {
                _isConditionSubmitting.value = false
            }
        }
    }

    fun verifyAllergy(allergyId: String) {
        launchAllergyMutation {
            allergyRepo.verifyAllergy(allergyId)
        }
    }

    fun refuteAllergy(allergyId: String, reason: String = "Clinical refutation") {
        launchAllergyMutation {
            allergyRepo.refuteAllergy(allergyId, reason)
        }
    }

    fun verifyCondition(conditionId: String) {
        launchConditionMutation {
            conditionRepo.verifyCondition(conditionId)
        }
    }

    fun refuteCondition(conditionId: String, reason: String = "Clinical refutation") {
        launchConditionMutation {
            conditionRepo.refuteCondition(conditionId, reason)
        }
    }

    fun resolveCondition(conditionId: String, reason: String = "Resolved") {
        launchConditionMutation {
            conditionRepo.resolveCondition(conditionId, reason)
        }
    }
}
