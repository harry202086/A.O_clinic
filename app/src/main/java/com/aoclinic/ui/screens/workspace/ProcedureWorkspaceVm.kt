package com.aoclinic.ui.screens.workspace

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.coordination.TransactionCoordinator
import com.aoclinic.data.coordination.CoordinationResult
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.domain.pricing.PriceVariantResolver
import com.aoclinic.domain.workspace.CanonicalProcedureWorkspaceContext
import com.aoclinic.domain.workspace.ProcedureModuleRegistry
import com.aoclinic.system.*
import com.aoclinic.ui.components.clinical.findingBelongsToTooth
import com.aoclinic.usecase.clinical.DeleteMediaUseCase
import com.aoclinic.usecase.clinical.DeleteToothRecordUseCase
import com.aoclinic.usecase.clinical.SaveProcedureUseCase
import com.aoclinic.usecase.clinical.UpsertLabOrderUseCase
import com.aoclinic.usecase.clinical.UpsertMediaUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import javax.inject.Inject

private data class LabOrderCreationArgs(
    val workType: String,
    val labName: String,
    val expectedDate: Long,
    val initialCost: Double
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class ProcedureWorkspaceVm @Inject constructor(
    private val patientRepo: PatientRepository,
    private val clinicalRepo: ClinicalRepository,
    private val toothRecordRepo: ToothRecordRepository,
    private val templateRepo: ClinicalTemplateRepository,
    private val priceRepo: PriceListRepository,
    private val ledgerEngine: LedgerEngine,
    private val saveProcedureUseCase: SaveProcedureUseCase,
    private val deleteToothRecordUseCase: DeleteToothRecordUseCase,
    private val upsertLabOrderUseCase: UpsertLabOrderUseCase,
    private val upsertMediaUseCase: UpsertMediaUseCase,
    private val deleteMediaUseCase: DeleteMediaUseCase,
    private val labOrderRepository: LabOrderRepository,
    private val encounterRepo: EncounterRepository,
    private val appointmentDao: AppointmentDao,
    private val mediaRepo: ClinicalMediaRepository,
    private val mediaStoreManager: MediaStoreManager,
    private val sessionManager: SessionManager,
    private val accessPolicy: AccessPolicy,
    private val db: AppDatabase,
    private val clinicalContextRegistry: ClinicalContextRegistry = ClinicalContextRegistry(),
    private val transactionCoordinator: TransactionCoordinator,
    private val diagnosisRepo: DiagnosisRepository
) : ViewModel() {

    private var labOrderCreateInFlight = false
    private var pendingLabOrderCreationArgs: LabOrderCreationArgs? = null

    private val _uiState = MutableStateFlow(ProcedureWorkspaceUiState())
    val uiState: StateFlow<ProcedureWorkspaceUiState> = _uiState.asStateFlow()

    val currentClinicId: String? get() = sessionManager.session.value.activeClinicId.takeIf { it.isNotBlank() }
    val currentUserUid: String? get() = sessionManager.session.value.uid.takeIf { it.isNotBlank() }

    init {
        // Evaluate Session Capabilities
        sessionManager.session.onEach { session ->
            val canView = accessPolicy.can(Capability.PROCEDURE_VIEW, session)
            val canCreate = accessPolicy.can(Capability.PROCEDURE_CREATE, session)
            val canEdit = accessPolicy.can(Capability.PROCEDURE_EDIT, session)
            val isDoctor = session.role == UserRole.OWNER || session.role == UserRole.SPECIALIST
            _uiState.update { 
                it.copy(
                    canView = canView,
                    canCreate = canCreate,
                    canEdit = canEdit,
                    canDelete = canEdit,
                    canCancelCompleted = isDoctor
                )
            }
        }.launchIn(viewModelScope)

        // Observe Note Templates
        templateRepo.allNoteTemplatesFlow().onEach { templates ->
            _uiState.update { it.copy(noteTemplates = templates) }
        }.launchIn(viewModelScope)

        // Reactive Cost Calculation
        combine(
            _uiState.map { it.currentRecord }.distinctUntilChanged(),
            _uiState.map { it.selectedVariant }.distinctUntilChanged(),
            _uiState.map { it.manualCostOverride }.distinctUntilChanged(),
            _uiState.map { it.procedureDetails }.distinctUntilChanged()
        ) { currentRecord, variant, override, details ->
            resolveCostLogic(currentRecord, details, variant, override)
        }.onEach { cost ->
            _uiState.update { it.copy(resolvedCost = cost) }
        }.launchIn(viewModelScope)
    }

    private fun resolveCostLogic(
        currentRecord: ToothRecordEntity?,
        details: ProcedureDetails,
        variant: PriceListEntity?,
        override: Double?
    ): Double {
        if (override != null) return override
        if (currentRecord != null && variant == _uiState.value.selectedVariant) {
            return currentRecord.cost
        }
        val unitPrice = variant?.price ?: 0.0
        if (unitPrice <= 0.0) return currentRecord?.cost ?: 0.0
        return unitPrice * PriceVariantResolver.unitsForDetails(details)
    }

    fun initWorkspace(
        patientId: String,
        explicitVisitId: String? = null,
        explicitAppointmentId: String? = null,
        toothNumber: Int,
        procedureType: ProcedureType,
        existingRecordId: String? = null,
        unitsArg: String = "none",
        contextId: String? = null
    ) {
        val initCorr = "INIT_" + UUID.randomUUID().toString().substring(0, 8)
        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_START | patientId=$patientId, tooth=$toothNumber, type=$procedureType, existingId=$existingRecordId")
        _uiState.update { it.copy(isLoading = true, validationError = null) }
        viewModelScope.launch {
            try {
                val session = sessionManager.session.value
                val clinicId = session.activeClinicId
                if (clinicId.isBlank() || !session.isAuthorized) {
                    _uiState.update { it.copy(validationError = "SECURITY_VIOLATION: No active authorized ClinicSession found.", isLoading = false) }
                    return@launch
                }

                // Load Patient
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_PATIENT_START")
                val patient = patientRepo.patientFlow(patientId).firstOrNull()
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_PATIENT_END | found=${patient != null}")
                if (patient == null) {
                    _uiState.update { it.copy(validationError = "Patient $patientId not found.", isLoading = false) }
                    return@launch
                }

                // 1. Encounter Context Resolution (P2-02 Locked Rules)
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_VISIT_START")
                val resolvedVisit: VisitEntity = when {
                    !explicitVisitId.isNullOrBlank() && explicitVisitId != "current" -> {
                        val foundVisit = encounterRepo.getVisitById(explicitVisitId)
                        if (foundVisit == null || foundVisit.patientId != patientId || foundVisit.isDeleted) {
                            throw IllegalStateException("Invalid or unauthorized visit ID: $explicitVisitId")
                        }
                        foundVisit
                    }
                    !explicitAppointmentId.isNullOrBlank() -> {
                        val res = encounterRepo.resolveOrCreateActiveVisit(patientId, explicitAppointmentId)
                        when (res) {
                            is AppResult.Success -> res.data
                            is AppResult.Error -> throw IllegalStateException(res.error.message)
                        }
                    }
                    else -> {
                        // Check ARRIVED/SEATED appointments for patient
                        val appointments = appointmentDao.forPatientOnce(clinicId, patientId)
                            .filter { it.contactStatus == "ARRIVED" || it.contactStatus == "SEATED" }
                        
                        when {
                            appointments.size == 1 -> {
                                val res = encounterRepo.resolveOrCreateActiveVisit(patientId, appointments.first().id)
                                when (res) {
                                    is AppResult.Success -> res.data
                                    is AppResult.Error -> throw IllegalStateException(res.error.message)
                                }
                            }
                            appointments.size > 1 -> {
                                // P2-02 LOCKED RULE: DO NOT GUESS! Surface Conflict State!
                                _uiState.update { 
                                    it.copy(
                                        patient = patient,
                                        encounterConflict = ProcedureEncounterConflictState(patientId, appointments),
                                        isLoading = false
                                    ) 
                                }
                                return@launch
                            }
                            else -> {
                                // Zero ARRIVED appointments -> Walk-in visit resolution
                                val res = encounterRepo.resolveOrCreateActiveVisit(patientId, null)
                                when (res) {
                                    is AppResult.Success -> res.data
                                    is AppResult.Error -> throw IllegalStateException(res.error.message)
                                }
                            }
                        }
                    }
                }
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_VISIT_END | visitId=${resolvedVisit.id}")

                // Retrieve Authoritative Semantic Context from Registry if contextId provided
                val retrievedContext = clinicalContextRegistry.retrieve(clinicId, patientId, contextId)
                val resolvedToothNumber = retrievedContext?.anchorTooth ?: toothNumber
                val parsedUnits = when {
                    retrievedContext != null && retrievedContext.targetTeeth.isNotEmpty() -> retrievedContext.targetTeeth
                    unitsArg != "none" && unitsArg.isNotBlank() -> unitsArg.split(",").mapNotNull { it.trim().toIntOrNull() }
                    else -> emptyList()
                }

                // Resolve Canonical Workspace Context
                val context = CanonicalProcedureWorkspaceContext.resolve(
                    session = session,
                    patientId = patientId,
                    visitId = resolvedVisit.id,
                    procedureType = procedureType,
                    toothNumber = resolvedToothNumber,
                    existingRecordId = existingRecordId,
                    appointmentId = explicitAppointmentId,
                    objectiveId = resolvedVisit.objectiveId,
                    groupId = null,
                    units = parsedUnits,
                    semanticContext = retrievedContext
                )

                // Load Existing Record if provided or search by visit/tooth/type
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_EXISTING_RECORD_START | existingRecordId=$existingRecordId")
                var isFromHistoricalLookup = false
                var historicalVisitDate: Long? = null

                val existingRecord = if (!existingRecordId.isNullOrBlank()) {
                    val found = toothRecordRepo.getToothRecordByIdOnce(existingRecordId)
                    if (found == null) {
                        _uiState.update { it.copy(validationError = "Nothing was found for tooth $resolvedToothNumber", isLoading = false) }
                        return@launch
                    }
                    found
                } else {
                    val inVisit = toothRecordRepo.getToothRecordByVisitToothAndType(resolvedVisit.id, resolvedToothNumber, procedureType)
                    if (inVisit != null) {
                        inVisit
                    } else {
                        val ongoing = toothRecordRepo.getOngoingToothRecord(
                            patientId = resolvedVisit.patientId,
                            clinicId = resolvedVisit.clinicId,
                            toothNumber = resolvedToothNumber,
                            type = procedureType
                        )
                        if (ongoing != null) {
                            ongoing
                        } else {
                            val historical = toothRecordRepo.getLatestForPatientToothAndType(
                                patientId = patientId,
                                toothNumber = resolvedToothNumber,
                                procedureType = procedureType
                            )
                            if (historical != null) {
                                isFromHistoricalLookup = true
                                historical
                            } else {
                                null
                            }
                        }
                    }
                }

                val targetVisit = if (isFromHistoricalLookup && existingRecord != null) {
                    encounterRepo.getVisitById(existingRecord.visitId) ?: resolvedVisit
                } else {
                    resolvedVisit
                }
                if (isFromHistoricalLookup) {
                    historicalVisitDate = targetVisit.visitDate
                }

                if (existingRecord != null) {
                    Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_EXISTING_RECORD_FOUND | id=${existingRecord.id}, historical=$isFromHistoricalLookup")
                } else {
                    Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_EXISTING_RECORD_NOT_FOUND")
                }



                // Parse or create default ProcedureDetails
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_DETAILS_PARSE_START")
                val initialDetails = if (existingRecord != null) {
                    try {
                        val parsed = ProcedureDetails.parse(existingRecord.detailsJson, existingRecord.procedureType)
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_DETAILS_PARSE_SUCCESS")
                        parsed
                    } catch (e: Exception) {
                        Log.e("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_DETAILS_PARSE_ERROR: ${e.message}", e)
                        _uiState.update { it.copy(validationError = "Saved details could not be read for record '${existingRecord.id}' (${existingRecord.procedureType}): ${e.message}") }
                        ProcedureDetails.default(procedureType)
                    }
                } else {
                    Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_DEFAULT_DETAILS_FALLBACK")
                    val def = ProcedureDetails.default(procedureType)
                    when (def) {
                        is ProcedureDetails.ProsthodonticDetails -> {
                            val targetTeeth = when {
                                retrievedContext != null && retrievedContext.targetTeeth.isNotEmpty() -> retrievedContext.targetTeeth
                                parsedUnits.isNotEmpty() -> parsedUnits
                                else -> listOf(resolvedToothNumber)
                            }
                            val archVal = retrievedContext?.arch ?: def.arch
                            def.copy(units = targetTeeth.map { ProsthoUnit(toothNumber = it) }, arch = archVal)
                        }
                        is ProcedureDetails.RpdDetails -> {
                            val targetTeeth = if (retrievedContext != null && retrievedContext.targetTeeth.isNotEmpty()) retrievedContext.targetTeeth else parsedUnits
                            def.copy(missingTeeth = targetTeeth)
                        }
                        else -> {
                            if (def is ProcedureDetails.RctDetails && def.rootCanals.isEmpty()) {
                                def.copy(rootCanals = EndodonticAnatomyResolver.resolve(resolvedToothNumber))
                            } else {
                                def
                            }
                        }
                    }
                }

                // Load Price Variants
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_PRICE_START")
                val variants = priceRepo.getPricesForProcedure(clinicId, procedureType)
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_PRICE_END | count=${variants.size}")
                
                // Match persisted or default material against available price variants without arbitrary first variant fallback
                val matchedVariant = when (initialDetails) {
                    is ProcedureDetails.FillingDetails ->
                        variants.find { it.variant.equals(initialDetails.material.variant, true) }
                    is ProcedureDetails.ProsthodonticDetails ->
                        variants.find { it.variant.equals(initialDetails.material.name, true) }
                    is ProcedureDetails.RestorativeIndirectDetails ->
                        variants.find { it.variant.equals(initialDetails.material.name, true) }
                    is ProcedureDetails.RpdDetails ->
                        variants.find {
                            it.variant.equals(
                                initialDetails.frameworkMaterial.uppercase().filter { c -> c.isLetterOrDigit() },
                                true
                            )
                        }
                    else ->
                        variants.find {
                            it.variant.equals(
                                PriceVariantResolver.forTooth(procedureType, resolvedToothNumber),
                                true
                            )
                        }
                }

                val resolvedVariant = matchedVariant
                    ?: variants.find { it.variant.equals("DEFAULT", true) }

                val initialCost = if (existingRecord != null) {
                    existingRecord.cost
                } else {
                    resolvedVariant?.price ?: 0.0
                }

                // Load Patient Lab Orders
                val labOrders = try {
                    withTimeoutOrNull(200) {
                        labOrderRepository.labOrdersForPatient(clinicId, patientId).firstOrNull()
                    } ?: emptyList()
                } catch (_: Exception) { emptyList() }
                val linkedLabOrder = if (existingRecord != null) {
                    labOrderRepository.getLabOrdersForProcedureOnce(clinicId, existingRecord.id).firstOrNull()
                        ?: labOrders.find { it.procedureId == existingRecord.id }
                } else null

                val resolvedLabOrderId = when {
                    linkedLabOrder != null -> linkedLabOrder.id
                    initialDetails is ProcedureDetails.ProsthodonticDetails && initialDetails.labOrderId.isNotBlank() -> initialDetails.labOrderId
                    else -> null
                }

                // Load Findings, Tooth States, Diagnosis Catalog and Current Tooth Diagnosis
                val allFindings = runCatching {
                    clinicalRepo.getFindingsForPatientFlow(patientId).firstOrNull() ?: emptyList()
                }.getOrDefault(emptyList())
                val toothFindings = allFindings.filter { findingBelongsToTooth(it.siteJson, resolvedToothNumber) }

                val allToothStates = runCatching {
                    clinicalRepo.getToothStatesForPatientFlow(patientId).firstOrNull() ?: emptyList()
                }.getOrDefault(emptyList())
                val toothStates = allToothStates.filter { it.toothNumber == resolvedToothNumber }

                var diagError = false
                val currentDiagnoses = runCatching {
                    db.toothDiagnosisDao().getPatientDiagnosesOnce(clinicId, patientId)
                        .filter { it.toothNumber == resolvedToothNumber && !it.isDeleted }
                        .map { it.diagnosisName }
                }.getOrElse {
                    diagError = true
                    emptyList()
                }

                loadVisitRecords(targetVisit.id)

                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_STATE_EMIT")
                _uiState.update { 
                    it.copy(
                        patient = patient,
                        visit = targetVisit,
                        currentRecord = existingRecord,
                        canonicalContext = context,
                        procedureDetails = initialDetails,
                        availableVariants = variants,
                        selectedVariant = resolvedVariant,
                        resolvedCost = initialCost,
                        isSavedRecord = existingRecord != null,

                        patientLabOrders = labOrders,
                        selectedLabOrderId = resolvedLabOrderId,
                        encounterConflict = null,
                        isFromHistoricalLookup = isFromHistoricalLookup,
                        historicalVisitDate = historicalVisitDate,
                        findings = toothFindings,
                        toothStates = toothStates,
                        diagnosisNames = currentDiagnoses,
                        diagnosisLoadError = diagError,
                        isLoading = false
                    )
                }
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_FINISH")
            } catch (e: Exception) {
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$initCorr] INIT_EXCEPTION: ${e.message}", e)
                _uiState.update { it.copy(validationError = e.message ?: "Failed to initialize workspace", isLoading = false) }
            }
        }
    }



    fun selectArrivedAppointment(appointmentId: String) {
        val state = _uiState.value
        val patientId = state.patient?.id ?: return
        val context = state.canonicalContext
        val tooth = context?.toothNumber ?: 0
        val type = context?.procedureType ?: ProcedureType.FILLING
        
        _uiState.update { it.copy(encounterConflict = null) }
        initWorkspace(
            patientId = patientId,
            explicitAppointmentId = appointmentId,
            toothNumber = tooth,
            procedureType = type
        )
    }

    fun updateProcedureDetails(newDetails: ProcedureDetails) {
        val variants = _uiState.value.availableVariants
        val matchedVariant = when (newDetails) {
            is ProcedureDetails.FillingDetails ->
                variants.find { it.variant.equals(newDetails.material.variant, true) }
            is ProcedureDetails.ProsthodonticDetails ->
                variants.find { it.variant.equals(newDetails.material.name, true) }
            is ProcedureDetails.RestorativeIndirectDetails ->
                variants.find { it.variant.equals(newDetails.material.name, true) }
            is ProcedureDetails.RpdDetails ->
                variants.find {
                    it.variant.equals(
                        newDetails.frameworkMaterial.uppercase().filter { c -> c.isLetterOrDigit() },
                        true
                    )
                }
            else -> _uiState.value.selectedVariant
        }

        val newVariant = matchedVariant ?: _uiState.value.selectedVariant
        val newCost = resolveCostLogic(
            currentRecord = _uiState.value.currentRecord,
            details = newDetails,
            variant = newVariant,
            override = _uiState.value.manualCostOverride
        )

        _uiState.update { 
            it.copy(
                procedureDetails = newDetails,
                selectedVariant = newVariant,
                resolvedCost = newCost
            ) 
        }
    }

    fun updateRestorativeMaterial(material: FillingMaterial) {
        val current = _uiState.value.procedureDetails
        val updatedDetails = if (current is ProcedureDetails.FillingDetails) {
            current.copy(material = material)
        } else current

        updateProcedureDetails(updatedDetails)
    }

    fun updateProsthoMaterial(material: ProsthoMaterial) {
        val current = _uiState.value.procedureDetails
        val updatedDetails = if (current is ProcedureDetails.ProsthodonticDetails) {
            current.copy(material = material)
        } else current

        updateProcedureDetails(updatedDetails)
    }

    fun selectPriceVariant(variant: PriceListEntity) {
        _uiState.update { it.copy(selectedVariant = variant, manualCostOverride = null) }
    }

    fun overrideCost(cost: Double?) {
        val newCost = resolveCostLogic(
            currentRecord = _uiState.value.currentRecord,
            details = _uiState.value.procedureDetails,
            variant = _uiState.value.selectedVariant,
            override = cost
        )
        _uiState.update { it.copy(manualCostOverride = cost, resolvedCost = newCost) }
    }

    fun selectLabOrder(labOrderId: String?) {
        val currentProcedureId = _uiState.value.currentRecord?.id
        if (labOrderId != null) {
            viewModelScope.launch {
                val labOrder = labOrderRepository.getLabOrderByIdOnce(labOrderId)
                if (labOrder != null) {
                    if (!labOrder.procedureId.isNullOrBlank() && labOrder.procedureId != currentProcedureId) {
                        _uiState.update { it.copy(validationError = "LAB_ORDER_ALREADY_LINKED: This Lab Order is already assigned to another Procedure.") }
                        return@launch
                    }
                }
                _uiState.update { it.copy(selectedLabOrderId = labOrderId, validationError = null) }
            }
        } else {
            val oldLabOrderId = _uiState.value.selectedLabOrderId
            if (oldLabOrderId != null) {
                viewModelScope.launch {
                    val labOrder = labOrderRepository.getLabOrderByIdOnce(oldLabOrderId)
                    if (labOrder != null) {
                        if (labOrder.status != "CREATED") {
                            _uiState.update { it.copy(validationError = "CANNOT_UNLINK_SENT_ORDER: Sent lab orders cannot be unlinked.") }
                            return@launch
                        }
                        val res = labOrderRepository.unlinkLabOrder(oldLabOrderId)
                        when (res) {
                            is AppResult.Success -> {
                                _uiState.update { it.copy(selectedLabOrderId = null, validationError = null) }
                            }
                            is AppResult.Error -> {
                                _uiState.update { it.copy(validationError = res.error.message) }
                            }
                        }
                    } else {
                        _uiState.update { it.copy(selectedLabOrderId = null, validationError = null) }
                    }
                }
            } else {
                _uiState.update { it.copy(selectedLabOrderId = null, validationError = null) }
            }
        }
    }

    fun generatePrescriptionPdf(
        labels: PrescriptionPdfLabels,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val state = _uiState.value
        val pat = state.patient
        val vis = state.visit
        val rec = state.currentRecord
        val det = state.procedureDetails as? ProcedureDetails.PrescriptionDetails
        if (pat == null || vis == null || rec == null || det == null) {
            onError("Missing prescription context")
            return
        }

        viewModelScope.launch {
            var file: java.io.File? = null
            try {
                val cid = rec.clinicId.ifBlank { state.canonicalContext?.clinicId ?: currentClinicId ?: "" }
                val vid = rec.visitId.ifBlank { vis.id }
                val pid = vis.patientId.ifBlank { pat.id }
                val rid = rec.id
                val version = det.previousSends.size + 1

                val fileName = buildPrescriptionPdfFileName(rid, version)
                file = mediaStoreManager.fileForVisit(vid, fileName)

                val session = sessionManager.session.value
                val doctorName = session.actorName.takeIf { it.isNotBlank() }
                val settings = withContext(Dispatchers.IO) {
                    db.clinicSettingsDao().getSettingsOnce(cid)
                }

                val writer = PrescriptionPdfWriter()
                val pdfDoc = writer.generatePdf(
                    details = det,
                    patientName = pat.name,
                    visitDateMillis = vis.visitDate,
                    clinicName = settings?.clinicName,
                    doctorName = doctorName,
                    labels = labels
                )

                withContext(Dispatchers.IO) {
                    java.io.FileOutputStream(file).use { out ->
                        pdfDoc.writeTo(out)
                    }
                }
                pdfDoc.close()

                val allMedia = withContext(Dispatchers.IO) {
                    db.mediaDao().getByPatientIdOnce(cid, pid)
                }
                val existingMedia = allMedia.find { it.procedureId == rid && it.fileName == fileName }

                val mediaEntity = if (existingMedia != null) {
                    existingMedia.copy(
                        updatedAt = System.currentTimeMillis()
                    )
                } else {
                    MediaEntity(
                        id = IdGenerator.media(),
                        clinicId = cid,
                        patientId = pid,
                        visitId = vid,
                        procedureId = rid,
                        fileName = fileName,
                        category = "General",
                        isXRay = false,
                        createdAt = System.currentTimeMillis()
                    )
                }

                val res = mediaRepo.upsertMedia(mediaEntity)
                if (res is AppResult.Success) {
                    onSuccess(fileName)
                } else {
                    if (file.exists()) file.delete()
                    val err = (res as? AppResult.Error)?.error?.message ?: "Failed to save PDF media"
                    onError(err)
                }
            } catch (e: Exception) {
                if (file != null && file.exists()) file.delete()
                val err = e.message ?: "Failed to generate PDF"
                onError(err)
            }
        }
    }

    fun saveActiveProcedure(onSuccess: () -> Unit = {}, onError: (String) -> Unit = {}) {
        val corr = "SAVE_" + java.util.UUID.randomUUID().toString().substring(0, 8)
        android.util.Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$corr] SAVE_VM_ENTRY | status=ACTIVE")
        saveProcedureInternal(status = RecordStatus.ACTIVE, correlationId = corr, onSuccess = onSuccess, onError = onError)
    }

    fun completeProcedure(onSuccess: () -> Unit = {}, onError: (String) -> Unit = {}) {
        val corr = "SAVE_" + UUID.randomUUID().toString().substring(0, 8)
        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$corr] SAVE_VM_ENTRY | status=COMPLETED")
        saveProcedureInternal(status = RecordStatus.COMPLETED, correlationId = corr, onSuccess = onSuccess, onError = onError)
    }

    private fun saveProcedureInternal(status: RecordStatus, correlationId: String, onSuccess: () -> Unit, onError: (String) -> Unit = {}) {
        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_INTERNAL_ENTRY")
        if (_uiState.value.isLoading) {
            Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_GUARD_REJECTED | isLoading=true")
            return
        }
        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_GUARD_ACCEPTED")
        _uiState.update { it.copy(isLoading = true, validationError = null) }
        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_LOADING_SET")
        
        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_LAUNCH_REQUESTED")
        viewModelScope.launch {
            Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_COROUTINE_STARTED")
            try {
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_STATE_SNAPSHOT_START")
                val state = _uiState.value
                val patientId = state.patient?.id ?: throw IllegalStateException("Patient context missing")
                val visitId = state.visit?.id ?: throw IllegalStateException("Visit context missing")
                val context = state.canonicalContext ?: throw IllegalStateException("Canonical context missing")
                val existingRecordId = state.currentRecord?.id
                val procedureType = context.procedureType.name
                val toothNumber = context.toothNumber
                val groupId = state.currentRecord?.groupId ?: context.groupId
                val resolvedCost = state.resolvedCost
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_STATE_SNAPSHOT_END | patientId=$patientId, visitId=$visitId, existingRecordId=$existingRecordId, procedureType=$procedureType, toothNumber=$toothNumber, groupId=$groupId, status=$status, resolvedCost=$resolvedCost")

                val totalLabFee = state.procedureDetails.sessions.sumOf { it.labFee }
                val labOrderId = state.selectedLabOrderId

                val isLabRequiredType = context.procedureType in setOf(
                    ProcedureType.CROWN,
                    ProcedureType.BRIDGE,
                    ProcedureType.VENEER,
                    ProcedureType.COMPLETE_DENTURE
                )

                if (status == RecordStatus.COMPLETED && isLabRequiredType && labOrderId.isNullOrBlank()) {
                    val err = "LAB_ORDER_REQUIRED: Procedure requires a linked Lab Order before completion."
                    _uiState.update { 
                        it.copy(
                            validationError = err,
                            isLoading = false
                        )
                    }
                    onError(err)
                    Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_COROUTINE_FINISH | validationError=LAB_ORDER_REQUIRED")
                    return@launch
                }

                if (totalLabFee > 0.01 && labOrderId.isNullOrBlank()) {
                    val err = "LAB_ORDER_REQUIRED: Select a Lab Order to record a Lab Fee."
                    _uiState.update { 
                        it.copy(
                            validationError = err,
                            isLoading = false
                        )
                    }
                    onError(err)
                    Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_COROUTINE_FINISH | validationError=LAB_ORDER_REQUIRED")
                    return@launch
                }

                val finalCost = state.resolvedCost
                val startTime = System.currentTimeMillis()
                Log.d("AO_FORENSIC_SAVE", "[elapsed=$startTime, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_USECASE_START | procId=$existingRecordId, visitId=$visitId, type=$procedureType")
                
                val result = saveProcedureUseCase(
                    patientId = patientId,
                    explicitVisitId = visitId,
                    explicitAppointmentId = context.appointmentId,
                    toothNumber = toothNumber,
                    procedureType = context.procedureType,
                    status = status,
                    details = state.procedureDetails,
                    cost = finalCost,
                    discount = 0.0,
                    snapshotVariant = state.selectedVariant?.variant ?: "DEFAULT",
                    groupId = groupId,
                    existingRecordId = existingRecordId,
                    doctorId = currentUserUid ?: "",
                    labFee = totalLabFee,
                    labOrderId = labOrderId
                )
                val duration = System.currentTimeMillis() - startTime

                when (result) {
                    is AppResult.Success -> {
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_USECASE_RETURN | SUCCESS | durationMs=$duration")
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_RESULT_SUCCESS")
                        val savedRecord = result.data.second
                        val parsedDetails = ProcedureDetails.parse(savedRecord.detailsJson, savedRecord.procedureType)
                        
                        val clinicId = state.canonicalContext?.clinicId ?: currentClinicId ?: ""
                        if (clinicId.isNotBlank()) {
                            try {
                                val activeOrders = labOrderRepository.getLabOrdersForProcedureOnce(clinicId, savedRecord.id)
                                val createdOrder = activeOrders.find { it.status == "CREATED" } ?: labOrderId?.let { id -> labOrderRepository.getLabOrderByIdOnce(id)?.takeIf { it.status == "CREATED" } }
                                if (createdOrder != null) {
                                    val newSnapshot = LabPrescriptionSerializer.fromProcedureDetails(savedRecord.procedureType, parsedDetails, createdOrder.workType, createdOrder.toothNumbers, createdOrder.units, createdOrder.shade)
                                    val newSnapshotJson = LabPrescriptionSerializer.encode(newSnapshot)
                                    val newToothNumbers = when (val d = parsedDetails) {
                                        is ProcedureDetails.ProsthodonticDetails -> if (d.units.isNotEmpty()) d.units.joinToString(",") { it.toothNumber.toString() } else createdOrder.toothNumbers
                                        is ProcedureDetails.RpdDetails -> if (d.missingTeeth.isNotEmpty()) d.missingTeeth.joinToString(",") else createdOrder.toothNumbers
                                        else -> createdOrder.toothNumbers
                                    }
                                    val newUnits = when (val d = parsedDetails) {
                                        is ProcedureDetails.ProsthodonticDetails -> d.units.size.coerceAtLeast(1)
                                        is ProcedureDetails.RpdDetails -> d.missingTeeth.size.coerceAtLeast(1)
                                        else -> createdOrder.units
                                    }
                                    val newShade = when (val d = parsedDetails) {
                                        is ProcedureDetails.ProsthodonticDetails -> d.shade.ifBlank { createdOrder.shade }
                                        is ProcedureDetails.RpdDetails -> d.teethShade.ifBlank { createdOrder.shade }
                                        else -> createdOrder.shade
                                    }
                                    labOrderRepository.updateLabOrderPrescriptionFromWorkspace(
                                        labOrderId = createdOrder.id,
                                        workType = createdOrder.workType,
                                        units = newUnits,
                                        toothNumbers = newToothNumbers,
                                        shade = newShade,
                                        prescriptionSnapshotJson = newSnapshotJson
                                    )
                                }
                            } catch (_: Exception) {}
                        }

                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_LOADING_CLEAR_START")
                        _uiState.update { 
                            it.copy(
                                currentRecord = savedRecord,
                                procedureDetails = parsedDetails,
                                showNextAppointmentPrompt = (status == RecordStatus.COMPLETED),
                                isSavedRecord = true,
                                isLoading = false
                            )
                        }
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_LOADING_CLEAR_END")
                        
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_ONSUCCESS_START")
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_NAVIGATION_START")
                        onSuccess()
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_NAVIGATION_END")
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_COROUTINE_FINISH")
                    }
                    is AppResult.Error -> {
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_USECASE_RETURN | ERROR | durationMs=$duration | error=${result.error.message}")
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_RESULT_ERROR")
                        val err = result.error.message ?: "Failed to save procedure"
                        _uiState.update { it.copy(validationError = err, isLoading = false) }
                        onError(err)
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_COROUTINE_FINISH")
                    }
                }
            } catch (ce: CancellationException) {
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${System.currentTimeMillis()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_COROUTINE_CANCELLED: ${ce.message}")
                throw ce
            } catch (e: Exception) {
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}, corr=$correlationId] SAVE_COROUTINE_EXCEPTION: ${e.message}", e)
                val err = e.message ?: "Failed to save procedure"
                _uiState.update { it.copy(validationError = err, isLoading = false) }
                onError(err)
            }
        }
    }

    fun cancelProcedure(retainedAmount: Double = 0.0, reasonNote: String = "", onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, validationError = null) }
            try {
                val record = _uiState.value.currentRecord
                if (record == null) {
                    _uiState.update { it.copy(validationError = "No active procedure record to cancel", isLoading = false) }
                    return@launch
                }

                if (record.status == RecordStatus.COMPLETED && !_uiState.value.canCancelCompleted) {
                    _uiState.update { it.copy(validationError = "Only a doctor can cancel a completed procedure.", isLoading = false) }
                    return@launch
                }
                if (record.status == RecordStatus.COMPLETED && reasonNote.isBlank()) {
                    _uiState.update { it.copy(validationError = "A reason is required to cancel a completed procedure.", isLoading = false) }
                    return@launch
                }

                val res = transactionCoordinator.cancelProcedure(
                    operationId = IdGenerator.transaction(),
                    procedureId = record.id,
                    visitId = record.visitId,
                    patientId = _uiState.value.patient?.id ?: "",
                    originalChargeAmount = 0.0,
                    reason = RefundReason.TREATMENT_CANCELLED,
                    refundAmount = 0.0,
                    retainedAmount = retainedAmount,
                    cancelCompleted = record.status == RecordStatus.COMPLETED,
                    reasonNote = reasonNote,
                    doctorId = currentUserUid ?: "",
                    doctorIdActor = currentUserUid ?: "SYSTEM",
                    doctorNameActor = sessionManager.session.value.actorName
                )
                when (res) {
                    is CoordinationResult.Success, is CoordinationResult.IdempotentReplay -> {
                        _uiState.update { it.copy(currentRecord = record.copy(isDeleted = true, status = RecordStatus.CANCELLED), isLoading = false) }
                        onSuccess()
                    }
                    is CoordinationResult.Error -> {
                        _uiState.update { it.copy(validationError = res.message, isLoading = false) }
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(validationError = e.message ?: "Failed to cancel procedure", isLoading = false) }
            }
        }
    }

    fun reactivateProcedure(onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, validationError = null) }
            try {
                val record = _uiState.value.currentRecord ?: throw IllegalStateException("No procedure record to reactivate")
                
                // Re-save as ACTIVE preserving record identity, patient, clinic, visit, tooth, procedure type, case, group, creationTimestamp
                val res = saveProcedureUseCase(
                    patientId = _uiState.value.patient?.id ?: "",
                    explicitVisitId = record.visitId,
                    toothNumber = record.toothNumber,
                    procedureType = record.procedureType,
                    status = RecordStatus.ACTIVE,
                    details = _uiState.value.procedureDetails,
                    cost = record.cost,
                    existingRecordId = record.id,
                    doctorId = currentUserUid ?: ""
                )

                when (res) {
                    is AppResult.Success -> {
                        val reactivated = res.data.second
                        _uiState.update { it.copy(currentRecord = reactivated, isLoading = false) }
                        onSuccess()
                    }
                    is AppResult.Error -> {
                        _uiState.update { it.copy(validationError = res.error.message, isLoading = false) }
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(validationError = e.message ?: "Failed to reactivate procedure", isLoading = false) }
            }
        }
    }

    fun createLabOrderFromWorkspace(
        workType: String = "",
        labName: String = "Default Lab",
        expectedDate: Long = 0L,
        initialCost: Double = 0.0
    ) {
        if (labOrderCreateInFlight || _uiState.value.isLoading || _uiState.value.labOrderCreateConfirmation != null) return
        runLabOrderCreation(workType, labName, expectedDate, initialCost, confirmedExistingOrderIds = null)
    }

    fun confirmCreateNewLabOrder(confirmedExistingOrderIds: Set<String>) {
        if (labOrderCreateInFlight || _uiState.value.isLoading) return
        val state = _uiState.value
        if (state.labOrderCreateConfirmation.isNullOrEmpty() ||
            state.labOrderCreateConfirmation.map { it.id }.toSet() != confirmedExistingOrderIds
        ) return
        val args = pendingLabOrderCreationArgs ?: LabOrderCreationArgs("", "Default Lab", 0L, 0.0)
        pendingLabOrderCreationArgs = null
        _uiState.update { it.copy(labOrderCreateConfirmation = null) }
        runLabOrderCreation(args.workType, args.labName, args.expectedDate, args.initialCost, confirmedExistingOrderIds)
    }

    fun dismissLabOrderCreateConfirmation() {
        pendingLabOrderCreationArgs = null
        _uiState.update { it.copy(labOrderCreateConfirmation = null) }
    }

    private fun runLabOrderCreation(
        workType: String,
        labName: String,
        expectedDate: Long,
        initialCost: Double,
        confirmedExistingOrderIds: Set<String>?
    ) {
        val state = _uiState.value
        val patientId = state.patient?.id ?: return
        val visitId = state.visit?.id ?: return
        val clinicId = state.canonicalContext?.clinicId ?: currentClinicId ?: return
        val toothNumber = state.canonicalContext?.toothNumber ?: 0
        labOrderCreateInFlight = true

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, validationError = null) }
            try {
                var record = state.currentRecord
                if (record == null) {
                    val saveRes = saveProcedureUseCase(
                        patientId = patientId,
                        explicitVisitId = visitId,
                        toothNumber = toothNumber,
                        procedureType = state.canonicalContext?.procedureType ?: ProcedureType.CROWN,
                        status = RecordStatus.ACTIVE,
                        details = state.procedureDetails,
                        cost = state.resolvedCost,
                        doctorId = currentUserUid ?: ""
                    )
                    when (saveRes) {
                        is AppResult.Success -> {
                            record = saveRes.data.second
                            _uiState.update { it.copy(currentRecord = record) }
                        }
                        is AppResult.Error -> {
                            _uiState.update { it.copy(validationError = saveRes.error.message) }
                            return@launch
                        }
                    }
                }

                val procedureId = record.id
                val linkedOrders = labOrderRepository.getLabOrdersForProcedureOnce(clinicId, procedureId)
                val linkedIds = linkedOrders.map { it.id }.toSet()
                if (linkedIds.isNotEmpty() && linkedIds != confirmedExistingOrderIds) {
                    pendingLabOrderCreationArgs = LabOrderCreationArgs(workType, labName, expectedDate, initialCost)
                    _uiState.update { it.copy(labOrderCreateConfirmation = linkedOrders) }
                    return@launch
                }

                val procType = state.canonicalContext?.procedureType ?: ProcedureType.CROWN
                val details = state.procedureDetails

                val toothNumbers = when (procType) {
                    ProcedureType.COMPLETE_DENTURE -> (details as? ProcedureDetails.ProsthodonticDetails)?.arch?.takeIf { it.isNotBlank() } ?: "UPPER"
                    ProcedureType.RPD -> (details as? ProcedureDetails.RpdDetails)?.missingTeeth?.joinToString(",")?.takeIf { it.isNotBlank() } ?: toothNumber.toString()
                    ProcedureType.BRIDGE, ProcedureType.VENEER -> (details as? ProcedureDetails.ProsthodonticDetails)?.units?.joinToString(",") { it.toothNumber.toString() }?.takeIf { it.isNotBlank() } ?: toothNumber.toString()
                    else -> when (details) {
                        is ProcedureDetails.ProsthodonticDetails -> details.units.joinToString(",") { it.toothNumber.toString() }.takeIf { it.isNotBlank() } ?: toothNumber.toString()
                        else -> toothNumber.toString()
                    }
                }

                val units = when (procType) {
                    ProcedureType.COMPLETE_DENTURE -> 1
                    ProcedureType.RPD -> (details as? ProcedureDetails.RpdDetails)?.missingTeeth?.size?.coerceAtLeast(1) ?: 1
                    ProcedureType.BRIDGE, ProcedureType.VENEER -> (details as? ProcedureDetails.ProsthodonticDetails)?.units?.size?.coerceAtLeast(1) ?: 1
                    else -> when (details) {
                        is ProcedureDetails.ProsthodonticDetails -> details.units.size.coerceAtLeast(1)
                        else -> 1
                    }
                }

                val shade = when (val d = details) {
                    is ProcedureDetails.ProsthodonticDetails -> d.shade
                    is ProcedureDetails.FillingDetails -> d.shade
                    is ProcedureDetails.RpdDetails -> d.teethShade
                    else -> ""
                }
                val resolvedWorkType = workType.ifBlank { procType.name }
                val res = labOrderRepository.createLabOrder(
                    patientId = patientId,
                    procedureId = procedureId,
                    labName = labName,
                    labPhone = "",
                    workType = resolvedWorkType,
                    units = units,
                    toothNumbers = toothNumbers,
                    shade = shade,
                    expectedDate = expectedDate,
                    confirmedExistingOrderIds = confirmedExistingOrderIds
                )

                when (res) {
                    is AppResult.Success -> {
                        val newOrder = res.data
                        if (initialCost > 0.0) {
                            labOrderRepository.updateLabFee(newOrder.id, initialCost, currentUserUid ?: "")
                        }
                        pendingLabOrderCreationArgs = null
                        val updatedOrders = labOrderRepository.labOrdersForPatient(clinicId, patientId).firstOrNull() ?: emptyList()
                        _uiState.update {
                            it.copy(
                                patientLabOrders = updatedOrders,
                                selectedLabOrderId = newOrder.id,
                                labOrderCreateConfirmation = null
                            )
                        }
                    }
                    is AppResult.Error -> {
                        if (res.error.message == LAB_ORDER_CONFIRMATION_REQUIRED) {
                            val latest = labOrderRepository.getLabOrdersForProcedureOnce(clinicId, procedureId)
                            if (latest.isNotEmpty()) {
                                pendingLabOrderCreationArgs = LabOrderCreationArgs(workType, labName, expectedDate, initialCost)
                                _uiState.update { it.copy(labOrderCreateConfirmation = latest) }
                            } else {
                                _uiState.update { it.copy(validationError = res.error.message) }
                            }
                        } else {
                            _uiState.update { it.copy(validationError = res.error.message) }
                        }
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(validationError = e.message ?: "Failed to create lab order") }
            } finally {
                labOrderCreateInFlight = false
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun updateLabOrderCost(labOrderId: String, cost: Double?) {
        viewModelScope.launch {
            try {
                labOrderRepository.updateLabFee(labOrderId, cost, currentUserUid ?: "")
                val clinicId = currentClinicId ?: return@launch
                val patientId = _uiState.value.patient?.id ?: return@launch
                val updatedOrders = labOrderRepository.labOrdersForPatient(clinicId, patientId).firstOrNull() ?: emptyList()
                _uiState.update { it.copy(patientLabOrders = updatedOrders) }
            } catch (e: Exception) {
                _uiState.update { it.copy(validationError = e.message ?: "Failed to update lab cost") }
            }
        }
    }

    fun requestLabOrderRemake(labOrderId: String, expectedVersion: Long) {
        viewModelScope.launch {
            try {
                val res = labOrderRepository.resendRemake(labOrderId, 0L, expectedVersion)
                when (res) {
                    is AppResult.Success -> {
                        val clinicId = currentClinicId ?: return@launch
                        val patientId = _uiState.value.patient?.id ?: return@launch
                        val updatedOrders = labOrderRepository.labOrdersForPatient(clinicId, patientId).firstOrNull() ?: emptyList()
                        _uiState.update { it.copy(patientLabOrders = updatedOrders, selectedLabOrderId = res.data.id) }
                    }
                    is AppResult.Error -> {
                        _uiState.update { it.copy(validationError = res.error.message) }
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(validationError = e.message ?: "Failed to request remake") }
            }
        }
    }

    fun dismissNextAppointmentPrompt() {
        _uiState.update { it.copy(showNextAppointmentPrompt = false) }
    }

    private suspend fun fetchVisitRecordsState(visitId: String): VisitRecordsState = withContext(Dispatchers.IO) {
        try {
            val recs = toothRecordRepo.toothRecordsFlow(visitId).firstOrNull() ?: emptyList()
            VisitRecordsState.Loaded(recs)
        } catch (e: Exception) {
            Log.e("ProcedureWorkspaceVm", "Failed to load visit records for $visitId", e)
            VisitRecordsState.Failed(e.message ?: "Failed to load visit records")
        }
    }

    fun loadVisitRecords(explicitVisitId: String? = null) {
        val visitId = explicitVisitId ?: _uiState.value.visit?.id
        if (visitId.isNullOrBlank()) return
        _uiState.update { it.copy(visitRecordsState = VisitRecordsState.Loading) }
        viewModelScope.launch {
            val state = fetchVisitRecordsState(visitId)
            _uiState.update { it.copy(visitRecordsState = state) }
        }
    }

    fun clearValidationError() {
        _uiState.update { it.copy(validationError = null) }
    }
}
