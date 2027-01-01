package com.aoclinic.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.data.sync.SyncTables
import com.aoclinic.data.coordination.TransactionCoordinator
import com.aoclinic.data.coordination.CoordinationResult
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.domain.pricing.PriceVariantResolver
import com.aoclinic.system.*
import com.aoclinic.usecase.clinical.*
import com.aoclinic.usecase.finance.RecordPaymentUseCase
import com.aoclinic.usecase.patient.DeletePatientUseCase
import com.aoclinic.usecase.patient.ReevaluatePatientRisksUseCase
import com.aoclinic.usecase.patient.UpsertPatientUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.FileOutputStream
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

fun calculateVisitProcedureCount(records: List<ToothRecordEntity>, visitId: String): Int {
    return records.count { it.visitId == visitId && !it.isDeleted && it.procedureType != ProcedureType.DRUG_PRESCRIPTION }
}

enum class EncounterResolutionStatus {
    NO_ACTIVE_ENCOUNTER,
    ACTIVE,
    MULTIPLE_OPEN_AMBIGUOUS
}

data class ActiveEncounterUiModel(
    val status: EncounterResolutionStatus = EncounterResolutionStatus.NO_ACTIVE_ENCOUNTER,
    val activeVisitWithFinance: VisitWithCalculatedFinance? = null,
    val ambiguousVisits: List<VisitWithCalculatedFinance> = emptyList(),
    val matchedAppointment: AppointmentEntity? = null,
    val totalProceduresCount: Int = 0
)

data class PatientProfileUiState(
    val patient: PatientEntity? = null,
    val isLoading: Boolean = false,
    val canEdit: Boolean = false,
    val visitsWithFinance: List<VisitWithCalculatedFinance> = emptyList(),
    val activeEncounter: ActiveEncounterUiModel = ActiveEncounterUiModel(),
    val finance: PatientFinance = PatientFinance(),
    val complications: List<String> = emptyList(),
    val appointments: List<AppointmentEntity> = emptyList(),
    val media: List<MediaEntity> = emptyList(),
    val clinicDoctors: List<UserProfile> = emptyList(),
    val timeline: List<TimelineEntry> = emptyList(),
    val familyMembers: List<PatientEntity> = emptyList(),
    val treatmentCases: List<TreatmentCaseEntity> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val records: List<ToothRecordEntity> = emptyList(),
    val visitRecords: Map<String, List<ToothRecordEntity>> = emptyMap(),
    val canonicalFindings: List<CanonicalClinicalFindingEntity> = emptyList(),
    val canonicalToothStates: List<CanonicalToothStateEntity> = emptyList(),
    val error: AppError? = null,
)

sealed class PatientProfileUiEvent {
    data class AddPayment(val amount: Double, val desc: String, val source: TransactionSource) : PatientProfileUiEvent()
    data class AddDiscount(val amount: Double, val desc: String) : PatientProfileUiEvent()
    data class AddRefund(val amount: Double, val reason: RefundReason, val note: String, val selectedProcedureIds: List<String> = emptyList(), val retainedAmount: Double = 0.0) : PatientProfileUiEvent()
    data class ReactivateProcedure(val procedureId: String) : PatientProfileUiEvent()
    data class TransferCase(val doctorUid: String) : PatientProfileUiEvent()
    data class DeleteProcedure(val id: String) : PatientProfileUiEvent()
    data class DeleteVisit(val id: String) : PatientProfileUiEvent()
    data class FinalizeVisit(val id: String) : PatientProfileUiEvent()
    data class UseWallet(val amount: Double) : PatientProfileUiEvent()
    data class SaveMediaAnnotations(val id: String, val json: String) : PatientProfileUiEvent()
    data class ApplyGlobalDiscount(val amount: Double, val desc: String) : PatientProfileUiEvent()
    data class ReopenProcedure(val id: String) : PatientProfileUiEvent()
    data class DeleteMedia(val id: String) : PatientProfileUiEvent()
    data class ScheduleAppointment(val date: Long, val note: String) : PatientProfileUiEvent()
    object DeletePatient : PatientProfileUiEvent()
    object DismissError : PatientProfileUiEvent()
}

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class PatientProfileVm @Inject constructor(
    private val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val syncManager: SyncManager,
    private val patientRepo: PatientRepository,
    private val clinicalRepo: ClinicalRepository,
    private val toothRecordRepo: ToothRecordRepository,
    private val labOrderRepo: LabOrderRepository,
    private val appointmentRepo: AppointmentRepository,
    private val priceRepo: PriceListRepository,
    private val ledgerEngine: LedgerEngine,
    private val transactionCoordinator: TransactionCoordinator,
    private val mediaManager: MediaStoreManager,
    private val mediaRepo: ClinicalMediaRepository,
    private val auditRepo: AuditRepository,
    private val treatmentCaseRepo: TreatmentCaseRepository,
    private val recordPaymentUseCase: RecordPaymentUseCase,
    private val upsertPatientUseCase: UpsertPatientUseCase,
    private val deletePatientUseCase: DeletePatientUseCase,
    private val upsertToothRecordUseCase: UpsertToothRecordUseCase,
    private val deleteToothRecordUseCase: DeleteToothRecordUseCase,
    private val upsertMediaUseCase: UpsertMediaUseCase,
    private val deleteMediaUseCase: DeleteMediaUseCase,
    private val allergyRepo: PatientAllergyRepository,
    private val medicationRepo: PatientMedicationRepository,
    private val conditionRepo: PatientConditionRepository,
    private val riskRepo: PatientRiskRepository,
    private val surgicalHistoryRepo: PatientSurgicalHistoryRepository,
    private val accessPolicy: AccessPolicy,
    private val diagRepo: DiagnosisRepository,
    private val clinicalActionHandler: ClinicalActionHandler,
    private val reevaluatePatientRisks: ReevaluatePatientRisksUseCase,
    private val closeVisitUseCase: CloseVisitUseCase
) : ViewModel() {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _patientId = MutableStateFlow<String?>(null)
    private val _appointmentId = MutableStateFlow<String?>(null)
    private val isRecordingPaymentAction = AtomicBoolean(false)
    val appointmentIdState: StateFlow<String?> = _appointmentId
    private val _isLoading = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            _patientId.filterNotNull().distinctUntilChanged().collect { patientId ->
                try {
                    reevaluatePatientRisks.invoke(patientId)
                } catch (_: Exception) {
                    // fail quietly
                }
            }
        }
    }

    val canEditClinical: StateFlow<Boolean> = sessionManager.session
        .map { session -> accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, session) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val longitudinalAvailable: StateFlow<Boolean> = sessionManager.session
        .map { session ->
            if (session.role == UserRole.NONE) true
            else SyncTables.isReadable(session.role, "patient_allergies") &&
                 SyncTables.isReadable(session.role, "patient_medications") &&
                 SyncTables.isReadable(session.role, "patient_conditions") &&
                 SyncTables.isReadable(session.role, "patient_risks") &&
                 SyncTables.isReadable(session.role, "patient_surgical_history")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    @OptIn(ExperimentalCoroutinesApi::class)
    val longitudinalSummary: StateFlow<PatientLongitudinalSummary> = combine(
        sessionManager.session.map { it.activeClinicId }.distinctUntilChanged(),
        _patientId.filterNotNull()
    ) { clinicId, patientId ->
        Pair(clinicId, patientId)
    }.flatMapLatest { (clinicId, patientId) ->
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

    private val _isAllergySubmitting = MutableStateFlow(false)
    val isAllergySubmitting: StateFlow<Boolean> = _isAllergySubmitting.asStateFlow()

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

    suspend fun addAllergy(allergen: String, type: String, severity: String, reaction: String, onsetDate: Long): AppResult<PatientAllergyEntity> {
        if (_isAllergySubmitting.value) return AppResult.Error(AppError.ValidationError("Mutation in flight"))
        _isAllergySubmitting.value = true
        _error.value = null
        try {
            val pId = _patientId.value ?: return AppResult.Error(AppError.DatabaseError("No patient selected"))
            val res = allergyRepo.createAllergy(patientId = pId, allergen = allergen, allergyType = type, severity = severity, reactionDescription = reaction, onsetDate = onsetDate)
            if (res is AppResult.Error) _error.value = res.error
            return res
        } finally {
            _isAllergySubmitting.value = false
        }
    }

    fun verifyAllergy(allergyId: String) {
        launchAllergyMutation {
            allergyRepo.verifyAllergy(allergyId)
        }
    }

    suspend fun updateAllergy(
        allergyId: String,
        allergen: String,
        type: String,
        severity: String,
        reaction: String,
        onsetDate: Long
    ): AppResult<PatientAllergyEntity> {
        if (_isAllergySubmitting.value) return AppResult.Error(AppError.ValidationError("Mutation in flight"))
        _isAllergySubmitting.value = true
        _error.value = null
        try {
            val res = allergyRepo.updateAllergyDetails(
                allergyId = allergyId,
                allergen = allergen,
                allergyType = type,
                severity = severity,
                reactionDescription = reaction,
                onsetDate = onsetDate
            )
            if (res is AppResult.Error) _error.value = res.error
            return res
        } finally {
            _isAllergySubmitting.value = false
        }
    }

    fun refuteAllergy(allergyId: String, reason: String = "Clinical refutation") {
        launchAllergyMutation {
            allergyRepo.refuteAllergy(allergyId, reason)
        }
    }

    fun deactivateAllergy(allergyId: String, reason: String = "Deactivated") {
        launchAllergyMutation {
            allergyRepo.deactivateAllergy(allergyId, reason)
        }
    }

    fun reactivateAllergy(allergyId: String) {
        launchAllergyMutation {
            allergyRepo.reactivateAllergy(allergyId)
        }
    }

    private val _isMedicationSubmitting = MutableStateFlow(false)
    val isMedicationSubmitting: StateFlow<Boolean> = _isMedicationSubmitting.asStateFlow()

    private fun launchMedicationMutation(block: suspend () -> AppResult<*>) {
        if (_isMedicationSubmitting.value) return
        viewModelScope.launch {
            _isMedicationSubmitting.value = true
            _error.value = null
            try {
                val result = block()
                when (result) {
                    is AppResult.Success -> { _error.value = null }
                    is AppResult.Error -> { _error.value = result.error }
                }
            } finally {
                _isMedicationSubmitting.value = false
            }
        }
    }

    fun addMedication(name: String, dose: String, frequency: String, indication: String) {
        val pId = _patientId.value ?: return
        launchMedicationMutation {
            medicationRepo.createMedication(patientId = pId, medicationName = name, dose = dose, frequency = frequency, indication = indication)
        }
    }

    private val _isConditionSubmitting = MutableStateFlow(false)
    val isConditionSubmitting: StateFlow<Boolean> = _isConditionSubmitting.asStateFlow()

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

    fun addCondition(name: String, severity: String, notes: String) {
        val pId = _patientId.value ?: return
        launchConditionMutation {
            conditionRepo.createCondition(patientId = pId, conditionName = name, severity = severity, notes = notes)
        }
    }

    fun modifyCondition(conditionId: String, name: String, severity: String, notes: String, onsetDate: Long) {
        launchConditionMutation {
            conditionRepo.modifyCondition(conditionId, name, severity, notes, onsetDate)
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

    fun inactivateCondition(conditionId: String, reason: String = "Inactivated") {
        launchConditionMutation {
            conditionRepo.inactivateCondition(conditionId, reason)
        }
    }

    fun resolveCondition(conditionId: String, reason: String = "Resolved") {
        launchConditionMutation {
            conditionRepo.resolveCondition(conditionId, reason)
        }
    }

    fun reactivateCondition(conditionId: String) {
        launchConditionMutation {
            conditionRepo.reactivateCondition(conditionId)
        }
    }

    fun correctCondition(conditionId: String, notes: String) {
        launchConditionMutation {
            conditionRepo.correctCondition(conditionId, notes)
        }
    }

    fun enterConditionInError(conditionId: String, reason: String) {
        launchConditionMutation {
            conditionRepo.enterConditionInError(conditionId, reason)
        }
    }

    private val _isRiskSubmitting = MutableStateFlow(false)
    val isRiskSubmitting: StateFlow<Boolean> = _isRiskSubmitting.asStateFlow()

    private fun launchRiskMutation(block: suspend () -> AppResult<*>) {
        if (_isRiskSubmitting.value) return
        viewModelScope.launch {
            _isRiskSubmitting.value = true
            _error.value = null
            try {
                val result = block()
                when (result) {
                    is AppResult.Success -> { _error.value = null }
                    is AppResult.Error -> { _error.value = result.error }
                }
            } finally {
                _isRiskSubmitting.value = false
            }
        }
    }

    fun addRisk(name: String, severity: String, notes: String) {
        val pId = _patientId.value ?: return
        launchRiskMutation {
            riskRepo.createRisk(patientId = pId, riskName = name, severity = severity, notes = notes)
        }
    }

    fun addSurgery(procedureName: String, ageAtEvent: Int?, facility: String, notes: String) {
        val pId = _patientId.value ?: return
        viewModelScope.launch {
            surgicalHistoryRepo.createSurgicalHistory(patientId = pId, procedureName = procedureName, ageAtEvent = ageAtEvent, facilityName = facility, notes = notes)
        }
    }
    private val _error = MutableStateFlow<AppError?>(null)
    fun clearError() {
        _error.value = null
    }
    private val _clinicDoctors = MutableStateFlow<List<UserProfile>>(emptyList())

    val currentClinicId: String? get() = sessionManager.session.value.activeClinicId.takeIf { it.isNotBlank() }
    val currentUserUid: String? get() = sessionManager.session.value.uid.takeIf { it.isNotBlank() }
    val userProfile: StateFlow<UserProfile?> = authManager.userProfile
    val session: StateFlow<ClinicSession> = sessionManager.session

    fun upsertVisit(visit: VisitEntity) {
        viewModelScope.launch {
            _error.value = null
            when (val res = clinicalRepo.upsertVisit(visit)) {
                is AppResult.Success -> {}
                is AppResult.Error -> {
                    val msg = res.error.message
                    val customMsg = when {
                        msg.contains("PERMISSION_DENIED") || msg.contains("SECURITY_VIOLATION") -> "مش مسموح لك تعدل الزيارة دي."
                        else -> "ماحفظتش. جرب تاني."
                    }
                    _error.value = AppError.DatabaseError(customMsg)
                }
            }
        }
    }

    suspend fun resolveOrCreateActiveVisit(explicitAppointmentId: String? = null): AppResult<VisitEntity> {
        val pId = _patientId.value ?: return AppResult.Error(AppError.DatabaseError("No patient ID selected"))
        val apptId = explicitAppointmentId ?: _appointmentId.value
        return clinicalRepo.resolveOrCreateActiveVisit(pId, apptId)
    }

    val finance: StateFlow<PatientFinance> = _patientId
        .filterNotNull()
        .flatMapLatest { ledgerEngine.patientFinanceFlow(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PatientFinance())

    private val sessionSource = sessionManager.session.onEach {
        Log.d("AO_FORENSIC_B1_SOURCE", "Source 1 [session]: state=${it.sessionState} clinicId=${it.activeClinicId} timestamp=${System.currentTimeMillis()}")
    }

    private val patientSource = _patientId.filterNotNull().flatMapLatest { patientRepo.patientFlow(it) }.distinctUntilChanged().onEach { p ->
        Log.d("AO_FORENSIC_B1_SOURCE", "Source 2 [patientFlow]: id=${p?.id} name=${p?.name} timestamp=${System.currentTimeMillis()}")
    }

    private val toothRecordsSource = _patientId.filterNotNull().flatMapLatest { pId ->
        toothRecordRepo.allToothRecordsForPatientFlow(pId)
    }.onEach { recs ->
        Log.d("AO_FORENSIC_B1_SOURCE", "Source 3 [allToothRecordsForPatientFlow]: size=${recs.size} timestamp=${System.currentTimeMillis()}")
        recs.forEachIndexed { i, r ->
            Log.d("AO_FORENSIC_B1_SOURCE", "  [$i] id=${r.id} visitId=${r.visitId} toothNumber=${r.toothNumber} procedureType=${r.procedureType} status=${r.status} isDeleted=${r.isDeleted}")
        }
    }

    private val visitsSource = _patientId.filterNotNull().flatMapLatest { pId ->
        clinicalRepo.visitsFlow(pId)
    }.onEach { visits ->
        Log.d("AO_FORENSIC_B1_SOURCE", "Source 4 [visitsFlow]: size=${visits.size} timestamp=${System.currentTimeMillis()}")
        visits.forEachIndexed { i, v ->
            Log.d("AO_FORENSIC_B1_SOURCE", "  [$i] id=${v.id} patientId=${v.patientId} clinicId=${v.clinicId} isClosed=${v.isClosed} isDeleted=${v.isDeleted}")
        }
    }

    private val loadingSource = _isLoading.onEach {
        Log.d("AO_FORENSIC_B1_SOURCE", "Source 5 [isLoading]: value=$it timestamp=${System.currentTimeMillis()}")
    }

    private val errorSource = _error.onEach {
        Log.d("AO_FORENSIC_B1_SOURCE", "Source 6 [error]: value=$it timestamp=${System.currentTimeMillis()}")
    }

    private val syncStatusSource = syncManager.syncStatus.onEach {
        Log.d("AO_FORENSIC_B1_SOURCE", "Source 7 [syncStatus]: value=$it timestamp=${System.currentTimeMillis()}")
    }

    private var previousRecordsCount = -1

    // 1. Core Patient & Clinical Data (High Priority)
    private val coreDataFlow = combine(
        sessionSource,
        patientSource,
        toothRecordsSource,
        visitsSource,
        loadingSource,
        errorSource,
        syncStatusSource
    ) { array ->
        val recs = array[2] as List<ToothRecordEntity>
        val visits = array[3] as List<VisitEntity>
        val currentCount = recs.size

        Log.d("AO_FORENSIC_B1_VM", "PatientProfileVm VM@${System.identityHashCode(this)} coreDataFlow EMISSION records.size=$currentCount timestamp=${System.currentTimeMillis()}")
        recs.forEachIndexed { i, r ->
            Log.d("AO_FORENSIC_B1_VM", "  [$i] id=${r.id} visitId=${r.visitId} toothNumber=${r.toothNumber} procedureType=${r.procedureType} status=${r.status}")
        }

        if (previousRecordsCount > 1 && currentCount < previousRecordsCount) {
            Log.e("AO_FORENSIC_B1_VM", "AO_FORENSIC_B1_VM RECORD DISAPPEARANCE DETECTED! Count dropped from $previousRecordsCount to $currentCount at timestamp=${System.currentTimeMillis()}")
            val pId = _patientId.value ?: ""
            viewModelScope.launch(Dispatchers.IO) {
                val directRecords = toothRecordRepo.getAllToothRecordsOnce().filter { !it.isDeleted }
                val directVisits = clinicalRepo.getAllVisitsOnce().filter { !it.isDeleted }
                Log.d("AO_FORENSIC_B1_VM", "DIRECT DB READ-BACK ON DISAPPEARANCE: totalNonDeletedToothRecords=${directRecords.size}, totalNonDeletedVisits=${directVisits.size}")
                directRecords.forEach { r ->
                    Log.d("AO_FORENSIC_B1_VM", "  DirectRecord: id=${r.id} visitId=${r.visitId} tooth=${r.toothNumber} proc=${r.procedureType}")
                }
                directVisits.forEach { v ->
                    Log.d("AO_FORENSIC_B1_VM", "  DirectVisit: id=${v.id} patientId=${v.patientId} clinicId=${v.clinicId}")
                }
            }
        }
        previousRecordsCount = currentCount

        CoreResult(
            session = array[0] as ClinicSession,
            patient = array[1] as? PatientEntity,
            records = recs,
            visits = visits,
            isLoading = array[4] as Boolean,
            error = array[5] as? AppError,
            syncStatus = array[6] as SyncStatus
        )
    }

    // 2. Secondary/Optional Data (Can load independently)
    private val secondaryDataFlow = _patientId.filterNotNull().flatMapLatest { pid ->
        combine(
            patientRepo.allMediaForPatientFlow(pid).distinctUntilChanged().onStart { emit(emptyList()) },
            appointmentRepo.patientAppointmentsFlow(pid).distinctUntilChanged().onStart { emit(emptyList()) },
            labOrderRepo.labOrdersFlow(pid).distinctUntilChanged().onStart { emit(emptyList()) },
            ledgerEngine.patientEntriesFlow(pid).distinctUntilChanged().onStart { emit(emptyList()) },
            ledgerEngine.patientFinanceFlow(pid).distinctUntilChanged().onStart { emit(PatientFinance()) },
            patientRepo.patientFlow(pid).map { it?.familyId }.distinctUntilChanged().flatMapLatest { fid ->
                if (fid.isNullOrBlank()) flowOf(emptyList())
                else patientRepo.familyMembersFlow(fid)
            }.onStart { emit(emptyList()) },
            _clinicDoctors,
            treatmentCaseRepo.casesForPatientFlow(pid).distinctUntilChanged().onStart { emit(emptyList()) },
            clinicalRepo.getFactsForPatientFlow(pid).distinctUntilChanged().onStart { emit(emptyList()) },
            clinicalRepo.getFindingsForPatientFlow(pid).distinctUntilChanged().onStart { emit(emptyList()) },
            clinicalRepo.getToothStatesForPatientFlow(pid).distinctUntilChanged().onStart { emit(emptyList()) }
        ) { array ->
            SecondaryResult(
                media = array[0] as List<MediaEntity>,
                appointments = array[1] as List<AppointmentEntity>,
                labOrders = array[2] as List<LabOrderEntity>,
                ledgerEntries = array[3] as List<LedgerEntry>,
                finance = array[4] as PatientFinance,
                familyMembers = array[5] as List<PatientEntity>,
                doctors = array[6] as List<UserProfile>,
                treatmentCases = array[7] as List<TreatmentCaseEntity>,
                clinicalFacts = array[8] as List<ClinicalFactEntity>,
                canonicalFindings = array[9] as List<CanonicalClinicalFindingEntity>,
                canonicalToothStates = array[10] as List<CanonicalToothStateEntity>
            )
        }
    }

    val uiState: StateFlow<PatientProfileUiState> = combine(
        coreDataFlow,
        secondaryDataFlow.onStart { emit(SecondaryResult()) }
    ) { core, extra ->
        val session = core.session
        
        // Session Gating
        when (session.sessionState) {
            SessionState.AUTHENTICATING,
            SessionState.IDENTITY_READY,
            SessionState.RESOLVING_SESSION,
            SessionState.SWITCHING_CLINIC -> {
                return@combine PatientProfileUiState(isLoading = true, records = core.records)
            }
            SessionState.SIGNED_OUT,
            SessionState.SESSION_ERROR,
            SessionState.ONBOARDING_REQUIRED,
            SessionState.EMAIL_VERIFICATION_REQUIRED -> {
                return@combine PatientProfileUiState(
                    error = AppError.DatabaseError("Session not authorized or signed out"),
                    records = core.records
                )
            }
            SessionState.SESSION_READY -> {
                if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                    return@combine PatientProfileUiState(
                        error = AppError.DatabaseError("Session active clinic is unauthorized or blank"),
                        records = core.records
                    )
                }
            }
        }

        if (core.isLoading) {
            return@combine PatientProfileUiState(isLoading = true, records = core.records)
        }

        // Triage Error: Only report "Patient not found" if core loading finished and patient is null
        val combinedError = if (core.patient == null && !core.isLoading) {
            core.error ?: AppError.DatabaseError("Patient not found")
        } else {
            core.error
        }

        // Projection: Visits with Finance
        val visitsWithFinance = core.visits.map { visit ->
            val vEntries = extra.ledgerEntries.filter { it.visitId == visit.id }
            val charged = vEntries.filter { it.type == LedgerEntryType.CHARGE }.sumOf { it.amountP() } / 100.0
            val settled = vEntries.filter { it.type == LedgerEntryType.PAYMENT }.sumOf { it.amountP() } / 100.0
            val discount = vEntries.filter { it.type == LedgerEntryType.DISCOUNT }.sumOf { it.amountP() } / 100.0
            val refund = vEntries.filter { it.type == LedgerEntryType.REFUND }.sumOf { it.amountP() } / 100.0
            VisitWithCalculatedFinance(
                visit = visit,
                calculatedCost = charged,
                calculatedPaid = settled,
                calculatedDue = maxOf(0.0, charged - settled - discount + refund)
            )
        }

        // Derived Active Encounter Projection
        val openVisits = visitsWithFinance.filter { !it.visit.isClosed && it.visit.status != EncounterStatus.COMPLETED && it.visit.status != EncounterStatus.UNKNOWN && !it.visit.isDeleted }
        val currentApptId = _appointmentId.value
        val matchedAppt = if (!currentApptId.isNullOrBlank()) {
            extra.appointments.find { it.id == currentApptId }
        } else null

        val apptMatchedVisit = if (!currentApptId.isNullOrBlank()) {
            openVisits.find { it.visit.objectiveId == currentApptId }
        } else null

        val activeEncounterModel = if (apptMatchedVisit != null) {
            val procCount = calculateVisitProcedureCount(core.records, apptMatchedVisit.visit.id)
            ActiveEncounterUiModel(
                status = EncounterResolutionStatus.ACTIVE,
                activeVisitWithFinance = apptMatchedVisit,
                matchedAppointment = matchedAppt,
                totalProceduresCount = procCount
            )
        } else {
            val todayStart = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val todayEnd = todayStart + 86400000L

            val todayOpenVisits = openVisits.filter { it.visit.visitDate in todayStart until todayEnd }

            when {
                todayOpenVisits.isEmpty() && openVisits.isEmpty() -> {
                    ActiveEncounterUiModel(
                        status = EncounterResolutionStatus.NO_ACTIVE_ENCOUNTER,
                        matchedAppointment = matchedAppt
                    )
                }
                todayOpenVisits.size == 1 -> {
                    val single = todayOpenVisits.first()
                    val procCount = calculateVisitProcedureCount(core.records, single.visit.id)
                    val appt = matchedAppt ?: extra.appointments.find { it.id == single.visit.objectiveId }
                    ActiveEncounterUiModel(
                        status = EncounterResolutionStatus.ACTIVE,
                        activeVisitWithFinance = single,
                        matchedAppointment = appt,
                        totalProceduresCount = procCount
                    )
                }
                todayOpenVisits.size > 1 -> {
                    ActiveEncounterUiModel(
                        status = EncounterResolutionStatus.MULTIPLE_OPEN_AMBIGUOUS,
                        ambiguousVisits = todayOpenVisits,
                        matchedAppointment = matchedAppt
                    )
                }
                else -> {
                    val singleOpen = openVisits.singleOrNull()
                    if (singleOpen != null) {
                        val procCount = calculateVisitProcedureCount(core.records, singleOpen.visit.id)
                        val appt = matchedAppt ?: extra.appointments.find { it.id == singleOpen.visit.objectiveId }
                        ActiveEncounterUiModel(
                            status = EncounterResolutionStatus.ACTIVE,
                            activeVisitWithFinance = singleOpen,
                            matchedAppointment = appt,
                            totalProceduresCount = procCount
                        )
                    } else {
                        ActiveEncounterUiModel(
                            status = EncounterResolutionStatus.MULTIPLE_OPEN_AMBIGUOUS,
                            ambiguousVisits = openVisits,
                            matchedAppointment = matchedAppt
                        )
                    }
                }
            }
        }
        
        // Timeline Construction (Longitudinal Patient Story)
        val timelineEntries = mutableListOf<TimelineEntry>()
        extra.clinicalFacts.forEach { fact ->
            timelineEntries.add(ClinicalHistoryProjectionAdapter.toTimelineEntry(fact))
        }

        val factSourceRecordIds = extra.clinicalFacts.map { it.sourceRecordId }.toSet()
        core.records.filter { 
            !it.isDeleted && 
            (it.status == RecordStatus.COMPLETED || it.status == RecordStatus.ACTIVE || it.status == RecordStatus.EXISTING || it.status == RecordStatus.PROPOSED) &&
            !factSourceRecordIds.contains(it.id) &&
            it.procedureType != ProcedureType.CARIES &&
            it.procedureType != ProcedureType.MISSING &&
            it.procedureType != ProcedureType.EXISTING_RESTO &&
            it.procedureType != ProcedureType.EXISTING_PROSTHO
        }.forEach { timelineEntries.add(ClinicalHistoryProjectionAdapter.toTimelineEntry(it)) }

        extra.appointments.filter { !it.isDeleted }.forEach { timelineEntries.add(TimelineEntry.AppointmentEntry(it)) }
        extra.labOrders.filter { !it.isDeleted }.forEach { timelineEntries.add(TimelineEntry.LabEntry(it)) }
        extra.ledgerEntries.filter { !it.isDeleted }.forEach { timelineEntries.add(TimelineEntry.LedgerEntry(it)) }
        
        val sortedTimeline = timelineEntries.sortedByDescending { it.timestamp }
        val canEdit = (session.role == UserRole.OWNER) || (session.role == UserRole.SPECIALIST)

        PatientProfileUiState(
            patient = core.patient,
            isLoading = false,
            canEdit = canEdit,
            visitsWithFinance = visitsWithFinance,
            activeEncounter = activeEncounterModel,
            finance = extra.finance,
            complications = calculateComplications(core.records),
            appointments = extra.appointments,
            media = extra.media,
            clinicDoctors = extra.doctors,
            timeline = sortedTimeline,
            familyMembers = extra.familyMembers,
            treatmentCases = extra.treatmentCases,
            syncStatus = core.syncStatus,
            records = core.records,
            visitRecords = core.records.groupBy { it.visitId },
            canonicalFindings = extra.canonicalFindings,
            canonicalToothStates = extra.canonicalToothStates,
            error = combinedError,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, PatientProfileUiState(isLoading = true))

    // Helper data classes for combine result
    private data class CoreResult(
        val session: ClinicSession,
        val patient: PatientEntity?,
        val records: List<ToothRecordEntity>,
        val visits: List<VisitEntity>,
        val isLoading: Boolean,
        val error: AppError?,
        val syncStatus: SyncStatus
    )

    private data class SecondaryResult(
        val media: List<MediaEntity> = emptyList(),
        val appointments: List<AppointmentEntity> = emptyList(),
        val labOrders: List<LabOrderEntity> = emptyList(),
        val ledgerEntries: List<LedgerEntry> = emptyList(),
        val finance: PatientFinance = PatientFinance(),
        val familyMembers: List<PatientEntity> = emptyList(),
        val doctors: List<UserProfile> = emptyList(),
        val treatmentCases: List<TreatmentCaseEntity> = emptyList(),
        val clinicalFacts: List<ClinicalFactEntity> = emptyList(),
        val canonicalFindings: List<CanonicalClinicalFindingEntity> = emptyList(),
        val canonicalToothStates: List<CanonicalToothStateEntity> = emptyList()
    )

    val patient = uiState.map { it.patient }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val visitsWithFinance = uiState.map { it.visitsWithFinance }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val financialSummary = uiState.map { it.finance }.stateIn(viewModelScope, SharingStarted.Eagerly, PatientFinance())
    val complications = uiState.map { it.complications }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val patientTimeline = uiState.map { it.timeline }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val syncStatus = uiState.map { it.syncStatus }.stateIn(viewModelScope, SharingStarted.Eagerly, SyncStatus.SYNCED)
    val allRecords = uiState.map { it.records }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val allPatientMedia = uiState.map { it.media }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val clinicDoctors = uiState.map { it.clinicDoctors }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val priceForProc = MutableStateFlow<Map<ProcedureType, Double>>(emptyMap())

    val catalog: StateFlow<List<ClinicDiagnosisCatalogEntity>> = sessionManager.session
        .map { it.activeClinicId }
        .distinctUntilChanged()
        .flatMapLatest { cid: String ->
            if (cid.isBlank()) flowOf(emptyList())
            else diagRepo.observeCatalog(cid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun loadPriceFor(type: ProcedureType, variant: String = PriceVariantResolver.DEFAULT) {
        viewModelScope.launch(Dispatchers.IO) {
            val cid = sessionManager.session.value.activeClinicId
            if (cid.isBlank()) return@launch
            val price = clinicalActionHandler.getDefaultPrice(cid, type, variant)
            withContext(Dispatchers.Main) {
                priceForProc.value = priceForProc.value + (type to price)
            }
        }
    }

    suspend fun toothDiagnosisNames(toothNumber: Int): List<String> {
        val cid = sessionManager.session.value.activeClinicId
        val pid = _patientId.value ?: return emptyList()
        if (cid.isBlank()) return emptyList()
        return diagRepo.observeToothDiagnoses(cid, pid, toothNumber).first()
            .filter { !it.isDeleted }
            .map { it.diagnosisName }
    }

    fun setToothDiagnoses(toothNumber: Int, names: List<String>) {
        val cid = sessionManager.session.value.activeClinicId
        val pid = _patientId.value ?: return
        if (cid.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            _error.value = null
            try {
                clinicalActionHandler.setToothDiagnoses(cid, pid, toothNumber, names)
                _error.value = null
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _error.value = AppError.DatabaseError(e.message ?: "Failed to save diagnoses", e)
                }
            }
        }
    }

    fun addDiagnosisToCatalog(name: String) {
        val cid = sessionManager.session.value.activeClinicId
        if (cid.isBlank() || name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            clinicalActionHandler.addDiagnosisToCatalog(cid, name)
        }
    }

    fun retrySeedDiagnoses() {
        val cid = sessionManager.session.value.activeClinicId
        if (cid.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            clinicalActionHandler.seedDiagnoses(cid)
        }
    }

    suspend fun getBestSuggestedProcedure(diagnosisNames: Set<String>): ProcedureType? {
        val cid = sessionManager.session.value.activeClinicId
        return clinicalActionHandler.getBestSuggestedProcedure(cid, diagnosisNames)
    }

    fun recordPickedLink(diagnosisName: String, procedureType: ProcedureType) {
        val cid = sessionManager.session.value.activeClinicId
        if (cid.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            clinicalActionHandler.recordPickedLink(cid, diagnosisName, procedureType)
        }
    }

    fun getPriceForProcedure(type: ProcedureType) = priceForProc.value[type] ?: 0.0
    val clinicId: String get() = sessionManager.session.value.activeClinicId

    fun init(id: String, apptId: String? = null) {
        if (_patientId.value == id && _appointmentId.value == apptId) return
        _patientId.value = id
        _appointmentId.value = apptId
    }

    fun loadClinicDoctors() {
        val cid = sessionManager.session.value.activeClinicId
        if (cid.isNotBlank()) authManager.startStaffSync(cid)
    }

    fun deleteProcedure(id: String) = onEvent(PatientProfileUiEvent.DeleteProcedure(id))
    fun deleteVisit(id: String) = onEvent(PatientProfileUiEvent.DeleteVisit(id))
    fun finalizeVisit(id: String) = onEvent(PatientProfileUiEvent.FinalizeVisit(id))
    fun applyGlobalDiscount(amount: Double, desc: String) = onEvent(PatientProfileUiEvent.ApplyGlobalDiscount(amount, desc))
    fun transferCaseTo(doctorUid: String) = onEvent(PatientProfileUiEvent.TransferCase(doctorUid))
    fun deletePatient(onSuccess: () -> Unit = {}) {
        onEvent(PatientProfileUiEvent.DeletePatient)
        onSuccess()
    }
    fun dismissError() = onEvent(PatientProfileUiEvent.DismissError)
    fun deleteMedia(id: String) = onEvent(PatientProfileUiEvent.DeleteMedia(id))

    fun photoFile(visitId: String, fileName: String) = mediaManager.fileForVisit(visitId, fileName)

    fun uploadBitmap(bitmap: Bitmap, patientId: String, visitId: String = "") {
        viewModelScope.launch {
            val fileName = "IMG_${System.currentTimeMillis()}.jpg"
            val targetVisit = visitId.ifBlank { "PATIENT_$patientId" }
            val file = mediaManager.fileForVisit(targetVisit, fileName)
            withContext(Dispatchers.IO) {
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
            }
            val media = MediaEntity(
                id = IdGenerator.media(),
                clinicId = sessionManager.session.value.activeClinicId,
                patientId = patientId,
                visitId = visitId,
                fileName = fileName,
                createdAt = System.currentTimeMillis()
            )
            upsertMediaUseCase(media)
        }
    }

    fun uploadUri(uri: Uri, patientId: String, context: Context, visitId: String = "") {
        viewModelScope.launch {
            val fileName = "IMG_${System.currentTimeMillis()}.jpg"
            val targetVisit = visitId.ifBlank { "PATIENT_$patientId" }
            val file = mediaManager.fileForVisit(targetVisit, fileName)
            withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(file).use { output ->
                        input.copyTo(output)
                    }
                }
            }
            val media = MediaEntity(
                id = IdGenerator.media(),
                clinicId = sessionManager.session.value.activeClinicId,
                patientId = patientId,
                visitId = visitId,
                fileName = fileName,
                createdAt = System.currentTimeMillis()
            )
            upsertMediaUseCase(media)
        }
    }

    fun loadPricesForProcedures(types: List<ProcedureType>) {
        viewModelScope.launch {
            val map = mutableMapOf<ProcedureType, Double>()
            types.forEach { type ->
                val price = priceRepo.getDefaultPrice(sessionManager.session.value.activeClinicId, type, "DEFAULT")
                map[type] = price
            }
            priceForProc.value = map
        }
    }

    fun getSymptomsForTooth(toothNumber: Int): ToothSymptoms {
        val rec = uiState.value.records.currentRecordForTooth(toothNumber) ?: return ToothSymptoms()
        return try {
            json.decodeFromString<ToothSymptoms>(rec.symptomsJson)
        } catch (_: Exception) { ToothSymptoms() }
    }

    fun saveToothSymptoms(toothNumber: Int, symptoms: ToothSymptoms) {
        viewModelScope.launch {
            val rec = uiState.value.records.currentRecordForTooth(toothNumber)
            if (rec != null) {
                val updated = rec.copy(symptomsJson = json.encodeToString(symptoms), updatedAt = System.currentTimeMillis())
                upsertToothRecordUseCase(updated)
            }
        }
    }

    fun chartCariesFinding(toothNumber: Int, surfaces: List<String>, notes: String, existingId: String? = null) {
        val pid = _patientId.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val details = ProcedureDetails.FillingDetails(
                surfaces = surfaces,
                notes = notes
            )
            clinicalRepo.saveClinicalFinding(
                patientId = pid,
                toothNumber = toothNumber,
                findingType = FindingType.CARIES,
                description = notes.ifBlank { "Caries finding for tooth #$toothNumber" },
                details = details,
                existingRecordId = existingId
            )
        }
    }

    fun chartMissingCondition(toothNumber: Int, existingId: String? = null) {
        val pid = _patientId.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val details = ProcedureDetails.GeneralProcedureDetails(notes = "Marked as Missing")
            clinicalRepo.saveClinicalCondition(
                patientId = pid,
                toothNumber = toothNumber,
                procedureType = ProcedureType.MISSING,
                toothStateStatus = ToothStateStatus.MISSING,
                details = details,
                existingRecordId = existingId
            )
        }
    }

    fun chartExistingRestorationCondition(toothNumber: Int, material: String, surfaces: List<String>, notes: String, existingId: String? = null) {
        val pid = _patientId.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val details = ProcedureDetails.FillingDetails(
                material = material,
                surfaces = surfaces,
                notes = notes
            )
            clinicalRepo.saveClinicalCondition(
                patientId = pid,
                toothNumber = toothNumber,
                procedureType = ProcedureType.EXISTING_RESTO,
                toothStateStatus = ToothStateStatus.EXISTING_RESTO,
                details = details,
                existingRecordId = existingId
            )
        }
    }

    fun chartExistingRestorationCondition(toothNumber: Int, material: FillingMaterial, surfaces: List<String>, notes: String, existingId: String? = null) {
        chartExistingRestorationCondition(toothNumber, material.name, surfaces, notes, existingId)
    }

    fun onEvent(event: PatientProfileUiEvent) {
        viewModelScope.launch {
            val patientId = _patientId.value ?: return@launch
            when (event) {
                is PatientProfileUiEvent.AddPayment -> {
                    if (!isRecordingPaymentAction.compareAndSet(false, true)) return@launch
                    try {
                        recordPaymentUseCase(
                            patientId = patientId,
                            amount = event.amount,
                            discount = 0.0,
                            note = event.desc,
                            doctorId = currentUserUid ?: "",
                            source = event.source,
                            visitId = null
                        )
                    } finally {
                        isRecordingPaymentAction.set(false)
                    }
                }
                is PatientProfileUiEvent.AddDiscount -> {
                    val role = sessionManager.session.value.role
                    if (role == UserRole.ASSISTANT || role == UserRole.RECEPTION) return@launch
                    if (!isRecordingPaymentAction.compareAndSet(false, true)) return@launch
                    try {
                        ledgerEngine.recordPayment(
                            paymentId = IdGenerator.transaction(),
                            patientId = patientId,
                            visitId = null,
                            amount = 0.0,
                            discount = event.amount,
                            doctorId = currentUserUid ?: "",
                            note = event.desc,
                            source = TransactionSource.CASH
                        )
                    } finally {
                        isRecordingPaymentAction.set(false)
                    }
                }
                is PatientProfileUiEvent.AddRefund -> {
                    if (event.reason == RefundReason.TREATMENT_CANCELLED) {
                        if (event.selectedProcedureIds.isEmpty()) {
                            _error.value = AppError.DatabaseError("TREATMENT_CANCELLED requires selecting at least one procedure.")
                            return@launch
                        }
                        val res = transactionCoordinator.cancelProceduresWithRefund(
                            operationId = IdGenerator.transaction(),
                            procedureIds = event.selectedProcedureIds,
                            patientId = patientId,
                            refundAmount = event.amount,
                            reason = event.reason,
                            doctorId = currentUserUid ?: "",
                            retainedAmount = event.retainedAmount
                        )
                        if (res is CoordinationResult.Error) {
                            _error.value = AppError.ValidationError(res.message)
                        }
                    } else {
                        try {
                            ledgerEngine.recordRefund(
                                refundId = IdGenerator.transaction(),
                                patientId = patientId,
                                visitId = null,
                                amount = event.amount,
                                doctorId = currentUserUid ?: ""
                            )
                        } catch (e: IllegalStateException) {
                            _error.value = AppError.ValidationError(e.message ?: "Refund exceeds maximum refundable limit.")
                        }
                    }
                }
                is PatientProfileUiEvent.ReactivateProcedure -> {
                    val proc = toothRecordRepo.getAllToothRecordsOnce().find { it.id == event.procedureId } ?: return@launch
                    val chargeAmount = priceRepo.getDefaultPrice(currentClinicId ?: "", proc.procedureType, "DEFAULT")
                    transactionCoordinator.reactivateProcedure(
                        operationId = IdGenerator.transaction(),
                        procedureId = proc.id,
                        visitId = proc.visitId,
                        patientId = patientId,
                        originalChargeAmount = chargeAmount,
                        doctorId = currentUserUid ?: ""
                    )
                }
                is PatientProfileUiEvent.UseWallet -> {
                    if (!isRecordingPaymentAction.compareAndSet(false, true)) return@launch
                    try {
                        ledgerEngine.recordPayment(
                            paymentId = IdGenerator.transaction(),
                            patientId = patientId,
                            visitId = null,
                            amount = event.amount,
                            note = "Wallet payment",
                            source = TransactionSource.WALLET,
                            doctorId = currentUserUid ?: ""
                        )
                    } finally {
                        isRecordingPaymentAction.set(false)
                    }
                }
                is PatientProfileUiEvent.TransferCase -> {
                    val p = uiState.value.patient ?: return@launch
                    upsertPatientUseCase(p.copy(
                        assignedDoctorId = event.doctorUid,
                        updatedAt = System.currentTimeMillis()
                    ))
                }
                is PatientProfileUiEvent.DeleteProcedure -> {
                    deleteToothRecordUseCase(event.id)
                    auditRepo.logAction(AuditActions.DELETE_PROCEDURE, "ToothRecord", event.id, patientId)
                }
                is PatientProfileUiEvent.DeleteVisit -> {
                    val visitId = event.id
                    toothRecordRepo.getAllToothRecordsOnce().filter { it.visitId == visitId }.forEach {
                        deleteToothRecordUseCase(it.id)
                    }
                    clinicalRepo.deleteVisit(visitId)
                    auditRepo.logAction(AuditActions.DELETE_VISIT, "Visit", visitId, patientId)
                }
                is PatientProfileUiEvent.FinalizeVisit -> {
                    closeVisitUseCase(event.id, patientId)
                }
                is PatientProfileUiEvent.SaveMediaAnnotations -> {
                    val m = mediaRepo.getAllMediaOnce().find { it.id == event.id } ?: return@launch
                    upsertMediaUseCase(m.copy(annotationsJson = event.json, updatedAt = System.currentTimeMillis()))
                }
                is PatientProfileUiEvent.ApplyGlobalDiscount -> {
                    val role = sessionManager.session.value.role
                    if (role == UserRole.ASSISTANT || role == UserRole.RECEPTION) return@launch
                    if (!isRecordingPaymentAction.compareAndSet(false, true)) return@launch
                    try {
                        ledgerEngine.recordPayment(
                            paymentId = IdGenerator.transaction(),
                            patientId = patientId,
                            visitId = null,
                            amount = 0.0,
                            discount = event.amount,
                            doctorId = currentUserUid ?: "",
                            note = event.desc,
                            source = TransactionSource.CASH
                        )
                    } finally {
                        isRecordingPaymentAction.set(false)
                    }
                }
                is PatientProfileUiEvent.ReopenProcedure -> {
                    val record = toothRecordRepo.getAllToothRecordsOnce().find { it.id == event.id } ?: return@launch
                    upsertToothRecordUseCase(record.copy(status = RecordStatus.ACTIVE, updatedAt = System.currentTimeMillis()))
                    auditRepo.logAction(AuditActions.REOPEN_PROCEDURE, "ToothRecord", event.id, patientId, "Status: COMPLETED", "Status: ACTIVE")
                }
                is PatientProfileUiEvent.DeleteMedia -> {
                    deleteMediaUseCase(event.id)
                    auditRepo.logAction(AuditActions.DELETE_MEDIA, "Media", event.id, patientId)
                }
                is PatientProfileUiEvent.ScheduleAppointment -> {
                    val cId = sessionManager.session.value.activeClinicId
                    if (cId.isBlank()) return@launch
                    withContext(Dispatchers.IO) {
                        val startMs = com.aoclinic.domain.AppointmentSchedule.floorToMinute(event.date)
                        val endMs = com.aoclinic.domain.AppointmentSchedule.endAt(startMs, 30)
                        val clashes = appointmentRepo.conflictingAppointments(startMs, endMs, "")
                        if (clashes.isNotEmpty()) {
                            val firstClash = clashes.first()
                            val clashTime = java.text.SimpleDateFormat("HH:mm", java.util.Locale.ENGLISH).format(java.util.Date(firstClash.date))
                            val pName = firstClash.patientName
                            val isArabic = java.util.Locale.getDefault().language == "ar"
                            val currentAppointmentStrings = if (isArabic) com.aoclinic.ui.theme.ArabicStrings.appointmentGroup else com.aoclinic.ui.theme.EnglishStrings.appointmentGroup
                            val msg = String.format(java.util.Locale.getDefault(), currentAppointmentStrings.clash_format, pName, clashTime)
                            _error.value = AppError.DatabaseError(msg)
                            return@withContext
                        }

                        val existingAppts = appointmentRepo.getAllAppointmentsOnce()
                        val existing = existingAppts.find { appt ->
                            !appt.isDeleted &&
                            appt.patientId == patientId &&
                            appt.contactStatus != "CANCELLED" &&
                            appt.contactStatus != "NO_SHOW" &&
                            (appt.date == event.date || Math.abs(appt.date - event.date) < 60_000L)
                        }
                        if (existing != null) {
                            appointmentRepo.upsertAppointment(
                                existing.copy(
                                    date = event.date,
                                    notes = event.note.ifBlank { existing.notes },
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        } else {
                            val nowMs = System.currentTimeMillis()
                            val actionablePlanItems = uiState.value.records.filter { record ->
                                record.status == RecordStatus.PROPOSED && !record.isDeleted &&
                                uiState.value.visitsWithFinance.find { it.visit.id == record.visitId }?.visit?.isClosed != true &&
                                uiState.value.appointments.none { appt ->
                                    !appt.isDeleted && appt.date >= nowMs &&
                                    appt.contactStatus != "CANCELLED" && appt.contactStatus != "NO_SHOW" &&
                                    (appt.procedureId == record.id || appt.procedureId.isNullOrBlank())
                                }
                            }
                            val autoProcedureId = if (actionablePlanItems.size == 1) actionablePlanItems.first().id else null

                            val appt = AppointmentEntity(
                                id = IdGenerator.appointment(),
                                clinicId = cId,
                                patientId = patientId,
                                patientName = uiState.value.patient?.name ?: "",
                                date = event.date,
                                procedureId = autoProcedureId,
                                notes = event.note,
                                updatedAt = nowMs
                            )
                            appointmentRepo.upsertAppointment(appt)
                        }
                    }
                }
                is PatientProfileUiEvent.DeletePatient -> {
                    deletePatientUseCase(patientId)
                    _error.value = AppError.DatabaseError("PATIENT_DELETED")
                }
                is PatientProfileUiEvent.DismissError -> {
                    _error.value = null
                }
            }
        }
    }

    fun linkFamilyMember(targetPatientId: String, relation: String) {
        val currentPatient = patient.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val targetPatient = patientRepo.getPatientByIdOnce(targetPatientId) ?: return@launch
            val famId = currentPatient.familyId ?: targetPatient.familyId ?: "FAM_${IdGenerator.patient().takeLast(6)}"

            val targetGender = targetPatient.gender
            val currentGender = currentPatient.gender
            val reverseRole = when (relation.lowercase()) {
                "husband", "wife" -> if (currentGender.equals("FEMALE", true)) "Husband" else "Wife"
                "brother", "sister" -> if (targetGender.equals("FEMALE", true)) "Sister" else "Brother"
                else -> null
            }

            val updatedCurrent = currentPatient.copy(
                familyId = famId,
                familyRole = reverseRole ?: currentPatient.familyRole,
                updatedAt = System.currentTimeMillis(),
                version = currentPatient.version + 1
            )
            val updatedTarget = targetPatient.copy(
                familyId = famId,
                familyRole = relation,
                updatedAt = System.currentTimeMillis(),
                version = targetPatient.version + 1
            )

            upsertPatientUseCase(updatedCurrent)
            upsertPatientUseCase(updatedTarget)
        }
    }

    fun unlinkFamilyMember(targetPatientId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val targetPatient = patientRepo.getPatientByIdOnce(targetPatientId) ?: return@launch
            val updated = targetPatient.copy(
                familyId = null,
                familyRole = null,
                updatedAt = System.currentTimeMillis(),
                version = targetPatient.version + 1
            )
            upsertPatientUseCase(updated)
        }
    }

    suspend fun getAllClinicPatients(): List<PatientEntity> {
        return patientRepo.getAllPatientsOnce()
    }

    private fun calculateComplications(records: List<ToothRecordEntity>): List<String> {
        val comp = mutableListOf<String>()
        records.forEach { r ->
            if (r.detailsJson.contains("brokenFile") && r.detailsJson.contains("true")) {
                comp.add("Tooth ${r.toothNumber}: Broken Instrument")
            }
            if (r.detailsJson.contains("perforation") && r.detailsJson.contains("true")) {
                comp.add("Tooth ${r.toothNumber}: Perforation")
            }
            if (r.detailsJson.contains("ledge") && r.detailsJson.contains("true")) {
                comp.add("Tooth ${r.toothNumber}: Ledge Formation")
            }
        }
        return comp.distinct()
    }
}
