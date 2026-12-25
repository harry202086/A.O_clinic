package com.aoclinic.ui.screens.prescription

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.buildPrescriptionWhatsAppMessage
import com.aoclinic.domain.handlePrescriptionSend
import com.aoclinic.domain.validateAndBuildWhatsAppNumber
import com.aoclinic.system.PrescriptionPdfLabels
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.ProcedureStrings
import com.aoclinic.domain.PrescriptionVersion
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

fun pdfFileProviderAuthority(context: android.content.Context): String = "${context.packageName}.provider"

@Composable
fun PdfOpenErrorLine(errorKey: String?, strings: ProcedureStrings) {
    if (errorKey != null) {
        Text(
            text = strings.rx_err_open_pdf,
            color = LocalAppColors.current.danger,
            fontSize = 11.sp
        )
    }
}

fun parseAndFormatSendTime(rawTime: String): String {
    if (rawTime.isBlank()) return ""
    return try {
        val dt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.parse(rawTime) ?: SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.parse(rawTime) ?: SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.parse(rawTime)
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply {
            timeZone = TimeZone.getDefault()
        }.format(dt!!)
    } catch (_: Exception) {
        try {
            val dt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()).parse(rawTime)
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(dt!!)
        } catch (_: Exception) {
            rawTime.take(16).replace("T", " ")
        }
    }
}

private data class QuickDrugPreset(
    val name: String,
    val frequency: String,
    val duration: String
)

private data class PrescriptionTemplate(
    val title: String,
    val drugs: List<ProcedureDetails.PrescriptionDetails.DrugEntry>
)

private fun getLocalizedProcedureName(type: ProcedureType, strings: com.aoclinic.ui.theme.AppStrings): String {
    return when (type) {
        ProcedureType.FILLING -> strings.chartGroup.filling
        ProcedureType.RCT -> strings.chartGroup.root_canal
        ProcedureType.CROWN -> strings.chartGroup.crown
        ProcedureType.EXTRACTION -> strings.chartGroup.extraction
        ProcedureType.BRIDGE -> strings.chartGroup.bridge
        ProcedureType.VENEER -> strings.chartGroup.veneer
        ProcedureType.SCALING -> strings.chartGroup.scaling
        ProcedureType.DRUG_PRESCRIPTION -> strings.chartGroup.drug_prescription
        else -> type.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

@Composable
fun PrescriptionScreen(
    patientId: String,
    visitId: String,
    recordId: String?,
    onBack: () -> Unit,
    vm: PrescriptionVm = hiltViewModel()
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val uiState by vm.uiState.collectAsState()

    LaunchedEffect(patientId, visitId, recordId) {
        vm.init(patientId, visitId, recordId)
    }

    val details = uiState.details
    val patient = uiState.patient
    val visit = uiState.visit
    val visitRecords = uiState.visitRecords

    var showProcedurePicker by remember { mutableStateOf(false) }
    var showVisitPicker by remember { mutableStateOf(false) }
    var showWhatsAppDialog by remember { mutableStateOf(false) }
    var selectedTemplateForConfirm by remember { mutableStateOf<PrescriptionTemplate?>(null) }
    var actionHint by remember { mutableStateOf("") }
    var showSaveSuccessNotice by remember { mutableStateOf(false) }
    var lastPdfFileName by remember { mutableStateOf<String?>(null) }
    var selectedVersionForDialog by remember { mutableStateOf<PrescriptionVersion?>(null) }

    fun openPdfFile(vId: String, fName: String) {
        vm.setPdfOpenErrorKey(null)
        val file = vm.fileForVisit(vId, fName)
        if (!file.exists()) {
            vm.setPdfOpenErrorKey("rx_err_open_pdf")
            return
        }
        try {
            val uri = FileProvider.getUriForFile(context, pdfFileProviderAuthority(context), file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, strings.procedureGroup.rx_open_pdf))
        } catch (_: Exception) {
            vm.setPdfOpenErrorKey("rx_err_open_pdf")
        }
    }

    val phoneRaw = patient?.phone ?: ""
    val normalizedPhone = remember(phoneRaw) { validateAndBuildWhatsAppNumber(phoneRaw) }
    val hasValidPhone = normalizedPhone != null

    val messageBody = remember(details, visit, strings) {
        buildPrescriptionWhatsAppMessage(
            details = details,
            dateMillis = visit?.visitDate ?: System.currentTimeMillis(),
            headerPrefix = strings.procedureGroup.whatsapp_msg_header,
            notesLabel = strings.procedureGroup.whatsapp_notes_prefix
        )
    }

    val commonEgyptianDrugs = remember {
        listOf(
            QuickDrugPreset("Augmentin 1g", "every 12 hours", "5 days"),
            QuickDrugPreset("Hibiotic 1g", "every 12 hours", "7 days"),
            QuickDrugPreset("Cataflam 50mg", "every 8 hours after meals", "3 days"),
            QuickDrugPreset("Brufen 600mg", "every 8 hours after meals", "5 days"),
            QuickDrugPreset("Flagyl 500mg", "every 8 hours after meals", "5 days"),
            QuickDrugPreset("Dalacin C 300mg", "every 8 hours", "5 days"),
            QuickDrugPreset("Alphintern", "2 tabs 3 times daily before meals", "5 days"),
            QuickDrugPreset("Hexitol Mouthwash", "Rinse 2-3 times daily", "7 days"),
            QuickDrugPreset("Orex Spray", "3 puffs 3 times daily", "5 days"),
            QuickDrugPreset("Gengigel", "Apply to gums 3 times daily", "7 days"),
            QuickDrugPreset("Paramol 500mg", "1-2 tabs as needed", "3 days")
        )
    }

    val filteredPresets = remember(commonEgyptianDrugs, uiState.rememberedDrugs) {
        commonEgyptianDrugs.filter { preset ->
            uiState.rememberedDrugs.none { it.name.trim().equals(preset.name.trim(), true) }
        }
    }

    val templates = remember(strings) {
        listOf(
            PrescriptionTemplate(
                strings.procedureGroup.tmpl_surgical_extraction,
                listOf(
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Augmentin 1g", "1 tab", "every 12 hours", "5 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Cataflam 50mg", "1 tab", "every 8 hours after meals", "3 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Alphintern", "2 tabs", "every 8 hours before meals", "5 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Hexitol Mouthwash", "15ml", "twice daily after 24h", "7 days")
                )
            ),
            PrescriptionTemplate(
                strings.procedureGroup.tmpl_pain_endo,
                listOf(
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Hibiotic 1g", "1 tab", "every 12 hours", "7 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Flagyl 500mg", "1 tab", "every 8 hours", "5 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Brufen 600mg", "1 tab", "every 8 hours after meals", "5 days")
                )
            ),
            PrescriptionTemplate(
                strings.procedureGroup.tmpl_pediatric,
                listOf(
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Curam Syrup 228mg", "5 ml", "every 12 hours", "5 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Cetal Syrup", "5 ml", "every 8 hours as needed", "3 days")
                )
            ),
            PrescriptionTemplate(
                strings.procedureGroup.tmpl_pregnancy_safe,
                listOf(
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Paramol 500mg", "1 tab", "every 8 hours as needed", "3 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Amoxil 500mg", "1 cap", "every 8 hours", "5 days")
                )
            )
        )
    }

    val visitChipLabel = remember(visit, uiState.isClosedVisit, strings) {
        if (visit != null) {
            val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(visit.visitDate))
            val statusStr = if (uiState.isClosedVisit) strings.procedureGroup.rx_visit_closed else strings.procedureGroup.rx_visit_open
            "$dateStr ($statusStr)"
        } else {
            strings.procedureGroup.rx_new_visit_on_save
        }
    }

    val eligibleProcs: List<ToothRecordEntity> = remember(visitRecords) {
        visitRecords.filter { it.procedureType != ProcedureType.DRUG_PRESCRIPTION }
    }

    // Visit Picker Dialog
    if (showVisitPicker) {
        AlertDialog(
            onDismissRequest = { showVisitPicker = false },
            title = { Text(strings.procedureGroup.rx_visit_picker_title, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.recentVisits.forEach { vis ->
                        val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(vis.visitDate))
                        val statusStr = if (vis.isClosed) strings.procedureGroup.rx_visit_closed else strings.procedureGroup.rx_visit_open
                        val isSelected = vis.id == uiState.visit?.id
                        Surface(
                            onClick = {
                                showVisitPicker = false
                                vm.selectVisit(vis.id)
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) LocalAppColors.current.primary.copy(alpha = 0.12f) else LocalAppColors.current.surfaceAlt,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("$dateStr ($statusStr)", style = MaterialTheme.typography.bodyMedium)
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showVisitPicker = false }) {
                    Text(strings.general.cancel)
                }
            }
        )
    }

    // Procedure Picker Dialog
    if (showProcedurePicker) {
        AlertDialog(
            onDismissRequest = { showProcedurePicker = false },
            title = { Text(strings.procedureGroup.rx_link_procedure, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    eligibleProcs.forEach { record ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = LocalAppColors.current.surfaceAlt,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    actionHint = ""
                                    vm.updateDetails(details.applyEdit(newLinkedProcedureId = record.id))
                                    showProcedurePicker = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = getLocalizedProcedureName(record.procedureType, strings),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = LocalAppColors.current.text
                                )
                                Text(
                                    text = if (record.toothNumber > 0) "${strings.procedureGroup.tooth_prefix}${record.toothNumber}" else strings.procedureGroup.general_parenthetical,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = LocalAppColors.current.textMuted
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                OutlinedButton(onClick = { showProcedurePicker = false }) {
                    Text(strings.general.cancel)
                }
            }
        )
    }

    if (showWhatsAppDialog) {
        AlertDialog(
            onDismissRequest = { showWhatsAppDialog = false },
            title = { Text(strings.procedureGroup.send_whatsapp_dialog_title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(messageBody)
                    if (uiState.whatsappErrorKey != null) {
                        val errText = when (uiState.whatsappErrorKey) {
                            "rx_err_send_not_launched" -> strings.procedureGroup.rx_err_send_not_launched
                            else -> strings.procedureGroup.whatsapp_launch_error
                        }
                        Text(
                            text = errText,
                            color = LocalAppColors.current.danger,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        actionHint = ""
                        vm.setWhatsappErrorKey(null)
                        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
                        val launchResult = runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=$normalizedPhone&text=${Uri.encode(messageBody)}"))
                            context.startActivity(intent)
                        }
                        if (launchResult.isSuccess) {
                            val updatedDetails = handlePrescriptionSend(details, messageBody, success = true, timestamp = nowIso)
                            vm.savePrescription(
                                detailsOverride = updatedDetails,
                                onSuccess = {
                                    showWhatsAppDialog = false
                                },
                                onError = { errKey ->
                                    vm.setWhatsappErrorKey(errKey)
                                }
                            )
                        } else {
                            vm.setWhatsappErrorKey("rx_err_send_not_launched")
                            showWhatsAppDialog = true
                        }
                    },
                    enabled = !uiState.isSaving
                ) {
                    Text(strings.general.confirm)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showWhatsAppDialog = false }) {
                    Text(strings.general.cancel)
                }
            }
        )
    }

    if (selectedTemplateForConfirm != null) {
        AlertDialog(
            onDismissRequest = { selectedTemplateForConfirm = null },
            title = { Text(strings.procedureGroup.rx_templates_header) },
            text = { Text(strings.formGroup.unsaved_changes_confirm) },
            confirmButton = {
                Button(
                    onClick = {
                        val tmpl = selectedTemplateForConfirm
                        selectedTemplateForConfirm = null
                        if (tmpl != null) {
                            actionHint = ""
                            vm.updateDetails(details.applyEdit(newDrugs = tmpl.drugs))
                        }
                    }
                ) {
                    Text(strings.general.confirm)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { selectedTemplateForConfirm = null }) {
                    Text(strings.general.cancel)
                }
            }
        )
    }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                color = LocalAppColors.current.background,
                tonalElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.general.back,
                                modifier = Modifier.size(24.dp),
                                tint = LocalAppColors.current.text
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (uiState.currentRecord == null) strings.procedureGroup.rx_new_title else strings.procedureGroup.rx_edit_title,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.text
                            )
                            Text(
                                text = patient?.name ?: "",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = LocalAppColors.current.textMuted
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = LocalAppColors.current.background,
                tonalElevation = 0.dp,
                border = BorderStroke(1.dp, LocalAppColors.current.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            actionHint = ""
                            showSaveSuccessNotice = false
                            vm.clearErrors()
                            vm.savePrescription(
                                onSuccess = { showSaveSuccessNotice = true },
                                onError = { }
                            )
                        },
                        enabled = !uiState.isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(26.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                    ) {
                        if (uiState.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = LocalAppColors.current.onPrimary
                            )
                        } else {
                            Text(
                                text = strings.procedureGroup.rx_save_prescription,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!uiState.isSaved && details.drugs.isEmpty()) {
                                    actionHint = strings.procedureGroup.rx_pdf_save_first_notice
                                } else {
                                    actionHint = ""
                                    showSaveSuccessNotice = false
                                    vm.clearErrors()
                                    val isRtl = strings.procedureGroup.rx_pdf_title.any { it in '\u0600'..'\u06FF' }
                                    val labels = PrescriptionPdfLabels(
                                        title = strings.procedureGroup.rx_pdf_title,
                                        defaultClinic = strings.procedureGroup.rx_pdf_default_clinic,
                                        patientLabel = strings.procedureGroup.rx_pdf_patient_label,
                                        visitDateLabel = strings.procedureGroup.rx_pdf_visit_date_label,
                                        doctorLabel = strings.procedureGroup.rx_pdf_doctor_label,
                                        colNo = strings.procedureGroup.rx_pdf_col_no,
                                        colDrug = strings.procedureGroup.rx_pdf_col_drug,
                                        colDose = strings.procedureGroup.rx_pdf_col_dose,
                                        colFreq = strings.procedureGroup.rx_pdf_col_freq,
                                        colDur = strings.procedureGroup.rx_pdf_col_dur,
                                        notesLabel = strings.procedureGroup.rx_pdf_notes_label,
                                        isRtl = isRtl,
                                        dispenseNote = strings.procedureGroup.rx_pdf_dispense_note,
                                        signatureLabel = strings.procedureGroup.rx_pdf_signature,
                                        stampLabel = strings.procedureGroup.rx_pdf_stamp,
                                        yearsSuffix = strings.procedureGroup.years_suffix,
                                        ageLabel = strings.procedureGroup.rx_pdf_age_label
                                    )
                                    vm.savePdf(
                                        labels,
                                        onSuccess = { fileName ->
                                            lastPdfFileName = fileName
                                            showSaveSuccessNotice = true
                                        },
                                        onError = { }
                                    )
                                }
                            },
                            enabled = !uiState.isSaving,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, LocalAppColors.current.outline)
                        ) {
                            Text(
                                text = strings.procedureGroup.save_pdf,
                                fontSize = 14.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                if (!uiState.isSaved && details.drugs.isEmpty()) {
                                    actionHint = strings.procedureGroup.rx_pdf_save_first_notice
                                } else {
                                    actionHint = ""
                                    showSaveSuccessNotice = false
                                    vm.clearErrors()
                                    showWhatsAppDialog = true
                                }
                            },
                            enabled = !uiState.isSaving && hasValidPhone,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, LocalAppColors.current.outline)
                        ) {
                            Text(
                                text = strings.procedureGroup.send_whatsapp,
                                fontSize = 14.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    val activeNotice = when {
                        actionHint.isNotBlank() -> actionHint
                        uiState.saveErrorKey == "rx_err_visit_create_permission" -> strings.procedureGroup.rx_err_visit_create_permission
                        uiState.saveErrorKey == "rx_err_missing_context" -> strings.procedureGroup.rx_err_missing_context
                        uiState.saveErrorKey == "rx_err_empty_prescription" -> strings.procedureGroup.rx_err_empty_prescription
                        uiState.saveErrorKey == "rx_err_parse_failed" -> strings.procedureGroup.rx_err_parse_failed
                        uiState.saveErrorKey == "rx_err_save_failed" -> strings.procedureGroup.rx_err_save_failed
                        uiState.saveErrorKey != null -> strings.procedureGroup.rx_err_save_failed
                        uiState.pdfErrorKey == "rx_err_missing_context" -> strings.procedureGroup.rx_err_missing_context
                        uiState.pdfErrorKey == "rx_err_pdf_media_failed" -> strings.procedureGroup.rx_err_pdf_media_failed
                        uiState.pdfErrorKey == "rx_err_pdf_gen_failed" -> strings.procedureGroup.rx_err_pdf_gen_failed
                        uiState.pdfErrorKey != null -> strings.procedureGroup.rx_err_pdf_gen_failed
                        uiState.whatsappErrorKey == "rx_err_send_not_launched" -> strings.procedureGroup.rx_err_send_not_launched
                        uiState.whatsappErrorKey != null -> strings.procedureGroup.rx_whatsapp_launch_failed
                        showSaveSuccessNotice -> strings.procedureGroup.rx_saved_confirmation
                        details.sentAt.isNotBlank() -> "${strings.procedureGroup.sent_notice_opened} ${details.sentAt.take(10)}"
                        else -> ""
                    }

                    if (activeNotice.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = activeNotice,
                                modifier = Modifier.clickable {
                                    actionHint = ""
                                    showSaveSuccessNotice = false
                                    vm.clearErrors()
                                },
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    uiState.saveErrorKey != null || uiState.pdfErrorKey != null || uiState.whatsappErrorKey != null || actionHint.isNotBlank() -> LocalAppColors.current.danger
                                    showSaveSuccessNotice -> LocalAppColors.current.success
                                    else -> LocalAppColors.current.textMuted
                                },
                                fontSize = 12.sp
                            )
                            val successVisitId = uiState.currentRecord?.visitId?.takeIf { it.isNotBlank() } ?: uiState.visit?.id.orEmpty()
                            if (showSaveSuccessNotice && !lastPdfFileName.isNullOrBlank() && successVisitId.isNotBlank()) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = strings.procedureGroup.rx_open_pdf,
                                    modifier = Modifier.clickable {
                                        openPdfFile(successVisitId, lastPdfFileName!!)
                                    },
                                    color = LocalAppColors.current.primary,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Spacer(Modifier.width(8.dp))
                                PdfOpenErrorLine(uiState.pdfOpenErrorKey, strings.procedureGroup)
                            }
                        }
                    }

                    Text(
                        text = strings.procedureGroup.rx_recording_notice,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.textMuted,
                        fontSize = 11.sp
                    )
                }
            }
        },
        content = { padding ->
            if (uiState.isLoading) {
                Box(
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                Column(
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Validation Error Banner
                    if (uiState.validationErrorKey != null) {
                        Surface(
                            color = LocalAppColors.current.surfaceAlt,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.procedureGroup.rx_err_visit_mismatch,
                                color = LocalAppColors.current.danger,
                                modifier = Modifier.padding(12.dp),
                                fontSize = 14.sp
                            )
                        }
                    }

                    // Visit Info & Picker Block (Section 1)
                    uiState.visit?.let { visitObj ->
                        val visitDateStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(visitObj.visitDate))
                        val statusStr = if (uiState.isClosedVisit) strings.procedureGroup.rx_visit_closed else strings.procedureGroup.rx_visit_open
                        val filedOnText = String.format(Locale.getDefault(), strings.procedureGroup.rx_filed_on_format, visitDateStr, statusStr)

                        Surface(
                            color = if (uiState.isClosedVisit) LocalAppColors.current.warning.copy(alpha = 0.12f) else LocalAppColors.current.surfaceAlt,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(0.5.dp, if (uiState.isClosedVisit) LocalAppColors.current.warning else LocalAppColors.current.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = filedOnText,
                                    color = if (uiState.isClosedVisit) LocalAppColors.current.warning else LocalAppColors.current.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 13.sp
                                )
                                if (uiState.recentVisits.size > 1) {
                                    TextButton(
                                        onClick = { showVisitPicker = true },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Text(strings.procedureGroup.rx_visit_picker_title, fontSize = 12.sp, color = LocalAppColors.current.primary)
                                    }
                                }
                            }
                        }
                    }

                    // Visit Row with Procedure Link Chip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssistChip(
                            onClick = {
                                if (uiState.recentVisits.size > 1) {
                                    showVisitPicker = true
                                }
                            },
                            label = {
                                Text(
                                    text = visitChipLabel,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp
                                )
                            },
                            modifier = Modifier.height(32.dp),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, LocalAppColors.current.outline)
                        )
                        val linkedRecord = uiState.linkedRecord
                        if (linkedRecord != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            val procName = getLocalizedProcedureName(linkedRecord.procedureType, strings)
                            val isOlderVisit = linkedRecord.visitId != uiState.visit?.id
                            val labelText = if (isOlderVisit) {
                                val recVisitDateStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(linkedRecord.creationTimestamp))
                                "$procName ${String.format(Locale.getDefault(), strings.procedureGroup.rx_linked_older_visit, recVisitDateStr)}"
                            } else {
                                procName
                            }

                            InputChip(
                                selected = true,
                                onClick = {},
                                label = { Text(labelText, fontSize = 13.sp) },
                                trailingIcon = {
                                    IconButton(
                                        onClick = {
                                            actionHint = ""
                                            vm.updateDetails(details.applyEdit(newLinkedProcedureId = ""))
                                        },
                                        modifier = Modifier.size(16.dp)
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = strings.general.close, modifier = Modifier.size(16.dp))
                                    }
                                },
                                modifier = Modifier.height(32.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = InputChipDefaults.inputChipColors(containerColor = LocalAppColors.current.primary.copy(alpha = 0.12f))
                            )
                        } else if (eligibleProcs.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = {
                                    actionHint = ""
                                    showProcedurePicker = true
                                },
                                modifier = Modifier.height(32.dp),
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                border = BorderStroke(1.dp, LocalAppColors.current.outline)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(strings.procedureGroup.rx_link_procedure, fontSize = 13.sp)
                            }
                        }
                    }

                    // Versions Section
                    if (details.versions.isNotEmpty()) {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = strings.procedureGroup.rx_versions_title,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LocalAppColors.current.text
                                )
                                details.versions.sortedByDescending { it.versionNumber }.forEach { ver ->
                                    val formattedTime = parseAndFormatSendTime(ver.sentAt)
                                    val drugCountText = String.format(Locale.getDefault(), strings.procedureGroup.rx_drug_count_format, ver.drugs.size)
                                    val verTitle = String.format(Locale.getDefault(), strings.procedureGroup.rx_version_format, ver.versionNumber)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            selectedVersionForDialog = ver
                                        },
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "$verTitle • $formattedTime",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold,
                                                color = LocalAppColors.current.text
                                            )
                                            Text(
                                                text = drugCountText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = LocalAppColors.current.textMuted
                                            )
                                        }
                                        Text(
                                            text = strings.procedureGroup.rx_version_open,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LocalAppColors.current.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Send History Section
                    val filteredSends = details.previousSends.filter { entry ->
                        val rawTime = entry.substringBefore("|")
                        details.versions.none { it.sentAt == rawTime }
                    }
                    if (filteredSends.isNotEmpty()) {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = strings.procedureGroup.rx_send_history,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LocalAppColors.current.text
                                )
                                filteredSends.take(5).forEach { entry ->
                                    val rawTime = entry.substringBefore("|")
                                    val formattedTime = try {
                                        val dt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                                            timeZone = TimeZone.getTimeZone("UTC")
                                        }.parse(rawTime) ?: SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                                            timeZone = TimeZone.getTimeZone("UTC")
                                        }.parse(rawTime) ?: SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                                            timeZone = TimeZone.getTimeZone("UTC")
                                        }.parse(rawTime)
                                        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply {
                                            timeZone = TimeZone.getDefault()
                                        }.format(dt!!)
                                    } catch (_: Exception) {
                                        try {
                                            val dt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()).parse(rawTime)
                                            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(dt!!)
                                        } catch (_: Exception) {
                                            rawTime.take(16).replace("T", " ")
                                        }
                                    }
                                    Text(
                                        text = "• $formattedTime",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocalAppColors.current.textMuted
                                    )
                                }
                                val extraSends = filteredSends.size - 5
                                if (extraSends > 0) {
                                    Text(
                                        text = String.format(Locale.getDefault(), strings.procedureGroup.rx_send_history_more_format, extraSends),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocalAppColors.current.textMuted
                                    )
                                }
                            }
                        }
                    }

                    // Templates Section
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.procedureGroup.rx_templates_header,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.text
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${templates.size}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = LocalAppColors.current.textMuted
                            )
                            Spacer(Modifier.weight(1f))
                        }
                        LazyRow(
                            modifier = Modifier.height(40.dp),
                            contentPadding = PaddingValues(horizontal = 0.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(templates) { tmpl ->
                                OutlinedButton(
                                    onClick = {
                                        actionHint = ""
                                        if (details.drugs.isNotEmpty()) {
                                            selectedTemplateForConfirm = tmpl
                                        } else {
                                            vm.updateDetails(details.applyEdit(newDrugs = tmpl.drugs))
                                        }
                                    },
                                    modifier = Modifier.height(40.dp),
                                    shape = RoundedCornerShape(20.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    border = BorderStroke(1.dp, LocalAppColors.current.outline)
                                ) {
                                    Text(tmpl.title, fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    // Drugs Section Header & Presets
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = strings.procedureGroup.medicines,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LocalAppColors.current.text
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${details.drugs.size}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    color = LocalAppColors.current.textMuted
                                )
                            }

                            Button(
                                onClick = {
                                    actionHint = ""
                                    val newDrugs = details.drugs + ProcedureDetails.PrescriptionDetails.DrugEntry("", strings.procedureGroup.rx_default_dose, "", "")
                                    vm.updateDetails(details.applyEdit(newDrugs = newDrugs))
                                },
                                modifier = Modifier.height(40.dp),
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.procedureGroup.rx_add_drug, fontSize = 14.sp)
                            }
                        }

                        // Remembered Drugs Row (Section 6)
                        if (uiState.rememberedDrugs.isNotEmpty()) {
                            Text(
                                text = strings.procedureGroup.rx_remembered_drugs,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.textMuted
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(uiState.rememberedDrugs) { drug ->
                                    AssistChip(
                                        onClick = {
                                            actionHint = ""
                                            vm.updateDetails(details.applyEdit(newDrugs = details.drugs + drug))
                                        },
                                        label = { Text(drug.name, fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.History, null, modifier = Modifier.size(14.dp)) },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = AssistChipDefaults.assistChipColors(containerColor = LocalAppColors.current.surfaceAlt),
                                        border = BorderStroke(1.dp, LocalAppColors.current.outline)
                                    )
                                }
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(filteredPresets) { preset ->
                                AssistChip(
                                    onClick = {
                                        actionHint = ""
                                        val newEntry = ProcedureDetails.PrescriptionDetails.DrugEntry(
                                            name = preset.name,
                                            dose = strings.procedureGroup.rx_default_dose,
                                            frequency = preset.frequency,
                                            duration = preset.duration
                                        )
                                        vm.updateDetails(details.applyEdit(newDrugs = details.drugs + newEntry))
                                    },
                                    label = { Text(preset.name, fontSize = 12.sp) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = AssistChipDefaults.assistChipColors(containerColor = LocalAppColors.current.surfaceAlt),
                                    border = BorderStroke(1.dp, LocalAppColors.current.outline)
                                )
                            }
                        }

                        // Drug Cards Column
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            details.drugs.forEachIndexed { index, drug ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt),
                                    border = BorderStroke(1.dp, LocalAppColors.current.outline)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = String.format(Locale.getDefault(), "%02d", index + 1),
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 12.sp,
                                                color = LocalAppColors.current.textMuted
                                            )
                                            IconButton(
                                                onClick = {
                                                    actionHint = ""
                                                    val updated = details.drugs.toMutableList().apply { removeAt(index) }
                                                    vm.updateDetails(details.applyEdit(newDrugs = updated))
                                                },
                                                modifier = Modifier.size(20.dp)
                                            ) {
                                                Icon(
                                                    Icons.Filled.Delete,
                                                    contentDescription = strings.general.delete,
                                                    tint = LocalAppColors.current.danger,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }

                                        OutlinedTextField(
                                            value = drug.name,
                                            onValueChange = { newName ->
                                                actionHint = ""
                                                val updated = details.drugs.toMutableList()
                                                updated[index] = drug.copy(name = newName)
                                                vm.updateDetails(details.applyEdit(newDrugs = updated))
                                            },
                                            label = { Text(strings.procedureGroup.drug_name_hint, fontSize = 11.sp) },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            textStyle = LocalTextStyle.current.copy(fontSize = 15.sp)
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = drug.dose,
                                                onValueChange = { newDose ->
                                                    actionHint = ""
                                                    val updated = details.drugs.toMutableList()
                                                    updated[index] = drug.copy(dose = newDose)
                                                    vm.updateDetails(details.applyEdit(newDrugs = updated))
                                                },
                                                label = { Text(strings.procedureGroup.dose, fontSize = 11.sp) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(12.dp),
                                                textStyle = LocalTextStyle.current.copy(fontSize = 14.sp)
                                            )

                                            OutlinedTextField(
                                                value = drug.frequency,
                                                onValueChange = { newFreq ->
                                                    actionHint = ""
                                                    val updated = details.drugs.toMutableList()
                                                    updated[index] = drug.copy(frequency = newFreq)
                                                    vm.updateDetails(details.applyEdit(newDrugs = updated))
                                                },
                                                label = { Text(strings.procedureGroup.frequency, fontSize = 11.sp) },
                                                singleLine = false,
                                                minLines = 1,
                                                maxLines = 2,
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(12.dp),
                                                textStyle = LocalTextStyle.current.copy(fontSize = 14.sp)
                                            )

                                            OutlinedTextField(
                                                value = drug.duration,
                                                onValueChange = { newDur ->
                                                    actionHint = ""
                                                    val updated = details.drugs.toMutableList()
                                                    updated[index] = drug.copy(duration = newDur)
                                                    vm.updateDetails(details.applyEdit(newDrugs = updated))
                                                },
                                                label = { Text(strings.procedureGroup.duration, fontSize = 11.sp) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(12.dp),
                                                textStyle = LocalTextStyle.current.copy(fontSize = 14.sp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Notes Section
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = strings.procedureGroup.rx_notes_patient,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = LocalAppColors.current.text
                        )
                        OutlinedTextField(
                            value = details.notes,
                            onValueChange = { newNotes ->
                                actionHint = ""
                                vm.updateDetails(details.applyEdit(newNotes = newNotes))
                            },
                            label = { Text(strings.procedureGroup.rx_notes_patient, fontSize = 11.sp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 120.dp),
                            minLines = 5,
                            shape = RoundedCornerShape(12.dp),
                            textStyle = LocalTextStyle.current.copy(fontSize = 14.sp)
                        )
                    }

                    // Past Prescriptions Card (Section 3)
                    if (uiState.pastPrescriptions.isNotEmpty()) {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surface),
                            border = BorderStroke(0.5.dp, LocalAppColors.current.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = strings.procedureGroup.rx_past_prescriptions,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                    color = LocalAppColors.current.text
                                )
                                uiState.pastPrescriptions.forEach { past ->
                                    val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(past.dateMillis))
                                    val countStr = String.format(Locale.getDefault(), strings.procedureGroup.rx_drug_count_format, past.drugCount)

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "$dateStr • $countStr",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = LocalAppColors.current.text
                                        )
                                        if (!past.pdfFileName.isNullOrBlank()) {
                                            Column(horizontalAlignment = Alignment.End) {
                                                TextButton(
                                                    onClick = { openPdfFile(past.visitId, past.pdfFileName) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                                ) {
                                                    Icon(Icons.Rounded.PictureAsPdf, null, modifier = Modifier.size(16.dp), tint = LocalAppColors.current.primary)
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(strings.procedureGroup.rx_open_pdf, fontSize = 12.sp, color = LocalAppColors.current.primary)
                                                }
                                                PdfOpenErrorLine(uiState.pdfOpenErrorKey, strings.procedureGroup)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    )

    if (selectedVersionForDialog != null) {
        val ver = selectedVersionForDialog!!
        val verTitle = String.format(Locale.getDefault(), strings.procedureGroup.rx_version_format, ver.versionNumber)
        AlertDialog(
            onDismissRequest = { selectedVersionForDialog = null },
            title = { Text(verTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    val formattedTime = parseAndFormatSendTime(ver.sentAt)
                    if (formattedTime.isNotBlank()) {
                        Text(text = "${strings.procedureGroup.rx_version_sent_label} $formattedTime", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                    }
                    Text(text = strings.procedureGroup.medicines, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    for (d in ver.drugs) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = LocalAppColors.current.surface,
                            border = BorderStroke(0.5.dp, LocalAppColors.current.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(text = d.name, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(text = "${strings.procedureGroup.rx_version_dose_label} ${d.dose} • ${strings.procedureGroup.rx_version_freq_label} ${d.frequency} • ${strings.procedureGroup.rx_version_dur_label} ${d.duration}", fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                            }
                        }
                    }
                    if (ver.notes.isNotBlank()) {
                        Text(text = "${strings.procedureGroup.rx_version_notes_label} ${ver.notes}", fontSize = 12.sp, color = LocalAppColors.current.text)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val isRtl = strings.procedureGroup.rx_pdf_title.any { it in '\u0600'..'\u06FF' }
                        val pdfLabels = PrescriptionPdfLabels(
                            title = strings.procedureGroup.rx_pdf_title,
                            defaultClinic = strings.procedureGroup.rx_pdf_default_clinic,
                            patientLabel = strings.procedureGroup.rx_pdf_patient_label,
                            visitDateLabel = strings.procedureGroup.rx_pdf_visit_date_label,
                            doctorLabel = strings.procedureGroup.rx_pdf_doctor_label,
                            colNo = strings.procedureGroup.rx_pdf_col_no,
                            colDrug = strings.procedureGroup.rx_pdf_col_drug,
                            colDose = strings.procedureGroup.rx_pdf_col_dose,
                            colFreq = strings.procedureGroup.rx_pdf_col_freq,
                            colDur = strings.procedureGroup.rx_pdf_col_dur,
                            notesLabel = strings.procedureGroup.rx_pdf_notes_label,
                            isRtl = isRtl,
                            dispenseNote = strings.procedureGroup.rx_pdf_dispense_note,
                            signatureLabel = strings.procedureGroup.rx_pdf_signature,
                            stampLabel = strings.procedureGroup.rx_pdf_stamp,
                            yearsSuffix = strings.procedureGroup.years_suffix,
                            ageLabel = strings.procedureGroup.rx_pdf_age_label
                        )
                        vm.generateVersionPdf(
                            version = ver,
                            labels = pdfLabels,
                            onSuccess = { fileName ->
                                selectedVersionForDialog = null
                                val verVisitId = uiState.currentRecord?.visitId?.takeIf { it.isNotBlank() } ?: visit?.id.orEmpty()
                                if (verVisitId.isNotBlank()) {
                                    openPdfFile(verVisitId, fileName)
                                } else {
                                    vm.setPdfOpenErrorKey("rx_err_open_pdf")
                                }
                            },
                            onError = {}
                        )
                    }
                ) {
                    Text(strings.procedureGroup.rx_version_pdf)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { selectedVersionForDialog = null }) {
                    Text(strings.general.close)
                }
            }
        )
    }
}
