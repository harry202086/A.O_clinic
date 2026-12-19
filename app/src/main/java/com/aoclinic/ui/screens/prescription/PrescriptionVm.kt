package com.aoclinic.ui.screens.prescription

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalMediaRepository
import com.aoclinic.domain.*
import com.aoclinic.system.IdGenerator
import com.aoclinic.system.MediaStoreManager
import com.aoclinic.system.PrescriptionPdfLabels
import com.aoclinic.system.PrescriptionPdfWriter
import com.aoclinic.system.SessionManager
import com.aoclinic.system.buildPrescriptionPdfFileName
import com.aoclinic.usecase.clinical.SaveProcedureUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.*
import javax.inject.Inject

data class PrescriptionUiState(
    val patient: PatientEntity? = null,
    val visit: VisitEntity? = null,
    val currentRecord: ToothRecordEntity? = null,
    val details: ProcedureDetails.PrescriptionDetails = ProcedureDetails.PrescriptionDetails(),
    val visitRecords: List<ToothRecordEntity> = emptyList(),
    val isLoading: Boolean = true,
    val validationError: String? = null,
    val isSaved: Boolean = false
)

@HiltViewModel
class PrescriptionVm @Inject constructor(
    private val db: AppDatabase,
    private val saveProcedureUseCase: SaveProcedureUseCase,
    private val mediaRepo: ClinicalMediaRepository,
    private val mediaStoreManager: MediaStoreManager,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(PrescriptionUiState())
    val uiState: StateFlow<PrescriptionUiState> = _uiState.asStateFlow()

    fun init(visitId: String, recordId: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val visitObj = if (visitId != "current" && visitId.isNotBlank()) {
                    db.visitDao().getByIdOnce(visitId)
                } else {
                    val all = db.visitDao().getAllOnce()
                    all.firstOrNull()
                }
                val patientObj = if (visitObj != null) {
                    db.patientDao().getByIdOnce(visitObj.clinicId, visitObj.patientId)
                } else {
                    null
                }

                val records = if (visitObj != null) {
                    db.toothRecordDao().getByVisitIdOnce(visitObj.id)
                } else {
                    emptyList()
                }

                val recordObj = if (!recordId.isNullOrBlank()) {
                    db.toothRecordDao().getByIdOnce(recordId)
                } else {
                    null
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
        val vis = state.visit
        val pat = state.patient
        if (vis == null || pat == null) {
            onError("Missing visit or patient context")
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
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
                                isSaved = true
                            )
                        }
                        withContext(Dispatchers.Main) { onSuccess() }
                    }
                    is AppResult.Error -> {
                        val err = result.error.message ?: "Failed to save prescription"
                        withContext(Dispatchers.Main) { onError(err) }
                    }
                }
            } catch (e: Exception) {
                val err = e.message ?: "Failed to save prescription"
                withContext(Dispatchers.Main) { onError(err) }
            }
        }
    }

    fun savePdf(labels: PrescriptionPdfLabels, onSuccess: (String) -> Unit, onError: (String) -> Unit) {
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

        viewModelScope.launch(Dispatchers.IO) {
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
                    withContext(Dispatchers.Main) { onSuccess(fileName) }
                } else {
                    if (file.exists()) file.delete()
                    val err = (res as? AppResult.Error)?.error?.message ?: "Failed to save PDF media"
                    withContext(Dispatchers.Main) { onError(err) }
                }
            } catch (e: Exception) {
                if (file != null && file.exists()) file.delete()
                val err = e.message ?: "Failed to generate PDF"
                withContext(Dispatchers.Main) { onError(err) }
            }
        }
    }
}
