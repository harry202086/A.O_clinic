package com.aoclinic.ui.screens.prescription

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalMediaRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.domain.*
import com.aoclinic.data.local.PrescriptionDraftStore
import com.aoclinic.domain.workspace.PrescriptionVersions
import com.aoclinic.system.IdGenerator
import com.aoclinic.system.MediaStoreManager
import com.aoclinic.system.PrescriptionPdfLabels
import com.aoclinic.system.PrescriptionPdfWriter
import com.aoclinic.system.SessionManager
import com.aoclinic.system.buildPrescriptionPdfFileName
import com.aoclinic.system.buildPrescriptionVersionPdfFileName
import com.aoclinic.usecase.clinical.SaveProcedureUseCase
import com.aoclinic.usecase.clinical.SeatPatientUseCase
import com.aoclinic.usecase.clinical.CloseVisitUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.*
import javax.inject.Inject

data class PastPrescriptionUiModel(
    val recordId: String,
    val visitId: String,
    val dateMillis: Long,
    val drugCount: Int,
    val pdfFileName: String?
)

data class PrescriptionUiState(
    val patient: PatientEntity? = null,
    val visit: VisitEntity? = null,
    val currentRecord: ToothRecordEntity? = null,
    val details: ProcedureDetails.PrescriptionDetails = ProcedureDetails.PrescriptionDetails(),
    val visitRecords: List<ToothRecordEntity> = emptyList(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val validationErrorKey: String? = null,
    val saveErrorKey: String? = null,
    val pdfErrorKey: String? = null,
    val pdfOpenErrorKey: String? = null,
    val whatsappErrorKey: String? = null,
    val isClosedVisit: Boolean = false,
    val isSaved: Boolean = false,
    val recentVisits: List<VisitEntity> = emptyList(),
    val pastPrescriptions: List<PastPrescriptionUiModel> = emptyList(),
    val linkedRecord: ToothRecordEntity? = null,
    val rememberedDrugs: List<ProcedureDetails.PrescriptionDetails.DrugEntry> = emptyList()
)

object PrescriptionCategories {
    const val CURRENT = "Prescription (Current)"
    const val OLDER_PREFIX = "Prescription (Older v"
    fun isCurrent(category: String?): Boolean {
        return category?.trim() == CURRENT
    }
    fun olderVersion(category: String?): Int? {
        val trimmed = category?.trim() ?: return null
        if (!trimmed.startsWith(OLDER_PREFIX)) return null
        val remainder = trimmed.removePrefix(OLDER_PREFIX).removeSuffix(")")
        return remainder.toIntOrNull()
    }
}

@HiltViewModel
class PrescriptionVm @Inject constructor(
    private val db: AppDatabase,
    private val saveProcedureUseCase: SaveProcedureUseCase,
    private val encounterRepo: EncounterRepository,
    private val mediaRepo: ClinicalMediaRepository,
    private val mediaStoreManager: MediaStoreManager,
    private val sessionManager: SessionManager,
    private val draftStore: PrescriptionDraftStore,
    private val seatPatientUseCase: SeatPatientUseCase? = null,
    private val closeVisitUseCase: CloseVisitUseCase? = null
) : ViewModel() {

    constructor(
        db: AppDatabase,
        saveProcedureUseCase: SaveProcedureUseCase,
        encounterRepo: EncounterRepository,
        mediaRepo: ClinicalMediaRepository,
        mediaStoreManager: MediaStoreManager,
        sessionManager: SessionManager
    ) : this(
        db = db,
        saveProcedureUseCase = saveProcedureUseCase,
        encounterRepo = encounterRepo,
        mediaRepo = mediaRepo,
        mediaStoreManager = mediaStoreManager,
        sessionManager = sessionManager,
        draftStore = PrescriptionDraftStore(mediaStoreManager.context)
    )

    private val _uiState = MutableStateFlow(PrescriptionUiState())
    val uiState: StateFlow<PrescriptionUiState> = _uiState.asStateFlow()

    private val visitDrafts = mutableMapOf<String, ProcedureDetails.PrescriptionDetails>()

    private suspend fun loadPastPrescriptionsAndDrugs(clinicId: String, patientId: String): Pair<List<PastPrescriptionUiModel>, List<ProcedureDetails.PrescriptionDetails.DrugEntry>> {
        val pastRecords = db.toothRecordDao().getByPatientAndTypeOnce(clinicId, patientId, ProcedureType.DRUG_PRESCRIPTION)
        if (pastRecords.isEmpty()) {
            return Pair(emptyList(), emptyList())
        }

        val procedureIds = pastRecords.map { it.id }
        val allMedia = db.mediaDao().getByProcedureIdsOnce(clinicId, patientId, procedureIds)

        val remembered = mutableListOf<ProcedureDetails.PrescriptionDetails.DrugEntry>()
        val pastModels = ArrayList<PastPrescriptionUiModel>(pastRecords.size)

        for (rec in pastRecords) {
            val det = try {
                ProcedureSerializer.parse(rec.detailsJson, ProcedureType.DRUG_PRESCRIPTION) as? ProcedureDetails.PrescriptionDetails
            } catch (_: Exception) { null }

            val drugCount = det?.drugs?.size ?: 0
            val prescriptionMedia = allMedia.filter { it.procedureId == rec.id && it.fileName.endsWith(".pdf") }
            val pdfFileName = prescriptionMedia.find { PrescriptionCategories.isCurrent(it.category) }?.fileName
                ?: prescriptionMedia.firstOrNull()?.fileName

            pastModels.add(
                PastPrescriptionUiModel(
                    recordId = rec.id,
                    visitId = rec.visitId,
                    dateMillis = rec.creationTimestamp,
                    drugCount = drugCount,
                    pdfFileName = pdfFileName
                )
            )

            det?.drugs?.forEach { d ->
                if (d.name.isNotBlank() && remembered.none { it.name.trim().equals(d.name.trim(), true) }) {
                    remembered.add(d)
                }
            }
        }

        val cappedRemembered = remembered.take(12)
        return Pair(pastModels, cappedRemembered)
    }

    fun init(patientId: String, visitId: String?, recordId: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, validationErrorKey = null) }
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
                            isClosed = visitObj.isClosed
                        }
                    }
                } else if (!visitId.isNullOrBlank() && visitId != "current") {
                    visitObj = db.visitDao().getByIdOnce(visitId)
                    if (visitObj != null) {
                        if (visitObj.patientId != patientId) {
                            _uiState.update { it.copy(validationErrorKey = "rx_err_visit_mismatch", isLoading = false) }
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
                    val patientVisits = db.visitDao().getByPatientIdOnce(clinicId, patientId)
                    val openVisit = patientVisits.firstOrNull { !it.isClosed }
                    if (openVisit != null) {
                        visitObj = openVisit
                        isClosed = false
                    } else if (patientVisits.isNotEmpty()) {
                        visitObj = patientVisits.first()
                        isClosed = true
                    } else {
                        visitObj = null
                        isClosed = false
                    }
                }

                if (visitObj != null && visitObj.patientId != patientId) {
                    _uiState.update { it.copy(validationErrorKey = "rx_err_visit_mismatch", isLoading = false) }
                    return@launch
                }

                val records = if (visitObj != null) {
                    db.toothRecordDao().getByVisitIdOnce(visitObj.id)
                } else {
                    emptyList()
                }

                if (recordObj == null && records.isNotEmpty()) {
                    recordObj = records.find { it.procedureType == ProcedureType.DRUG_PRESCRIPTION && !it.isDeleted }
                }

                var parseError = false
                val detailsObj = if (recordObj != null) {
                    try {
                        ProcedureSerializer.parse(recordObj.detailsJson, ProcedureType.DRUG_PRESCRIPTION) as? ProcedureDetails.PrescriptionDetails
                            ?: run { parseError = true; ProcedureDetails.PrescriptionDetails() }
                    } catch (_: Exception) {
                        parseError = true
                        ProcedureDetails.PrescriptionDetails()
                    }
                } else {
                    val draftDetails = if (recordId.isNullOrBlank()) {
                        draftStore.load(patientId, visitObj?.id) ?: draftStore.load(patientId, null)
                    } else {
                        null
                    }
                    draftDetails ?: ProcedureDetails.PrescriptionDetails()
                }

                if (parseError) {
                    recordObj = null
                }

                val patientVisits = if (patientObj != null) {
                    db.visitDao().getByPatientIdOnce(clinicId, patientObj.id).sortedByDescending { it.visitDate }
                } else {
                    emptyList()
                }

                var pastModels = emptyList<PastPrescriptionUiModel>()
                var rememberedDrugs = emptyList<ProcedureDetails.PrescriptionDetails.DrugEntry>()
                if (patientObj != null) {
                    val pair = loadPastPrescriptionsAndDrugs(clinicId, patientObj.id)
                    pastModels = pair.first
                    rememberedDrugs = pair.second
                }

                val linkedRecord = if (detailsObj.linkedProcedureId.isNotBlank()) {
                    db.toothRecordDao().getByIdOnce(detailsObj.linkedProcedureId)
                } else {
                    null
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
                        saveErrorKey = if (parseError) "rx_err_parse_failed" else null,
                        recentVisits = patientVisits,
                        pastPrescriptions = pastModels,
                        rememberedDrugs = rememberedDrugs,
                        linkedRecord = linkedRecord,
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(validationErrorKey = "rx_err_missing_context", isLoading = false) }
            }
        }
    }

    fun selectVisit(visitId: String) {
        viewModelScope.launch {
            val state = _uiState.value
            val patientObj = state.patient ?: return@launch

            val currentVisitId = state.visit?.id
            if (!currentVisitId.isNullOrBlank()) {
                visitDrafts[currentVisitId] = state.details
            }

            val visitObj = db.visitDao().getByIdOnce(visitId) ?: return@launch
            if (visitObj.patientId != patientObj.id) {
                _uiState.update { it.copy(validationErrorKey = "rx_err_visit_mismatch") }
                return@launch
            }

            val isClosed = visitObj.isClosed
            val records = db.toothRecordDao().getByVisitIdOnce(visitObj.id)
            val existingRxRecord = records.find { it.procedureType == ProcedureType.DRUG_PRESCRIPTION && !it.isDeleted }

            var parseError = false
            val (detailsToUse, recordToUse) = if (existingRxRecord != null) {
                try {
                    val parsed = ProcedureSerializer.parse(existingRxRecord.detailsJson, ProcedureType.DRUG_PRESCRIPTION) as? ProcedureDetails.PrescriptionDetails
                    if (parsed != null) {
                        Pair(parsed, existingRxRecord)
                    } else {
                        parseError = true
                        Pair(ProcedureDetails.PrescriptionDetails(), null)
                    }
                } catch (_: Exception) {
                    parseError = true
                    Pair(ProcedureDetails.PrescriptionDetails(), null)
                }
            } else {
                val draft = visitDrafts[visitObj.id] ?: draftStore.load(patientObj.id, visitObj.id) ?: ProcedureDetails.PrescriptionDetails()
                Pair(draft, null)
            }

            if (parseError) {
                _uiState.update { it.copy(saveErrorKey = "rx_err_parse_failed") }
            }

            val linkedRecord = if (detailsToUse.linkedProcedureId.isNotBlank()) {
                db.toothRecordDao().getByIdOnce(detailsToUse.linkedProcedureId)
            } else {
                null
            }

            _uiState.update {
                it.copy(
                    visit = visitObj,
                    isClosedVisit = isClosed,
                    visitRecords = records,
                    currentRecord = recordToUse,
                    linkedRecord = linkedRecord,
                    details = detailsToUse,
                    isSaved = recordToUse != null,
                    validationErrorKey = null
                )
            }
        }
    }

    fun fileForVisit(visitId: String, fileName: String): java.io.File = mediaStoreManager.fileForVisit(visitId, fileName)

    fun updateDetails(newDetails: ProcedureDetails.PrescriptionDetails) {
        val state = _uiState.value
        val pat = state.patient
        val vis = state.visit
        if (pat != null) {
            draftStore.save(pat.id, vis?.id, newDetails)
            if (vis == null) {
                draftStore.save(pat.id, null, newDetails)
            }
        }
        val currentLinkedId = state.details.linkedProcedureId
        val newLinkedId = newDetails.linkedProcedureId
        if (newLinkedId != currentLinkedId) {
            viewModelScope.launch {
                val linked = if (newLinkedId.isNotBlank()) db.toothRecordDao().getByIdOnce(newLinkedId) else null
                _uiState.update { it.copy(details = newDetails, linkedRecord = linked) }
            }
        } else {
            _uiState.update { it.copy(details = newDetails) }
        }
    }

    fun setWhatsappErrorKey(key: String?) {
        _uiState.update { it.copy(whatsappErrorKey = key) }
    }

    fun setPdfErrorKey(key: String?) {
        _uiState.update { it.copy(pdfErrorKey = key) }
    }

    fun setPdfOpenErrorKey(key: String?) {
        _uiState.update { it.copy(pdfOpenErrorKey = key) }
    }

    fun clearErrors() {
        _uiState.update { it.copy(saveErrorKey = null, pdfErrorKey = null, whatsappErrorKey = null, pdfOpenErrorKey = null) }
    }

    fun savePrescription(detailsOverride: ProcedureDetails.PrescriptionDetails? = null, onSuccess: () -> Unit = {}, onError: (String) -> Unit = {}) {
        val state = _uiState.value
        if (state.isSaving) return
        _uiState.update { it.copy(isSaving = true, saveErrorKey = null) }

        val pat = state.patient
        if (pat == null) {
            _uiState.update { it.copy(isSaving = false, saveErrorKey = "rx_err_missing_context") }
            onError("rx_err_missing_context")
            return
        }

        val storedDetails: ProcedureDetails.PrescriptionDetails? = state.currentRecord?.detailsJson?.let { json ->
            try {
                ProcedureSerializer.parse(json, ProcedureType.DRUG_PRESCRIPTION) as? ProcedureDetails.PrescriptionDetails
            } catch (_: Exception) { null }
        }
        val rawDetailsToSave = detailsOverride ?: state.details
        if (storedDetails != null && storedDetails.drugs.isNotEmpty() && rawDetailsToSave.drugs.isEmpty()) {
            _uiState.update { it.copy(isSaving = false, saveErrorKey = "rx_err_empty_prescription") }
            onError("rx_err_empty_prescription")
            return
        }
        val detailsToSave = PrescriptionVersions.withVersionIfNeeded(storedDetails, rawDetailsToSave)

        viewModelScope.launch {
            try {
                var vis = _uiState.value.visit
                if (vis == null) {
                    val res = encounterRepo.resolveOrCreateActiveVisit(pat.id, null)
                    when (res) {
                        is AppResult.Success -> {
                            vis = res.data
                            _uiState.update { it.copy(visit = vis, isClosedVisit = vis.isClosed) }
                        }
                        is AppResult.Error -> {
                            val errKey = if (res.error.message.contains("VISIT_CREATE") || res.error.message.contains("PERMISSION")) {
                                "rx_err_visit_create_permission"
                            } else {
                                "rx_err_save_failed"
                            }
                            _uiState.update { it.copy(isSaving = false, saveErrorKey = errKey) }
                            onError(errKey)
                            return@launch
                        }
                    }
                }

                val rec = state.currentRecord
                val statusToSave = rec?.status ?: RecordStatus.ACTIVE
                val costToSave = rec?.cost ?: 0.0
                val discountToSave = rec?.discount ?: 0.0
                val snapshotVariantToSave = rec?.snapshotVariant ?: "DEFAULT"
                val groupIdToSave = rec?.groupId
                val toothNumberToSave = rec?.toothNumber ?: 0
                val doctorIdToSave = rec?.doctorId?.takeIf { it.isNotBlank() } ?: sessionManager.session.value.uid.takeIf { it.isNotBlank() } ?: ""
                val doctorShareToSave = rec?.doctorShareAmount ?: 0.0
                val selectedCaseIdToSave = rec?.caseId

                val result = saveProcedureUseCase(
                    patientId = pat.id,
                    explicitVisitId = vis.id,
                    explicitAppointmentId = null,
                    toothNumber = toothNumberToSave,
                    procedureType = ProcedureType.DRUG_PRESCRIPTION,
                    status = statusToSave,
                    details = detailsToSave,
                    cost = costToSave,
                    discount = discountToSave,
                    snapshotVariant = snapshotVariantToSave,
                    groupId = groupIdToSave,
                    existingRecordId = rec?.id,
                    doctorId = doctorIdToSave,
                    doctorShare = doctorShareToSave,
                    labFee = 0.0,
                    labOrderId = null,
                    selectedCaseId = selectedCaseIdToSave
                )

                when (result) {
                    is AppResult.Success -> {
                        val savedRec = result.data.second
                        val updatedRecords = db.toothRecordDao().getByVisitIdOnce(vis.id)
                        val (pastModels, rememberedDrugs) = loadPastPrescriptionsAndDrugs(pat.clinicId, pat.id)
                        draftStore.clear(pat.id, vis.id)
                        draftStore.clear(pat.id, null)
                        _uiState.update {
                            it.copy(
                                currentRecord = savedRec,
                                details = detailsToSave,
                                visit = vis,
                                visitRecords = updatedRecords,
                                pastPrescriptions = pastModels,
                                rememberedDrugs = rememberedDrugs,
                                isSaved = true,
                                isSaving = false,
                                saveErrorKey = null
                            )
                        }
                        onSuccess()
                    }
                    is AppResult.Error -> {
                        _uiState.update { it.copy(isSaving = false, saveErrorKey = "rx_err_save_failed") }
                        onError("rx_err_save_failed")
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, saveErrorKey = "rx_err_save_failed") }
                onError("rx_err_save_failed")
            }
        }
    }

    fun generateVersionPdf(version: PrescriptionVersion, labels: PrescriptionPdfLabels, onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        val state = _uiState.value
        val pat = state.patient
        val vis = state.visit
        val rec = state.currentRecord
        if (pat == null || vis == null || rec == null) {
            _uiState.update { it.copy(pdfErrorKey = "rx_err_missing_context") }
            onError("rx_err_missing_context")
            return
        }

        viewModelScope.launch {
            var file: java.io.File? = null
            try {
                val cid = rec.clinicId.ifBlank { vis.clinicId }
                val vid = rec.visitId.ifBlank { vis.id }
                val fileName = buildPrescriptionVersionPdfFileName(rec.id, version.versionNumber)
                file = mediaStoreManager.fileForVisit(vid, fileName)

                val session = sessionManager.session.value
                val actorName = session.actorName.takeIf { it.isNotBlank() }
                val settings = db.clinicSettingsDao().getSettingsOnce(cid)
                val doctorName = if (settings != null && settings.doctorName.isNotBlank()) settings.doctorName else actorName
                val patientName = pat.name
                val patientAge = pat.age

                val versionDetails = ProcedureDetails.PrescriptionDetails(
                    drugs = version.drugs,
                    notes = version.notes,
                    linkedProcedureId = version.linkedProcedureId,
                    sentAt = version.sentAt,
                    sentText = version.sentText
                )

                val writer = PrescriptionPdfWriter()
                val pdfDoc = writer.generatePdf(
                    details = versionDetails,
                    patientName = patientName,
                    visitDateMillis = vis.visitDate,
                    clinicName = settings?.clinicName,
                    doctorName = doctorName,
                    labels = labels,
                    specialtyTitle = settings?.specialtyTitle,
                    phone = settings?.phone,
                    address = settings?.address,
                    patientAge = patientAge,
                    context = mediaStoreManager.context
                )

                java.io.FileOutputStream(file).use { out ->
                    pdfDoc.writeTo(out)
                }
                pdfDoc.close()
                onSuccess(fileName)
            } catch (e: Exception) {
                if (file?.exists() == true) file.delete()
                _uiState.update { it.copy(pdfErrorKey = "rx_err_pdf_gen_failed") }
                onError("rx_err_pdf_gen_failed")
            }
        }
    }

    fun savePdf(labels: PrescriptionPdfLabels, onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        val state = _uiState.value
        if (state.isSaving) return

        val rec = state.currentRecord
        val currentDetails = state.details
        val storedDetails = rec?.let { record ->
            try {
                ProcedureSerializer.parse(record.detailsJson, ProcedureType.DRUG_PRESCRIPTION) as? ProcedureDetails.PrescriptionDetails
            } catch (_: Exception) { null }
        }

        val detailsUnchanged = rec != null && storedDetails != null && storedDetails == currentDetails

        if (detailsUnchanged) {
            generatePdfInternal(labels, onSuccess, onError)
        } else {
            savePrescription(
                onSuccess = {
                    generatePdfInternal(labels, onSuccess, onError)
                },
                onError = { errKey ->
                    _uiState.update { it.copy(pdfErrorKey = errKey) }
                    onError(errKey)
                }
            )
        }
    }

    private suspend fun demoteOlderPrescriptions(currentMediaId: String, prescriptionMedia: List<MediaEntity>) {
        for (med in prescriptionMedia) {
            if (med.id != currentMediaId) {
                val vMatch = Regex("""_v(\d+)\.pdf$""").find(med.fileName)
                val vNum = vMatch?.groupValues?.get(1) ?: "1"
                val updatedMed = med.copy(category = "${PrescriptionCategories.OLDER_PREFIX}$vNum)")
                mediaRepo.upsertMedia(updatedMed)
            }
        }
    }

    private fun generatePdfInternal(labels: PrescriptionPdfLabels, onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        val state = _uiState.value
        val pat = state.patient
        val vis = state.visit
        val rec = state.currentRecord
        val det = state.details
        if (pat == null || vis == null || rec == null) {
            _uiState.update { it.copy(pdfErrorKey = "rx_err_missing_context") }
            onError("rx_err_missing_context")
            return
        }

        viewModelScope.launch {
            var file: java.io.File? = null
            try {
                val cid = rec.clinicId.ifBlank { vis.clinicId }
                val vid = rec.visitId.ifBlank { vis.id }
                val pid = pat.id
                val rid = rec.id

                val allMedia = db.mediaDao().getByProcedureIdsOnce(cid, pid, listOf(rid))
                val prescriptionMedia = allMedia.filter { it.procedureId == rid && it.fileName.endsWith(".pdf") }

                val encodedCurrentDet = ProcedureSerializer.encode(det)
                val matchingMedia = prescriptionMedia.find { it.annotationsJson == encodedCurrentDet }

                if (matchingMedia != null) {
                    val updatedMatching = matchingMedia.copy(category = PrescriptionCategories.CURRENT)
                    mediaRepo.upsertMedia(updatedMatching)
                    demoteOlderPrescriptions(matchingMedia.id, prescriptionMedia)
                    val (pastModels, rememberedDrugs) = loadPastPrescriptionsAndDrugs(cid, pid)
                    _uiState.update {
                        it.copy(
                            pdfErrorKey = null,
                            pastPrescriptions = pastModels,
                            rememberedDrugs = rememberedDrugs
                        )
                    }
                    onSuccess(matchingMedia.fileName)
                    return@launch
                }

                val maxVersion = prescriptionMedia.mapNotNull {
                    val match = Regex("""_v(\d+)\.pdf$""").find(it.fileName)
                    match?.groupValues?.get(1)?.toIntOrNull()
                }.maxOrNull() ?: 0

                val version = maxVersion + 1
                val fileName = buildPrescriptionPdfFileName(rid, version)
                file = mediaStoreManager.fileForVisit(vid, fileName)

                val session = sessionManager.session.value
                val actorName = session.actorName.takeIf { it.isNotBlank() }
                val settings = db.clinicSettingsDao().getSettingsOnce(cid)
                val doctorName = if (settings != null && settings.doctorName.isNotBlank()) settings.doctorName else actorName
                val patientName = pat.name
                val patientAge = pat.age

                val writer = PrescriptionPdfWriter()
                val pdfDoc = writer.generatePdf(
                    details = det,
                    patientName = patientName,
                    visitDateMillis = vis.visitDate,
                    clinicName = settings?.clinicName,
                    doctorName = doctorName,
                    labels = labels,
                    specialtyTitle = settings?.specialtyTitle,
                    phone = settings?.phone,
                    address = settings?.address,
                    patientAge = patientAge,
                    context = mediaStoreManager.context
                )

                java.io.FileOutputStream(file).use { out ->
                    pdfDoc.writeTo(out)
                }
                pdfDoc.close()

                val now = System.currentTimeMillis()
                val mediaEntity = MediaEntity(
                    id = IdGenerator.media(),
                    clinicId = cid,
                    patientId = pid,
                    visitId = vid,
                    procedureId = rid,
                    fileName = fileName,
                    category = PrescriptionCategories.CURRENT,
                    annotationsJson = encodedCurrentDet,
                    isXRay = false,
                    createdAt = now
                )

                val res = mediaRepo.upsertMedia(mediaEntity)
                if (res is AppResult.Success) {
                    demoteOlderPrescriptions(mediaEntity.id, prescriptionMedia)
                    val (pastModels, rememberedDrugs) = loadPastPrescriptionsAndDrugs(cid, pid)
                    _uiState.update {
                        it.copy(
                            pdfErrorKey = null,
                            pastPrescriptions = pastModels,
                            rememberedDrugs = rememberedDrugs
                        )
                    }
                    onSuccess(fileName)
                } else {
                    if (file.exists()) file.delete()
                    _uiState.update { it.copy(pdfErrorKey = "rx_err_pdf_media_failed") }
                    onError("rx_err_pdf_media_failed")
                }
            } catch (e: Exception) {
                if (file?.exists() == true) file.delete()
                _uiState.update { it.copy(pdfErrorKey = "rx_err_pdf_gen_failed") }
                onError("rx_err_pdf_gen_failed")
            }
        }
    }
}
