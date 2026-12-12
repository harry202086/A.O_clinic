package com.aoclinic.ui.screens.workspace.modules

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.ui.screens.workspace.components.WorkflowAccordionCard
import com.aoclinic.ui.theme.v2.LocalAppColors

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
    onDetailsChange: (ProcedureDetails.PrescriptionDetails) -> Unit
) {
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

    val templates = remember {
        listOf(
            PrescriptionTemplate(
                "روشتة خلع جراحي",
                listOf(
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Augmentin 1g", "1 tab", "every 12 hours", "5 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Cataflam 50mg", "1 tab", "every 8 hours after meals", "3 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Alphintern", "2 tabs", "every 8 hours before meals", "5 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Hexitol Mouthwash", "15ml", "twice daily after 24h", "7 days")
                )
            ),
            PrescriptionTemplate(
                "روشتة ألم وأندو",
                listOf(
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Hibiotic 1g", "1 tab", "every 12 hours", "7 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Flagyl 500mg", "1 tab", "every 8 hours", "5 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Brufen 600mg", "1 tab", "every 8 hours after meals", "5 days")
                )
            ),
            PrescriptionTemplate(
                "روشتة أطفال",
                listOf(
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Curam Syrup 228mg", "5 ml", "every 12 hours", "5 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Cetal Syrup", "5 ml", "every 8 hours as needed", "3 days")
                )
            ),
            PrescriptionTemplate(
                "روشتة حوامل آمنة",
                listOf(
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Paramol 500mg", "1 tab", "every 8 hours as needed", "3 days"),
                    ProcedureDetails.PrescriptionDetails.DrugEntry("Amoxil 500mg", "1 cap", "every 8 hours", "5 days")
                )
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1-CLICK TEMPLATES & EGYPTIAN DRUGS QUICK ACCESS
        if (!readOnly) {
            Card(
                colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "⚡ روشتات نموذجية سريعة (1-Click Templates)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = LocalAppColors.current.primary
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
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

                    Text(
                        text = "💊 أدوية أسنان شائعة في مصر",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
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
            }
        }

        // STAGE 1: Medication Regimen
        WorkflowAccordionCard(
            stageNumber = 1,
            title = "Medication Regimen",
            badgeText = "${details.drugs.size} Drugs",
            defaultExpanded = true
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Prescribed Medications", style = MaterialTheme.typography.labelLarge)

                if (!readOnly) {
                    Button(
                        onClick = {
                            val newDrug = ProcedureDetails.PrescriptionDetails.DrugEntry("", "", "", "")
                            onDetailsChange(details.copy(drugs = details.drugs + newDrug))
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Drug")
                    }
                }
            }

            if (details.drugs.isEmpty()) {
                Text(
                    text = "No medications added yet. Click 'Add Drug' or choose a quick template above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAppColors.current.textMuted
                )
            }

            details.drugs.forEachIndexed { index, drug ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surface)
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
                            Text("Medication #${index + 1}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (!readOnly) {
                                IconButton(
                                    onClick = {
                                        val updated = details.drugs.toMutableList()
                                        updated.removeAt(index)
                                        onDetailsChange(details.copy(drugs = updated))
                                    }
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = LocalAppColors.current.danger)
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
                            label = { Text("Drug Name & Strength") },
                            modifier = Modifier.fillMaxWidth()
                        )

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
                                label = { Text("Dose") },
                                modifier = Modifier.weight(1f)
                            )

                            OutlinedTextField(
                                value = drug.frequency,
                                onValueChange = { newFreq ->
                                    val updated = details.drugs.toMutableList()
                                    updated[index] = drug.copy(frequency = newFreq)
                                    onDetailsChange(details.copy(drugs = updated))
                                },
                                enabled = !readOnly,
                                label = { Text("Frequency") },
                                modifier = Modifier.weight(1f)
                            )

                            OutlinedTextField(
                                value = drug.duration,
                                onValueChange = { newDur ->
                                    val updated = details.drugs.toMutableList()
                                    updated[index] = drug.copy(duration = newDur)
                                    onDetailsChange(details.copy(drugs = updated))
                                },
                                enabled = !readOnly,
                                label = { Text("Duration") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // STAGE 2: Patient Instructions & Notes
        WorkflowAccordionCard(
            stageNumber = 2,
            title = "Patient Instructions & Notes",
            badgeText = if (details.notes.isNotBlank()) "Notes Added" else "Optional",
            defaultExpanded = false
        ) {
            OutlinedTextField(
                value = details.notes,
                onValueChange = { onDetailsChange(details.copy(notes = it)) },
                enabled = !readOnly,
                label = { Text("Special Patient Instructions & Warnings") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
