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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.buildPrescriptionWhatsAppMessage
import com.aoclinic.domain.handlePrescriptionSend
import com.aoclinic.domain.validateAndBuildWhatsAppNumber
import com.aoclinic.system.PrescriptionPdfLabels
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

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
    var showWhatsAppDialog by remember { mutableStateOf(false) }
    var selectedTemplateForConfirm by remember { mutableStateOf<PrescriptionTemplate?>(null) }
    var actionHint by remember { mutableStateOf("") }
    var showSaveSuccessNotice by remember { mutableStateOf(false) }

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

    val timeStr = remember(visit?.visitDate) {
        visit?.visitDate?.let { SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(it)) } ?: ""
    }
    val visitShortId = remember(visit?.id) {
        visit?.id?.takeLast(4)?.uppercase() ?: ""
    }
    val visitChipLabel = remember(visit, visitShortId, timeStr, strings) {
        if (visit != null) {
            "${strings.procedureGroup.visit_prefix}$visitShortId · $timeStr"
        } else {
            strings.procedureGroup.rx_new_visit_on_save
        }
    }

    val eligibleProcs: List<ToothRecordEntity> = remember(visitRecords) {
        visitRecords.filter { it.procedureType != ProcedureType.DRUG_PRESCRIPTION }
    }
    val linkedProc: ToothRecordEntity? = remember(visitRecords, details.linkedProcedureId) {
        visitRecords.find { it.id == details.linkedProcedureId }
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
                        Text(
                            text = strings.procedureGroup.whatsapp_launch_error,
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
                        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).format(Date())
                        val updatedDetails = handlePrescriptionSend(details, messageBody, success = true, timestamp = nowIso)
                        vm.updateDetails(updatedDetails)
                        vm.savePrescription(
                            onSuccess = {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=$normalizedPhone&text=${Uri.encode(messageBody)}"))
                                    context.startActivity(intent)
                                    showWhatsAppDialog = false
                                } catch (_: Exception) {
                                    vm.setWhatsappErrorKey("rx_whatsapp_launch_failed")
                                    showWhatsAppDialog = true
                                }
                            },
                            onError = {
                                val reverted = handlePrescriptionSend(updatedDetails, messageBody, success = false)
                                vm.updateDetails(reverted)
                            }
                        )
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
                                        onSuccess = { showSaveSuccessNotice = true },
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
                        uiState.saveErrorKey == "rx_err_save_failed" -> strings.procedureGroup.rx_err_save_failed
                        uiState.saveErrorKey != null -> strings.procedureGroup.rx_err_save_failed
                        uiState.pdfErrorKey == "rx_err_missing_context" -> strings.procedureGroup.rx_err_missing_context
                        uiState.pdfErrorKey == "rx_err_pdf_media_failed" -> strings.procedureGroup.rx_err_pdf_media_failed
                        uiState.pdfErrorKey == "rx_err_pdf_gen_failed" -> strings.procedureGroup.rx_err_pdf_gen_failed
                        uiState.pdfErrorKey != null -> strings.procedureGroup.rx_err_pdf_gen_failed
                        uiState.whatsappErrorKey != null -> strings.procedureGroup.rx_whatsapp_launch_failed
                        showSaveSuccessNotice -> strings.procedureGroup.rx_saved_confirmation
                        details.sentAt.isNotBlank() -> "${strings.procedureGroup.sent_notice_opened} ${details.sentAt.take(10)}"
                        uiState.isClosedVisit -> strings.procedureGroup.rx_closed_visit_notice
                        else -> ""
                    }

                    if (activeNotice.isNotBlank()) {
                        Text(
                            text = activeNotice,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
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

                    // Visit Row with Procedure Link Chip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssistChip(
                            onClick = {},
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
                        if (eligibleProcs.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            if (linkedProc != null) {
                                InputChip(
                                    selected = true,
                                    onClick = {},
                                    label = { Text(getLocalizedProcedureName(linkedProc.procedureType, strings), fontSize = 13.sp) },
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
                            } else {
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

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(commonEgyptianDrugs) { preset ->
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
                }
            }
        }
    )
}
