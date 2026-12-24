package com.aoclinic.ui.screens.workspace.restorative

import android.app.DatePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.CanonicalClinicalFindingEntity
import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.domain.*
import com.aoclinic.domain.anatomy.FdiAnatomyRegistry
import com.aoclinic.ui.components.clinical.decodeFindingSurfaces
import com.aoclinic.ui.components.map.ToothAnatomyType
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceUiState
import com.aoclinic.ui.screens.workspace.components.WorkspaceContextBar
import com.aoclinic.ui.screens.workspace.components.cancelEnabled
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.RestorativeStrings
import com.aoclinic.ui.theme.v2.AppColors
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RestorativeWorkspaceScreen(
    uiState: ProcedureWorkspaceUiState,
    onBack: () -> Unit,
    onSaveActive: () -> Unit,
    onComplete: () -> Unit,
    onCancel: (Double, String) -> Unit,
    onOverrideCost: (Double?) -> Unit,
    onUpdateDetails: (ProcedureDetails) -> Unit,
    onClearError: () -> Unit,
    onSelectAppointment: (String) -> Unit,
    onDismissNextAppointment: () -> Unit,
    onReactivate: () -> Unit,
    onOpenPrescription: (() -> Unit)? = null
) {
    val strings = LocalStrings.current.restorative
    val generalStrings = LocalStrings.current
    val details = (uiState.procedureDetails as? ProcedureDetails.FillingDetails) ?: ProcedureDetails.FillingDetails()
    val readOnly = !uiState.canEdit

    var selectedTab by remember { mutableIntStateOf(0) }
    var showPriceDialog by remember { mutableStateOf(false) }
    var showNotesDialog by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }

    val currentVisitId = uiState.canonicalContext?.visitId ?: uiState.visit?.id ?: "current"
    val sortedSessions = remember(details.sessions) { details.sessions.sortedBy { it.date } }
    val existingSession = sortedSessions.find { it.visitId == currentVisitId }
    val currentSession = existingSession ?: TreatmentSession(
        visitId = currentVisitId,
        date = System.currentTimeMillis(),
        doctorId = "",
        doctorName = ""
    )

    fun updateCurrentSessionSteps(newSteps: List<String>) {
        val updatedSession = currentSession.copy(restorativeSteps = newSteps)
        val newSessions = if (existingSession == null) {
            details.sessions + updatedSession
        } else {
            details.sessions.map { if (it.visitId == currentVisitId) updatedSession else it }
        }
        onUpdateDetails(details.copy(sessions = newSessions))
    }

    val toothNumber = uiState.canonicalContext?.toothNumber ?: 0
    val toothStr = if (toothNumber == 0) generalStrings.procedureGroup.general_badge else "Tooth #$toothNumber"

    val currentSessionIndex = sortedSessions.indexOfFirst { it.visitId == currentVisitId }
    val sessionNumber = if (currentSessionIndex >= 0) currentSessionIndex + 1 else sortedSessions.size + 1
    val totalSessionsCount = if (currentSessionIndex >= 0) sortedSessions.size else sortedSessions.size + 1

    val createdAt = uiState.visit?.visitDate ?: System.currentTimeMillis()
    val daysOpen = ((System.currentTimeMillis() - createdAt) / (1000 * 60 * 60 * 24)).toInt()
    val openDaysText = if (daysOpen <= 0) "Open today" else "Open for $daysOpen days"

    val diagnosisText = if (uiState.diagnosisNames.isEmpty()) {
        "No diagnosis recorded"
    } else {
        "Diagnosis: ${uiState.diagnosisNames.joinToString(", ")}"
    }

    val procedureType = uiState.canonicalContext?.procedureType ?: ProcedureType.FILLING
    val procedureName = getLocalizedProcedureName(procedureType, generalStrings)

    val matchedVariant = uiState.availableVariants.find { it.variant.equals(details.material, true) }
    val resolvedPrice = uiState.manualCostOverride ?: matchedVariant?.price ?: uiState.resolvedCost
    val priceText = if (matchedVariant != null || uiState.manualCostOverride != null || resolvedPrice > 0.0) {
        String.format(Locale.US, "%.0f %s", resolvedPrice, generalStrings.currency)
    } else {
        generalStrings.unpriced
    }

    val recordStatus = uiState.currentRecord?.status
    val canOfferCancel = recordStatus != null &&
        recordStatus != RecordStatus.CANCELLED &&
        (recordStatus != RecordStatus.COMPLETED || uiState.canCancelCompleted)

    val colors = LocalAppColors.current

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .border(BorderStroke(0.5.dp, colors.outline))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = uiState.patient?.name ?: "",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.text
                    )
                    IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.ArrowForward, null, tint = colors.text)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = priceText,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.primary
                        )
                        TextButton(
                            onClick = { showPriceDialog = true },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.height(24.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(12.dp), tint = colors.primary)
                            Spacer(Modifier.width(4.dp))
                            Text("Edit price", style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = colors.primary)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = procedureName,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                            color = colors.text,
                            textAlign = TextAlign.Right
                        )
                        Text(
                            text = "Session $sessionNumber of $totalSessionsCount · $openDaysText",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = colors.textMuted,
                            textAlign = TextAlign.Right,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.primary.copy(alpha = 0.15f),
                        border = BorderStroke(0.5.dp, colors.primary.copy(alpha = 0.3f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (toothNumber > 0) "#$toothNumber" else "General",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
                                color = colors.primary
                            )
                            Text(
                                text = toothStr,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                color = colors.textMuted
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = colors.surfaceAlt
                ) {
                    Text(
                        text = diagnosisText,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = colors.textMuted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        },
        bottomBar = {
            Surface(
                tonalElevation = 8.dp,
                shadowElevation = 8.dp,
                color = colors.surface,
                modifier = Modifier.border(BorderStroke(0.5.dp, colors.outline))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canOfferCancel) {
                        OutlinedButton(
                            onClick = { showCancelDialog = true },
                            enabled = cancelEnabled(uiState.isLoading, uiState.canDelete),
                            modifier = Modifier
                                .widthIn(min = 72.dp)
                                .heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.outline)
                        ) {
                            Text("Cancel", style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = colors.textMuted, maxLines = 1)
                        }
                    }

                    if (uiState.currentRecord?.status == RecordStatus.CANCELLED) {
                        Button(
                            onClick = onReactivate,
                            enabled = !uiState.isLoading && uiState.canCreate,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                        ) {
                            Text(
                                text = generalStrings.procedureGroup.reactivate,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = colors.onPrimary
                            )
                        }
                    } else {
                        Button(
                            onClick = onSaveActive,
                            enabled = !uiState.isLoading && uiState.canCreate,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceAlt),
                            border = BorderStroke(1.dp, colors.outline)
                        ) {
                            Text(
                                text = generalStrings.save_open,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = colors.text
                            )
                        }

                        Button(
                            onClick = onComplete,
                            enabled = !uiState.isLoading && uiState.canCreate,
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                        ) {
                            Text(
                                text = generalStrings.finalizeGroup.finalize,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = colors.onPrimary
                            )
                        }
                    }
                }
            }
        }
    ) { paddingVals ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingVals)
                .background(colors.background)
        ) {
            WorkspaceContextBar(
                canEdit = uiState.canEdit,
                encounterConflict = uiState.encounterConflict,
                validationError = uiState.validationError,
                showNextAppointmentPrompt = uiState.showNextAppointmentPrompt,
                onSelectAppointment = onSelectAppointment,
                onDismissNextAppointment = onDismissNextAppointment,
                onClearError = onClearError
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (onOpenPrescription != null) {
                    item {
                        OutlinedButton(
                            onClick = onOpenPrescription,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Description, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(generalStrings.prescription, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                item { Spacer(Modifier.height(4.dp)) }

                if (uiState.isFromHistoricalLookup) {
                    item {
                        val dateStr = uiState.historicalVisitDate?.let { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it)) } ?: ""
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = colors.warning.copy(alpha = 0.12f),
                            border = BorderStroke(0.5.dp, colors.warning.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = String.format(Locale.US, generalStrings.procedureGroup.completed_cancel_info, dateStr),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = colors.text,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // TAB STRIP
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceAlt
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp)
                                    .height(56.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val tabLabels = listOf(strings.tab_surfaces, strings.tab_material, strings.tab_steps, strings.tab_notes)
                                val tabNumbers = listOf("1", "2", "3", "4")

                                tabLabels.indices.forEach { idx ->
                                    val active = selectedTab == idx
                                    Surface(
                                        onClick = { selectedTab = idx },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxSize(),
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (active) colors.surface else Color.Transparent,
                                        border = if (active) BorderStroke(0.5.dp, colors.outline) else null
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = tabLabels[idx],
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontSize = 11.sp,
                                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                                ),
                                                color = if (active) colors.primary else colors.textMuted,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = tabNumbers[idx],
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                                color = if (active) colors.textMuted else colors.textMuted.copy(alpha = 0.6f)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (selectedTab) {
                                    0 -> "${details.surfaces.size} surfaces selected"
                                    1 -> details.material
                                    2 -> "${currentSession.restorativeSteps.size} steps recorded"
                                    3 -> "${details.complications.size} complications"
                                    else -> ""
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = colors.textMuted
                            )
                            Text(
                                text = "Stage ${selectedTab + 1} of 4",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = colors.textMuted
                            )
                        }
                    }
                }

                // TAB CONTENT
                item {
                    when (selectedTab) {
                        0 -> RestorativeTabSurfaces(
                            details = details,
                            toothNumber = toothNumber,
                            findings = uiState.findings,
                            diagnosisNames = uiState.diagnosisNames,
                            readOnly = readOnly,
                            strings = strings,
                            colors = colors,
                            onUpdateDetails = onUpdateDetails
                        )
                        1 -> RestorativeTabMaterial(
                            details = details,
                            availableVariants = uiState.availableVariants,
                            readOnly = readOnly,
                            strings = strings,
                            colors = colors,
                            onUpdateDetails = onUpdateDetails
                        )
                        2 -> RestorativeTabSteps(
                            currentSession = currentSession,
                            readOnly = readOnly,
                            strings = strings,
                            colors = colors,
                            onUpdateSteps = { updateCurrentSessionSteps(it) }
                        )
                        3 -> RestorativeTabNotes(
                            details = details,
                            readOnly = readOnly,
                            strings = strings,
                            colors = colors,
                            onUpdateDetails = onUpdateDetails
                        )
                    }
                }

                // SHARED NOTES CARD
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        border = BorderStroke(0.5.dp, colors.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (!readOnly) showNotesDialog = true }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { if (!readOnly) showNotesDialog = true },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.height(24.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(12.dp), tint = colors.primary)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit notes", style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = colors.primary)
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = colors.primary.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = "Shared",
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                            color = colors.primary,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = "Notes",
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                        color = colors.text
                                    )
                                }
                            }

                            if (details.notes.isBlank()) {
                                Text(
                                    text = "No notes yet",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = colors.textMuted
                                )
                            } else {
                                Text(
                                    text = details.notes,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 18.sp),
                                    color = colors.text
                                )
                            }

                            HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                            Text(
                                text = "A single text at the procedure level appears in all four tabs.",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = colors.textMuted,
                                textAlign = TextAlign.Right,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showPriceDialog) {
        PriceDialog(
            initialCost = resolvedPrice,
            variantLabel = matchedVariant?.label ?: details.material,
            strings = strings,
            colors = colors,
            onDismiss = { showPriceDialog = false },
            onOverride = { cost ->
                onOverrideCost(cost)
                showPriceDialog = false
            }
        )
    }

    if (showNotesDialog) {
        TextEditDialog(
            title = "Notes",
            initialValue = details.notes,
            singleLine = false,
            maxLines = 8,
            strings = strings,
            colors = colors,
            onDismiss = { showNotesDialog = false },
            onSave = { newNotes ->
                onUpdateDetails(details.copy(notes = newNotes))
                showNotesDialog = false
            }
        )
    }

    if (showCancelDialog) {
        CancelProcedureDialog(
            strings = strings,
            colors = colors,
            onDismiss = { showCancelDialog = false },
            onConfirm = { retained, note ->
                showCancelDialog = false
                onCancel(retained, note)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RestorativeTabSurfaces(
    details: ProcedureDetails.FillingDetails,
    toothNumber: Int,
    findings: List<CanonicalClinicalFindingEntity>,
    diagnosisNames: List<String>,
    readOnly: Boolean,
    strings: RestorativeStrings,
    colors: AppColors,
    onUpdateDetails: (ProcedureDetails) -> Unit
) {
    val isAnterior = toothNumber > 0 && toothNumber % 10 <= 3
    val applicableSurfaces = if (isAnterior) listOf("M", "D", "B", "L", "I") else listOf("M", "O", "D", "B", "L")
    val findingSurfaces = findings.flatMap { decodeFindingSurfaces(it.detailsJson) }
    val diagSurfaces = diagnosisNames.flatMap { diag ->
        applicableSurfaces.filter { diag.contains(it, true) }
    }
    val displaySurfaces = (applicableSurfaces + details.surfaces + findingSurfaces + diagSurfaces).distinct()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Involved Surfaces", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.text)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    displaySurfaces.forEach { surf ->
                        val selected = details.surfaces.contains(surf)
                        FilterChip(
                            selected = selected,
                            enabled = !readOnly,
                            onClick = {
                                val newSurfaces = if (selected) details.surfaces - surf else details.surfaces + surf
                                onUpdateDetails(details.copy(surfaces = newSurfaces))
                            },
                            label = { Text(surf, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Caries Depth", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.text)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CariesDepth.entries.forEach { depth ->
                        FilterChip(
                            selected = details.cariesDepth == depth,
                            enabled = !readOnly,
                            onClick = { onUpdateDetails(details.copy(cariesDepth = depth)) },
                            label = { Text(depth.label) }
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Caries Removal Method", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.text)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val methods = listOf("BUR" to strings.caries_bur, "EXCAVATOR" to strings.caries_excavator, "CHEMO_MECHANICAL" to strings.caries_chemo)
                    methods.forEach { (code, label) ->
                        FilterChip(
                            selected = details.cariesRemovalMethod == code,
                            enabled = !readOnly,
                            onClick = { onUpdateDetails(details.copy(cariesRemovalMethod = code)) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RestorativeTabMaterial(
    details: ProcedureDetails.FillingDetails,
    availableVariants: List<PriceListEntity>,
    readOnly: Boolean,
    strings: RestorativeStrings,
    colors: AppColors,
    onUpdateDetails: (ProcedureDetails) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Material", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.text)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val variants = availableVariants.ifEmpty {
                        FillingMaterial.entries.map { PriceListEntity(id = it.name, clinicId = "", procedureType = ProcedureType.FILLING, variant = it.name, label = it.label, price = 0.0, updatedAt = 0) }
                    }
                    variants.forEach { v ->
                        val displayLabel = v.label.ifBlank { v.variant }
                        val selected = details.material.equals(v.variant, true)
                        FilterChip(
                            selected = selected,
                            enabled = !readOnly,
                            onClick = { onUpdateDetails(details.copy(material = v.variant)) },
                            label = { Text(displayLabel) }
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Clinical Parameters", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.text)

                OutlinedTextField(
                    value = details.shade,
                    onValueChange = { onUpdateDetails(details.copy(shade = it)) },
                    enabled = !readOnly,
                    label = { Text(strings.shade) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedTextField(
                    value = details.baseUsed,
                    onValueChange = { onUpdateDetails(details.copy(baseUsed = it)) },
                    enabled = !readOnly,
                    label = { Text(strings.base_liner) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedTextField(
                    value = details.matrix,
                    onValueChange = { onUpdateDetails(details.copy(matrix = it)) },
                    enabled = !readOnly,
                    label = { Text(strings.matrix) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.dme, style = MaterialTheme.typography.bodyMedium, color = colors.text)
                    Switch(
                        checked = details.dme,
                        onCheckedChange = { onUpdateDetails(details.copy(dme = it)) },
                        enabled = !readOnly
                    )
                }

                Spacer(Modifier.height(4.dp))
                Text("Isolation", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val isolations = listOf("RUBBER_DAM" to strings.iso_rubber_dam, "COTTON_ROLL" to strings.iso_cotton_roll)
                    isolations.forEach { (code, label) ->
                        FilterChip(
                            selected = details.isolation.equals(code, true),
                            enabled = !readOnly,
                            onClick = { onUpdateDetails(details.copy(isolation = code)) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RestorativeTabSteps(
    currentSession: TreatmentSession,
    readOnly: Boolean,
    strings: RestorativeStrings,
    colors: AppColors,
    onUpdateSteps: (List<String>) -> Unit
) {
    val prepSteps = listOf(
        "ANESTHESIA" to strings.step_anesthesia,
        "CARIES_REMOVAL" to strings.step_caries_removal
    )
    val restoSteps = listOf(
        "ETCH" to strings.step_etch,
        "BOND" to strings.step_bond,
        "INCREMENTS" to strings.step_increments,
        "CURING" to strings.step_curing,
        "OCCLUSION" to strings.step_occlusion,
        "FINISHING" to strings.step_finishing,
        "POLISH" to strings.step_polish
    )

    val currentSteps = currentSession.restorativeSteps

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val prepCount = prepSteps.count { it.first in currentSteps }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tooth Preparation", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.text)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.primary.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = "$prepCount / ${prepSteps.size}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                prepSteps.forEach { (code, label) ->
                    val checked = code in currentSteps
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !readOnly) {
                                val updated = if (checked) currentSteps - code else currentSteps + code
                                onUpdateSteps(updated)
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.text)
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                val updated = if (isChecked) currentSteps + code else currentSteps - code
                                onUpdateSteps(updated)
                            },
                            enabled = !readOnly
                        )
                    }
                }
            }
        }

        val restoCount = restoSteps.count { it.first in currentSteps }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Restoration Placement", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.text)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.primary.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = "$restoCount / ${restoSteps.size}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                restoSteps.forEach { (code, label) ->
                    val checked = code in currentSteps
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !readOnly) {
                                val updated = if (checked) currentSteps - code else currentSteps + code
                                onUpdateSteps(updated)
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.text)
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                val updated = if (isChecked) currentSteps + code else currentSteps - code
                                onUpdateSteps(updated)
                            },
                            enabled = !readOnly
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RestorativeTabNotes(
    details: ProcedureDetails.FillingDetails,
    readOnly: Boolean,
    strings: RestorativeStrings,
    colors: AppColors,
    onUpdateDetails: (ProcedureDetails) -> Unit
) {
    val context = LocalContext.current
    val complicationCodes = listOf(
        "SENSITIVITY" to strings.comp_sensitivity,
        "HIGH_SPOT" to strings.comp_high_spot,
        "OVERHANG" to strings.comp_overhang,
        "FRACTURE" to strings.comp_fracture,
        "PULPITIS" to strings.comp_pulpitis
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Complications", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.text)

                complicationCodes.forEach { (code, label) ->
                    val existing = details.complications.find { it.tag.equals(code, true) }
                    val selected = existing != null
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.text)
                            Checkbox(
                                checked = selected,
                                onCheckedChange = { checked ->
                                    val newComps = if (checked) {
                                        details.complications + ProcedureDetails.FillingDetails.ComplicationTag(tag = code, detail = "")
                                    } else {
                                        details.complications.filter { !it.tag.equals(code, true) }
                                    }
                                    onUpdateDetails(details.copy(complications = newComps))
                                },
                                enabled = !readOnly
                            )
                        }
                        if (selected) {
                            OutlinedTextField(
                                value = existing?.detail ?: "",
                                onValueChange = { newDetail ->
                                    val newComps = details.complications.map {
                                        if (it.tag.equals(code, true)) it.copy(detail = newDetail) else it
                                    }
                                    onUpdateDetails(details.copy(complications = newComps))
                                },
                                enabled = !readOnly,
                                placeholder = { Text("Detail (optional)") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.follow_up_date, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.text)

                val dateStr = details.followUpReviewDate?.let {
                    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it))
                } ?: "No review date set"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(dateStr, style = MaterialTheme.typography.bodyMedium, color = colors.text)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (details.followUpReviewDate != null && !readOnly) {
                            TextButton(onClick = { onUpdateDetails(details.copy(followUpReviewDate = null)) }) {
                                Text("Clear", color = colors.danger)
                            }
                        }
                        Button(
                            onClick = {
                                if (readOnly) return@Button
                                val cal = Calendar.getInstance()
                                details.followUpReviewDate?.let { cal.timeInMillis = it }
                                DatePickerDialog(context, { _, y, m, d ->
                                    cal.set(y, m, d)
                                    onUpdateDetails(details.copy(followUpReviewDate = cal.timeInMillis))
                                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                            },
                            enabled = !readOnly,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Select Date")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PriceDialog(
    initialCost: Double,
    variantLabel: String?,
    strings: RestorativeStrings,
    colors: AppColors,
    onDismiss: () -> Unit,
    onOverride: (Double?) -> Unit
) {
    var text by remember { mutableStateOf(if (initialCost > 0.0) initialCost.toInt().toString() else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit price", fontWeight = FontWeight.Bold, color = colors.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                variantLabel?.let {
                    Text("Variant: $it", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.all { c -> c.isDigit() }) text = it },
                    label = { Text("Price") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onOverride(text.toDoubleOrNull()) },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text("Save", color = colors.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textMuted)
            }
        },
        containerColor = colors.surface
    )
}

@Composable
fun TextEditDialog(
    title: String,
    initialValue: String,
    singleLine: Boolean,
    maxLines: Int,
    strings: RestorativeStrings,
    colors: AppColors,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold, color = colors.text) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = singleLine,
                maxLines = maxLines,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(text) },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text("Save", color = colors.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textMuted)
            }
        },
        containerColor = colors.surface
    )
}

@Composable
fun CancelProcedureDialog(
    strings: RestorativeStrings,
    colors: AppColors,
    onDismiss: () -> Unit,
    onConfirm: (Double, String) -> Unit
) {
    var retainedText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cancel procedure", fontWeight = FontWeight.Bold, color = colors.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = retainedText,
                    onValueChange = { if (it.all { c -> c.isDigit() }) retainedText = it },
                    label = { Text("Retained amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Reason") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val retained = retainedText.toDoubleOrNull() ?: 0.0
                    onConfirm(retained, noteText)
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.danger)
            ) {
                Text("Confirm", color = colors.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Keep procedure", color = colors.textMuted)
            }
        },
        containerColor = colors.surface
    )
}
