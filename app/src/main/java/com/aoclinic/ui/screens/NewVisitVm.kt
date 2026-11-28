package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.NoteTemplateEntity
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.ClinicalTemplateRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.data.repo.ToothRecordRepository
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.domain.ToothSymptoms
import com.aoclinic.domain.EncounterStatus
import com.aoclinic.domain.defaultPrice
import com.aoclinic.system.AuthManager
import com.aoclinic.system.SessionManager
import com.aoclinic.system.UserRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.util.UUID

import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import com.aoclinic.usecase.patient.UpsertPatientUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi

@HiltViewModel
class NewVisitVm @Inject constructor(
    private val patientRepo: PatientRepository,
    private val clinicalRepo: ClinicalRepository,
    private val toothRecordRepo: ToothRecordRepository,
    private val templateRepo: ClinicalTemplateRepository,
    private val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val upsertPatientUseCase: UpsertPatientUseCase
) : ViewModel() {
    private val _patientId = MutableStateFlow("")
    
    private val _patient = MutableStateFlow<PatientEntity?>(null)
    val patient = _patient.asStateFlow()

    private val _lastVisit = MutableStateFlow<VisitEntity?>(null)
    val lastVisit = _lastVisit.asStateFlow()

    private val _templates = MutableStateFlow<List<NoteTemplateEntity>>(emptyList())
    val templates = _templates.asStateFlow()

    private val _selectedProcedures = MutableStateFlow<List<ProcedureType>>(emptyList())
    val selectedProcedures = _selectedProcedures.asStateFlow()

    private val _proposedProcedures = MutableStateFlow<List<ProcedureType>>(emptyList())
    val proposedProcedures = _proposedProcedures.asStateFlow()

    val currentClinicId: String? get() = sessionManager.session.value.activeClinicId.takeIf { it.isNotBlank() }
    fun hasClinicalAccess(): Boolean = authManager.hasAccess(UserRole.SPECIALIST)

    @OptIn(ExperimentalCoroutinesApi::class)
    val patientSymptomsFlow: StateFlow<List<Pair<Int, ToothSymptoms>>> =
        _patientId.flatMapLatest { pid ->
            if (pid.isBlank()) flowOf(emptyList())
            else toothRecordRepo.allToothRecordsForPatientFlow(pid).map { records ->
                records.filter { it.symptomsJson.isNotBlank() }.mapNotNull { record ->
                    try {
                        record.toothNumber to Json.decodeFromString<ToothSymptoms>(record.symptomsJson)
                    } catch (e: Exception) {
                        null
                    }
                }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun init(patientId: String) {
        _patientId.value = patientId
        viewModelScope.launch {
            patientRepo.patientFlow(patientId).collect {
                _patient.value = it
            }
        }
        viewModelScope.launch {
            val visits = clinicalRepo.getAllVisitsOnce().filter { it.patientId == patientId }
            _lastVisit.value = visits.maxByOrNull { it.visitDate }
        }
        viewModelScope.launch {
            templateRepo.allNoteTemplatesFlow().collect {
                _templates.value = it
            }
        }
        viewModelScope.launch {
            toothRecordRepo.allToothRecordsForPatientFlow(patientId).collect { records ->
                _proposedProcedures.value = records
                    .filter { it.status == RecordStatus.PROPOSED }
                    .map { it.procedureType }
                    .distinct()
            }
        }
    }

    fun toggleProcedure(type: ProcedureType) {
        val current = _selectedProcedures.value.toMutableList()
        if (current.contains(type)) {
            current.remove(type)
        } else {
            current.add(type)
        }
        _selectedProcedures.value = current
    }

    fun isFullMouth(type: ProcedureType): Boolean {
        return type == ProcedureType.SCALING || 
               type == ProcedureType.DEEP_SCALING || 
               type == ProcedureType.COMPLETE_DENTURE ||
               type == ProcedureType.BLEACHING ||
               type == ProcedureType.PERIODONTAL_CHART ||
               type == ProcedureType.DRUG_PRESCRIPTION
    }

    fun toggleTooth(tooth: Int) {
    }

    fun createVisit(
        patientId: String, 
        complaint: String, 
        notes: String, 
        treatmentPlan: String,
        prescription: String,
        paid: Double,
        discount: Double,
        onCreated: (String, List<ProcedureType>) -> Unit
    ) {
        if (!hasClinicalAccess()) return
        val id = UUID.randomUUID().toString()
        val cid = currentClinicId ?: ""
        
        val visit = VisitEntity(
            id = id,
            patientId = patientId,
            clinicId = cid,
            visitDate = System.currentTimeMillis(),
            complaint = complaint,
            notes = notes,
            treatmentPlan = treatmentPlan,
            prescription = prescription,
            status = EncounterStatus.OPEN,
            attendingProviderId = null,
            updatedAt = System.currentTimeMillis()
        )
        viewModelScope.launch(Dispatchers.IO) {
            clinicalRepo.upsertVisit(visit)
            val now = System.currentTimeMillis()
            patientRepo.getPatientOnce(patientId)?.let { p ->
                upsertPatientUseCase(p.copy(
                    lastVisitDate = now,
                    updatedAt = now
                ))
            }
            onCreated(id, _selectedProcedures.value)
        }
    }
}
