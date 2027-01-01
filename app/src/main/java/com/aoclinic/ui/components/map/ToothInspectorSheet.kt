package com.aoclinic.ui.components.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.CanonicalClinicalFindingEntity
import com.aoclinic.data.db.CanonicalToothStateEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.components.AOClinicButton
import com.aoclinic.ui.components.BadgeStyle
import com.aoclinic.ui.components.ButtonVariant
import com.aoclinic.ui.components.SmartTextField
import com.aoclinic.ui.components.StatusBadge
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.screens.workspace.restorative.materialLabelFor
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

object ToothInspectorIndex {

    fun getToothDisplayName(toothNumber: Int): String {
        val isUpper = toothNumber / 10 in listOf(1, 2, 5, 6)
        val jawName = if (isUpper) "Upper" else "Lower"
        val toothDigit = toothNumber % 10
        val name = when (toothDigit) {
            1 -> "Central Incisor"
            2 -> "Lateral Incisor"
            3 -> "Canine"
            4 -> "First Premolar"
            5 -> "Second Premolar"
            6 -> "First Molar"
            7 -> "Second Molar"
            8 -> "Third Molar"
            else -> "Tooth"
        }
        val isPrimary = toothNumber > 50
        return "$jawName $name${if (isPrimary) " (Primary)" else ""}"
    }

    fun findRepresentationsForTooth(
        toothNumber: Int,
        representations: List<ClinicalProcedureRepresentation>
    ): List<ClinicalProcedureRepresentation> {
        return representations.filter { rep ->
            when (rep.context.type) {
                SemanticContextType.TOOTH -> rep.anchorTooth == toothNumber || numInTargetTeeth(toothNumber, rep)
                SemanticContextType.TOOTH_SPAN -> numInSpan(toothNumber, rep) || numInTargetTeeth(toothNumber, rep)
                SemanticContextType.SELECTED_TEETH -> numInTargetTeeth(toothNumber, rep)
                SemanticContextType.SURFACE -> numInTargetTeeth(toothNumber, rep) || rep.anchorTooth == toothNumber
                SemanticContextType.ARCH -> numInArch(toothNumber, rep) || numInTargetTeeth(toothNumber, rep)
                SemanticContextType.FULL_MOUTH -> true
                SemanticContextType.AREA, SemanticContextType.SITE_REGION -> numInTargetTeeth(toothNumber, rep) || rep.anchorTooth == toothNumber
                else -> rep.anchorTooth == toothNumber
            }
        }.sortedByDescending { it.creationTimestamp }
    }

    private fun numInTargetTeeth(toothNumber: Int, rep: ClinicalProcedureRepresentation): Boolean {
        return rep.context.targetTeeth.contains(toothNumber) || rep.linkedTeeth.contains(toothNumber)
    }

    private fun numInSpan(toothNumber: Int, rep: ClinicalProcedureRepresentation): Boolean {
        return rep.spanUnits.any { it.toothNumber == toothNumber }
    }

    private fun numInArch(toothNumber: Int, rep: ClinicalProcedureRepresentation): Boolean {
        val isUpper = toothNumber / 10 in listOf(1, 2, 5, 6)
        if (rep.arch.equals("UPPER", true) && isUpper) return true
        if (rep.arch.equals("LOWER", true) && !isUpper) return true
        return rep.missingTeeth.contains(toothNumber) || rep.teethPresent.contains(toothNumber)
    }
}



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CariesChartingSheet(
    toothNumber: Int,
    onDismiss: () -> Unit,
    onSave: (surfaces: List<String>, notes: String) -> Unit
) {
    var selectedSurfaces by remember { mutableStateOf(setOf<String>()) }
    var notes by remember { mutableStateOf("") }

    val availableSurfaces = listOf("M", "O", "D", "B", "L", "I")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "Chart Caries Finding — Tooth #$toothNumber",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = LocalAppColors.current.text
            )

            Text("Select Affected Surface(s):", fontSize = 12.sp, color = LocalAppColors.current.textMuted, fontWeight = FontWeight.Bold)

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
                            selectedContainerColor = Cyan,
                            selectedLabelColor = Color.Black,
                            containerColor = LocalAppColors.current.surface,
                            labelColor = LocalAppColors.current.text
                        )
                    )
                }
            }

            SmartTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes (Optional)"
            )

            AOClinicButton(
                text = "Save Caries Finding",
                variant = ButtonVariant.PRIMARY,
                enabled = selectedSurfaces.isNotEmpty(),
                onClick = {
                    onSave(selectedSurfaces.toList(), notes)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExistingRestoChartingSheet(
    toothNumber: Int,
    onDismiss: () -> Unit,
    onSave: (material: FillingMaterial, surfaces: List<String>, notes: String) -> Unit
) {
    var selectedMaterial by remember { mutableStateOf(FillingMaterial.COMPOSITE) }
    var materialExpanded by remember { mutableStateOf(false) }
    var selectedSurfaces by remember { mutableStateOf(setOf<String>()) }
    var notes by remember { mutableStateOf("") }

    val availableSurfaces = listOf("M", "O", "D", "B", "L", "I")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "Chart Existing Restoration — Tooth #$toothNumber",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = LocalAppColors.current.text
            )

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
                        .menuAnchor()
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

            Text("Select Restored Surface(s):", fontSize = 12.sp, color = LocalAppColors.current.textMuted, fontWeight = FontWeight.Bold)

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
                            selectedContainerColor = Cyan,
                            selectedLabelColor = Color.Black,
                            containerColor = LocalAppColors.current.surface,
                            labelColor = LocalAppColors.current.text
                        )
                    )
                }
            }

            SmartTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes (Optional)"
            )

            AOClinicButton(
                text = "Save Existing Restoration",
                variant = ButtonVariant.PRIMARY,
                enabled = selectedSurfaces.isNotEmpty(),
                onClick = {
                    onSave(selectedMaterial, selectedSurfaces.toList(), notes)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun MarkMissingDialog(
    toothNumber: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mark Tooth #$toothNumber as Missing?", fontWeight = FontWeight.Bold, color = LocalAppColors.current.text) },
        text = { Text("This will record Tooth #$toothNumber as a missing condition in the clinical chart.", color = LocalAppColors.current.textMuted) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) {
                Text("Confirm Missing", color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LocalAppColors.current.textMuted)
            }
        },
        containerColor = LocalAppColors.current.surface
    )
}
