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
fun ToothInspectorSheet(
    toothNumber: Int,
    records: List<ToothRecordEntity>,
    canonicalFindings: List<CanonicalClinicalFindingEntity> = emptyList(),
    canonicalToothStates: List<CanonicalToothStateEntity> = emptyList(),
    onOpenProcedure: (visitId: String, toothNumber: Int, procedureType: String, recordId: String?) -> Unit = { _, _, _, _ -> },
    onAddProcedure: (toothNumber: Int, procedureType: String?) -> Unit = { _, _ -> },
    onChartCaries: (toothNumber: Int, surfaces: List<String>, notes: String) -> Unit = { _, _, _ -> },
    onChartMissing: (toothNumber: Int) -> Unit = { _ -> },
    onChartExistingResto: (toothNumber: Int, material: FillingMaterial, surfaces: List<String>, notes: String) -> Unit = { _, _, _, _ -> },
    onEditFinding: (findingId: String, toothNumber: Int, surfaces: List<String>, notes: String) -> Unit = { _, _, _, _ -> },
    onEditCondition: (stateId: String, toothNumber: Int, material: FillingMaterial, surfaces: List<String>, notes: String) -> Unit = { _, _, _, _, _ -> },
    onDismiss: () -> Unit
) {
    val L = LocalStrings.current
    val representations = remember(records, canonicalFindings, canonicalToothStates) {
        if (canonicalFindings.isNotEmpty() || canonicalToothStates.isNotEmpty()) {
            ClinicalRepresentationBuilder.buildFromCanonical(canonicalFindings, canonicalToothStates, records)
        } else {
            ClinicalRepresentationBuilder.build(records)
        }
    }
    val toothReps = remember(toothNumber, representations) {
        ToothInspectorIndex.findRepresentationsForTooth(toothNumber, representations)
    }
    val primaryRep = toothReps.firstOrNull()
    val df = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    var showCariesSheet by remember { mutableStateOf(false) }
    var showMissingDialog by remember { mutableStateOf(false) }
    var showExistingRestoSheet by remember { mutableStateOf(false) }
    var selectedFindingRep by remember { mutableStateOf<ClinicalProcedureRepresentation?>(null) }
    var selectedConditionRep by remember { mutableStateOf<ClinicalProcedureRepresentation?>(null) }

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
            // HEADER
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
                            .clip(RoundedCornerShape(12.dp))
                            .background(LocalAppColors.current.primary.copy(alpha = 0.15f))
                            .border(1.dp, LocalAppColors.current.primary.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (toothNumber == 0) L.procedureGroup.general_badge else "$toothNumber",
                            fontSize = if (toothNumber == 0) 14.sp else 18.sp,
                            fontWeight = FontWeight.Black,
                            color = LocalAppColors.current.primary
                        )
                    }
                    Column {
                        Text(
                            text = if (toothNumber == 0) L.procedureGroup.general_procedure_uppercase else "TOOTH #$toothNumber",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = LocalAppColors.current.text
                        )
                        Text(
                            text = if (toothNumber == 0) L.procedureGroup.general_procedure else ToothInspectorIndex.getToothDisplayName(toothNumber),
                            fontSize = 12.sp,
                            color = LocalAppColors.current.textMuted
                        )
                    }
                }

                if (primaryRep != null) {
                    StatusBadge(
                        style = when (primaryRep.status) {
                            RecordStatus.COMPLETED -> BadgeStyle.COMPLETED
                            RecordStatus.ACTIVE -> BadgeStyle.IN_PROGRESS
                            else -> BadgeStyle.PLANNED
                        },
                        label = when (primaryRep.status) {
                            RecordStatus.COMPLETED -> L.completed
                            RecordStatus.ACTIVE -> L.in_progress
                            else -> L.planned
                        }
                    )
                }
            }

            HorizontalDivider(color = LocalAppColors.current.outline)

            // MULTI-UNIT MEMBERSHIP BANNER (BRIDGE / RPD / DENTURE)
            if (primaryRep != null) {
                val spanUnit = primaryRep.spanUnits.find { it.toothNumber == toothNumber }
                if (spanUnit != null && primaryRep.spanUnits.size > 1) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LocalAppColors.current.primary.copy(alpha = 0.08f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.primary.copy(alpha = 0.18f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "🔗 Multi-Unit Bridge Member",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.primary
                            )
                            val roleLabel = when (spanUnit.role) {
                                UnitRole.ABUTMENT -> "Abutment (ركيزة)"
                                UnitRole.PONTIC -> "Pontic (جسر معلق)"
                                UnitRole.CANTILEVER -> "Cantilever"
                            }
                            val spanStr = primaryRep.spanUnits.joinToString(", ") { it.toothNumber.toString() }
                            Text(
                                text = "Role: $roleLabel • Span: teeth $spanStr",
                                fontSize = 11.sp,
                                color = LocalAppColors.current.text
                            )
                            primaryRep.material?.let { mat ->
                                val resolvedMat = materialLabelFor(mat, null, LocalStrings.current.restorative)
                                val matText = String.format(Locale.getDefault(), LocalStrings.current.restorative.material_label_format, resolvedMat)
                                val shadeStr = if (!primaryRep.shade.isNullOrBlank()) "• ${String.format(Locale.getDefault(), LocalStrings.current.restorative.shade_value_format, primaryRep.shade)}" else ""
                                Text("$matText $shadeStr", fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                            }
                        }
                    }
                } else if (primaryRep.procedureType == ProcedureType.RPD) {
                    val isMissing = primaryRep.missingTeeth.contains(toothNumber)
                    val isClasp = primaryRep.clasps.contains(toothNumber)
                    val isRest = primaryRep.restTeeth.contains(toothNumber)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LocalAppColors.current.surface,
                        border = androidx.compose.foundation.BorderStroke(0.5.dp, LocalAppColors.current.outline)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("🦷 Removable Partial Denture (RPD)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.warning)
                            val roleDetails = mutableListOf<String>()
                            if (isMissing) roleDetails.add("Missing Tooth Site")
                            if (isClasp) roleDetails.add("Clasp Retainer Tooth")
                            if (isRest) roleDetails.add("Rest Seat Tooth")
                            Text("Relation: ${roleDetails.joinToString(" • ").ifBlank { "Associated Tooth" }}", fontSize = 11.sp, color = LocalAppColors.current.text)
                        }
                    }
                }
            }

            // CLINICAL CHARTING ACTIONS (CARIES, MISSING, EXISTING RESTO)
            Text(
                text = "Clinical Charting (Findings & Conditions)",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = LocalAppColors.current.textMuted
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showCariesSheet = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.warning)
                ) {
                    Text("Caries", color = LocalAppColors.current.warning, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }

                OutlinedButton(
                    onClick = { showExistingRestoSheet = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ToothFilling)
                ) {
                    Text("Existing Resto", color = ToothFilling, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }

                OutlinedButton(
                    onClick = { showMissingDialog = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.danger)
                ) {
                    Text("Missing", color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }

            HorizontalDivider(color = LocalAppColors.current.outline)

            // CLINICAL PROCEDURES LIST
            Text(
                text = "Clinical History & Active Procedures (${toothReps.size})",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = LocalAppColors.current.textMuted
            )

            if (toothReps.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LocalAppColors.current.surfaceAlt,
                    border = androidx.compose.foundation.BorderStroke(0.5.dp, LocalAppColors.current.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No clinical procedures recorded for Tooth #$toothNumber.",
                        modifier = Modifier.padding(16.dp),
                        fontSize = 12.sp,
                        color = LocalAppColors.current.textMuted
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    toothReps.forEach { rep ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = LocalAppColors.current.surface,
                            border = androidx.compose.foundation.BorderStroke(0.5.dp, LocalAppColors.current.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when {
                                        rep.recordId.startsWith("CF_") -> {
                                            selectedFindingRep = rep
                                        }
                                        rep.recordId.startsWith("CS_") -> {
                                            selectedConditionRep = rep
                                        }
                                        else -> {
                                            onDismiss()
                                            onOpenProcedure(rep.visitId, rep.anchorTooth, rep.procedureType.name, rep.recordId)
                                        }
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val (statusIcon, statusColor) = when (rep.status) {
                                            RecordStatus.COMPLETED -> Pair(Icons.Rounded.CheckCircle, ToothFilling)
                                            RecordStatus.ACTIVE -> Pair(Icons.Rounded.PlayCircle, LocalAppColors.current.primary)
                                            else -> Pair(Icons.Rounded.Schedule, LocalAppColors.current.warning)
                                        }
                                        Icon(statusIcon, null, tint = statusColor, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = getLocalizedProcedureName(rep.procedureType, L),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = LocalAppColors.current.text
                                        )
                                    }

                                    if (rep.surfaces.isNotEmpty()) {
                                        Text("Surfaces: ${rep.surfaces.joinToString(", ")}", fontSize = 11.sp, color = LocalAppColors.current.primary)
                                    }
                                    if (rep.rootCanals.isNotEmpty()) {
                                        val totalCanals = rep.rootCanals.sumOf { it.canals.size }
                                        Text("Root Canals: ${rep.rootCanals.size} Roots • $totalCanals Canals", fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                                    }
                                    rep.material?.let { mat ->
                                        val resolvedMat = materialLabelFor(mat, null, LocalStrings.current.restorative)
                                        val matText = String.format(Locale.getDefault(), LocalStrings.current.restorative.material_label_format, resolvedMat)
                                        Text(matText, fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                                    }

                                    Text(
                                        text = df.format(Date(rep.creationTimestamp)),
                                        fontSize = 10.sp,
                                        color = LocalAppColors.current.textMuted
                                    )
                                }

                                Icon(Icons.Rounded.ChevronRight, null, tint = LocalAppColors.current.textMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // ACTION BUTTONS FOR TREATMENT PROCEDURES
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onAddProcedure(toothNumber, null)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.primary)
                ) {
                    Icon(Icons.Rounded.Add, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Procedure", color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                if (primaryRep != null) {
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenProcedure(primaryRep.visitId, primaryRep.anchorTooth, primaryRep.procedureType.name, primaryRep.recordId)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color.Black)
                    ) {
                        Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit Procedure", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }

    if (showCariesSheet) {
        CariesChartingSheet(
            toothNumber = toothNumber,
            onDismiss = { showCariesSheet = false },
            onSave = { surfaces, notes ->
                onChartCaries(toothNumber, surfaces, notes)
                onDismiss()
            }
        )
    }

    if (showExistingRestoSheet) {
        ExistingRestoChartingSheet(
            toothNumber = toothNumber,
            onDismiss = { showExistingRestoSheet = false },
            onSave = { material, surfaces, notes ->
                onChartExistingResto(toothNumber, material, surfaces, notes)
                onDismiss()
            }
        )
    }

    if (showMissingDialog) {
        MarkMissingDialog(
            toothNumber = toothNumber,
            onDismiss = { showMissingDialog = false },
            onConfirm = {
                onChartMissing(toothNumber)
                onDismiss()
            }
        )
    }

    if (selectedFindingRep != null) {
        FindingDetailSheet(
            representation = selectedFindingRep!!,
            onDismiss = { selectedFindingRep = null },
            onAddProcedure = { tNum ->
                selectedFindingRep = null
                onDismiss()
                onAddProcedure(tNum, null)
            },
            onEditFinding = { surfaces, notes ->
                onEditFinding(selectedFindingRep!!.recordId, toothNumber, surfaces, notes)
                selectedFindingRep = null
                onDismiss()
            }
        )
    }

    if (selectedConditionRep != null) {
        ConditionDetailSheet(
            representation = selectedConditionRep!!,
            onDismiss = { selectedConditionRep = null },
            onAddProcedure = { tNum ->
                selectedConditionRep = null
                onDismiss()
                onAddProcedure(tNum, null)
            },
            onEditCondition = { material, surfaces, notes ->
                onEditCondition(selectedConditionRep!!.recordId, toothNumber, material, surfaces, notes)
                selectedConditionRep = null
                onDismiss()
            }
        )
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
