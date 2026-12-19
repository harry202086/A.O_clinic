package com.aoclinic.ui.screens.prescription

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import com.aoclinic.ui.components.DetailTopBar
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

@Composable
fun PrescriptionScreen(
    visitId: String,
    recordId: String?,
    onBack: () -> Unit,
    onOpenFiles: (String) -> Unit = {},
    vm: PrescriptionVm = hiltViewModel()
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val uiState by vm.uiState.collectAsState()

    LaunchedEffect(visitId, recordId) {
        vm.init(visitId, recordId)
    }

    val details = uiState.details
    val patient = uiState.patient
    val visit = uiState.visit
    val visitRecords = uiState.visitRecords

    var showProcedurePicker by remember { mutableStateOf(false) }
    var showWhatsAppDialog by remember { mutableStateOf(false) }
    var whatsappError by remember { mutableStateOf("") }
    var pdfStatusMessage by remember { mutableStateOf("") }
    var pdfErrorMsg by remember { mutableStateOf("") }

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
    val visitChipLabel = if (visit != null && visit.id.isNotBlank()) {
        "${strings.procedureGroup.visit_prefix}${visit.id.take(4)}${if (timeStr.isNotBlank()) " · $timeStr" else ""}"
    } else {
        strings.procedureGroup.visit_prefix.replace("#", "").trim()
    }

    val eligibleProcs = visitRecords.filter { it.procedureType != ProcedureType.DRUG_PRESCRIPTION }
    val linkedProc = visitRecords.find { it.id == details.linkedProcedureId }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            DetailTopBar(
                title = if (recordId.isNullOrBlank()) strings.procedureGroup.rx_new_title else strings.procedureGroup.rx_edit_title,
                onBack = onBack,
                badge = {
                    Surface(
                        color = LocalAppColors.current.primary.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, LocalAppColors.current.primary.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = strings.procedureGroup.rx_subtitle,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalAppColors.current.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            )
        }
    ) { padding ->
        if (uiState.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
                // Chip row: Visit chip and Linked Procedure chip / Link Procedure button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = LocalAppColors.current.surfaceAlt,
                        border = BorderStroke(1.dp, LocalAppColors.current.outline)
                    ) {
                        Text(
                            text = visitChipLabel,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalAppColors.current.text
                        )
                    }

                    if (linkedProc != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = LocalAppColors.current.primary.copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, LocalAppColors.current.primary)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${linkedProc.procedureType.name} (Tooth #${linkedProc.toothNumber})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalAppColors.current.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Unlink",
                                    tint = LocalAppColors.current.primary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable {
                                            vm.updateDetails(details.applyEdit(newLinkedProcedureId = ""))
                                        }
                                )
                            }
                        }
                    } else if (eligibleProcs.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { showProcedurePicker = true },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.procedureGroup.rx_link_procedure, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // Templates row
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.procedureGroup.rx_templates_header,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(templates) { tmpl ->
                            OutlinedButton(
                                onClick = {
                                    val newDrugs = tmpl.drugs
                                    vm.updateDetails(details.applyEdit(newDrugs = details.drugs + newDrugs))
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalAppColors.current.primary)
                            ) {
                                Text(tmpl.title, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                // Drugs Section Header & Count
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Medications (${details.drugs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = {
                            val newDrugs = details.drugs + ProcedureDetails.PrescriptionDetails.DrugEntry("", "1", "", "")
                            vm.updateDetails(details.applyEdit(newDrugs = newDrugs))
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.procedureGroup.rx_add_drug)
                    }
                }

                // Quick Presets Row
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(commonEgyptianDrugs) { preset ->
                        Surface(
                            modifier = Modifier.clickable {
                                val newEntry = ProcedureDetails.PrescriptionDetails.DrugEntry(
                                    name = preset.name,
                                    dose = "1",
                                    frequency = preset.frequency,
                                    duration = preset.duration
                                )
                                vm.updateDetails(details.applyEdit(newDrugs = details.drugs + newEntry))
                            },
                            shape = RoundedCornerShape(6.dp),
                            color = LocalAppColors.current.surfaceAlt,
                            border = BorderStroke(1.dp, LocalAppColors.current.outline)
                        ) {
                            Text(
                                text = preset.name,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                // Drug Cards
                details.drugs.forEachIndexed { index, drug ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt),
                        border = BorderStroke(1.dp, LocalAppColors.current.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = LocalAppColors.current.primary
                                )
                                IconButton(
                                    onClick = {
                                        val updated = details.drugs.toMutableList().apply { removeAt(index) }
                                        vm.updateDetails(details.applyEdit(newDrugs = updated))
                                    },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, null, tint = LocalAppColors.current.danger, modifier = Modifier.size(16.dp))
                                }
                            }

                            OutlinedTextField(
                                value = drug.name,
                                onValueChange = { newName ->
                                    val updated = details.drugs.toMutableList()
                                    updated[index] = drug.copy(name = newName)
                                    vm.updateDetails(details.applyEdit(newDrugs = updated))
                                },
                                label = { Text("Medication Name") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = drug.dose,
                                    onValueChange = { newDose ->
                                        val updated = details.drugs.toMutableList()
                                        updated[index] = drug.copy(dose = newDose)
                                        vm.updateDetails(details.applyEdit(newDrugs = updated))
                                    },
                                    label = { Text("Dose") },
                                    modifier = Modifier.weight(0.8f),
                                    shape = RoundedCornerShape(8.dp)
                                )

                                OutlinedTextField(
                                    value = drug.frequency,
                                    onValueChange = { newFreq ->
                                        val updated = details.drugs.toMutableList()
                                        updated[index] = drug.copy(frequency = newFreq)
                                        vm.updateDetails(details.applyEdit(newDrugs = updated))
                                    },
                                    label = { Text(strings.frequency) },
                                    modifier = Modifier.weight(1.2f),
                                    shape = RoundedCornerShape(8.dp)
                                )

                                OutlinedTextField(
                                    value = drug.duration,
                                    onValueChange = { newDur ->
                                        val updated = details.drugs.toMutableList()
                                        updated[index] = drug.copy(duration = newDur)
                                        vm.updateDetails(details.applyEdit(newDrugs = updated))
                                    },
                                    label = { Text(strings.duration) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                            }
                        }
                    }
                }

                // Notes Block
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.procedureGroup.rx_notes_patient,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = details.notes,
                        onValueChange = { vm.updateDetails(details.applyEdit(newNotes = it)) },
                        label = { Text(strings.procedureGroup.rx_notes_patient) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                // Footer Actions: Save Prescription, Save PDF, Send WhatsApp
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            pdfStatusMessage = ""
                            pdfErrorMsg = ""
                            vm.savePrescription(
                                onSuccess = { pdfStatusMessage = strings.save },
                                onError = { err -> pdfErrorMsg = err }
                            )
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                    ) {
                        Text(strings.procedureGroup.rx_save_prescription)
                    }

                    Button(
                        onClick = {
                            pdfStatusMessage = ""
                            pdfErrorMsg = ""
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
                                isRtl = isRtl
                            )
                            vm.savePdf(
                                labels,
                                onSuccess = { fileName -> pdfStatusMessage = String.format(Locale.US, strings.procedureGroup.pdf_save_success, fileName) },
                                onError = { err -> pdfErrorMsg = err.ifBlank { strings.procedureGroup.pdf_save_error } }
                            )
                        },
                        enabled = uiState.isSaved,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.surfaceAlt),
                        border = BorderStroke(1.dp, LocalAppColors.current.primary)
                    ) {
                        Text(strings.procedureGroup.save_pdf, color = LocalAppColors.current.primary)
                    }

                    Button(
                        onClick = { showWhatsAppDialog = true },
                        enabled = hasValidPhone,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                    ) {
                        Text(strings.procedureGroup.send_whatsapp)
                    }
                }

                if (!uiState.isSaved) {
                    Text(
                        text = strings.procedureGroup.rx_pdf_save_first_notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.danger
                    )
                }

                if (pdfStatusMessage.isNotBlank()) {
                    Text(
                        text = pdfStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.success
                    )
                }

                if (pdfErrorMsg.isNotBlank()) {
                    Text(
                        text = pdfErrorMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.danger
                    )
                }

                if (details.sentAt.isNotBlank()) {
                    Text(
                        text = "${strings.procedureGroup.sent_notice_opened} ${details.sentAt.take(10)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.textMuted
                    )
                }
            }
        }
    }

    if (showProcedurePicker) {
        AlertDialog(
            onDismissRequest = { showProcedurePicker = false },
            title = { Text(strings.procedureGroup.rx_link_procedure) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    eligibleProcs.forEach { proc ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.updateDetails(details.applyEdit(newLinkedProcedureId = proc.id))
                                    showProcedurePicker = false
                                },
                            shape = RoundedCornerShape(8.dp),
                            color = LocalAppColors.current.surfaceAlt
                        ) {
                            Text(
                                text = "${proc.procedureType.name} (Tooth #${proc.toothNumber})",
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProcedurePicker = false }) {
                    Text("Close")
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
                    Text(messageBody, style = MaterialTheme.typography.bodyMedium)
                    if (whatsappError.isNotBlank()) {
                        Text(whatsappError, color = LocalAppColors.current.danger, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val whatsappUrl = "https://wa.me/$normalizedPhone?text=${Uri.encode(messageBody)}"
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(whatsappUrl)).apply {
                            putExtra(Intent.EXTRA_TEXT, messageBody)
                        }
                        try {
                            context.startActivity(intent)
                            val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }.format(Date())

                            val sentDetails = handlePrescriptionSend(details, messageBody, success = true, timestamp = nowIso)
                            vm.updateDetails(sentDetails)
                            showWhatsAppDialog = false
                            whatsappError = ""
                        } catch (_: Exception) {
                            whatsappError = strings.procedureGroup.whatsapp_launch_error
                        }
                    }
                ) {
                    Text("Send")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWhatsAppDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
