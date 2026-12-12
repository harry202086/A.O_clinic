package com.aoclinic.ui.screens.workspace.modules

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.ui.screens.workspace.components.WorkflowAccordionCard
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun PeriodontalWorkspaceModule(
    details: ProcedureDetails,
    procedureType: ProcedureType,
    readOnly: Boolean,
    onDetailsChange: (ProcedureDetails) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (details) {
            is ProcedureDetails.PeriodontalDetails -> {
                val sitesList = listOf("MB", "B", "DB", "ML", "L", "DL")
                var selectedSite by remember { mutableStateOf("MB") }

                // STAGE 1: Exam Scope & Overview
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Periodontal Exam Scope",
                    badgeText = details.examScope,
                    defaultExpanded = true
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = details.examScope == "FULL_MOUTH",
                            enabled = !readOnly,
                            onClick = { onDetailsChange(details.copy(examScope = "FULL_MOUTH")) },
                            label = { Text("Full Mouth") }
                        )
                        FilterChip(
                            selected = details.examScope == "PARTIAL_AREA",
                            enabled = !readOnly,
                            onClick = { onDetailsChange(details.copy(examScope = "PARTIAL_AREA")) },
                            label = { Text("Partial Area") }
                        )
                    }
                }

                // STAGE 2: 6-Site Periodontal Charting
                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "6-Site Periodontal Charting",
                    badgeText = "${details.teethData.size} Teeth Charted",
                    defaultExpanded = true
                ) {
                    Text("Select Site Identity:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        sitesList.forEach { siteKey ->
                            FilterChip(
                                selected = selectedSite == siteKey,
                                onClick = { selectedSite = siteKey },
                                label = { Text(siteKey, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    val currentToothKey = "TOOTH_CURRENT"
                    val toothData = details.teethData[currentToothKey] ?: ProcedureDetails.PerioToothData()
                    val siteData = toothData.sites[selectedSite] ?: ProcedureDetails.PerioSiteData(site = selectedSite)
                    val cal = siteData.probingDepth + siteData.gingivalMargin

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Site Measurements for $selectedSite", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = if (siteData.probingDepth == 0) "" else siteData.probingDepth.toString(),
                                    onValueChange = { input ->
                                        val pd = input.toIntOrNull() ?: 0
                                        val newSites = toothData.sites.toMutableMap()
                                        newSites[selectedSite] = siteData.copy(probingDepth = pd)
                                        val newTeeth = details.teethData.toMutableMap()
                                        newTeeth[currentToothKey] = toothData.copy(sites = newSites)
                                        onDetailsChange(details.copy(teethData = newTeeth))
                                    },
                                    enabled = !readOnly,
                                    label = { Text("Probing Depth (mm)") },
                                    modifier = Modifier.weight(1f)
                                )

                                OutlinedTextField(
                                    value = if (siteData.gingivalMargin == 0) "" else siteData.gingivalMargin.toString(),
                                    onValueChange = { input ->
                                        val gm = input.toIntOrNull() ?: 0
                                        val newSites = toothData.sites.toMutableMap()
                                        newSites[selectedSite] = siteData.copy(gingivalMargin = gm)
                                        val newTeeth = details.teethData.toMutableMap()
                                        newTeeth[currentToothKey] = toothData.copy(sites = newSites)
                                        onDetailsChange(details.copy(teethData = newTeeth))
                                    },
                                    enabled = !readOnly,
                                    label = { Text("Recession (mm)") },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Clinical Attachment Loss (CAL): $cal mm", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.primary)
                            }

                            HorizontalDivider()

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = siteData.bleedingOnProbing,
                                        enabled = !readOnly,
                                        onCheckedChange = { bopVal ->
                                            val newSites = toothData.sites.toMutableMap()
                                            newSites[selectedSite] = siteData.copy(bleedingOnProbing = bopVal)
                                            val newTeeth = details.teethData.toMutableMap()
                                            newTeeth[currentToothKey] = toothData.copy(sites = newSites)
                                            onDetailsChange(details.copy(teethData = newTeeth))
                                        }
                                    )
                                    Text("BOP", fontSize = 12.sp)
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = siteData.plaque,
                                        enabled = !readOnly,
                                        onCheckedChange = { pVal ->
                                            val newSites = toothData.sites.toMutableMap()
                                            newSites[selectedSite] = siteData.copy(plaque = pVal)
                                            val newTeeth = details.teethData.toMutableMap()
                                            newTeeth[currentToothKey] = toothData.copy(sites = newSites)
                                            onDetailsChange(details.copy(teethData = newTeeth))
                                        }
                                    )
                                    Text("Plaque", fontSize = 12.sp)
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = siteData.calculus,
                                        enabled = !readOnly,
                                        onCheckedChange = { cVal ->
                                            val newSites = toothData.sites.toMutableMap()
                                            newSites[selectedSite] = siteData.copy(calculus = cVal)
                                            val newTeeth = details.teethData.toMutableMap()
                                            newTeeth[currentToothKey] = toothData.copy(sites = newSites)
                                            onDetailsChange(details.copy(teethData = newTeeth))
                                        }
                                    )
                                    Text("Calculus", fontSize = 12.sp)
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = siteData.suppuration,
                                        enabled = !readOnly,
                                        onCheckedChange = { sVal ->
                                            val newSites = toothData.sites.toMutableMap()
                                            newSites[selectedSite] = siteData.copy(suppuration = sVal)
                                            val newTeeth = details.teethData.toMutableMap()
                                            newTeeth[currentToothKey] = toothData.copy(sites = newSites)
                                            onDetailsChange(details.copy(teethData = newTeeth))
                                        }
                                    )
                                    Text("Pus", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = if (toothData.mobility == 0) "" else toothData.mobility.toString(),
                            onValueChange = { input ->
                                val mob = input.toIntOrNull() ?: 0
                                val newTeeth = details.teethData.toMutableMap()
                                newTeeth[currentToothKey] = toothData.copy(mobility = mob)
                                onDetailsChange(details.copy(teethData = newTeeth))
                            },
                            enabled = !readOnly,
                            label = { Text("Mobility (Grade 0-3)") },
                            modifier = Modifier.weight(1f)
                        )

                        OutlinedTextField(
                            value = if (toothData.furcation == 0) "" else toothData.furcation.toString(),
                            onValueChange = { input ->
                                val furc = input.toIntOrNull() ?: 0
                                val newTeeth = details.teethData.toMutableMap()
                                newTeeth[currentToothKey] = toothData.copy(furcation = furc)
                                onDetailsChange(details.copy(teethData = newTeeth))
                            },
                            enabled = !readOnly,
                            label = { Text("Furcation (Grade 0-3)") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // STAGE 3: Notes
                WorkflowAccordionCard(
                    stageNumber = 3,
                    title = "Periodontal Evaluation Notes",
                    badgeText = if (details.notes.isNotBlank()) "Notes Recorded" else "Optional",
                    defaultExpanded = false
                ) {
                    OutlinedTextField(
                        value = details.notes,
                        onValueChange = { onDetailsChange(details.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Clinical Examination Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.ScalingDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Scaling & Prophylaxis",
                    badgeText = procedureType.name,
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.notes,
                        onValueChange = { onDetailsChange(details.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Scaling & Plaque/Calculus Removal Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.DeepScalingDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Deep Scaling & Root Planing",
                    badgeText = procedureType.name,
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.anesthesiaUsed,
                        onValueChange = { onDetailsChange(details.copy(anesthesiaUsed = it)) },
                        enabled = !readOnly,
                        label = { Text("Anesthesia Information") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.findings,
                        onValueChange = { onDetailsChange(details.copy(findings = it)) },
                        enabled = !readOnly,
                        label = { Text("Subgingival Scaling Findings") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.notes,
                        onValueChange = { onDetailsChange(details.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Root Planing & Debridement Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.GingivectomyDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Gingivectomy Procedure Details",
                    badgeText = procedureType.name,
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.indication,
                        onValueChange = { onDetailsChange(details.copy(indication = it)) },
                        enabled = !readOnly,
                        label = { Text("Indication (e.g. Hyperplasia, Crown Lengthening)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.technique,
                        onValueChange = { onDetailsChange(details.copy(technique = it)) },
                        enabled = !readOnly,
                        label = { Text("Excision Technique (e.g. Scalpel, Electrosurgery)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.anesthesia,
                        onValueChange = { onDetailsChange(details.copy(anesthesia = it)) },
                        enabled = !readOnly,
                        label = { Text("Anesthesia Administered") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.notes,
                        onValueChange = { onDetailsChange(details.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Gingivectomy Operation Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.GumGraftDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Gum Graft Procedure Details",
                    badgeText = procedureType.name,
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.recipientSite,
                        onValueChange = { onDetailsChange(details.copy(recipientSite = it)) },
                        enabled = !readOnly,
                        label = { Text("Recipient Site / Recession Defect") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.graftType,
                        onValueChange = { onDetailsChange(details.copy(graftType = it)) },
                        enabled = !readOnly,
                        label = { Text("Graft Type (e.g. Free Gingival, Connective Tissue)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.donorSite,
                        onValueChange = { onDetailsChange(details.copy(donorSite = it)) },
                        enabled = !readOnly,
                        label = { Text("Donor Site") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.notes,
                        onValueChange = { onDetailsChange(details.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Gum Graft Operation Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            else -> {}
        }
    }
}
