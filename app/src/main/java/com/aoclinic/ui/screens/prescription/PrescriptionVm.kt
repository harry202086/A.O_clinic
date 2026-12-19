package com.aoclinic.ui.screens.prescription

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalMediaRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.domain.*
import com.aoclinic.system.IdGenerator
import com.aoclinic.system.MediaStoreManager
import com.aoclinic.system.PrescriptionPdfLabels
import com.aoclinic.system.PrescriptionPdfWriter
import com.aoclinic.system.SessionManager
import com.aoclinic.system.buildPrescriptionPdfFileName
import com.aoclinic.usecase.clinical.SaveProcedureUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.*
import javax.inject.Inject

data class PrescriptionUiState(
    val patient: PatientEntity? = null,
    val visit: VisitEntity? = null,
    val currentRecord: ToothRecordEntity? = null,
    val details: ProcedureDetails.PrescriptionDetails = ProcedureDetails.PrescriptionDetails(),
    val visitRecords: List<ToothRecordEntity> = emptyList(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val validationError: String? = null,
    val isClosedVisit: Boolean = false,
    val isSaved: Boolean = false
)

@HiltViewModel
class PrescriptionVm @Inject constructor(
    private val db: AppDatabase,
    private val saveProcedureUseCase: SaveProcedureUseCase,
    private val encounterRepo: EncounterRepository,
    private val mediaRepo: ClinicalMediaRepository,
    private val mediaStoreManager: MediaStoreManager,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(PrescriptionUiState())
    val uiState: StateFlow<PrescriptionUiState> = _uiState.asStateFlow()

    fun init(patientId: String, visitId: String?, recordId: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                var patientObj: PatientEntity? = null
                var visitObj: VisitEntity? = null
                var recordObj: ToothRecordEntity? = null
                var isClosed = false

                val clinicId = sessionManager.session.value.activeClinicId

                if (!recordId.isNullOrBlank()) {
                    recordObj = db.toothRecordDao().getByIdOnce(recordId)
                    if (recordObj != null) {
                        visitObj = db.visitDao().getByIdOnce(recordObj.visitId)
                        if (visitObj != null) {
                            patientObj = db.patientDao().getByIdOnce(visitObj.clinicId, visitObj.patientId)
                        }
                    }
                } else if (!visitId.isNullOrBlank() && visitId != "current") {
                    visitObj = db.visitDao().getByIdOnce(visitId)
                    if (visitObj != null) {
                        if (visitObj.patientId != patientId) {
                            _uiState.update { it.copy(validationError = "Visit does not match patient", isLoading = false) }
                            return@launch
                        }
                        patientObj = db.patientDao().getByIdOnce(visitObj.clinicId, visitObj.patientId)
                        isClosed = visitObj.isClosed
                    }
                }

                if (patientObj == null) {
                    patientObj = db.patientDao().getByIdOnce(clinicId, patientId)
                }

                if (visitObj == null && patientObj != null) {
                    val patientVisits = db.visitDao().getByPatientIdOnce(patientId).sortedByDescending { it.visitDate }
                    if (patientVisits.isNotEmpty()) {
                        visitObj = patientVisits.first()
                        isClosed = visitObj.isClosed
                    } else {
                        val res = encounterRepo.resolveOrCreateActiveVisit(patientId, null)
                        visitObj = when (res) {
                            is AppResult.Success -> res.data
                            is AppResult.Error -> null
                        }
                        isClosed = visitObj?.isClosed == true
                    }
                }

                if (visitObj != null && visitObj.patientId != patientId) {
                    _uiState.update { it.copy(validationError = "Visit does not match patient", isLoading = false) }
                    return@launch
                }

                val records = if (visitObj != null) {
                    db.toothRecordDao().getByVisitIdOnce(visitObj.id)
                } else {
                    emptyList()
                }

                val detailsObj = if (recordObj != null) {
                    ProcedureSerializer.parse(recordObj.detailsJson, ProcedureType.DRUG_PRESCRIPTION) as? ProcedureDetails.PrescriptionDetails
                        ?: ProcedureDetails.PrescriptionDetails()
                } else {
                    ProcedureDetails.PrescriptionDetails()
                }

                _uiState.update {
                    it.copy(
                        patient = patientObj,
                        visit = visitObj,
                        currentRecord = recordObj,
                        details = detailsObj,
                        visitRecords = records,
                        isClosedVisit = isClosed,
                        isSaved = recordObj != null,
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(validationError = e.message ?: "Failed to load prescription", isLoading = false) }
            }
        }
    }

    fun updateDetails(newDetails: ProcedureDetails.PrescriptionDetails) {
        _uiState.update { it.copy(details = newDetails) }
    }

    fun savePrescription(onSuccess: () -> Unit, onError: (String) -> Unit) {
        val state = _uiState.value
        if (state.isSaving) return
        _uiState.update { it.copy(isSaving = true) }

        val vis = state.visit
        val pat = state.patient
        if (vis == null || pat == null) {
            _uiState.update { it.copy(isSaving = false) }
            onError("Missing visit or patient context")
            return
        }

        viewModelScope.launch {
            try {
                val rec = state.currentRecord
                val result = saveProcedureUseCase(
                    patientId = pat.id,
                    explicitVisitId = vis.id,
                    explicitAppointmentId = null,
                    toothNumber = 0,
                    procedureType = ProcedureType.DRUG_PRESCRIPTION,
                    status = RecordStatus.ACTIVE,
                    details = state.details,
                    cost = 0.0,
                    discount = 0.0,
                    snapshotVariant = "DEFAULT",
                    groupId = null,
                    existingRecordId = rec?.id,
                    doctorId = sessionManager.session.value.uid.takeIf { it.isNotBlank() } ?: "",
                    labFee = 0.0,
                    labOrderId = null
                )

                when (result) {
                    is AppResult.Success -> {
                        val savedRec = result.data.second
                        val updatedRecords = db.toothRecordDao().getByVisitIdOnce(vis.id)
                        _uiState.update {
                            it.copy(
                                currentRecord = savedRec,
                                visitRecords = updatedRecords,
                                isSaved = true,
                                isSaving = false
                            )
                        }
                        onSuccess()
                    }
                    is AppResult.Error -> {
                        val err = result.error.message ?: "Failed to save prescription"
                        _uiState.update { it.copy(isSaving = false) }
                        onError(err)
                    }
                }
            } catch (e: Exception) {
                val err = e.message ?: "Failed to save prescription"
                _uiState.update { it.copy(isSaving = false) }
                onError(err)
            }
        }
    }

    fun savePdf(labels: PrescriptionPdfLabels, onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        val state = _uiState.value
        if (state.isSaving) return
        savePrescription(
            onSuccess = {
                generatePdfInternal(labels, onSuccess, onError)
            },
            onError = { err ->
                onError(err)
            }
        )
    }

    private fun generatePdfInternal(labels: PrescriptionPdfLabels, onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        val state = _uiState.value
        val pat = state.patient
        val vis = state.visit
        val rec = state.currentRecord
        val det = state.details
        if (pat == null || vis == null || rec == null) {
            onError("Missing prescription context")
            return
        }

        viewModelScope.launch {
            var file: java.io.File? = null
            try {
                val cid = rec.clinicId.ifBlank { vis.clinicId }
                val vid = rec.visitId.ifBlank { vis.id }
                val pid = pat.id
                val rid = rec.id
                val version = det.previousSends.size + 1

                val fileName = buildPrescriptionPdfFileName(rid, version)
                file = mediaStoreManager.fileForVisit(vid, fileName)

                val session = sessionManager.session.value
                val doctorName = session.actorName.takeIf { it.isNotBlank() }
                val settings = db.clinicSettingsDao().getSettingsOnce(cid)

                val writer = PrescriptionPdfWriter()
                val pdfDoc = writer.generatePdf(
                    details = det,
                    patientName = pat.name,
                    visitDateMillis = vis.visitDate,
                    clinicName = settings?.clinicName,
                    doctorName = doctorName,
                    labels = labels
                )

                java.io.FileOutputStream(file).use { out ->
                    pdfDoc.writeTo(out)
                }
                pdfDoc.close()

                val allMedia = db.mediaDao().getByPatientIdOnce(cid, pid)
                val existingMedia = allMedia.find { it.procedureId == rid && it.fileName == fileName }

                val mediaEntity = if (existingMedia != null) {
                    existingMedia.copy(updatedAt = System.currentTimeMillis())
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
                if (file?.exists() == true) file.delete()
                val err = e.message ?: "Failed to generate PDF"
                onError(err)
            }
        }
    }
}
