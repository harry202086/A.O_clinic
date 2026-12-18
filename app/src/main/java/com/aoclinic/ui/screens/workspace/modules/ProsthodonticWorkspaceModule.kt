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
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.ProsthoMaterial
import com.aoclinic.domain.UnitRole
import com.aoclinic.ui.screens.workspace.components.WorkflowAccordionCard
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProsthodonticWorkspaceModule(
    details: ProcedureDetails,
    procedureType: ProcedureType = ProcedureType.CROWN,
    patientLabOrders: List<LabOrderEntity>,
    selectedLabOrderId: String?,
    readOnly: Boolean,
    onDetailsChange: (ProcedureDetails) -> Unit,
    onSelectLabOrder: (String?) -> Unit,
    onCreateLabOrder: () -> Unit = {},
    labOrderCreationEnabled: Boolean = true,
    onUpdateLabCost: (String, Double?) -> Unit = { _, _ -> },
    onResendRemake: (String, Long) -> Unit = { _, _ -> }
) {
    var materialExpanded by remember { mutableStateOf(false) }

    val prosthDetails = details as? ProcedureDetails.ProsthodonticDetails ?: ProcedureDetails.ProsthodonticDetails()
    val rpdDetails = details as? ProcedureDetails.RpdDetails

    val isLabRequired = procedureType in setOf(
        ProcedureType.CROWN,
        ProcedureType.BRIDGE,
        ProcedureType.VENEER,
        ProcedureType.COMPLETE_DENTURE,
        ProcedureType.RPD
    )
    val isLabOptional = procedureType in setOf(
        ProcedureType.SPLINTING,
        ProcedureType.BITE_RAISING,
        ProcedureType.NIGHT_GUARD
    )
    val isLabApplicable = isLabRequired || isLabOptional

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (procedureType) {
            ProcedureType.RPD -> {
                // RPD / PARTIAL DENTURE (Acrylic / Flexible)
                val currentRpd = rpdDetails ?: ProcedureDetails.RpdDetails()
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Removable Partial Denture Scope & Material",
                    badgeText = currentRpd.frameworkMaterial,
                    defaultExpanded = true
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Partial Denture Type (Acrylic / Flexible / CrCo)", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("Acrylic", "Flexible", "CrCo").forEach { matOpt ->
                                FilterChip(
                                    selected = currentRpd.frameworkMaterial.equals(matOpt, true),
                                    enabled = !readOnly,
                                    onClick = { onDetailsChange(currentRpd.copy(frameworkMaterial = matOpt)) },
                                    label = { Text(matOpt) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = currentRpd.kennedyClass,
                            onValueChange = { onDetailsChange(currentRpd.copy(kennedyClass = it)) },
                            enabled = !readOnly,
                            label = { Text("Kennedy Classification (e.g. Class I, Class II)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = currentRpd.design,
                            onValueChange = { onDetailsChange(currentRpd.copy(design = it)) },
                            enabled = !readOnly,
                            label = { Text("Framework Design Description") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Teeth & Shade Specification",
                    badgeText = currentRpd.teethShade.ifBlank { "Shade Not Set" },
                    defaultExpanded = true
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = currentRpd.teethShade,
                            onValueChange = { onDetailsChange(currentRpd.copy(teethShade = it)) },
                            enabled = !readOnly,
                            label = { Text("Teeth Shade (e.g. A2)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = currentRpd.notes,
                            onValueChange = { onDetailsChange(currentRpd.copy(notes = it)) },
                            enabled = !readOnly,
                            label = { Text("RPD Clinical & Lab Notes") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                LabCaseSection(
                    stageNumber = 3,
                    materialLabel = currentRpd.frameworkMaterial,
                    shadeLabel = currentRpd.teethShade,
                    patientLabOrders = patientLabOrders,
                    selectedLabOrderId = selectedLabOrderId,
                    readOnly = readOnly,
                    labOrderCreationEnabled = labOrderCreationEnabled,
                    isLabRequired = isLabRequired,
                    onSelectLabOrder = onSelectLabOrder,
                    onCreateLabOrder = onCreateLabOrder,
                    onUpdateLabCost = onUpdateLabCost,
                    onResendRemake = onResendRemake
                )

                WorkflowAccordionCard(
                    stageNumber = 4,
                    title = "Review & Completion",
                    badgeText = "Ready",
                    defaultExpanded = false
                ) {
                    Text("Verify partial design, shade, and lab linkage before completing RPD procedure.", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                }
            }

            ProcedureType.COMPLETE_DENTURE -> {
                // COMPLETE DENTURE: Arch-level workflow (UPPER, LOWER, BOTH)
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Arch Scope & Selection",
                    badgeText = if (prosthDetails.arch.isBlank()) "Legacy (Unclassified)" else prosthDetails.arch,
                    defaultExpanded = true
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (prosthDetails.arch.isBlank()) {
                            Text(
                                text = "Historical Record: Arch unclassified. Please select Upper, Lower, or Both.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalAppColors.current.danger
                            )
                        }
                        Text("Select Denture Arch Scope", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("UPPER", "LOWER", "BOTH").forEach { archOpt ->
                                FilterChip(
                                    selected = prosthDetails.arch == archOpt,
                                    enabled = !readOnly,
                                    onClick = { onDetailsChange(prosthDetails.copy(arch = archOpt)) },
                                    label = { Text(archOpt) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = prosthDetails.notes,
                            onValueChange = { onDetailsChange(prosthDetails.copy(notes = it)) },
                            enabled = !readOnly,
                            label = { Text("Complete Denture Clinical Notes / Milestones") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Material & Aesthetics",
                    badgeText = prosthDetails.material.label,
                    defaultExpanded = true
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExposedDropdownMenuBox(
                            expanded = materialExpanded && !readOnly,
                            onExpandedChange = { if (!readOnly) materialExpanded = !materialExpanded }
                        ) {
                            OutlinedTextField(
                                value = prosthDetails.material.label,
                                onValueChange = {},
                                readOnly = true,
                                enabled = !readOnly,
                                label = { Text("Denture Teeth / Base Material") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = materialExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = materialExpanded && !readOnly,
                                onDismissRequest = { materialExpanded = false }
                            ) {
                                ProsthoMaterial.entries.forEach { mat ->
                                    DropdownMenuItem(
                                        text = { Text(mat.label) },
                                        onClick = { onDetailsChange(prosthDetails.copy(material = mat)); materialExpanded = false }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = prosthDetails.shade,
                            onValueChange = { onDetailsChange(prosthDetails.copy(shade = it)) },
                            enabled = !readOnly,
                            label = { Text("Teeth Shade (e.g. A2, Vita)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (isLabApplicable) {
                    LabCaseSection(
                        stageNumber = 3,
                        materialLabel = prosthDetails.material.label,
                        shadeLabel = prosthDetails.shade,
                        patientLabOrders = patientLabOrders,
                        selectedLabOrderId = selectedLabOrderId,
                        readOnly = readOnly,
                        labOrderCreationEnabled = labOrderCreationEnabled,
                        isLabRequired = isLabRequired,
                        onSelectLabOrder = onSelectLabOrder,
                        onCreateLabOrder = onCreateLabOrder,
                        onUpdateLabCost = onUpdateLabCost,
                        onResendRemake = onResendRemake
                    )
                }

                WorkflowAccordionCard(
                    stageNumber = if (isLabApplicable) 4 else 3,
                    title = "Review & Completion",
                    badgeText = "Ready",
                    defaultExpanded = false
                ) {
                    Text("Verify arch scope, impressions, bite registration, shade, and lab linkage before completing arch procedure.", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                }
            }

            ProcedureType.NIGHT_GUARD -> {
                // NIGHT GUARD: Appliance-level workflow
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Appliance Scope & Arch",
                    badgeText = prosthDetails.arch,
                    defaultExpanded = true
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Night Guard Arch", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("UPPER", "LOWER").forEach { archOpt ->
                                FilterChip(
                                    selected = prosthDetails.arch == archOpt,
                                    enabled = !readOnly,
                                    onClick = { onDetailsChange(prosthDetails.copy(arch = archOpt)) },
                                    label = { Text(archOpt) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = prosthDetails.notes,
                            onValueChange = { onDetailsChange(prosthDetails.copy(notes = it)) },
                            enabled = !readOnly,
                            label = { Text("Appliance & Occlusal Scheme Notes") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Material & Design",
                    badgeText = prosthDetails.material.label,
                    defaultExpanded = true
                ) {
                    ExposedDropdownMenuBox(
                        expanded = materialExpanded && !readOnly,
                        onExpandedChange = { if (!readOnly) materialExpanded = !materialExpanded }
                    ) {
                        OutlinedTextField(
                            value = prosthDetails.material.label,
                            onValueChange = {},
                            readOnly = true,
                            enabled = !readOnly,
                            label = { Text("Appliance Material (e.g. Hard Acrylic, Soft)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = materialExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = materialExpanded && !readOnly,
                            onDismissRequest = { materialExpanded = false }
                        ) {
                            ProsthoMaterial.entries.forEach { mat ->
                                DropdownMenuItem(
                                    text = { Text(mat.label) },
                                    onClick = { onDetailsChange(prosthDetails.copy(material = mat)); materialExpanded = false }
                                )
                            }
                        }
                    }
                }

                LabCaseSection(
                    stageNumber = 3,
                    materialLabel = prosthDetails.material.label,
                    shadeLabel = prosthDetails.shade,
                    patientLabOrders = patientLabOrders,
                    selectedLabOrderId = selectedLabOrderId,
                    readOnly = readOnly,
                    labOrderCreationEnabled = labOrderCreationEnabled,
                    isLabRequired = isLabRequired,
                    onSelectLabOrder = onSelectLabOrder,
                    onCreateLabOrder = onCreateLabOrder,
                    onUpdateLabCost = onUpdateLabCost,
                    onResendRemake = onResendRemake
                )

                WorkflowAccordionCard(
                    stageNumber = 4,
                    title = "Review & Delivery",
                    badgeText = "Ready",
                    defaultExpanded = false
                ) {
                    Text("Verify fit, occlusion, and delivery.", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                }
            }

            ProcedureType.SPLINTING, ProcedureType.BITE_RAISING -> {
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "${procedureType.name.replace('_', ' ')} Scope & Units",
                    badgeText = "${prosthDetails.units.size} Units",
                    defaultExpanded = true
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Involved Units / Segment Span", style = MaterialTheme.typography.labelMedium)
                        if (prosthDetails.units.isNotEmpty()) {
                            Text("Units: ${prosthDetails.units.joinToString(", ") { "#${it.toothNumber}" }}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        } else {
                            Text("Single or segment span procedure", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                        }
                        OutlinedTextField(
                            value = prosthDetails.notes,
                            onValueChange = { onDetailsChange(prosthDetails.copy(notes = it)) },
                            enabled = !readOnly,
                            label = { Text("Clinical Notes & Stabilization Details") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                LabCaseSection(
                    stageNumber = 2,
                    materialLabel = prosthDetails.material.label,
                    shadeLabel = prosthDetails.shade,
                    patientLabOrders = patientLabOrders,
                    selectedLabOrderId = selectedLabOrderId,
                    readOnly = readOnly,
                    labOrderCreationEnabled = labOrderCreationEnabled,
                    isLabRequired = isLabRequired,
                    onSelectLabOrder = onSelectLabOrder,
                    onCreateLabOrder = onCreateLabOrder,
                    onUpdateLabCost = onUpdateLabCost,
                    onResendRemake = onResendRemake
                )

                WorkflowAccordionCard(
                    stageNumber = 3,
                    title = "Review & Completion",
                    badgeText = "Ready",
                    defaultExpanded = false
                ) {
                    Text("Review clinical outcome and complete procedure.", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                }
            }

            ProcedureType.RECEMENTATION, ProcedureType.EXISTING_PROSTHO -> {
                // MAINTENANCE & DIAGNOSTIC: NOT_APPLICABLE for LabOrder
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "${procedureType.name.replace('_', ' ')} Documentation",
                    badgeText = "${prosthDetails.units.size} Units",
                    defaultExpanded = true
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Affected Unit / Site", style = MaterialTheme.typography.labelMedium)
                        if (prosthDetails.units.isNotEmpty()) {
                            Text("Units: ${prosthDetails.units.joinToString(", ") { "#${it.toothNumber}" }}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }
                        OutlinedTextField(
                            value = prosthDetails.notes,
                            onValueChange = { onDetailsChange(prosthDetails.copy(notes = it)) },
                            enabled = !readOnly,
                            label = { Text("Clinical Assessment & Notes (No Lab Required)") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Review & Completion",
                    badgeText = "No Lab",
                    defaultExpanded = false
                ) {
                    Text("Maintenance or diagnostic record. No laboratory order required or permitted.", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                }
            }

            else -> {
                // CROWN, BRIDGE, VENEER: Standard 6-stage Fixed Prosthodontic Workflow
                val isBridge = procedureType == ProcedureType.BRIDGE
                val isVeneer = procedureType == ProcedureType.VENEER

                WorkflowAccordionCard(stageNumber = 1, title = "Case / Clinical Scope", badgeText = "${prosthDetails.units.size} Units", defaultExpanded = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${procedureType.name} Fixed Prosthetic Case", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Configuring span, unit roles, preparation, impression, and lab linkage.", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                    }
                }

                if (prosthDetails.units.isNotEmpty() && !isVeneer) {
                    val L = LocalStrings.current
                    WorkflowAccordionCard(stageNumber = 2, title = "Unit Mapping & Roles", badgeText = "${prosthDetails.units.size} Units", defaultExpanded = false) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            prosthDetails.units.forEachIndexed { index, unit ->
                                val unitToothStr = if (unit.toothNumber == 0) L.procedureGroup.general_badge else "Tooth #${unit.toothNumber}"
                                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surface)) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(unitToothStr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text("Role: ${unit.role.label}", style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.primary)
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            UnitRole.entries.forEach { role ->
                                                FilterChip(
                                                    selected = unit.role == role,
                                                    enabled = !readOnly,
                                                    onClick = {
                                                        val updated = prosthDetails.units.toMutableList()
                                                        updated[index] = unit.copy(role = role)
                                                        onDetailsChange(prosthDetails.copy(units = updated))
                                                    },
                                                    label = { Text(role.label) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                WorkflowAccordionCard(stageNumber = if (isVeneer || prosthDetails.units.isEmpty()) 2 else 3, title = "Preparation & Impression", badgeText = if (prosthDetails.units.all { it.isPrepared }) "Prepped" else "In Progress", defaultExpanded = false) {
                    val L = LocalStrings.current
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        prosthDetails.units.forEachIndexed { index, unit ->
                            val unitToothStr = if (unit.toothNumber == 0) L.procedureGroup.general_badge else "Tooth #${unit.toothNumber}"
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(unitToothStr)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = unit.isPrepared,
                                        enabled = !readOnly,
                                        onClick = {
                                            val updated = prosthDetails.units.toMutableList()
                                            updated[index] = unit.copy(isPrepared = !unit.isPrepared)
                                            onDetailsChange(prosthDetails.copy(units = updated))
                                        },
                                        label = { Text("Prepped") }
                                    )
                                    FilterChip(
                                        selected = unit.impressionTaken,
                                        enabled = !readOnly,
                                        onClick = {
                                            val updated = prosthDetails.units.toMutableList()
                                            updated[index] = unit.copy(impressionTaken = !unit.impressionTaken)
                                            onDetailsChange(prosthDetails.copy(units = updated))
                                        },
                                        label = { Text("Impression") }
                                    )
                                }
                            }
                        }
                    }
                }

                WorkflowAccordionCard(stageNumber = if (isVeneer || prosthDetails.units.isEmpty()) 3 else 4, title = "Material & Aesthetics", badgeText = prosthDetails.material.label, defaultExpanded = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExposedDropdownMenuBox(
                            expanded = materialExpanded && !readOnly,
                            onExpandedChange = { if (!readOnly) materialExpanded = !materialExpanded }
                        ) {
                            OutlinedTextField(
                                value = prosthDetails.material.label,
                                onValueChange = {},
                                readOnly = true,
                                enabled = !readOnly,
                                label = { Text("Prosthetic Material") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = materialExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = materialExpanded && !readOnly,
                                onDismissRequest = { materialExpanded = false }
                            ) {
                                ProsthoMaterial.entries.forEach { mat ->
                                    DropdownMenuItem(
                                        text = { Text(mat.label) },
                                        onClick = { onDetailsChange(prosthDetails.copy(material = mat)); materialExpanded = false }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = prosthDetails.shade,
                            onValueChange = { onDetailsChange(prosthDetails.copy(shade = it)) },
                            enabled = !readOnly,
                            label = { Text("Shade (e.g. A2)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (isBridge) {
                            OutlinedTextField(
                                value = prosthDetails.ponticDesign,
                                onValueChange = { onDetailsChange(prosthDetails.copy(ponticDesign = it)) },
                                enabled = !readOnly,
                                label = { Text("Pontic Design (e.g. Modified Ridge Lap)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                LabCaseSection(
                    stageNumber = if (isVeneer || prosthDetails.units.isEmpty()) 4 else 5,
                    materialLabel = prosthDetails.material.label,
                    shadeLabel = prosthDetails.shade,
                    patientLabOrders = patientLabOrders,
                    selectedLabOrderId = selectedLabOrderId,
                    readOnly = readOnly,
                    labOrderCreationEnabled = labOrderCreationEnabled,
                    isLabRequired = isLabRequired,
                    onSelectLabOrder = onSelectLabOrder,
                    onCreateLabOrder = onCreateLabOrder,
                    onUpdateLabCost = onUpdateLabCost,
                    onResendRemake = onResendRemake
                )

                WorkflowAccordionCard(
                    stageNumber = if (isVeneer || prosthDetails.units.isEmpty()) 5 else 6,
                    title = "Review & Completion",
                    badgeText = "Clinical Notes",
                    defaultExpanded = false
                ) {
                    OutlinedTextField(
                        value = prosthDetails.notes,
                        onValueChange = { onDetailsChange(prosthDetails.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Prosthodontic Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun LabCaseSection(
    stageNumber: Int,
    materialLabel: String,
    shadeLabel: String,
    patientLabOrders: List<LabOrderEntity>,
    selectedLabOrderId: String?,
    readOnly: Boolean,
    labOrderCreationEnabled: Boolean,
    isLabRequired: Boolean,
    onSelectLabOrder: (String?) -> Unit,
    onCreateLabOrder: () -> Unit,
    onUpdateLabCost: (String, Double?) -> Unit,
    onResendRemake: (String, Long) -> Unit
) {
    WorkflowAccordionCard(
        stageNumber = stageNumber,
        title = "Laboratory Decision & Lab Case",
        badgeText = if (selectedLabOrderId != null) "Linked" else if (isLabRequired) "Required (Mandatory)" else "Optional",
        defaultExpanded = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val selectedOrder = patientLabOrders.find { it.id == selectedLabOrderId }

            if (selectedOrder != null) {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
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
                            Text("Due: ${formatLabDate(selectedOrder.expectedDate)}", style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Material: $materialLabel", style = MaterialTheme.typography.bodyMedium)
                            Text("Shade: ${shadeLabel.ifBlank { "Not Specified" }}", style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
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
                                label = { Text("Actual Lab Cost") },
                                modifier = Modifier.width(150.dp),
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
                    text = if (isLabRequired) "A Lab Order is REQUIRED for this procedure before completion." else "No lab order linked (Optional).",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isLabRequired && selectedLabOrderId == null) LocalAppColors.current.danger else LocalAppColors.current.textMuted
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        OutlinedButton(onClick = { labExpanded = true }, enabled = !readOnly, modifier = Modifier.fillMaxWidth()) {
                            Text("Link Existing")
                        }
                        DropdownMenu(expanded = labExpanded, onDismissRequest = { labExpanded = false }) {
                            DropdownMenuItem(text = { Text("None (Unlink)") }, onClick = { onSelectLabOrder(null); labExpanded = false })
                            patientLabOrders.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text("${order.workType} — ${order.labName} (${order.status})") },
                                    onClick = { onSelectLabOrder(order.id); labExpanded = false }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatLabDate(timestamp: Long): String {
    if (timestamp <= 0L) return "Not Set"
    return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(timestamp))
}
