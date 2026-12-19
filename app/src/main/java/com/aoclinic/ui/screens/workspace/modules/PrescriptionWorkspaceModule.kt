package com.aoclinic.ui.screens.workspace.modules

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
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
    visit: VisitEntity? = null,
    visitRecordsState: VisitRecordsState = VisitRecordsState.Loading,
    onRetryLoadVisitRecords: () -> Unit = {},
    onDetailsChange: (ProcedureDetails.PrescriptionDetails) -> Unit
) {
    val strings = LocalStrings.current
    var showLinkDialog by remember { mutableStateOf(false) }

    val visitRecords = remember(visitRecordsState) {
        if (visitRecordsState is VisitRecordsState.Loaded) visitRecordsState.records else emptyList()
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
                                            onDetailsChange(details.copy(linkedProcedureId = rec.id))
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
                                    onDetailsChange(details.copy(linkedProcedureId = ""))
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
                            onClick = { onDetailsChange(details.copy(drugs = tmpl.drugs)) },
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
                            onDetailsChange(details.copy(drugs = details.drugs + entry))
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
                            onDetailsChange(details.copy(drugs = details.drugs + newDrug))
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
                                        onDetailsChange(details.copy(drugs = updated))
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
                                onDetailsChange(details.copy(drugs = updated))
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
                                    onDetailsChange(details.copy(drugs = updated))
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
                                    onDetailsChange(details.copy(drugs = updated))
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
                                    onDetailsChange(details.copy(drugs = updated))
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
                onValueChange = { onDetailsChange(details.copy(notes = it)) },
                enabled = !readOnly,
                label = { Text(strings.patient_notes) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            )
        }
    }
}
