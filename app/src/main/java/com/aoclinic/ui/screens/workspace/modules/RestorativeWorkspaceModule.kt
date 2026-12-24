package com.aoclinic.ui.screens.workspace.modules

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.data.db.LabOrderEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.workspace.components.WorkflowAccordionCard
import com.aoclinic.ui.screens.workspace.restorative.materialLabelFor
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RestorativeWorkspaceModule(
    details: ProcedureDetails,
    procedureType: ProcedureType,
    toothNumber: Int,
    patientLabOrders: List<LabOrderEntity>,
    selectedLabOrderId: String?,
    readOnly: Boolean,
    onDetailsChange: (ProcedureDetails) -> Unit,
    onMaterialChange: (String) -> Unit,
    onSelectLabOrder: (String?) -> Unit,
    onCreateLabOrder: () -> Unit = {},
    labOrderCreationEnabled: Boolean = true,
    onUpdateLabCost: (String, Double?) -> Unit = { _, _ -> },
    onResendRemake: (String, Long) -> Unit = { _, _ -> }
) {
    val isAnterior = toothNumber > 0 && toothNumber % 10 <= 3
    val applicableSurfaces = if (isAnterior) listOf("M", "D", "B", "L", "I") else listOf("M", "O", "D", "B", "L")
    val L = LocalStrings.current
    val toothStr = if (toothNumber == 0) L.procedureGroup.general_badge else "Tooth #$toothNumber"

    when (procedureType) {
        ProcedureType.CARIES -> {
            val fillDetails = details as? ProcedureDetails.FillingDetails ?: ProcedureDetails.FillingDetails()
            val displaySurfaces = (applicableSurfaces + fillDetails.surfaces).distinct()

            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Caries Lesion Assessment",
                    badgeText = fillDetails.cariesDepth.label,
                    defaultExpanded = true
                ) {
                    Text(text = "Involved Surfaces ($toothStr)", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        displaySurfaces.forEach { surf ->
                            val selected = fillDetails.surfaces.contains(surf)
                            FilterChip(
                                selected = selected,
                                enabled = !readOnly,
                                onClick = {
                                    val newSurfaces = if (selected) fillDetails.surfaces - surf else fillDetails.surfaces + surf
                                    onDetailsChange(fillDetails.copy(surfaces = newSurfaces))
                                },
                                label = { Text(surf, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = "Caries Depth Triage", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CariesDepth.entries.forEach { depth ->
                            FilterChip(
                                selected = fillDetails.cariesDepth == depth,
                                enabled = !readOnly,
                                onClick = { onDetailsChange(fillDetails.copy(cariesDepth = depth)) },
                                label = { Text(depth.label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }

                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Clinical Observations",
                    badgeText = if (fillDetails.notes.isNotBlank()) "Recorded" else "Optional",
                    defaultExpanded = false
                ) {
                    OutlinedTextField(
                        value = fillDetails.notes,
                        onValueChange = { onDetailsChange(fillDetails.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Diagnostic Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        ProcedureType.EXISTING_RESTO -> {
            val fillDetails = details as? ProcedureDetails.FillingDetails ?: ProcedureDetails.FillingDetails()
            val displaySurfaces = (applicableSurfaces + fillDetails.surfaces).distinct()
            var materialExpanded by remember { mutableStateOf(false) }

            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Existing Restoration Mapping",
                    badgeText = materialLabelFor(fillDetails.material, null, LocalStrings.current.restorative),
                    defaultExpanded = true
                ) {
                    Text(text = "Restoration Surfaces ($toothStr)", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        displaySurfaces.forEach { surf ->
                            val selected = fillDetails.surfaces.contains(surf)
                            FilterChip(
                                selected = selected,
                                enabled = !readOnly,
                                onClick = {
                                    val newSurfaces = if (selected) fillDetails.surfaces - surf else fillDetails.surfaces + surf
                                    onDetailsChange(fillDetails.copy(surfaces = newSurfaces))
                                },
                                label = { Text(surf, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    ExposedDropdownMenuBox(
                        expanded = materialExpanded && !readOnly,
                        onExpandedChange = { if (!readOnly) materialExpanded = !materialExpanded }
                    ) {
                        OutlinedTextField(
                            value = materialLabelFor(fillDetails.material, null, LocalStrings.current.restorative),
                            onValueChange = {},
                            readOnly = true,
                            enabled = !readOnly,
                            label = { Text("Existing Material") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = materialExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )

                        ExposedDropdownMenu(
                            expanded = materialExpanded && !readOnly,
                            onDismissRequest = { materialExpanded = false }
                        ) {
                            FillingMaterial.entries.forEach { mat ->
                                DropdownMenuItem(
                                    text = { Text(mat.label) },
                                    onClick = {
                                        onMaterialChange(mat.name)
                                        materialExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = fillDetails.shade,
                        onValueChange = { onDetailsChange(fillDetails.copy(shade = it)) },
                        enabled = !readOnly,
                        label = { Text("Shade (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Notes",
                    badgeText = "Optional",
                    defaultExpanded = false
                ) {
                    OutlinedTextField(
                        value = fillDetails.notes,
                        onValueChange = { onDetailsChange(fillDetails.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Condition Notes") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY, ProcedureType.ENDOCROWN -> {
            val restoDetails = details as? ProcedureDetails.RestorativeIndirectDetails ?: ProcedureDetails.RestorativeIndirectDetails()
            var materialExpanded by remember { mutableStateOf(false) }

            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Indirect Restoration Scope",
                    badgeText = procedureType.name,
                    defaultExpanded = true
                ) {
                    Text(text = "Indirect restoration for ${procedureType.name} on $toothStr. Ensure lab order is linked.", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                }

                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Material & Shade",
                    badgeText = restoDetails.material.label,
                    defaultExpanded = true
                ) {
                    ExposedDropdownMenuBox(
                        expanded = materialExpanded && !readOnly,
                        onExpandedChange = { if (!readOnly) materialExpanded = !materialExpanded }
                    ) {
                        OutlinedTextField(
                            value = restoDetails.material.label,
                            onValueChange = {},
                            readOnly = true,
                            enabled = !readOnly,
                            label = { Text("Material (e.g. Zirconia, E.max)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = materialExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )

                        ExposedDropdownMenu(
                            expanded = materialExpanded && !readOnly,
                            onDismissRequest = { materialExpanded = false }
                        ) {
                            ProsthoMaterial.entries.forEach { mat ->
                                DropdownMenuItem(
                                    text = { Text(mat.label) },
                                    onClick = {
                                        val updated = restoDetails.copy(material = mat)
                                        onDetailsChange(updated)
                                        materialExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = restoDetails.shade,
                        onValueChange = { onDetailsChange(restoDetails.copy(shade = it)) },
                        enabled = !readOnly,
                        label = { Text("Shade") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                WorkflowAccordionCard(
                    stageNumber = 3,
                    title = "Laboratory Linkage & Lab Order",
                    badgeText = if (selectedLabOrderId != null) "Linked" else "Required",
                    defaultExpanded = true
                ) {
                    val selectedOrder = patientLabOrders.find { it.id == selectedLabOrderId }

                    if (selectedOrder != null) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Lab Order: ${selectedOrder.workType}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Surface(
                                        color = when (selectedOrder.status) {
                                            "ACCEPTED" -> LocalAppColors.current.primary.copy(alpha = 0.08f)
                                            "RECEIVED" -> LocalAppColors.current.surfaceAlt
                                            else -> LocalAppColors.current.danger.copy(alpha = 0.08f)
                                        },
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = selectedOrder.status,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                HorizontalDivider()

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Lab Name: ${selectedOrder.labName}", style = MaterialTheme.typography.bodyMedium)
                                    Text("Due: ${formatRestoLabDate(selectedOrder.expectedDate)}", style = MaterialTheme.typography.bodyMedium)
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Material: ${restoDetails.material.label}", style = MaterialTheme.typography.bodyMedium)
                                    Text("Shade: ${restoDetails.shade.ifBlank { "Not Specified" }}", style = MaterialTheme.typography.bodyMedium)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    var costInput by remember(selectedOrder.id, selectedOrder.cost) {
                                        mutableStateOf(
                                            when {
                                                selectedOrder.cost == null -> ""
                                                selectedOrder.cost == 0.0 -> "0"
                                                else -> selectedOrder.cost.toString()
                                            }
                                        )
                                    }
                                    OutlinedTextField(
                                        value = costInput,
                                        onValueChange = {
                                            costInput = it
                                            val parsed = if (it.isBlank()) null else it.toDoubleOrNull()
                                            onUpdateLabCost(selectedOrder.id, parsed)
                                        },
                                        enabled = !readOnly,
                                        label = { Text("Actual Cost") },
                                        modifier = Modifier.width(140.dp),
                                        singleLine = true
                                    )

                                    if (!readOnly) {
                                        TextButton(onClick = { onResendRemake(selectedOrder.id, selectedOrder.version) }) {
                                            Text("Request Remake (#${selectedOrder.remakeCount + 1})")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "No lab order linked to this procedure yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalAppColors.current.textMuted
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onCreateLabOrder,
                            enabled = !readOnly && labOrderCreationEnabled,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Add, null)
                            Spacer(Modifier.width(4.dp))
                            Text("Create Lab Order")
                        }

                        if (patientLabOrders.isNotEmpty()) {
                            var labExpanded by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { labExpanded = true },
                                    enabled = !readOnly,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Link Existing")
                                }
                                DropdownMenu(
                                    expanded = labExpanded,
                                    onDismissRequest = { labExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("None (Unlink)") },
                                        onClick = {
                                            onSelectLabOrder(null)
                                            labExpanded = false
                                        }
                                    )
                                    patientLabOrders.forEach { order ->
                                        DropdownMenuItem(
                                            text = { Text("${order.workType} — ${order.labName} (${order.status})") },
                                            onClick = {
                                                onSelectLabOrder(order.id)
                                                labExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = restoDetails.notes,
                        onValueChange = { onDetailsChange(restoDetails.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Indirect Prep Notes") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        else -> {
            // Default FILLING direct restorative workflow
            val fillDetails = details as? ProcedureDetails.FillingDetails ?: ProcedureDetails.FillingDetails()
            val displaySurfaces = (applicableSurfaces + fillDetails.surfaces).distinct()
            var materialExpanded by remember { mutableStateOf(false) }

            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // STAGE 1: Site & Surface Assessment
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Site & Surface Assessment",
                    badgeText = "${fillDetails.surfaces.size} Surfaces",
                    defaultExpanded = true
                ) {
                    Text(text = "Involved Surfaces ($toothStr)", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        displaySurfaces.forEach { surf ->
                            val selected = fillDetails.surfaces.contains(surf)
                            FilterChip(
                                selected = selected,
                                enabled = !readOnly,
                                onClick = {
                                    val newSurfaces = if (selected) fillDetails.surfaces - surf else fillDetails.surfaces + surf
                                    onDetailsChange(fillDetails.copy(surfaces = newSurfaces))
                                },
                                label = { Text(surf, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = "Caries Depth Triage", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CariesDepth.entries.forEach { depth ->
                            FilterChip(
                                selected = fillDetails.cariesDepth == depth,
                                enabled = !readOnly,
                                onClick = { onDetailsChange(fillDetails.copy(cariesDepth = depth)) },
                                label = { Text(depth.label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }

                // STAGE 2: Substrate Protection & DME
                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Substrate Protection & DME",
                    badgeText = if (fillDetails.dme) "DME Active" else "Standard",
                    defaultExpanded = false
                ) {
                    OutlinedTextField(
                        value = fillDetails.baseUsed,
                        onValueChange = { onDetailsChange(fillDetails.copy(baseUsed = it)) },
                        enabled = !readOnly,
                        label = { Text("Base / Cavity Liner Used") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Deep Margin Elevation (DME)")
                        Switch(
                            checked = fillDetails.dme,
                            enabled = !readOnly,
                            onCheckedChange = { onDetailsChange(fillDetails.copy(dme = it)) }
                        )
                    }
                }

                // STAGE 3: Restoration Material & Aesthetics
                WorkflowAccordionCard(
                    stageNumber = 3,
                    title = "Restoration Material & Aesthetics",
                    badgeText = materialLabelFor(fillDetails.material, null, LocalStrings.current.restorative),
                    defaultExpanded = true
                ) {
                    ExposedDropdownMenuBox(
                        expanded = materialExpanded && !readOnly,
                        onExpandedChange = { if (!readOnly) materialExpanded = !materialExpanded }
                    ) {
                        OutlinedTextField(
                            value = materialLabelFor(fillDetails.material, null, LocalStrings.current.restorative),
                            onValueChange = {},
                            readOnly = true,
                            enabled = !readOnly,
                            label = { Text("Restorative Material") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = materialExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )

                        ExposedDropdownMenu(
                            expanded = materialExpanded && !readOnly,
                            onDismissRequest = { materialExpanded = false }
                        ) {
                            FillingMaterial.entries.forEach { mat ->
                                DropdownMenuItem(
                                    text = { Text(mat.label) },
                                    onClick = {
                                        onMaterialChange(mat.name)
                                        materialExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = fillDetails.shade,
                        onValueChange = { onDetailsChange(fillDetails.copy(shade = it)) },
                        enabled = !readOnly,
                        label = { Text("Shade") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // STAGE 4: Clinical Observations & Notes
                WorkflowAccordionCard(
                    stageNumber = 4,
                    title = "Clinical Observations & Notes",
                    badgeText = if (fillDetails.notes.isNotBlank()) "Recorded" else "Optional",
                    defaultExpanded = false
                ) {
                    OutlinedTextField(
                        value = fillDetails.notes,
                        onValueChange = { onDetailsChange(fillDetails.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Clinical Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

private fun formatRestoLabDate(timestamp: Long): String {
    if (timestamp <= 0L) return "Not Set"
    return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(timestamp))
}
