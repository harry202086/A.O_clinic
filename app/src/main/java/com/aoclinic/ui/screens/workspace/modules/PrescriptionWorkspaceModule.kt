package com.aoclinic.ui.screens.workspace.modules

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.buildPrescriptionWhatsAppMessage
import com.aoclinic.domain.handlePrescriptionSend
import com.aoclinic.domain.validateAndBuildWhatsAppNumber
import com.aoclinic.system.PrescriptionPdfLabels
import com.aoclinic.ui.screens.workspace.VisitRecordsState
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
fun PrescriptionWorkspaceModule(
    details: ProcedureDetails.PrescriptionDetails,
    readOnly: Boolean,
    patient: PatientEntity? = null,
    visit: VisitEntity? = null,
    visitRecordsState: VisitRecordsState = VisitRecordsState.Loading,
    isLoading: Boolean = false,
    isSavedRecord: Boolean = false,
    onRetryLoadVisitRecords: () -> Unit = {},
    onDetailsChange: (ProcedureDetails.PrescriptionDetails) -> Unit,
    onSave: ((onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit)? = null,
    onSavePdf: ((labels: PrescriptionPdfLabels, onSuccess: (String) -> Unit, onError: (String) -> Unit) -> Unit)? = null
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    var showLinkDialog by remember { mutableStateOf(false) }
    var showWhatsAppDialog by remember { mutableStateOf(false) }
    var whatsappError by remember { mutableStateOf("") }
    var pdfStatusMessage by remember { mutableStateOf("") }
    var pdfErrorMsg by remember { mutableStateOf("") }

    val visitRecords = remember(visitRecordsState) {
        if (visitRecordsState is VisitRecordsState.Loaded) visitRecordsState.records else emptyList()
    }

    val phoneRaw = patient?.phone ?: ""
    val normalizedPhone = remember(phoneRaw) {
        validateAndBuildWhatsAppNumber(phoneRaw)
    }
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

    val linkedRecord = remember(details.linkedProcedureId, visitRecords) {
        visitRecords.find { it.id == details.linkedProcedureId }
    }

    if (showLinkDialog) {
        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = { Text(strings.link_procedure, fontWeight = FontWeight.Bold) },
            text = {
                when (visitRecordsState) {
                    is VisitRecordsState.Loading -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(strings.procedureGroup.loading_visit_procedures)
                        }
                    }
                    is VisitRecordsState.Failed -> {
                        Text(strings.procedureGroup.visit_records_load_error, color = LocalAppColors.current.danger)
                    }
                    is VisitRecordsState.Loaded -> {
                        val eligibleProcs = visitRecordsState.records.filter { it.procedureType != ProcedureType.DRUG_PRESCRIPTION && !it.isDeleted }
                        if (eligibleProcs.isEmpty()) {
                            Text(strings.procedureGroup.no_other_procedures)
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                eligibleProcs.forEach { rec ->
                                    val procToothLabel = if (rec.toothNumber == 0) {
                                        strings.procedureGroup.general_badge
                                    } else {
                                        "${strings.procedureGroup.tooth_prefix}${rec.toothNumber}"
                                    }

                                    Surface(
                                        onClick = {
                                            onDetailsChange(details.applyEdit(newLinkedProcedureId = rec.id))
                                            showLinkDialog = false
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = LocalAppColors.current.surfaceAlt,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(text = rec.procedureType.name.replace("_", " "), fontWeight = FontWeight.Bold)
                                            Text(text = procToothLabel, fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showLinkDialog = false }) {
                    Text(strings.general.cancel)
                }
            },
            containerColor = LocalAppColors.current.surface
        )
    }

    if (showWhatsAppDialog) {
        AlertDialog(
            onDismissRequest = {
                showWhatsAppDialog = false
                whatsappError = ""
            },
            title = { Text(strings.procedureGroup.send_whatsapp_dialog_title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${strings.patient}: ${patient?.name ?: ""}", fontWeight = FontWeight.SemiBold)
                    Text("${strings.phone}: ${patient?.phone ?: ""}", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = LocalAppColors.current.surfaceAlt,
                        border = BorderStroke(1.dp, LocalAppColors.current.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Text(
                                text = messageBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocalAppColors.current.text
                            )
                        }
                    }
                    if (whatsappError.isNotBlank()) {
                        Text(
                            text = whatsappError,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalAppColors.current.danger,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isLoading) {
                            whatsappError = strings.procedureGroup.whatsapp_saving_in_progress
                            return@Button
                        }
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
                            onDetailsChange(sentDetails)

                            if (onSave != null) {
                                onSave(
                                    {
                                        showWhatsAppDialog = false
                                        whatsappError = ""
                                    },
                                    { err ->
                                        whatsappError = err
                                        onDetailsChange(handlePrescriptionSend(details, messageBody, success = false))
                                    }
                                )
                            } else {
                                showWhatsAppDialog = false
                                whatsappError = ""
                            }
                        } catch (_: Exception) {
                            whatsappError = strings.procedureGroup.whatsapp_launch_error
                        }
                    },
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                ) {
                    Text(strings.procedureGroup.send_whatsapp)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showWhatsAppDialog = false
                    whatsappError = ""
                }) {
                    Text(strings.general.cancel)
                }
            },
            containerColor = LocalAppColors.current.surface
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Explicit Error Banner for Visit Records Load Failure
        if (visitRecordsState is VisitRecordsState.Failed) {
            Surface(
                color = LocalAppColors.current.danger.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, LocalAppColors.current.danger.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.procedureGroup.visit_records_load_error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalAppColors.current.danger
                    )
                    TextButton(onClick = onRetryLoadVisitRecords) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.general.retry)
                    }
                }
            }
        }

        // Header
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = strings.new_prescription,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = LocalAppColors.current.text
            )
            Text(
                text = strings.prescription_saved_visit_notice,
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppColors.current.textMuted
            )
        }

        // Attachment row, chips
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Visit chip (read-only)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = LocalAppColors.current.surfaceAlt,
                border = BorderStroke(1.dp, LocalAppColors.current.outline)
            ) {
                Text(
                    text = visitChipLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = LocalAppColors.current.text,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            // Procedure chip or link chip
            if (details.linkedProcedureId.isNotBlank() && linkedRecord != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = LocalAppColors.current.primary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, LocalAppColors.current.primary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = linkedRecord.procedureType.name.replace("_", " "),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = LocalAppColors.current.primary
                        )
                        if (!readOnly) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear link",
                                tint = LocalAppColors.current.primary,
                                modifier = Modifier.size(14.dp).clickable {
                                    onDetailsChange(details.applyEdit(newLinkedProcedureId = ""))
                                }
                            )
                        }
                    }
                }
            } else {
                if (!readOnly) {
                    OutlinedButton(
                        onClick = { showLinkDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(strings.link_procedure, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Templates row
        if (!readOnly) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.ready_prescriptions,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.primary
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(templates) { tmpl ->
                        FilterChip(
                            selected = false,
                            onClick = { onDetailsChange(details.applyEdit(newDrugs = tmpl.drugs)) },
                            label = { Text(tmpl.title, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }
        }

        // Common Egyptian Drugs Presets
        if (!readOnly) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(commonEgyptianDrugs) { preset ->
                    AssistChip(
                        onClick = {
                            val entry = ProcedureDetails.PrescriptionDetails.DrugEntry(
                                name = preset.name,
                                dose = "1",
                                frequency = preset.frequency,
                                duration = preset.duration
                            )
                            onDetailsChange(details.applyEdit(newDrugs = details.drugs + entry))
                        },
                        label = { Text(preset.name, fontSize = 11.sp) }
                    )
                }
            }
        }

        // Drugs Section
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${strings.medicines} (${details.drugs.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (!readOnly) {
                    Button(
                        onClick = {
                            val newDrug = ProcedureDetails.PrescriptionDetails.DrugEntry("", "", "", "")
                            onDetailsChange(details.applyEdit(newDrugs = details.drugs + newDrug))
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.add_medicine, fontSize = 12.sp)
                    }
                }
            }

            if (details.drugs.isEmpty()) {
                Text(
                    text = strings.procedureGroup.no_medications_prompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAppColors.current.textMuted
                )
            }

            details.drugs.forEachIndexed { index, drug ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt),
                    border = BorderStroke(0.5.dp, LocalAppColors.current.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(Locale.US, "%02d", index + 1),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.primary
                            )
                            if (!readOnly) {
                                IconButton(
                                    onClick = {
                                        val updated = details.drugs.toMutableList()
                                        updated.removeAt(index)
                                        onDetailsChange(details.applyEdit(newDrugs = updated))
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = LocalAppColors.current.danger, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        OutlinedTextField(
                            value = drug.name,
                            onValueChange = { newName ->
                                val updated = details.drugs.toMutableList()
                                updated[index] = drug.copy(name = newName)
                                onDetailsChange(details.applyEdit(newDrugs = updated))
                            },
                            enabled = !readOnly,
                            label = { Text(strings.procedureGroup.drug_name_hint) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        )

                        // Three fields side by side: Dose / Frequency / Duration
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = drug.dose,
                                onValueChange = { newDose ->
                                    val updated = details.drugs.toMutableList()
                                    updated[index] = drug.copy(dose = newDose)
                                    onDetailsChange(details.applyEdit(newDrugs = updated))
                                },
                                enabled = !readOnly,
                                label = { Text(strings.dose) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            )

                            OutlinedTextField(
                                value = drug.frequency,
                                onValueChange = { newFreq ->
                                    val updated = details.drugs.toMutableList()
                                    updated[index] = drug.copy(frequency = newFreq)
                                    onDetailsChange(details.applyEdit(newDrugs = updated))
                                },
                                enabled = !readOnly,
                                label = { Text(strings.frequency) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            )

                            OutlinedTextField(
                                value = drug.duration,
                                onValueChange = { newDur ->
                                    val updated = details.drugs.toMutableList()
                                    updated[index] = drug.copy(duration = newDur)
                                    onDetailsChange(details.applyEdit(newDrugs = updated))
                                },
                                enabled = !readOnly,
                                label = { Text(strings.duration) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                }
            }
        }

        // Notes section
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = strings.patient_notes,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = details.notes,
                onValueChange = { onDetailsChange(details.applyEdit(newNotes = it)) },
                enabled = !readOnly,
                label = { Text(strings.patient_notes) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            )
        }

        // Footer Actions Section: Save Prescription, Save PDF, Send WhatsApp
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onSave != null) {
                Button(
                    onClick = {
                        pdfStatusMessage = ""
                        pdfErrorMsg = ""
                        onSave(
                            { pdfStatusMessage = strings.save },
                            { err -> pdfErrorMsg = err }
                        )
                    },
                    enabled = !isLoading && !readOnly,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                ) {
                    Text(strings.procedureGroup.save_prescription)
                }
            }

            Button(
                onClick = {
                    pdfStatusMessage = ""
                    pdfErrorMsg = ""
                    if (onSavePdf != null) {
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
                        onSavePdf(
                            labels,
                            { fileName -> pdfStatusMessage = String.format(Locale.US, strings.procedureGroup.pdf_save_success, fileName) },
                            { err -> pdfErrorMsg = err.ifBlank { strings.procedureGroup.pdf_save_error } }
                        )
                    }
                },
                enabled = isSavedRecord && !isLoading,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.surfaceAlt),
                border = BorderStroke(1.dp, LocalAppColors.current.primary)
            ) {
                Text(strings.procedureGroup.save_pdf, color = LocalAppColors.current.primary)
            }

            Button(
                onClick = { showWhatsAppDialog = true },
                enabled = hasValidPhone && !isLoading,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
            ) {
                Text(strings.procedureGroup.send_whatsapp)
            }
        }

        if (!isSavedRecord) {
            Text(
                text = strings.procedureGroup.rx_pdf_save_first_notice,
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppColors.current.danger
            )
        }

        if (!hasValidPhone) {
            val errText = if (phoneRaw.isBlank()) {
                strings.procedureGroup.whatsapp_phone_missing
            } else {
                strings.procedureGroup.whatsapp_phone_invalid
            }
            Text(
                text = errText,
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
            val sentDateFmt = remember(details.sentAt) {
                formatSentAtDate(details.sentAt)
            }
            Text(
                text = "${strings.procedureGroup.sent_notice_opened} $sentDateFmt",
                style = MaterialTheme.typography.labelSmall,
                color = LocalAppColors.current.textMuted
            )
        }
    }
}

private fun formatSentAtDate(sentAt: String): String {
    if (sentAt.isBlank()) return ""
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = sdf.parse(sentAt) ?: Date()
        SimpleDateFormat("dd/MM", Locale.US).format(date)
    } catch (_: Exception) {
        try {
            val millis = sentAt.toLongOrNull()
            if (millis != null) {
                SimpleDateFormat("dd/MM", Locale.US).format(Date(millis))
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }
}
