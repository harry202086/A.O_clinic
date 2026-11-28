package com.aoclinic.ui.screens

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalMediaRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.ClinicalTemplateRepository
import com.aoclinic.data.repo.LabOrderRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.data.repo.PriceListRepository
import com.aoclinic.data.repo.ToothRecordRepository
import com.aoclinic.domain.*
import com.aoclinic.system.AuthManager
import com.aoclinic.system.IdGenerator
import com.aoclinic.system.MediaStoreManager
import com.aoclinic.system.SessionManager
import com.aoclinic.system.UserRole
import com.aoclinic.usecase.clinical.DeleteMediaUseCase
import com.aoclinic.usecase.clinical.DeleteToothRecordUseCase
import com.aoclinic.usecase.clinical.SaveProcedureUseCase
import com.aoclinic.usecase.clinical.UpsertLabOrderUseCase
import com.aoclinic.usecase.clinical.UpsertMediaUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject

data class ProcedureConflictState(
    val message: String,
    val candidates: List<TreatmentCaseEntity>
)

data class ProcedureUiState(
    val patient: PatientEntity? = null,
    val currentRecord: ToothRecordEntity? = null,
    val allPatientRecords: List<ToothRecordEntity> = emptyList(),
    val procedureDetails: ProcedureDetails = ProcedureDetails.GeneralProcedureDetails(""),
    val availableVariants: List<PriceListEntity> = emptyList(),
    val selectedVariant: PriceListEntity? = null,
    val manualCostOverride: Double? = null,
    val resolvedCost: Double = 0.0,
    val validationError: String? = null,
    val showCompletionSuggestion: Boolean = false,
    val isLoading: Boolean = false,
    val priceForCurrentType: Map<ProcedureType, Double> = emptyMap(),
    val error: String? = null,
    val conflictState: ProcedureConflictState? = null
)

sealed class ProcedureUiEvent {
    data class LoadPatient(val visitId: String) : ProcedureUiEvent()
    data class SetInitialDetails(val details: ProcedureDetails, val recordId: String?) : ProcedureUiEvent()
    data class LoadVariants(val type: ProcedureType, val toothNumber: Int, val existingVariant: String? = null, val existingPrice: Double? = null) : ProcedureUiEvent()
    data class SelectVariant(val variant: PriceListEntity) : ProcedureUiEvent()
    data class OverrideCost(val cost: Double) : ProcedureUiEvent()
    object ClearCostOverride : ProcedureUiEvent()
    object ClearValidationError : ProcedureUiEvent()
    data class AddSession(val title: String, val doctorId: String) : ProcedureUiEvent()
    data class UpdateSession(val sessionId: String, val title: String) : ProcedureUiEvent()
    data class DeleteSession(val sessionId: String) : ProcedureUiEvent()
    object CompleteRecord : ProcedureUiEvent()
    object DismissSuggestion : ProcedureUiEvent()
    data class LoadPriceForType(val type: ProcedureType) : ProcedureUiEvent()
}

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class ProcedureVm @Inject constructor(
    private val patientRepo: PatientRepository,
    private val clinicalRepo: ClinicalRepository,
    private val toothRecordRepo: ToothRecordRepository,
    private val templateRepo: ClinicalTemplateRepository,
    private val priceRepo: PriceListRepository,
    private val ledgerEngine: LedgerEngine,
    private val saveProcedureUseCase: SaveProcedureUseCase,
    private val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val media: MediaStoreManager,
    private val mediaRepo: ClinicalMediaRepository,
    private val deleteToothRecordUseCase: DeleteToothRecordUseCase,
    private val upsertLabOrderUseCase: UpsertLabOrderUseCase,
    private val upsertMediaUseCase: UpsertMediaUseCase,
    private val deleteMediaUseCase: DeleteMediaUseCase,
    private val labOrderRepository: LabOrderRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProcedureUiState())
    val uiState: StateFlow<ProcedureUiState> = _uiState.asStateFlow()

    val patient = _uiState.map { it.patient }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val procedureDetails = _uiState.map { it.procedureDetails }.stateIn(viewModelScope, SharingStarted.Eagerly, ProcedureDetails.GeneralProcedureDetails(""))
    val currentRecord = _uiState.map { it.currentRecord }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val availableVariants = _uiState.map { it.availableVariants }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val selectedVariant = _uiState.map { it.selectedVariant }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val manualCostOverride = _uiState.map { it.manualCostOverride }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val validationError = _uiState.map { it.validationError }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val resolvedCost = _uiState.map { it.resolvedCost }.stateIn(viewModelScope, SharingStarted.Eagerly, 0.0)
    val showCompletionSuggestion = _uiState.map { it.showCompletionSuggestion }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val priceForCurrentType = _uiState.map { it.priceForCurrentType }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val noteTemplates: Flow<List<NoteTemplateEntity>> = templateRepo.allNoteTemplatesFlow()

    val currentClinicId: String? get() = sessionManager.session.value.activeClinicId.takeIf { it.isNotBlank() }
    val currentUserUid: String? get() = sessionManager.session.value.uid.takeIf { it.isNotBlank() }

    fun hasClinicalAccess(): Boolean = authManager.hasAccess(UserRole.SPECIALIST)
    fun hasFinancialAccess(): Boolean = authManager.hasAccess(UserRole.OWNER)
    fun hasOwnerAccess(): Boolean = authManager.hasAccess(UserRole.OWNER)

    val debt = _uiState.flatMapLatest { state ->
        state.patient?.id?.let { ledgerEngine.patientFinanceFlow(it) } ?: flowOf(null)
    }.map { it?.debt ?: 0.0 }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0.0)

    private val _currentVisitId = MutableStateFlow<String?>(null)
    private val _patientId = MutableStateFlow<String?>(null)
    
    private val _selectedLabOrderId = MutableStateFlow<String?>(null)
    val selectedLabOrderId: StateFlow<String?> = _selectedLabOrderId.asStateFlow()

    fun setSelectedLabOrderId(id: String?) {
        _selectedLabOrderId.value = id
    }

    val patientLabOrders: StateFlow<List<LabOrderEntity>> = _patientId.filterNotNull()
        .flatMapLatest { pId ->
            val clinicId = sessionManager.session.value.activeClinicId
            labOrderRepository.labOrdersForPatient(clinicId, pId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _appointmentId = MutableStateFlow<String?>(null)
    private val _currentRecordId = MutableStateFlow<String?>(null)
    var currentToothNumber: Int = 0
    private val json = Json { ignoreUnknownKeys = true }

    init {
        // Resolve cost reactively
        combine(
            _uiState.map { it.selectedVariant }.distinctUntilChanged(),
            _uiState.map { it.manualCostOverride }.distinctUntilChanged(),
            _uiState.map { it.procedureDetails }.distinctUntilChanged()
        ) { variant, override, details ->
            resolveCostLogic(details, variant, override)
        }.onEach { cost ->
            _uiState.update { it.copy(resolvedCost = cost) }
        }.launchIn(viewModelScope)

        // Observe patient and records
        combine(_patientId.filterNotNull(), _currentVisitId.filterNotNull()) { p, v -> p to v }
            .flatMapLatest { (pId, vId) ->
                combine(
                    patientRepo.patientFlow(pId),
                    toothRecordRepo.allToothRecordsForPatientFlow(pId)
                ) { p, records -> p to records }
            }.onEach { (p, records) ->
                _uiState.update { it.copy(patient = p, allPatientRecords = records) }
            }.launchIn(viewModelScope)
    }

    private fun resolveCostLogic(details: ProcedureDetails, variant: PriceListEntity?, override: Double?): Double {
        if (override != null) return override
        return when (details) {
            is ProcedureDetails.ProsthodonticDetails -> {
                val price = variant?.price ?: 0.0
                val units = details.units.size.coerceAtLeast(1)
                price * units
            }
            else -> variant?.price ?: 0.0
        }
    }

    fun onEvent(event: ProcedureUiEvent) {
        when (event) {
            is ProcedureUiEvent.LoadPatient -> _currentVisitId.value = event.visitId
            is ProcedureUiEvent.SetInitialDetails -> setInitialDetailsInternal(event.details, event.recordId)
            is ProcedureUiEvent.LoadVariants -> loadVariantsInternal(event.type, event.toothNumber, event.existingVariant, event.existingPrice)
            is ProcedureUiEvent.SelectVariant -> selectVariantInternal(event.variant)
            is ProcedureUiEvent.OverrideCost -> _uiState.update { it.copy(manualCostOverride = event.cost) }
            ProcedureUiEvent.ClearCostOverride -> _uiState.update { it.copy(manualCostOverride = null) }
            ProcedureUiEvent.ClearValidationError -> _uiState.update { it.copy(validationError = null) }
            is ProcedureUiEvent.AddSession -> addSessionInternal(event.title, event.doctorId)
            is ProcedureUiEvent.UpdateSession -> updateSessionInternal(event.sessionId, event.title)
            is ProcedureUiEvent.DeleteSession -> deleteSessionInternal(event.sessionId)
            ProcedureUiEvent.CompleteRecord -> completeRecordInternal()
            ProcedureUiEvent.DismissSuggestion -> _uiState.update { it.copy(showCompletionSuggestion = false) }
            is ProcedureUiEvent.LoadPriceForType -> loadPriceForTypeInternal(event.type)
        }
    }

    fun loadPatientByVisit(visitId: String) = onEvent(ProcedureUiEvent.LoadPatient(visitId))
    
    fun initContext(patientId: String, visitId: String, appointmentId: String?) {
        Log.d("AO_FORENSIC_B1_VM", "ProcedureVm.initContext VM@${System.identityHashCode(this)} patientId=$patientId visitId=$visitId appointmentId=$appointmentId")
        _patientId.value = patientId
        _currentVisitId.value = visitId
        _appointmentId.value = appointmentId
    }
    fun setInitialDetails(details: ProcedureDetails, recordId: String?) = onEvent(ProcedureUiEvent.SetInitialDetails(details, recordId))
    fun loadVariantsForProcedure(type: ProcedureType, tooth: Int, variant: String? = null, price: Double? = null) = onEvent(ProcedureUiEvent.LoadVariants(type, tooth, variant, price))
    fun selectVariant(item: PriceListEntity) = onEvent(ProcedureUiEvent.SelectVariant(item))
    fun overrideCost(cost: Double) = onEvent(ProcedureUiEvent.OverrideCost(cost))
    fun clearCostOverride() = onEvent(ProcedureUiEvent.ClearCostOverride)
    fun clearValidationError() = onEvent(ProcedureUiEvent.ClearValidationError)
    fun addSession(title: String, drId: String) = onEvent(ProcedureUiEvent.AddSession(title, drId))
    fun updateSession(id: String, title: String) = onEvent(ProcedureUiEvent.UpdateSession(id, title))
    fun deleteSession(id: String) = onEvent(ProcedureUiEvent.DeleteSession(id))
    fun completeRecord() = onEvent(ProcedureUiEvent.CompleteRecord)
    fun dismissSuggestion() = onEvent(ProcedureUiEvent.DismissSuggestion)
    fun loadPriceForType(type: ProcedureType) = onEvent(ProcedureUiEvent.LoadPriceForType(type))

    fun resolveConflictWithExistingCase(caseId: String) {
        _uiState.update { it.copy(conflictState = null) }
        requestSave(
            status = _uiState.value.currentRecord?.status ?: RecordStatus.ACTIVE,
            selectedCaseId = caseId,
            forceNewCase = false
        )
    }

    fun resolveConflictWithNewCase() {
        _uiState.update { it.copy(conflictState = null) }
        requestSave(
            status = _uiState.value.currentRecord?.status ?: RecordStatus.ACTIVE,
            selectedCaseId = null,
            forceNewCase = true
        )
    }

    fun dismissConflict() {
        _uiState.update { it.copy(conflictState = null) }
    }

    fun requestSave(
        status: RecordStatus,
        details: ProcedureDetails? = null,
        cost: Double? = null,
        toothNumber: Int? = null,
        selectedUnits: List<Int>? = null,
        snapshotVariant: String = "DEFAULT",
        procedureType: ProcedureType? = null,
        selectedCaseId: String? = null,
        forceNewCase: Boolean = false,
        onSuccess: () -> Unit = {}
    ) {
        if (!hasClinicalAccess()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, validationError = null) }
            try {
                var vId = _currentVisitId.value ?: ""
                val pId = _patientId.value ?: ""

                if (pId.isBlank()) {
                    _uiState.update { it.copy(validationError = "No patient context") }
                    return@launch
                }

                if (vId == "current" || vId.isBlank()) {
                    val res = clinicalRepo.resolveOrCreateActiveVisit(pId, _appointmentId.value)
                    if (res is AppResult.Success) {
                        vId = res.data.id
                        _currentVisitId.value = vId
                    } else {
                        val errorMsg = (res as? AppResult.Error)?.error?.message ?: "Failed to resolve active visit"
                        _uiState.update { it.copy(validationError = errorMsg) }
                        return@launch
                    }
                }

                val finalDetails = details ?: _uiState.value.procedureDetails
                val finalCost = cost ?: _uiState.value.resolvedCost
                val finalTooth = toothNumber ?: currentToothNumber
                val procType = procedureType
                    ?: _uiState.value.currentRecord?.procedureType
                    ?: throw IllegalArgumentException("Explicit ProcedureType required when creating a new procedure")

                Log.d("AO_FORENSIC_B1_SAVE", "ProcedureVm.requestSave VM@${System.identityHashCode(this)} patientId=$pId visitId=$vId toothNumber=$finalTooth procedureType=$procType status=$status cost=$finalCost selectedCaseId=$selectedCaseId forceNewCase=$forceNewCase timestamp=${System.currentTimeMillis()}")

                if (selectedUnits != null && selectedUnits.size > 1) {
                    bulkSaveRecordsInternal(vId, selectedUnits, procType, status, finalDetails, finalCost, snapshotVariant)
                } else {
                    saveRecordInternal(
                        existingId = _uiState.value.currentRecord?.id,
                        visitId = vId,
                        toothNumber = finalTooth,
                        procedureType = procType,
                        status = status,
                        details = finalDetails,
                        cost = finalCost,
                        snapshotVariant = snapshotVariant,
                        selectedCaseId = selectedCaseId,
                        forceNewCase = forceNewCase
                    )
                }
                onSuccess()
            } catch (e: Exception) {
                _uiState.update { it.copy(validationError = e.message ?: "Unknown save error") }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun onSave(status: RecordStatus, procedureType: ProcedureType? = null) = requestSave(status = status, procedureType = procedureType)

    private fun loadPriceForTypeInternal(type: ProcedureType) {
        viewModelScope.launch {
            if (_uiState.value.priceForCurrentType.containsKey(type)) return@launch
            val price = priceRepo.getDefaultPrice(currentClinicId ?: "", type, "DEFAULT")
            _uiState.update { it.copy(priceForCurrentType = it.priceForCurrentType + (type to price)) }
        }
    }

    private fun completeRecordInternal() {
        if (!hasClinicalAccess()) return
        viewModelScope.launch {
            val current = _uiState.value.currentRecord ?: return@launch
            val visit = clinicalRepo.getVisitById(current.visitId)
            val patientId = visit?.patientId ?: ""
            
            val result = saveProcedureUseCase(
                patientId = patientId,
                explicitVisitId = current.visitId,
                toothNumber = current.toothNumber,
                procedureType = current.procedureType,
                status = RecordStatus.COMPLETED,
                details = _uiState.value.procedureDetails,
                cost = _uiState.value.resolvedCost,
                existingRecordId = current.id,
                doctorId = currentUserUid ?: ""
            )

            if (result is AppResult.Success) {
                if (getNextSuggestions(current.procedureType).isNotEmpty()) {
                    _uiState.update { it.copy(showCompletionSuggestion = true) }
                }
            } else {
                _uiState.update { it.copy(validationError = (result as AppResult.Error).error.message) }
            }
        }
    }

    private fun setInitialDetailsInternal(details: ProcedureDetails, recordId: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            applyInitialDetails(details, recordId)
        }
    }

    private suspend fun applyInitialDetails(details: ProcedureDetails, recordId: String?) {
        _currentRecordId.value = recordId
        if (recordId != null) {
            val ledgerEntries = ledgerEngine.getLedgerByRecordIdOnce(recordId)
            val syncedSessions = details.sessions.toMutableList()

            // Only consider PAYMENT entries as sessions in this context
            ledgerEntries.filter { it.type == LedgerEntryType.PAYMENT }.forEach { entry ->
                val sessionId = entry.id.removePrefix("PAY_")
                if (syncedSessions.none { it.id == sessionId }) {
                    syncedSessions.add(
                        TreatmentSession(
                            id = sessionId,
                            date = entry.date,
                            title = entry.note,
                            paidInSession = entry.amount,
                            isFromWallet = entry.source == TransactionSource.WALLET,
                            labFee = entry.labFee,
                            doctorId = entry.doctorId,
                            myShare = 0.0
                        )
                    )
                }
            }
            _uiState.update { it.copy(procedureDetails = details.copyWithSessions(syncedSessions)) }
        } else {
            _uiState.update { it.copy(procedureDetails = details) }
        }
    }

    private fun updateSessionInternal(id: String, title: String) {
        if (!hasClinicalAccess()) return
        viewModelScope.launch(Dispatchers.IO) {
            val currentDetails = _uiState.value.procedureDetails
            val updatedSessions = currentDetails.sessions.map { if (it.id == id) it.copy(title = title) else it }
            _uiState.update { it.copy(procedureDetails = currentDetails.copyWithSessions(updatedSessions)) }
        }
    }

    private fun addSessionInternal(title: String, doctorId: String) {
        if (!hasClinicalAccess()) return
        viewModelScope.launch(Dispatchers.IO) {
            val sessionId = IdGenerator.transaction()
            val newSession = TreatmentSession(
                id = sessionId, 
                date = System.currentTimeMillis(), 
                title = title, 
                paidInSession = 0.0,
                doctorId = doctorId
            )
            val currentDetails = _uiState.value.procedureDetails
            val updatedSessions = currentDetails.sessions + newSession
            _uiState.update { it.copy(procedureDetails = currentDetails.copyWithSessions(updatedSessions)) }
        }
    }

    private fun deleteSessionInternal(sessionId: String) {
        if (!hasClinicalAccess()) return
        viewModelScope.launch(Dispatchers.IO) {
            val currentDetails = _uiState.value.procedureDetails
            val updatedSessions = currentDetails.sessions.filter { it.id != sessionId }
            _uiState.update { it.copy(procedureDetails = currentDetails.copyWithSessions(updatedSessions)) }
        }
    }

    private fun loadVariantsInternal(type: ProcedureType, toothNumber: Int, variant: String?, price: Double?) {
        currentToothNumber = toothNumber
        viewModelScope.launch {
            val cid = currentClinicId ?: ""
            val variants = priceRepo.getPricesForProcedure(cid, type)
            _uiState.update { it.copy(availableVariants = variants) }

            if (variant != null) {
                val found = variants.find { it.variant == variant }
                _uiState.update { it.copy(selectedVariant = found, manualCostOverride = if (price != null && price != found?.price) price else null) }
            } else {
                val default = when (type) {
                    ProcedureType.FILLING -> variants.find { it.variant == "COMPOSITE" } ?: variants.firstOrNull()
                    ProcedureType.RCT, ProcedureType.ENDO_REtreatment, ProcedureType.APEXIFICATION -> {
                        val pos = getToothQuadrantPosition(toothNumber)
                        val auto = when { pos <= 3 -> "ANTERIOR"; pos <= 5 -> "PREMOLAR"; else -> "MOLAR" }
                        variants.find { it.variant == auto } ?: variants.firstOrNull()
                    }
                    else -> variants.firstOrNull()
                }
                _uiState.update { it.copy(selectedVariant = default, manualCostOverride = null) }
            }
        }
    }

    private fun selectVariantInternal(item: PriceListEntity) {
        _uiState.update { it.copy(selectedVariant = item, manualCostOverride = null) }
        val currentDetails = _uiState.value.procedureDetails
        if (currentDetails is ProcedureDetails.FillingDetails) {
            val material = FillingMaterial.entries.find { it.variant == item.variant } ?: FillingMaterial.COMPOSITE
            _uiState.update { it.copy(procedureDetails = currentDetails.copy(material = material)) }
        }
    }

    fun getSessionPresets(type: ProcedureType): List<String> {
        return when (type) {
            ProcedureType.FILLING -> {
                val details = _uiState.value.procedureDetails
                if (details is ProcedureDetails.FillingDetails && details.material == FillingMaterial.AMALGAM) {
                    listOf("Cavity Preparation", "Cavity Disinfection", "Amalgam Packing", "Carving & Occlusion", "Temporary Filling", "Polishing")
                } else {
                    listOf("Shade Selection", "Cavity Preparation", "Cavity Disinfection", "Bonding & Layering", "Finishing & Polishing", "Temporary Filling")
                }
            }
            ProcedureType.RCT -> listOf("Access Cavity", "Working Length", "Canal Shaping", "Irrigation & Medication", "Obturation", "Post & Core", "Final Build-up")
            ProcedureType.ENDO_REtreatment -> listOf("GP Removal", "Canal Scouting", "Retreatment Shaping", "Irrigation", "Re-obturation", "Post & Core")
            ProcedureType.APEXIFICATION -> listOf("Access & WL", "Ca(OH)2 Dressing", "MTA Placement", "Apical Barrier Check", "Obturation", "Build-up")
            ProcedureType.CROWN, ProcedureType.BRIDGE -> listOf("Preparation", "Impression", "Temporary Crown", "Try-in", "Cementation")
            ProcedureType.IMPLANT_PLACEMENT -> listOf("Implant Placement", "Cover Screw", "Healing Abutment", "Final Impression", "Crown Delivery")
            ProcedureType.RPD, ProcedureType.COMPLETE_DENTURE -> listOf("Primary Impression", "Final Impression", "Try-in", "Delivery", "Follow-up")
            ProcedureType.SCALING, ProcedureType.DEEP_SCALING -> listOf("Upper Right", "Upper Left", "Lower Right", "Lower Left", "Polish & Review")
            else -> listOf("Session 1", "Session 2", "Session 3", "Follow-up")
        }
    }

    fun getNextSuggestedSession(type: ProcedureType, completedSessions: List<TreatmentSession>): String? {
        val presets = getSessionPresets(type)
        val completedNames = completedSessions.map { it.title.trim() }
        return presets.firstOrNull { preset -> completedNames.none { it.equals(preset, ignoreCase = true) } }
    }

    fun getSmartSuggestions(toothNumber: Int): List<ProcedureType> {
        val pos = getToothQuadrantPosition(toothNumber)
        val isMolar = pos >= 6; val isPremolar = pos in 4..5; val isAnterior = pos <= 3
        val existingSymptoms = getSymptomsForTooth(toothNumber)
        val recProc = existingSymptoms?.recommendedProcedure ?: ""
        return buildList {
            if (recProc.contains("RCT") || isMolar || isPremolar) add(ProcedureType.RCT)
            if (recProc.contains("Filling") || isAnterior) add(ProcedureType.FILLING)
            if (isMolar || isPremolar) add(ProcedureType.CROWN)
            if (recProc.contains("RCT")) add(ProcedureType.ENDO_REtreatment)
            if (isMolar) add(ProcedureType.EXTRACTION)
        }.distinct().take(4)
    }

    fun getSymptomsForTooth(toothNumber: Int): ToothSymptoms? {
        val record = _uiState.value.allPatientRecords.find { it.toothNumber == toothNumber }
        return record?.symptomsJson?.takeIf { it.isNotBlank() && it != "{}" }?.let {
            try { json.decodeFromString<ToothSymptoms>(it) } catch (e: Exception) { null }
        }
    }

    private fun getToothQuadrantPosition(n: Int): Int {
        return when (n) {
            in 11..18 -> n - 10
            in 21..28 -> n - 20
            in 31..38 -> n - 30
            in 41..48 -> n - 40
            in 51..55 -> n - 50
            in 61..65 -> n - 60
            in 71..75 -> n - 70
            in 81..85 -> n - 80
            else -> 0
        }
    }

    fun getNextSuggestions(type: ProcedureType): List<ProcedureType> {
        val currentDetails = _uiState.value.procedureDetails
        return when (type) {
            ProcedureType.FILLING -> {
                val depth = (currentDetails as? ProcedureDetails.FillingDetails)?.cariesDepth
                when (depth) {
                    CariesDepth.NEAR_PULP, CariesDepth.PULP_EXPOSURE -> listOf(ProcedureType.RCT, ProcedureType.VITAL_PULP_THERAPY)
                    else -> listOf(ProcedureType.CROWN)
                }
            }
            ProcedureType.RCT, ProcedureType.ENDO_REtreatment -> listOf(ProcedureType.CROWN, ProcedureType.FILLING)
            ProcedureType.APEXIFICATION -> listOf(ProcedureType.RCT, ProcedureType.CROWN)
            ProcedureType.CROWN -> listOf(ProcedureType.IMPLANT_RESTORATION)
            ProcedureType.EXTRACTION -> listOf(ProcedureType.IMPLANT_PLACEMENT, ProcedureType.BRIDGE)
            ProcedureType.IMPLANT_PLACEMENT -> listOf(ProcedureType.IMPLANT_RESTORATION)
            ProcedureType.SCALING -> listOf(ProcedureType.DEEP_SCALING)
            ProcedureType.BONE_GRAFT -> listOf(ProcedureType.IMPLANT_PLACEMENT)
            else -> emptyList()
        }
    }

    suspend fun getExistingRecord(visitId: String, toothNumber: Int, type: ProcedureType): ToothRecordEntity? {
        val record = withContext(Dispatchers.IO) { findRecordToReuse(visitId, toothNumber, type) }
        _uiState.update { it.copy(currentRecord = record) }
        return record
    }

    suspend fun loadRecordAndDetails(visitId: String, toothNumber: Int, type: ProcedureType): ToothRecordEntity? {
        return withContext(Dispatchers.IO) {
            val record = findRecordToReuse(visitId, toothNumber, type)
            _uiState.update { it.copy(currentRecord = record) }
            if (record != null) {
                val parsed = ProcedureDetails.parse(record.detailsJson, record.procedureType)
                applyInitialDetails(parsed, record.id)
            } else {
                applyInitialDetails(ProcedureDetails.default(type), null)
            }
            record
        }
    }

    suspend fun getGroupUnits(groupId: String, visitId: String): List<Int> = withContext(Dispatchers.IO) {
        toothRecordRepo.getAllToothRecordsOnce()
            .filter { it.visitId == visitId && it.groupId == groupId }
            .map { it.toothNumber }
            .distinct()
    }

    private suspend fun findRecordToReuse(visitId: String, toothNumber: Int, type: ProcedureType): ToothRecordEntity? {
        val exact = toothRecordRepo.getToothRecordByVisitToothAndType(visitId, toothNumber, type)
        if (exact != null) return exact
        return toothRecordRepo.getAllToothRecordsOnce().find { it.visitId == visitId && it.toothNumber == toothNumber && it.status == RecordStatus.PROPOSED && it.procedureType == ProcedureType.FOLLOW_UP }
    }

    private suspend fun saveRecordInternal(
        existingId: String?, visitId: String, toothNumber: Int, procedureType: ProcedureType, status: RecordStatus,
        details: ProcedureDetails, cost: Double, snapshotVariant: String = "DEFAULT", groupId: String? = null,
        selectedCaseId: String? = null, forceNewCase: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (!hasClinicalAccess()) return@withContext
        val pId = _patientId.value ?: ""
        val aId = _appointmentId.value

        val totalLabFee = details.sessions.sumOf { it.labFee }
        val labId = _selectedLabOrderId.value
        if (totalLabFee > 0.01 && labId.isNullOrBlank()) {
            _uiState.update { it.copy(validationError = "LAB_ORDER_REQUIRED: يجب تحديد طلب معمل (Lab Order) لتسجيل رسوم المعمل.") }
            return@withContext
        }

        val result = saveProcedureUseCase(
            patientId = pId,
            explicitVisitId = visitId.takeIf { it.isNotBlank() && it != "current" },
            explicitAppointmentId = aId,
            toothNumber = toothNumber,
            procedureType = procedureType,
            status = status,
            details = details,
            cost = cost,
            discount = 0.0,
            snapshotVariant = snapshotVariant,
            groupId = groupId,
            existingRecordId = existingId,
            doctorId = currentUserUid ?: "",
            labFee = totalLabFee,
            labOrderId = labId,
            selectedCaseId = selectedCaseId,
            forceNewCase = forceNewCase
        )

        if (result is AppResult.Error) {
            val err = result.error
            if (err is AppError.ConflictError) {
                _uiState.update { it.copy(conflictState = ProcedureConflictState(err.message, err.candidates)) }
            } else {
                throw IllegalStateException(err.message)
            }
        }
    }

    private suspend fun bulkSaveRecordsInternal(
        visitId: String, selectedUnits: List<Int>, procedureType: ProcedureType, status: RecordStatus,
        details: ProcedureDetails, totalCost: Double, snapshotVariant: String = "DEFAULT"
    ) = withContext(Dispatchers.IO) {
        if (!hasClinicalAccess()) return@withContext
        var vId = visitId
        val pId = _patientId.value ?: ""

        if ((vId == "current" || vId.isBlank()) && pId.isNotBlank()) {
            val res = clinicalRepo.resolveOrCreateActiveVisit(pId, _appointmentId.value)
            if (res is AppResult.Success<*>) {
                vId = (res.data as VisitEntity).id
                _currentVisitId.value = vId
            } else {
                return@withContext
            }
        }

        val count = selectedUnits.size.coerceAtLeast(1)
        val sharedGroupId = _uiState.value.currentRecord?.groupId ?: IdGenerator.generate("GRP")
        selectedUnits.forEach { unit ->
            saveRecordInternal(findRecordToReuse(vId, unit, procedureType)?.id, vId, unit, procedureType, status, details, totalCost / count, snapshotVariant, sharedGroupId)
        }
    }

    suspend fun createAndSelectLabOrder(
        workType: String,
        toothNumbers: String,
        cost: Double = 0.0,
        labName: String = "Default Lab"
    ): String = withContext(Dispatchers.IO) {
        val pId = _patientId.value ?: ""
        val patientObj = patientRepo.patientFlow(pId).firstOrNull()
        val labOrder = LabOrderEntity(
            id = IdGenerator.lab(),
            patientId = pId,
            patientName = patientObj?.name ?: "Patient",
            clinicId = currentClinicId ?: "",
            labName = labName,
            workType = workType,
            toothNumbers = toothNumbers,
            cost = cost
        )
        upsertLabOrderUseCase(labOrder)
        _selectedLabOrderId.value = labOrder.id
        labOrder.id
    }
    suspend fun quickLabOrder(patientId: String, patientName: String, toothNumbers: String, workType: String, cost: Double = 0.0, deductFromWallet: Boolean = false) {
        val order = LabOrderEntity(id = IdGenerator.lab(), patientId = patientId, patientName = patientName, toothNumbers = toothNumbers, workType = workType, cost = cost, status = "SENT", sentDate = System.currentTimeMillis())
        upsertLabOrderUseCase(order)
        _selectedLabOrderId.value = order.id
        if (deductFromWallet && cost > 0) {
            val id = IdGenerator.transaction()
            ledgerEngine.recordPayment(
                paymentId = id,
                patientId = patientId,
                visitId = null,
                amount = cost,
                discount = 0.0,
                doctorId = "",
                labFee = 0.0,
                note = "Lab Order: $workType",
                source = TransactionSource.WALLET
            )
        }
    }

    suspend fun handleLabReturn(order: LabOrderEntity, reason: String) {
        upsertLabOrderUseCase(order.copy(status = "RETURNED", updatedAt = System.currentTimeMillis()))
    }

    suspend fun uploadImage(visitId: String, uri: Uri, isXRay: Boolean = false): String {
        return withContext(Dispatchers.IO) {
            val fileName = media.saveImageToVisit(visitId, uri)
            if (fileName.isNotEmpty()) {
                upsertMediaUseCase(MediaEntity(id = IdGenerator.media(), visitId = visitId, fileName = fileName, isXRay = isXRay, createdAt = System.currentTimeMillis()))
            }
            fileName
        }
    }

    fun photoFile(visitId: String, fileName: String) = media.fileForVisit(visitId, fileName)

    fun deleteMediaByFileName(visitId: String, fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            mediaRepo.getAllMediaOnce().find { it.visitId == visitId && it.fileName == fileName }?.let { deleteMediaUseCase(it.id) }
        }
    }

    suspend fun deleteProcedure(visitId: String, toothNumber: Int, type: ProcedureType, selectedUnits: List<Int>) = withContext(Dispatchers.IO) {
        if (!hasClinicalAccess()) return@withContext
        val targets = if (selectedUnits.isNotEmpty()) toothRecordRepo.getAllToothRecordsOnce().filter { it.visitId == visitId && it.toothNumber in selectedUnits && it.procedureType == type } else listOfNotNull(toothRecordRepo.getToothRecordByVisitToothAndType(visitId, toothNumber, type))
        targets.forEach { record -> 
            deleteToothRecordUseCase(record.id)
        }
    }

    suspend fun changeProcedureType(
        newType: ProcedureType,
        visitId: String,
        toothNumber: Int
    ) = withContext(Dispatchers.IO) {
        val existingId = _uiState.value.currentRecord?.id
        if (existingId != null) {
            deleteToothRecordUseCase(existingId)
        }
        val doctorIdVal = sessionManager.session.value.uid.takeIf { it.isNotBlank() } ?: authManager.currentUid ?: ""
        val doctorNameVal = sessionManager.session.value.email.ifBlank { "Doctor" }
        val newRecord = ToothRecordEntity(
            id = IdGenerator.record(),
            visitId = visitId,
            clinicId = sessionManager.session.value.activeClinicId,
            toothNumber = toothNumber,
            procedureType = newType,
            status = RecordStatus.ACTIVE,
            detailsJson = ProcedureDetails.encode(ProcedureDetails.default(newType)),
            cost = 0.0,
            doctorId = doctorIdVal,
            doctorName = doctorNameVal,
            updatedAt = System.currentTimeMillis()
        )
        clinicalRepo.upsertToothRecord(newRecord)
        _uiState.update { it.copy(currentRecord = newRecord) }
        applyInitialDetails(ProcedureDetails.default(newType), newRecord.id)
    }

    fun upsertNoteTemplate(title: String, content: String, category: String = "General") {
        viewModelScope.launch { templateRepo.upsertNoteTemplate(NoteTemplateEntity(title = title, content = content, category = category)) }
    }

    fun deleteNoteTemplate(id: String) = viewModelScope.launch { templateRepo.deleteNoteTemplate(id) }
}
