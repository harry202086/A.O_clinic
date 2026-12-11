package com.aoclinic.ui.components.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.domain.*
import com.aoclinic.ui.components.AOClinicButton
import com.aoclinic.ui.components.ButtonVariant
import com.aoclinic.ui.components.SmartTextField
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FindingDetailSheet(
    representation: ClinicalProcedureRepresentation,
    onDismiss: () -> Unit,
    onAddProcedure: (toothNumber: Int) -> Unit,
    onEditFinding: (surfaces: List<String>, notes: String) -> Unit = { _, _ -> }
) {
    val df = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    var selectedSurfaces by remember { mutableStateOf(representation.surfaces.toSet()) }
    var notes by remember { mutableStateOf("") }
    val availableSurfaces = listOf("M", "O", "D", "B", "L", "I")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = LocalAppColors.current.outline) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(LocalAppColors.current.warning.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                            .border(1.dp, LocalAppColors.current.warning.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = LocalAppColors.current.warning)
                    }
                    Column {
                        Text(
                            text = "Clinical Finding — Tooth #${representation.anchorTooth}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = LocalAppColors.current.text
                        )
                        Text(
                            text = ToothInspectorIndex.getToothDisplayName(representation.anchorTooth),
                            fontSize = 12.sp,
                            color = LocalAppColors.current.textMuted
                        )
                    }
                }
            }

            HorizontalDivider(color = LocalAppColors.current.outline)

            // Finding Type & Metadata
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = LocalAppColors.current.surfaceAlt,
                border = androidx.compose.foundation.BorderStroke(0.5.dp, LocalAppColors.current.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Type: ${representation.procedureType.name.replace("_", " ")}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = LocalAppColors.current.warning
                    )
                    Text(
                        text = "Recorded: ${df.format(Date(representation.creationTimestamp))}",
                        fontSize = 11.sp,
                        color = LocalAppColors.current.textMuted
                    )
                }
            }

            // Surfaces Selection
            Text("Affected Surfaces:", fontSize = 12.sp, color = LocalAppColors.current.textMuted, fontWeight = FontWeight.Bold)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableSurfaces.forEach { surf ->
                    val isSelected = selectedSurfaces.contains(surf)
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedSurfaces = if (isSelected) selectedSurfaces - surf else selectedSurfaces + surf
                        },
                        label = { Text(surf, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LocalAppColors.current.warning,
                            selectedLabelColor = LocalAppColors.current.onPrimary,
                            containerColor = LocalAppColors.current.surfaceAlt,
                            labelColor = LocalAppColors.current.text
                        )
                    )
                }
            }

            SmartTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Update Notes (Optional)"
            )

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onAddProcedure(representation.anchorTooth)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.primary)
                ) {
                    Icon(Icons.Rounded.Add, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Procedure", color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Button(
                    onClick = {
                        onEditFinding(selectedSurfaces.toList(), notes)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.warning, contentColor = LocalAppColors.current.onPrimary)
                ) {
                    Icon(Icons.Rounded.Save, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Changes", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConditionDetailSheet(
    representation: ClinicalProcedureRepresentation,
    onDismiss: () -> Unit,
    onAddProcedure: (toothNumber: Int) -> Unit,
    onEditCondition: (material: FillingMaterial, surfaces: List<String>, notes: String) -> Unit = { _, _, _ -> }
) {
    val df = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    var selectedMaterial by remember { mutableStateOf(FillingMaterial.COMPOSITE) }
    var materialExpanded by remember { mutableStateOf(false) }
    var selectedSurfaces by remember { mutableStateOf(representation.surfaces.toSet()) }
    var notes by remember { mutableStateOf("") }
    val availableSurfaces = listOf("M", "O", "D", "B", "L", "I")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = LocalAppColors.current.outline) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(LocalAppColors.current.success.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                            .border(1.dp, LocalAppColors.current.success.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, tint = LocalAppColors.current.success)
                    }
                    Column {
                        Text(
                            text = "Tooth Condition — Tooth #${representation.anchorTooth}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = LocalAppColors.current.text
                        )
                        Text(
                            text = ToothInspectorIndex.getToothDisplayName(representation.anchorTooth),
                            fontSize = 12.sp,
                            color = LocalAppColors.current.textMuted
                        )
                    }
                }
            }

            HorizontalDivider(color = LocalAppColors.current.outline)

            // Condition Info
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = LocalAppColors.current.surfaceAlt,
                border = androidx.compose.foundation.BorderStroke(0.5.dp, LocalAppColors.current.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Condition: ${representation.procedureType.name.replace("_", " ")}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = LocalAppColors.current.success
                    )
                    representation.material?.let {
                        Text("Material: $it", fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                    }
                    Text(
                        text = "Recorded: ${df.format(Date(representation.creationTimestamp))}",
                        fontSize = 11.sp,
                        color = LocalAppColors.current.textMuted
                    )
                }
            }

            if (representation.procedureType == ProcedureType.EXISTING_RESTO) {
                ExposedDropdownMenuBox(
                    expanded = materialExpanded,
                    onExpandedChange = { materialExpanded = !materialExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedMaterial.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Restoration Material") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = materialExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = LocalAppColors.current.text,
                            unfocusedTextColor = LocalAppColors.current.text,
                            focusedBorderColor = LocalAppColors.current.primary,
                            unfocusedBorderColor = LocalAppColors.current.outline
                        )
                    )

                    ExposedDropdownMenu(
                        expanded = materialExpanded,
                        onDismissRequest = { materialExpanded = false },
                        modifier = Modifier.background(LocalAppColors.current.surfaceAlt)
                    ) {
                        FillingMaterial.entries.forEach { mat ->
                            DropdownMenuItem(
                                text = { Text(mat.label, color = LocalAppColors.current.text) },
                                onClick = {
                                    selectedMaterial = mat
                                    materialExpanded = false
                                }
                            )
                        }
                    }
                }

                Text("Restored Surface(s):", fontSize = 12.sp, color = LocalAppColors.current.textMuted, fontWeight = FontWeight.Bold)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableSurfaces.forEach { surf ->
                        val isSelected = selectedSurfaces.contains(surf)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedSurfaces = if (isSelected) selectedSurfaces - surf else selectedSurfaces + surf
                            },
                            label = { Text(surf, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LocalAppColors.current.success,
                                selectedLabelColor = LocalAppColors.current.onPrimary,
                                containerColor = LocalAppColors.current.surfaceAlt,
                                labelColor = LocalAppColors.current.text
                            )
                        )
                    }
                }
            }

            SmartTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Update Notes (Optional)"
            )

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onAddProcedure(representation.anchorTooth)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.primary)
                ) {
                    Icon(Icons.Rounded.Add, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Procedure", color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Button(
                    onClick = {
                        onEditCondition(selectedMaterial, selectedSurfaces.toList(), notes)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.success, contentColor = LocalAppColors.current.onPrimary)
                ) {
                    Icon(Icons.Rounded.Save, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Changes", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}
