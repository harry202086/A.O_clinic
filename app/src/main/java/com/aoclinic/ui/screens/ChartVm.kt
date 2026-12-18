package com.aoclinic.ui.screens

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalMediaRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.DiagnosisRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.data.repo.PriceListRepository
import com.aoclinic.data.repo.ToothRecordRepository
import com.aoclinic.domain.*
import com.aoclinic.domain.pricing.PriceVariantResolver
import com.aoclinic.system.AuthManager
import com.aoclinic.system.MediaStoreManager
import com.aoclinic.system.SessionManager
import com.aoclinic.system.UserRole
import com.aoclinic.usecase.clinical.UpsertMediaUseCase
import com.aoclinic.usecase.clinical.UpsertToothRecordUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class ChartVm @Inject constructor(
    private val patientRepo: PatientRepository,
    private val clinicalRepo: ClinicalRepository,
    private val toothRecordRepo: ToothRecordRepository,
    private val mediaRepo: ClinicalMediaRepository,
    private val diagnosisRepo: DiagnosisRepository,
    private val priceRepo: PriceListRepository,
    private val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val media: MediaStoreManager,
    private val upsertToothRecordUseCase: UpsertToothRecordUseCase,
    private val upsertMediaUseCase: UpsertMediaUseCase,
    private val clinicalContextRegistry: ClinicalContextRegistry
) : ViewModel() {

    private val _patientId = MutableStateFlow<String?>(null)
    private val _visitId = MutableStateFlow<String?>(null)
    private val _appointmentId = MutableStateFlow<String?>(null)

    private val _manualChartType = MutableStateFlow<ChartType?>(null)
    val manualChartType = _manualChartType.asStateFlow()

    private val _error = MutableStateFlow<AppError?>(null)
    val error: StateFlow<AppError?> = _error.asStateFlow()

    val priceForProc = MutableStateFlow<Map<ProcedureType, Double>>(emptyMap())

    fun loadPriceFor(type: ProcedureType, variant: String = PriceVariantResolver.DEFAULT) {
        viewModelScope.launch(Dispatchers.IO) {
            val cid = sessionManager.session.value.activeClinicId
            if (cid.isBlank()) return@launch
            val price = priceRepo.getDefaultPrice(cid, type, variant)
            withContext(Dispatchers.Main) {
                priceForProc.value = priceForProc.value + (type to price)
            }
        }
    }

    fun hasClinicalAccess(): Boolean {
        return authManager.hasAccess(UserRole.SPECIALIST)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val patient: StateFlow<PatientEntity?> = _patientId
        .filterNotNull()
        .flatMapLatest { patientRepo.patientFlow(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val allPatientRecords: StateFlow<List<ToothRecordEntity>> = _patientId
        .filterNotNull()
        .flatMapLatest { pId -> toothRecordRepo.allToothRecordsForPatientFlow(pId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mediaForVisit: StateFlow<List<MediaEntity>> = _visitId
        .filterNotNull()
        .flatMapLatest { mediaRepo.visitMediaFlow(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val catalog: StateFlow<List<ClinicDiagnosisCatalogEntity>> = sessionManager.session
        .map { it.activeClinicId }
        .filter { it.isNotBlank() }
        .flatMapLatest { diagnosisRepo.observeCatalog(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun observeFindings(patientId: String): Flow<List<CanonicalClinicalFindingEntity>> =
        clinicalRepo.getFindingsForPatientFlow(patientId)

    fun observeToothStates(patientId: String): Flow<List<CanonicalToothStateEntity>> =
        clinicalRepo.getToothStatesForPatientFlow(patientId)

    fun observeToothDiagnoses(patientId: String, toothNumber: Int): Flow<List<ToothDiagnosisEntity>> {
        val cid = sessionManager.session.value.activeClinicId
        if (cid.isBlank()) return flowOf(emptyList())
        return diagnosisRepo.observeToothDiagnoses(cid, patientId, toothNumber)
    }

    fun setToothDiagnoses(patientId: String, toothNumber: Int, names: List<String>, procedure: ProcedureType? = null) {
        val cid = sessionManager.session.value.activeClinicId
        if (cid.isBlank()) {
            _error.value = AppError.DatabaseError("Active clinic ID is blank")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                diagnosisRepo.setDiagnoses(cid, patientId, toothNumber, names, procedure)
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
            diagnosisRepo.addToCatalog(cid, name)
        }
    }

    fun retrySeedDiagnoses() {
        val cid = sessionManager.session.value.activeClinicId
        if (cid.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            priceRepo.seedDiagnoses(cid)
        }
    }

    suspend fun getBestSuggestedProcedure(diagnosisNames: Set<String>): ProcedureType? {
        val cid = sessionManager.session.value.activeClinicId
        if (cid.isBlank() || diagnosisNames.isEmpty()) return null
        return diagnosisRepo.getBestSuggestedProcedure(cid, diagnosisNames)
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

    fun chartExistingRestorationCondition(toothNumber: Int, material: FillingMaterial, surfaces: List<String>, notes: String, existingId: String? = null) {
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

    fun init(patientId: String, visitId: String, appointmentId: String? = null) {
        if (_patientId.value == patientId && _visitId.value == visitId && _appointmentId.value == appointmentId) return
        _patientId.value = patientId
        _visitId.value = visitId
        _appointmentId.value = appointmentId
    }

    fun registerContext(procedureType: ProcedureType, selectedTeeth: List<Int>): String {
        val clinicId = sessionManager.session.value.activeClinicId
        val patientId = _patientId.value ?: ""
        val semanticContext = ProcedureContextPolicy.createContext(procedureType, selectedTeeth)
        return clinicalContextRegistry.register(clinicId, patientId, semanticContext)
    }

    fun addPhoto(visitId: String, sourceUri: Uri, isXRay: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val fileName = media.saveImageToVisit(visitId, sourceUri)
                upsertMediaUseCase(
                    MediaEntity(
                        id = UUID.randomUUID().toString(),
                        visitId = visitId,
                        fileName = fileName,
                        isXRay = isXRay,
                        createdAt = System.currentTimeMillis()
                    )
                )
            } catch (e: Exception) {}
        }
    }

    fun photoFile(visitId: String, fileName: String) = media.fileForVisit(visitId, fileName)

    fun saveDiagnosis(toothNumber: Int, type: ProcedureType) {
        if (!hasClinicalAccess()) return
        var vId = _visitId.value ?: return
        val pId = _patientId.value ?: return

        viewModelScope.launch(Dispatchers.IO) {
            if ((vId == "current" || vId.isBlank() || vId == "none") && pId.isNotBlank()) {
                val res = clinicalRepo.resolveOrCreateActiveVisit(pId, _appointmentId.value)
                if (res is AppResult.Success) {
                    vId = res.data.id
                    _visitId.value = vId
                } else {
                    return@launch
                }
            }

            val doctorIdVal = sessionManager.session.value.uid.takeIf { it.isNotBlank() } ?: authManager.currentUid ?: ""
            val doctorNameVal = sessionManager.session.value.actorName

            upsertToothRecordUseCase(
                ToothRecordEntity(
                    id = UUID.randomUUID().toString(),
                    visitId = vId,
                    clinicId = sessionManager.session.value.activeClinicId,
                    toothNumber = toothNumber,
                    procedureType = type,
                    status = RecordStatus.EXISTING,
                    doctorId = doctorIdVal,
                    doctorName = doctorNameVal,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun setManualChartType(type: ChartType?) {
        _manualChartType.value = type
    }
}
