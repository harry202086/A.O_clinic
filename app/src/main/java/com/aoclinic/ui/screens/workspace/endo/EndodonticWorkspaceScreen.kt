package com.aoclinic.ui.screens.workspace.endo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.domain.*
import com.aoclinic.domain.anatomy.FdiAnatomyRegistry
import com.aoclinic.ui.components.map.ToothAnatomyType
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceUiState
import com.aoclinic.ui.screens.workspace.components.WorkspaceContextBar
import com.aoclinic.ui.screens.workspace.components.cancelEnabled
import com.aoclinic.ui.theme.EndoStrings
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.AppColors
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun EndodonticWorkspaceScreen(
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
    val strings = LocalStrings.current.endo
    val generalStrings = LocalStrings.current
    val details = (uiState.procedureDetails as? ProcedureDetails.RctDetails) ?: ProcedureDetails.RctDetails()
    val readOnly = !uiState.canEdit

    var selectedTab by remember { mutableIntStateOf(0) }
    var showPriceDialog by remember { mutableStateOf(false) }
    var showNotesDialog by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var showAccessStatusSheet by remember { mutableStateOf(false) }
    var activeFieldDialog by remember {
        mutableStateOf<Triple<String, String, (String) -> Unit>?>(null)
    }
    var activeCanalDeleteTarget by remember { mutableStateOf<Pair<String, ProcedureDetails.RctDetails.Canal>?>(null) }
    var showAddCanalSheet by remember { mutableStateOf(false) }

    // Current visit session management
    val currentVisitId = uiState.canonicalContext?.visitId?.takeIf { it.isNotBlank() } ?: uiState.visit?.id?.takeIf { it.isNotBlank() } ?: ""
    val hasRealVisit = currentVisitId.isNotBlank()
    val sortedSessions = remember(details.sessions) { details.sessions.sortedBy { it.date } }
    val existingSession = sortedSessions.find { it.visitId == currentVisitId }
    val currentSession = existingSession ?: TreatmentSession(
        visitId = currentVisitId,
        date = System.currentTimeMillis(),
        doctorId = "",
        doctorName = "",
    )

    fun updateCurrentSessionPhases(newPhases: List<String>) {
        if (!hasRealVisit) return
        val updatedSession = currentSession.copy(phases = newPhases)
        val newSessions = if (existingSession == null) {
            details.sessions + updatedSession
        } else {
            details.sessions.map { if (it.visitId == currentVisitId) updatedSession else it }
        }
        onUpdateDetails(details.copy(sessions = newSessions))
    }

    // Tooth and Anatomy
    val toothNumber = uiState.canonicalContext?.toothNumber ?: 0
    val anatomySpec = remember(toothNumber) { FdiAnatomyRegistry.getSpec(toothNumber) }
    val anatomyLabel = when {
        toothNumber == 0 -> strings.tooth_generic
        anatomySpec.isDeciduous -> strings.tooth_deciduous
        anatomySpec.anatomyType == ToothAnatomyType.MOLAR -> strings.tooth_molar
        anatomySpec.anatomyType == ToothAnatomyType.PREMOLAR -> strings.tooth_premolar
        anatomySpec.anatomyType == ToothAnatomyType.CANINE -> strings.tooth_canine
        anatomySpec.anatomyType == ToothAnatomyType.INCISOR -> strings.tooth_incisor
        else -> strings.tooth_generic
    }

    val currentSessionIndex = sortedSessions.indexOfFirst { it.visitId == currentVisitId }
    val sessionNumber = if (currentSessionIndex >= 0) currentSessionIndex + 1 else sortedSessions.size + 1
    val totalSessionsCount = if (currentSessionIndex >= 0) sortedSessions.size else sortedSessions.size + 1

    val createdAt = uiState.visit?.visitDate ?: System.currentTimeMillis()
    val daysOpen = ((System.currentTimeMillis() - createdAt) / (1000 * 60 * 60 * 24)).toInt()
    val openDaysText = if (daysOpen <= 0) strings.open_today else String.format(Locale.getDefault(), strings.open_for_days_format, daysOpen)

    val diagnosisText = if (uiState.diagnosisNames.isEmpty()) {
        strings.no_diagnosis
    } else {
        String.format(Locale.getDefault(), strings.diagnosis_prefix, uiState.diagnosisNames.joinToString(strings.list_separator))
    }

    val procedureType = uiState.canonicalContext?.procedureType ?: ProcedureType.RCT
    val procedureName = getLocalizedProcedureName(procedureType, generalStrings)

    val allCanals = details.canals
    val totalCanalsCount = allCanals.size
    val obturatedCount = allCanals.count { it.obturated }
    val measuredCanalsCount = allCanals.count { it.workingLengthMm.isNotBlank() || it.refPoint.isNotBlank() || it.maf.isNotBlank() }

    val obturationComplete = (totalCanalsCount > 0) && (obturatedCount == totalCanalsCount)
    val restorationDone = details.postAndCore?.done == true
    val canComplete = obturationComplete && restorationDone && uiState.currentRecord?.status != RecordStatus.COMPLETED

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
                // Row One
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = uiState.patient?.name ?: "",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp),
                        color = colors.text
                    )
                    IconButton(onClick = onBack, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowBack,
                            contentDescription = generalStrings.back,
                            tint = colors.text,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Row Two
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val visitDateStr = uiState.visit?.visitDate?.let {
                        SimpleDateFormat("d MMMM", Locale.getDefault()).format(Date(it))
                    } ?: ""
                    Text(
                        text = String.format(Locale.getDefault(), strings.visit_with_date, visitDateStr),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = colors.textMuted
                    )

                    if (uiState.syncStatus == "SYNCED") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = colors.primary.copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(colors.success, CircleShape)
                                )
                                Text(
                                    text = generalStrings.synced,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    color = colors.primary
                                )
                            }
                        }
                    }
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
                    // Cancel button
                    if (canOfferCancel) {
                        OutlinedButton(
                            onClick = {
                                if (uiState.isLoading) return@OutlinedButton
                                showCancelDialog = true
                            },
                            enabled = cancelEnabled(uiState.canDelete),
                            modifier = Modifier
                                .widthIn(min = 72.dp)
                                .heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.5f))
                        ) {
                            Text(strings.cancel, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = colors.danger, maxLines = 1)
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
                        // Finish treatment button
                        OutlinedButton(
                            onClick = onComplete,
                            enabled = !uiState.isLoading && canComplete && !readOnly,
                            modifier = Modifier
                                .widthIn(min = 132.dp)
                                .heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.outline)
                        ) {
                            Text(
                                text = strings.finish_treatment,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = if (canComplete && !readOnly) colors.text else colors.textMuted,
                                maxLines = 1
                            )
                        }

                        // Save primary button
                        Button(
                            onClick = onSaveActive,
                            enabled = !uiState.isLoading && (uiState.canCreate || uiState.canEdit) && !readOnly,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = strings.save,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    color = colors.onPrimary
                                )
                                Text(
                                    text = strings.keep_open,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                    color = colors.onPrimary.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }
            }
        },
        containerColor = colors.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (uiState.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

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

                // Closed visit notice if applicable
                if (uiState.isFromHistoricalLookup) {
                    item {
                        val dateStr = uiState.historicalVisitDate?.let { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it)) } ?: ""
                        val msg = String.format(Locale.US, generalStrings.procedureGroup.completed_cancel_info, dateStr)
                        Surface(
                            color = colors.surfaceAlt,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // SUMMARY CARD
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        border = BorderStroke(0.5.dp, colors.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Left Column: Price
                            Column(
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = strings.procedure_value,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    color = colors.textMuted
                                )
                                if (uiState.resolvedCost > 0.0) {
                                    Text(
                                        text = String.format(Locale.getDefault(), "%,.0f %s", uiState.resolvedCost, generalStrings.currency),
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
                                        color = colors.text
                                    )
                                    if (uiState.manualCostOverride != null) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = colors.surfaceAlt
                                        ) {
                                            Text(
                                                text = strings.custom_chip,
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                                color = colors.primary,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    uiState.selectedVariant?.let { variant ->
                                        Text(
                                            text = String.format(Locale.getDefault(), strings.list_price_format, variant.label),
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                            color = colors.textMuted
                                        )
                                    }
                                } else {
                                    Text(
                                        text = strings.unpriced,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                        color = colors.textMuted
                                    )
                                }
                                TextButton(
                                    onClick = { showPriceDialog = true },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.height(24.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(12.dp), tint = colors.primary)
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.edit_price, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = colors.primary)
                                }
                            }

                            // Middle Column: Info (Aligned Right)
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
                                    text = String.format(Locale.getDefault(), "${strings.session_of_format} · %s", sessionNumber, totalSessionsCount, openDaysText),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = colors.textMuted,
                                    textAlign = TextAlign.Right
                                )
                                Text(
                                    text = diagnosisText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = colors.textMuted,
                                    textAlign = TextAlign.Right
                                )
                            }

                            // Right Side: Tooth Badge (44x44)
                            Surface(
                                modifier = Modifier.size(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = colors.surfaceAlt
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = if (toothNumber > 0) toothNumber.toString() else "—",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                                        color = colors.text
                                    )
                                    Text(
                                        text = anatomyLabel,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                        color = colors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }

                // SESSION CARD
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
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = String.format(Locale.getDefault(), "${strings.session_of_format} · %s", sessionNumber, totalSessionsCount, String.format(Locale.getDefault(), strings.session_phases_count_format, 4)),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    color = colors.textMuted
                                )
                                Text(
                                    text = strings.this_session,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    color = colors.text
                                )
                            }

                            // Four Phase Chips Row
                            val phaseCodes = listOf("ACCESS", "BIOMECHANICAL", "OBTURATION", "RESTORATION")
                            val phaseLabels = listOf(strings.phase_access, strings.phase_biomech, strings.phase_obturation, strings.phase_restoration)
                            val currentPhases = currentSession.phases

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                phaseCodes.indices.forEach { idx ->
                                    val code = phaseCodes[idx]
                                    val label = phaseLabels[idx]
                                    val selected = currentPhases.contains(code)

                                    Surface(
                                        onClick = {
                                            if (!readOnly) {
                                                val updated = if (selected) currentPhases - code else currentPhases + code
                                                updateCurrentSessionPhases(updated)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp),
                                        shape = RoundedCornerShape(17.dp),
                                        color = if (selected) colors.primary.copy(alpha = 0.14f) else colors.surfaceAlt,
                                        border = BorderStroke(
                                            width = if (selected) 1.dp else 0.5.dp,
                                            color = if (selected) colors.primary.copy(alpha = 0.35f) else colors.outline
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(12.dp),
                                                    tint = colors.primary
                                                )
                                                Spacer(Modifier.width(2.dp))
                                            }
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
                                                color = if (selected) colors.primary else colors.textMuted,
                                                maxLines = 2,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }

                            // Previous sessions line
                            val earlierSessions = sortedSessions.filter { it.visitId != currentVisitId }
                            if (earlierSessions.isNotEmpty()) {
                                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                                val earlierTexts = earlierSessions.mapIndexed { index, sess ->
                                    val dateStr = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(sess.date))
                                    val phaseNames = sess.phases.map { code ->
                                        when (code) {
                                            "ACCESS" -> strings.phase_access
                                            "BIOMECHANICAL" -> strings.phase_biomech
                                            "OBTURATION" -> strings.phase_obturation
                                            "RESTORATION" -> strings.phase_restoration
                                            else -> code
                                        }
                                    }
                                    if (phaseNames.isNotEmpty()) {
                                        String.format(Locale.getDefault(), strings.session_label_phases_format, index + 1, dateStr, phaseNames.joinToString(strings.list_separator))
                                    } else {
                                        String.format(Locale.getDefault(), strings.session_label_format, index + 1, dateStr)
                                    }
                                }
                                Text(
                                    text = earlierTexts.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    color = colors.textMuted,
                                    textAlign = TextAlign.Right,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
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
                                val tabLabels = listOf(strings.tab_access, strings.tab_biomech, strings.tab_obturation, strings.tab_restoration)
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

                        // Meta row under tab strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val counterText = when (selectedTab) {
                                0 -> String.format(Locale.getDefault(), strings.canals_discovered_format, totalCanalsCount)
                                1 -> String.format(Locale.getDefault(), strings.measured_count_format, totalCanalsCount, measuredCanalsCount)
                                2 -> String.format(Locale.getDefault(), strings.obturated_of_canals_format, obturatedCount, totalCanalsCount)
                                3 -> when {
                                    !obturationComplete -> strings.waiting_obturation
                                    !restorationDone -> strings.waiting_restoration
                                    else -> strings.ready_to_finish
                                }
                                else -> ""
                            }
                            Text(
                                text = counterText,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = colors.textMuted
                            )
                            Text(
                                text = String.format(Locale.getDefault(), strings.stage_of_format, selectedTab + 1),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = colors.textMuted
                            )
                        }
                    }
                }

                // TAB CONTENT
                item {
                    when (selectedTab) {
                        0 -> TabAccessContent(
                            details = details,
                            readOnly = readOnly,
                            strings = strings,
                            colors = colors,
                            onUpdateDetails = onUpdateDetails,
                            onOpenFieldDialog = { title, value, callback -> activeFieldDialog = Triple(title, value, callback) },
                            onOpenAccessStatusSheet = { showAccessStatusSheet = true },
                            onDeleteCanal = { rootName, canal -> activeCanalDeleteTarget = Pair(rootName, canal) },
                            onAddCanal = { showAddCanalSheet = true }
                        )
                        1 -> TabBiomechContent(
                            details = details,
                            readOnly = readOnly,
                            strings = strings,
                            colors = colors,
                            onUpdateDetails = onUpdateDetails,
                            onOpenFieldDialog = { title, value, callback -> activeFieldDialog = Triple(title, value, callback) }
                        )
                        2 -> TabObturationContent(
                            details = details,
                            readOnly = readOnly,
                            strings = strings,
                            colors = colors,
                            onUpdateDetails = onUpdateDetails,
                            onOpenFieldDialog = { title, value, callback -> activeFieldDialog = Triple(title, value, callback) }
                        )
                        3 -> TabRestorationContent(
                            details = details,
                            readOnly = readOnly,
                            strings = strings,
                            colors = colors,
                            onUpdateDetails = onUpdateDetails,
                            onOpenFieldDialog = { title, value, callback -> activeFieldDialog = Triple(title, value, callback) }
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
                                    Text(strings.edit_notes, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = colors.primary)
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
                                            text = strings.shared_chip,
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                            color = colors.primary,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = strings.notes_card,
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                        color = colors.text
                                    )
                                }
                            }

                            if (details.notes.isBlank()) {
                                Text(
                                    text = strings.no_notes,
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
                                text = strings.notes_footnote,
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

    // DIALOGS & SHEETS
    if (showPriceDialog) {
        PriceDialog(
            initialCost = uiState.resolvedCost,
            variantLabel = uiState.selectedVariant?.label,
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
            title = strings.notes_card,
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

    activeFieldDialog?.let { (title, initial, callback) ->
        TextEditDialog(
            title = title,
            initialValue = initial,
            singleLine = true,
            maxLines = 1,
            strings = strings,
            colors = colors,
            suggestions = uiState.fieldSuggestions[suggestionKeyFor(title, strings)].orEmpty(),
            onDismiss = { activeFieldDialog = null },
            onSave = { newVal ->
                callback(newVal)
                activeFieldDialog = null
            }
        )
    }

    if (showAccessStatusSheet) {
        AccessStatusSheet(
            strings = strings,
            colors = colors,
            onDismiss = { showAccessStatusSheet = false },
            onSelect = { status ->
                onUpdateDetails(details.copy(accessComplete = status))
                showAccessStatusSheet = false
            }
        )
    }

    activeCanalDeleteTarget?.let { (rootName, canal) ->
        CanalDeleteDialog(
            canal = canal,
            strings = strings,
            colors = colors,
            onDismiss = { activeCanalDeleteTarget = null },
            onConfirm = {
                val updatedRoots = details.effectiveRootCanals.map { root ->
                    if (root.rootName == rootName) {
                        root.copy(canals = root.canals.filter { it.name != canal.name })
                    } else root
                }
                onUpdateDetails(details.withRootCanals(updatedRoots))
                activeCanalDeleteTarget = null
            }
        )
    }

    if (showAddCanalSheet) {
        AddCanalSheet(
            details = details,
            strings = strings,
            colors = colors,
            onDismiss = { showAddCanalSheet = false },
            onAdd = { rootName, code ->
                val newCanal = ProcedureDetails.RctDetails.Canal(name = code, isCustom = true)
                val updatedRoots = if (details.effectiveRootCanals.any { it.rootName == rootName }) {
                    details.effectiveRootCanals.map { root ->
                        if (root.rootName == rootName) root.copy(canals = root.canals + newCanal) else root
                    }
                } else {
                    details.effectiveRootCanals + ProcedureDetails.RctDetails.RootCanalConfig(rootName = rootName, canals = listOf(newCanal))
                }
                onUpdateDetails(details.withRootCanals(updatedRoots))
                showAddCanalSheet = false
            }
        )
    }

    if (showCancelDialog) {
        CancelProcedureDialog(
            isLoading = uiState.isLoading,
            strings = strings,
            colors = colors,
            onDismiss = { showCancelDialog = false },
            onConfirm = { retained, note ->
                onCancel(retained, note)
                showCancelDialog = false
            }
        )
    }
}

// ---------------------------------------------------------
// TAB 1: ACCESS CAVITY
// ---------------------------------------------------------
@Composable
fun TabAccessContent(
    details: ProcedureDetails.RctDetails,
    readOnly: Boolean,
    strings: EndoStrings,
    colors: AppColors,
    onUpdateDetails: (ProcedureDetails) -> Unit,
    onOpenFieldDialog: (String, String, (String) -> Unit) -> Unit,
    onOpenAccessStatusSheet: () -> Unit,
    onDeleteCanal: (String, ProcedureDetails.RctDetails.Canal) -> Unit,
    onAddCanal: () -> Unit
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.access_card,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = colors.text
                )

                FieldRow(
                    label = strings.access_type,
                    value = details.accessType.ifBlank { strings.unset },
                    readOnly = readOnly,
                    colors = colors,
                    onClick = {
                        onOpenFieldDialog(strings.access_type, details.accessType) { newVal ->
                            onUpdateDetails(details.copy(accessType = newVal))
                        }
                    }
                )

                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)

                val statusText = when (details.accessComplete) {
                    true -> strings.access_complete
                    false -> strings.access_incomplete
                    null -> strings.unset
                }
                FieldRow(
                    label = strings.access_status,
                    value = statusText,
                    readOnly = readOnly,
                    colors = colors,
                    onClick = { if (!readOnly) onOpenAccessStatusSheet() }
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = String.format(Locale.getDefault(), strings.canals_and_roots_format, details.canals.size, details.effectiveRootCanals.size),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = colors.textMuted
                    )
                    Text(
                        text = strings.canals_card,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = colors.text
                    )
                }

                if (details.effectiveRootCanals.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(strings.no_canals, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = colors.textMuted)
                    }
                } else {
                    details.effectiveRootCanals.forEach { root ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = root.rootName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    color = colors.text
                                )
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(colors.primary, CircleShape)
                                )
                            }

                            if (root.rootName == "Unspecified Root (Legacy)") {
                                Text(
                                    text = strings.legacy_canals_note,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                    color = colors.textMuted,
                                    textAlign = TextAlign.Right,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            root.canals.forEach { canal ->
                                CanalRowCard(
                                    canal = canal,
                                    readOnly = readOnly,
                                    strings = strings,
                                    colors = colors,
                                    onDelete = { onDeleteCanal(root.rootName, canal) }
                                )
                            }
                        }
                    }
                }

                if (!readOnly) {
                    Surface(
                        onClick = onAddCanal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.add_canal,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = colors.primary
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp), tint = colors.primary)
                        }
                    }
                }

                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                Text(
                    text = strings.access_footnote,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun CanalRowCard(
    canal: ProcedureDetails.RctDetails.Canal,
    readOnly: Boolean,
    strings: EndoStrings,
    colors: AppColors,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceAlt,
        border = BorderStroke(0.5.dp, colors.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!readOnly) {
                IconButton(onClick = onDelete, modifier = Modifier.size(18.dp)) {
                    Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(16.dp), tint = colors.danger)
                }
            } else {
                Spacer(Modifier.width(18.dp))
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.primary
            ) {
                Box(
                    modifier = Modifier.size(width = 32.dp, height = 22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = canal.name,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        ),
                        color = colors.onPrimary
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------
// TAB 2: BIOMECHANICAL
// ---------------------------------------------------------
@Composable
fun TabBiomechContent(
    details: ProcedureDetails.RctDetails,
    readOnly: Boolean,
    strings: EndoStrings,
    colors: AppColors,
    onUpdateDetails: (ProcedureDetails) -> Unit,
    onOpenFieldDialog: (String, String, (String) -> Unit) -> Unit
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.prep_card,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = colors.text
                )

                FieldRow(
                    label = strings.rotary,
                    value = details.rotarySystem.ifBlank { strings.unset },
                    readOnly = readOnly,
                    colors = colors,
                    onClick = {
                        onOpenFieldDialog(strings.rotary, details.rotarySystem) { newVal ->
                            onUpdateDetails(details.copy(rotarySystem = newVal))
                        }
                    }
                )
                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                FieldRow(
                    label = strings.apex_locator,
                    value = details.apexLocator.ifBlank { strings.unset },
                    readOnly = readOnly,
                    colors = colors,
                    onClick = {
                        onOpenFieldDialog(strings.apex_locator, details.apexLocator) { newVal ->
                            onUpdateDetails(details.copy(apexLocator = newVal))
                        }
                    }
                )
                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                FieldRow(
                    label = strings.irrigation,
                    value = details.irrigation.ifBlank { strings.unset },
                    readOnly = readOnly,
                    colors = colors,
                    onClick = {
                        onOpenFieldDialog(strings.irrigation, details.irrigation) { newVal ->
                            onUpdateDetails(details.copy(irrigation = newVal))
                        }
                    }
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = String.format(Locale.getDefault(), strings.canals_count_format, details.canals.size),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = colors.textMuted
                    )
                    Text(
                        text = strings.wl_card,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = colors.text
                    )
                }

                if (details.canals.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(strings.no_canals, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = colors.textMuted)
                    }
                } else {
                    details.effectiveRootCanals.forEach { root ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = root.rootName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    color = colors.text
                                )
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(colors.primary, CircleShape)
                                )
                            }

                            root.canals.forEach { canal ->
                                BiomechCanalCard(
                                    canal = canal,
                                    readOnly = readOnly,
                                    strings = strings,
                                    colors = colors,
                                    onUpdateCanal = { updatedCanal ->
                                        val updatedRoots = details.effectiveRootCanals.map { r ->
                                            if (r.rootName == root.rootName) {
                                                r.copy(canals = r.canals.map { c -> if (c.name == canal.name) updatedCanal else c })
                                            } else r
                                        }
                                        onUpdateDetails(details.withRootCanals(updatedRoots))
                                    },
                                    onOpenFieldDialog = onOpenFieldDialog
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BiomechCanalCard(
    canal: ProcedureDetails.RctDetails.Canal,
    readOnly: Boolean,
    strings: EndoStrings,
    colors: AppColors,
    onUpdateCanal: (ProcedureDetails.RctDetails.Canal) -> Unit,
    onOpenFieldDialog: (String, String, (String) -> Unit) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceAlt,
        border = BorderStroke(0.5.dp, colors.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (canal.obturated) strings.obturated else strings.not_obturated,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 10.sp,
                        color = if (canal.obturated) colors.success else colors.textMuted
                    )
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.primary
                ) {
                    Box(
                        modifier = Modifier.size(width = 32.dp, height = 22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = canal.name,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            ),
                            color = colors.onPrimary
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = colors.surface,
                border = BorderStroke(0.5.dp, colors.outline)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InlineFieldItem(
                        label = strings.maf,
                        value = canal.maf,
                        modifier = Modifier.weight(1f),
                        readOnly = readOnly,
                        colors = colors,
                        onClick = {
                            onOpenFieldDialog(strings.maf, canal.maf) { newVal ->
                                onUpdateCanal(canal.copy(maf = newVal))
                            }
                        }
                    )
                    VerticalDivider(modifier = Modifier.height(36.dp), color = colors.outline, thickness = 1.dp)
                    InlineFieldItem(
                        label = strings.ref_point,
                        value = canal.refPoint,
                        modifier = Modifier.weight(1f),
                        readOnly = readOnly,
                        colors = colors,
                        onClick = {
                            onOpenFieldDialog(strings.ref_point, canal.refPoint) { newVal ->
                                onUpdateCanal(canal.copy(refPoint = newVal))
                            }
                        }
                    )
                    VerticalDivider(modifier = Modifier.height(36.dp), color = colors.outline, thickness = 1.dp)
                    InlineFieldItem(
                        label = strings.wl,
                        value = canal.workingLengthMm,
                        modifier = Modifier.weight(1f),
                        readOnly = readOnly,
                        colors = colors,
                        onClick = {
                            onOpenFieldDialog(strings.wl, canal.workingLengthMm) { newVal ->
                                onUpdateCanal(canal.copy(workingLengthMm = newVal))
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun InlineFieldItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    readOnly: Boolean,
    colors: AppColors,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clickable(enabled = !readOnly, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
            color = colors.textMuted
        )
        Text(
            text = value.ifBlank { "—" },
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
            color = if (value.isNotBlank()) colors.text else colors.textMuted
        )
    }
}

// ---------------------------------------------------------
// TAB 3: OBTURATION
// ---------------------------------------------------------
@Composable
fun TabObturationContent(
    details: ProcedureDetails.RctDetails,
    readOnly: Boolean,
    strings: EndoStrings,
    colors: AppColors,
    onUpdateDetails: (ProcedureDetails) -> Unit,
    onOpenFieldDialog: (String, String, (String) -> Unit) -> Unit
) {
    val allCanals = details.canals
    val totalY = allCanals.size
    val obturatedX = allCanals.count { it.obturated }
    val progressFraction = if (totalY > 0) obturatedX.toFloat() / totalY.toFloat() else 0f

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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.obturation_card,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = colors.text
                )

                FieldRow(
                    label = strings.technique,
                    value = details.obturationType.ifBlank { strings.unset },
                    readOnly = readOnly,
                    colors = colors,
                    onClick = {
                        onOpenFieldDialog(strings.technique, details.obturationType) { newVal ->
                            onUpdateDetails(details.copy(obturationType = newVal))
                        }
                    }
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = String.format(Locale.getDefault(), strings.obturated_of_format, obturatedX, totalY),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = colors.textMuted
                    )
                    Text(
                        text = strings.obturation_status_card,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = colors.text
                    )
                }

                if (totalY > 0) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp),
                        shape = RoundedCornerShape(2.dp),
                        color = colors.surfaceAlt
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(progressFraction)
                                    .background(colors.primary)
                            )
                        }
                    }
                }

                if (allCanals.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(strings.no_canals, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = colors.textMuted)
                    }
                } else {
                    details.effectiveRootCanals.forEach { root ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = root.rootName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    color = colors.text
                                )
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(colors.primary, CircleShape)
                                )
                            }

                            root.canals.forEach { canal ->
                                ObturationCanalRow(
                                    canal = canal,
                                    readOnly = readOnly,
                                    strings = strings,
                                    colors = colors,
                                    onUpdateCanal = { updatedCanal ->
                                        val updatedRoots = details.effectiveRootCanals.map { r ->
                                            if (r.rootName == root.rootName) {
                                                r.copy(canals = r.canals.map { c -> if (c.name == canal.name) updatedCanal else c })
                                            } else r
                                        }
                                        onUpdateDetails(details.withRootCanals(updatedRoots))
                                    },
                                    onOpenFieldDialog = onOpenFieldDialog
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                Text(
                    text = strings.obturation_footnote,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun ObturationCanalRow(
    canal: ProcedureDetails.RctDetails.Canal,
    readOnly: Boolean,
    strings: EndoStrings,
    colors: AppColors,
    onUpdateCanal: (ProcedureDetails.RctDetails.Canal) -> Unit,
    onOpenFieldDialog: (String, String, (String) -> Unit) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceAlt,
        border = BorderStroke(0.5.dp, colors.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (canal.obturated) strings.obturated else strings.not_obturated,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = colors.textMuted
                )
                Switch(
                    checked = canal.obturated,
                    onCheckedChange = { checked ->
                        if (!readOnly) onUpdateCanal(canal.copy(obturated = checked))
                    },
                    enabled = !readOnly,
                    colors = SwitchDefaults.colors(checkedThumbColor = colors.primary, checkedTrackColor = colors.primary.copy(alpha = 0.3f))
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.clickable(
                        enabled = !readOnly,
                        onClick = {
                            onOpenFieldDialog(strings.master_cone_label, canal.masterCone) { newVal ->
                                onUpdateCanal(canal.copy(masterCone = newVal))
                            }
                        }
                    )
                ) {
                    Text(
                        text = strings.master_cone_label,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = colors.textMuted
                    )
                    Text(
                        text = canal.masterCone.ifBlank { "—" },
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = if (canal.masterCone.isNotBlank()) colors.text else colors.textMuted
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.primary
                ) {
                    Box(
                        modifier = Modifier.size(width = 32.dp, height = 22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = canal.name,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            ),
                            color = colors.onPrimary
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------
// TAB 4: FINAL RESTORATION
// ---------------------------------------------------------
@Composable
fun TabRestorationContent(
    details: ProcedureDetails.RctDetails,
    readOnly: Boolean,
    strings: EndoStrings,
    colors: AppColors,
    onUpdateDetails: (ProcedureDetails) -> Unit,
    onOpenFieldDialog: (String, String, (String) -> Unit) -> Unit
) {
    val postAndCore = details.postAndCore ?: ProcedureDetails.RctDetails.PostCoreData()
    val allCanals = details.canals
    val totalCanals = allCanals.size
    val obturatedCount = allCanals.count { it.obturated }
    val masterConeCount = allCanals.count { it.masterCone.isNotBlank() }

    val obturationSatisfied = totalCanals > 0 && obturatedCount == totalCanals
    val masterConeSatisfied = totalCanals > 0 && masterConeCount == totalCanals
    val restorationSatisfied = postAndCore.done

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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.restoration_card,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = colors.text
                )

                FieldRow(
                    label = strings.post_type,
                    value = postAndCore.postType.ifBlank { strings.unset },
                    readOnly = readOnly,
                    colors = colors,
                    onClick = {
                        onOpenFieldDialog(strings.post_type, postAndCore.postType) { newVal ->
                            onUpdateDetails(details.copy(postAndCore = postAndCore.copy(postType = newVal)))
                        }
                    }
                )
                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                FieldRow(
                    label = strings.core_material,
                    value = postAndCore.coreMaterial.ifBlank { strings.unset },
                    readOnly = readOnly,
                    colors = colors,
                    onClick = {
                        onOpenFieldDialog(strings.core_material, postAndCore.coreMaterial) { newVal ->
                            onUpdateDetails(details.copy(postAndCore = postAndCore.copy(coreMaterial = newVal)))
                        }
                    }
                )
                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Switch(
                        checked = postAndCore.done,
                        onCheckedChange = { checked ->
                            if (!readOnly) onUpdateDetails(details.copy(postAndCore = postAndCore.copy(done = checked)))
                        },
                        enabled = !readOnly,
                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary, checkedTrackColor = colors.primary.copy(alpha = 0.3f))
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (postAndCore.done) strings.done else strings.not_done,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            color = colors.textMuted
                        )
                        Text(
                            text = strings.restoration_done_row,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = colors.text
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.readiness_card,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = colors.text
                )

                ReadinessRow(
                    label = strings.readiness_obturation,
                    statusText = String.format(Locale.getDefault(), strings.obturated_of_format, obturatedCount, totalCanals),
                    satisfied = obturationSatisfied,
                    colors = colors
                )
                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                ReadinessRow(
                    label = strings.readiness_master_cone,
                    statusText = String.format(Locale.getDefault(), strings.obturated_of_format, masterConeCount, totalCanals),
                    satisfied = masterConeSatisfied,
                    colors = colors
                )
                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                ReadinessRow(
                    label = strings.readiness_restoration,
                    statusText = if (restorationSatisfied) strings.done else strings.not_done,
                    satisfied = restorationSatisfied,
                    colors = colors
                )

                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                Text(
                    text = strings.restoration_footnote,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun ReadinessRow(
    label: String,
    statusText: String,
    satisfied: Boolean,
    colors: AppColors
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(20.dp),
            shape = CircleShape,
            color = if (satisfied) colors.success.copy(alpha = 0.15f) else colors.surfaceAlt
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (satisfied) Icons.Rounded.Check else Icons.Rounded.Remove,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = if (satisfied) colors.success else colors.textMuted
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                color = colors.text
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = colors.textMuted
            )
        }
    }
}

// ---------------------------------------------------------
// REUSABLE COMPONENTS & DIALOGS
// ---------------------------------------------------------
@Composable
fun FieldRow(
    label: String,
    value: String,
    readOnly: Boolean,
    colors: AppColors,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(enabled = !readOnly, onClick = onClick),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.ChevronLeft,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = colors.textMuted
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                color = colors.text,
                textAlign = TextAlign.Left
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = colors.textMuted,
                textAlign = TextAlign.Right
            )
        }
    }
}

@Composable
fun PriceDialog(
    initialCost: Double,
    variantLabel: String?,
    strings: EndoStrings,
    colors: AppColors,
    onDismiss: () -> Unit,
    onOverride: (Double?) -> Unit
) {
    var textValue by remember { mutableStateOf(if (initialCost > 0) initialCost.toInt().toString() else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(strings.procedure_value, style = MaterialTheme.typography.titleMedium, color = colors.text)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { textValue = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                variantLabel?.let { label ->
                    Text(
                        text = String.format(Locale.getDefault(), strings.list_price_format, label),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = colors.textMuted
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onOverride(null) }) {
                    Text(strings.use_price, color = colors.textMuted)
                }
                Button(
                    onClick = {
                        val parsed = textValue.toDoubleOrNull() ?: 0.0
                        onOverride(parsed)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text(strings.save, color = colors.onPrimary)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel, color = colors.textMuted)
            }
        },
        containerColor = colors.surface
    )
}

private enum class NumberKind { NONE, INTEGER, DECIMAL }

private fun numberKindOf(title: String, strings: EndoStrings): NumberKind = when (title) {
    strings.wl -> NumberKind.DECIMAL
    strings.maf -> NumberKind.INTEGER
    strings.master_cone_label -> NumberKind.DECIMAL
    else -> NumberKind.NONE
}

private fun keepDigits(raw: String) = raw.filter { it.isDigit() }

private fun keepOneSeparator(raw: String, separator: Char): String {
    var used = false
    return buildString {
        raw.forEach { c ->
            if (c.isDigit()) append(c)
            else if (c == separator && !used) { used = true; append(c) }
        }
    }
}

private fun suggestionKeyFor(title: String, strings: EndoStrings): String? = when (title) {
    strings.irrigation -> "irrigation"
    strings.rotary -> "rotary"
    strings.apex_locator -> "apex"
    strings.technique -> "obturation"
    strings.post_type -> "post"
    strings.core_material -> "core"
    else -> null
}

@Composable
fun TextEditDialog(
    title: String,
    initialValue: String,
    singleLine: Boolean,
    maxLines: Int,
    strings: EndoStrings,
    colors: AppColors,
    suggestions: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var value by remember { mutableStateOf(initialValue) }
    val isAccessTypeDialog = title == strings.access_type
    val numberKind = numberKindOf(title, strings)
    val keyboardType = when (numberKind) {
        NumberKind.DECIMAL -> KeyboardType.Decimal
        NumberKind.INTEGER -> KeyboardType.Number
        else -> KeyboardType.Text
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium, color = colors.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isAccessTypeDialog || suggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isAccessTypeDialog) {
                            Surface(
                                onClick = { value = strings.access_suggestion_coronal },
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surfaceAlt
                            ) {
                                Text(
                                    text = strings.access_suggestion_coronal,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = colors.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                onClick = { value = strings.access_suggestion_conventional },
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surfaceAlt
                            ) {
                                Text(
                                    text = strings.access_suggestion_conventional,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = colors.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        suggestions.forEach { sug ->
                            Surface(
                                onClick = { value = sug },
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surfaceAlt
                            ) {
                                Text(
                                    text = sug,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = colors.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = value,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    onValueChange = { typed ->
                        value = when (numberKind) {
                            NumberKind.NONE -> typed
                            NumberKind.INTEGER -> keepDigits(typed)
                            NumberKind.DECIMAL -> keepOneSeparator(typed, '.')
                        }
                    },
                    singleLine = singleLine,
                    maxLines = maxLines,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(value.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text(strings.save, color = colors.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel, color = colors.textMuted)
            }
        },
        containerColor = colors.surface
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccessStatusSheet(
    strings: EndoStrings,
    colors: AppColors,
    onDismiss: () -> Unit,
    onSelect: (Boolean?) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(strings.access_status, style = MaterialTheme.typography.titleMedium, color = colors.text)

            Surface(
                onClick = { onSelect(true) },
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceAlt
            ) {
                Box(modifier = Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.CenterEnd) {
                    Text(strings.access_complete, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = colors.text)
                }
            }
            Surface(
                onClick = { onSelect(false) },
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceAlt
            ) {
                Box(modifier = Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.CenterEnd) {
                    Text(strings.access_incomplete, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = colors.text)
                }
            }
            Surface(
                onClick = { onSelect(null) },
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceAlt
            ) {
                Box(modifier = Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.CenterEnd) {
                    Text(strings.unset, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun CanalDeleteDialog(
    canal: ProcedureDetails.RctDetails.Canal,
    strings: EndoStrings,
    colors: AppColors,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val hasMeasurements = canal.workingLengthMm.isNotBlank() || canal.refPoint.isNotBlank() || canal.maf.isNotBlank() || canal.masterCone.isNotBlank() || canal.obturated

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(String.format(Locale.getDefault(), strings.delete_canal_title, canal.name), style = MaterialTheme.typography.titleMedium, color = colors.text)
        },
        text = {
            Text(
                text = if (hasMeasurements) strings.delete_canal_body else strings.delete_canal_body_plain,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = colors.danger)
            ) {
                Text(strings.delete, color = colors.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel, color = colors.textMuted)
            }
        },
        containerColor = colors.surface
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCanalSheet(
    details: ProcedureDetails.RctDetails,
    strings: EndoStrings,
    colors: AppColors,
    onDismiss: () -> Unit,
    onAdd: (String, String) -> Unit
) {
    val existingRootNames = details.effectiveRootCanals.map { it.rootName }
    var selectedRootName by remember { mutableStateOf(existingRootNames.firstOrNull() ?: strings.new_root) }
    var newRootNameInput by remember { mutableStateOf("") }
    val targetRootName = if (selectedRootName == strings.new_root) newRootNameInput else selectedRootName

    val existingCodes = remember(details) { details.canals.map { it.name.uppercase() }.toSet() }
    val suggestedCode = remember(targetRootName, existingCodes) {
        val candidates = listOf("MB", "MB2", "ML", "DB", "DL", "B", "P", "D", "MAIN")
        candidates.firstOrNull { it !in existingCodes } ?: "C1"
    }
    var canalCodeInput by remember { mutableStateOf(suggestedCode) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(strings.add_canal, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.text)

            Text(strings.root_label, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                existingRootNames.forEach { rName ->
                    val selected = selectedRootName == rName
                    Surface(
                        onClick = { selectedRootName = rName },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) colors.primary.copy(alpha = 0.15f) else colors.surfaceAlt
                    ) {
                        Text(
                            text = rName,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
                            color = if (selected) colors.primary else colors.text,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                val isNewRootSelected = selectedRootName == strings.new_root
                Surface(
                    onClick = { selectedRootName = strings.new_root },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isNewRootSelected) colors.primary.copy(alpha = 0.15f) else colors.surfaceAlt
                ) {
                    Text(
                        text = strings.new_root,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (isNewRootSelected) FontWeight.Bold else FontWeight.Normal),
                        color = if (isNewRootSelected) colors.primary else colors.text,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (selectedRootName == strings.new_root) {
                OutlinedTextField(
                    value = newRootNameInput,
                    onValueChange = { newRootNameInput = it },
                    placeholder = { Text(strings.new_root) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text(strings.canal_code, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
            OutlinedTextField(
                value = canalCodeInput,
                onValueChange = { canalCodeInput = it },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    if (canalCodeInput.isNotBlank() && targetRootName.isNotBlank()) {
                        onAdd(targetRootName, canalCodeInput.trim())
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text(strings.add, color = colors.onPrimary, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun CancelProcedureDialog(
    isLoading: Boolean,
    strings: EndoStrings,
    colors: AppColors,
    onDismiss: () -> Unit,
    onConfirm: (Double, String) -> Unit
) {
    var retainedText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.cancel_dialog_title, fontWeight = FontWeight.Bold, color = colors.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = retainedText,
                    onValueChange = { if (it.all { c -> c.isDigit() }) retainedText = it },
                    label = { Text(strings.retained_amount_hint) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(strings.reason_hint) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isLoading) return@Button
                    val retained = retainedText.toDoubleOrNull() ?: 0.0
                    onConfirm(retained, noteText)
                },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = colors.danger)
            ) {
                Text(strings.confirm_cancellation, color = colors.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.keep_procedure, color = colors.textMuted)
            }
        },
        containerColor = colors.surface
    )
}

private fun ProcedureDetails.RctDetails.withRootCanals(
    roots: List<ProcedureDetails.RctDetails.RootCanalConfig>
) = copy(rootCanals = roots, legacyCanals = null)
