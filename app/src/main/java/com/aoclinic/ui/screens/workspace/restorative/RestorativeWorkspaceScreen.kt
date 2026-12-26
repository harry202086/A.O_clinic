package com.aoclinic.ui.screens.workspace.restorative

import android.app.DatePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import com.aoclinic.domain.pricing.MissingPricePrompt
import com.aoclinic.domain.workspace.OptionPickerSelection
import com.aoclinic.domain.workspace.RestorativeWrites
import com.aoclinic.ui.screens.workspace.components.MissingPriceDialog
import com.aoclinic.ui.screens.workspace.components.WorkspaceContextBar
import com.aoclinic.ui.screens.workspace.components.cancelEnabled
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.RestorativeStrings
import com.aoclinic.ui.theme.v2.AppColors
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

private fun extractSurfaceTokens(text: String, applicable: List<String>): List<String> {
    val tokens = text.lowercase().split(Regex("[^a-z0-9\\u0600-\\u06FF]+"))
    val result = mutableSetOf<String>()
    tokens.forEach { token ->
        when (token) {
            "m", "mesial", "إنسي", "ميزيال" -> if ("M" in applicable) result.add("M")
            "o", "occlusal", "إطباقي", "أوكليزال" -> if ("O" in applicable) result.add("O")
            "d", "distal", "وحشي", "ديستال" -> if ("D" in applicable) result.add("D")
            "b", "buccal", "دهليزي", "بوكال", "شفوي" -> if ("B" in applicable) result.add("B")
            "l", "lingual", "لساني", "حنكي" -> if ("L" in applicable) result.add("L")
            "i", "incisal", "قمي", "قطعي" -> if ("I" in applicable) result.add("I")
            "mod" -> {
                if ("M" in applicable) result.add("M")
                if ("O" in applicable) result.add("O")
                if ("D" in applicable) result.add("D")
            }
            "mo" -> {
                if ("M" in applicable) result.add("M")
                if ("O" in applicable) result.add("O")
            }
            "do" -> {
                if ("D" in applicable) result.add("D")
                if ("O" in applicable) result.add("O")
            }
        }
    }
    return result.toList()
}

fun materialLabelFor(stored: String, variantLabel: String?, strings: RestorativeStrings): String {
    val map = mapOf(
        "COMPOSITE" to strings.mat_composite,
        "AMALGAM" to strings.mat_amalgam,
        "GIC" to strings.mat_gic,
        "RESIN_CEMENT" to strings.mat_resin_cement,
        "IRM" to strings.mat_irm
    )
    val variantKey = stored.materialVariant.uppercase()
    map[variantKey]?.let { return it }
    map[stored.uppercase()]?.let { return it }
    val matchedEnum = FillingMaterial.entries.find {
        it.name.equals(stored, true) || it.variant.equals(stored, true) || it.label.equals(stored, true)
    }
    if (matchedEnum != null) {
        map[matchedEnum.variant.uppercase()]?.let { return it }
        map[matchedEnum.name.uppercase()]?.let { return it }
    }
    if (!variantLabel.isNullOrBlank()) return variantLabel
    return stored
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RestorativeWorkspaceScreen(
    uiState: ProcedureWorkspaceUiState,
    onBack: () -> Unit,
    onSaveActive: () -> Unit,
    onComplete: () -> Unit,
    onCompleteWithPrice: (Double, Boolean) -> Unit = { _, _ -> },
    onClearPriceListFailure: () -> Unit = {},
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
    var showMissingPriceDialog by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val customOnUpdateDetails: (ProcedureDetails) -> Unit = { newDetails ->
        val filling = newDetails as? ProcedureDetails.FillingDetails
        if (filling != null && filling.surfaces.isNotEmpty() && filling.material.isNotBlank()) {
            localError = null
        }
        onUpdateDetails(newDetails)
    }

    var activePickerField by remember { mutableStateOf<String?>(null) } // "shade", "base", "matrix"

    val currentVisitId = uiState.canonicalContext?.visitId?.takeIf { it.isNotBlank() } ?: uiState.visit?.id?.takeIf { it.isNotBlank() } ?: ""
    val hasRealVisit = currentVisitId.isNotBlank()
    val sortedSessions = remember(details.sessions) { details.sessions.sortedBy { it.date } }
    val existingSession = sortedSessions.find { it.visitId == currentVisitId }
    val currentSession = existingSession ?: TreatmentSession(
        visitId = currentVisitId,
        date = System.currentTimeMillis(),
        doctorId = "",
        doctorName = ""
    )

    fun updateCurrentSessionSteps(newSteps: List<String>) {
        if (!hasRealVisit) return
        val updatedSession = currentSession.copy(restorativeSteps = newSteps)
        val newSessions = if (existingSession == null) {
            details.sessions + updatedSession
        } else {
            details.sessions.map { if (it.visitId == currentVisitId) updatedSession else it }
        }
        customOnUpdateDetails(details.copy(sessions = newSessions))
    }

    val toothNumber = uiState.canonicalContext?.toothNumber ?: 0
    val anatomySpec = remember(toothNumber) { FdiAnatomyRegistry.getSpec(toothNumber) }
    val toothTypeLabel = when {
        toothNumber == 0 -> strings.general_badge
        anatomySpec.anatomyType == ToothAnatomyType.MOLAR -> generalStrings.endo.tooth_molar
        anatomySpec.anatomyType == ToothAnatomyType.PREMOLAR -> generalStrings.endo.tooth_premolar
        anatomySpec.anatomyType == ToothAnatomyType.CANINE -> generalStrings.endo.tooth_canine
        anatomySpec.anatomyType == ToothAnatomyType.INCISOR -> generalStrings.endo.tooth_incisor
        else -> strings.general_badge
    }

    val currentSessionIndex = sortedSessions.indexOfFirst { it.visitId == currentVisitId }
    val sessionNumber = if (currentSessionIndex >= 0) currentSessionIndex + 1 else sortedSessions.size + 1
    val totalSessionsCount = if (currentSessionIndex >= 0) sortedSessions.size else sortedSessions.size + 1

    val createdAt = uiState.visit?.visitDate ?: System.currentTimeMillis()
    val daysOpen = ((System.currentTimeMillis() - createdAt) / (1000 * 60 * 60 * 24)).toInt()
    val openDaysText = if (daysOpen <= 0) strings.open_today else String.format(Locale.US, strings.open_for_days_format, daysOpen)

    val diagnosisText = if (uiState.diagnosisNames.isEmpty()) {
        strings.no_diagnosis
    } else {
        String.format(Locale.US, strings.diagnosis_format, uiState.diagnosisNames.joinToString(", "))
    }

    val procedureType = uiState.canonicalContext?.procedureType ?: ProcedureType.FILLING
    val procedureName = getLocalizedProcedureName(procedureType, generalStrings)

    val matchedVariant = uiState.availableVariants.find { it.variant.equals(details.material, true) }
    val resolvedMaterialLabel = materialLabelFor(details.material, matchedVariant?.label, strings)
    val resolvedPrice = uiState.manualCostOverride ?: matchedVariant?.price ?: uiState.resolvedCost
    val priceText = if (matchedVariant != null || uiState.manualCostOverride != null || resolvedPrice > 0.0) {
        String.format(Locale.getDefault(), "%.0f %s", resolvedPrice, generalStrings.currency)
    } else {
        generalStrings.unpriced
    }

    val isAnterior = toothNumber > 0 && toothNumber % 10 <= 3
    val applicableSurfaces = if (isAnterior) listOf("M", "D", "B", "L", "I") else listOf("M", "O", "D", "B", "L")

    val currentMaterialStepsCount = remember(currentSession.restorativeSteps, details.material) {
        val validCodes = stepCodesFor(details.material).toSet()
        currentSession.restorativeSteps.count { it in validCodes }
    }

    val recordStatus = uiState.currentRecord?.status
    val canOfferCancel = recordStatus != null &&
        recordStatus != RecordStatus.CANCELLED &&
        (recordStatus != RecordStatus.COMPLETED || uiState.canCancelCompleted)

    val canSaveOrComplete = !uiState.isLoading && uiState.canCreate && (uiState.currentRecord == null || uiState.canEdit)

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
                // Row 1: Back button, Patient name, Sync pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = colors.text)
                        }
                        Column {
                            Text(
                                text = uiState.patient?.name ?: "",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                                color = colors.text
                            )
                            val visitDateFormatted = uiState.visit?.visitDate?.let {
                                SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(it))
                            } ?: ""
                            Text(
                                text = String.format(Locale.getDefault(), strings.visit_subtitle_format, visitDateFormatted),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = colors.textMuted
                            )
                        }
                    }

                    if (uiState.syncStatus == "SYNCED") {
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = colors.primary.copy(alpha = 0.12f),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(colors.primary, CircleShape)
                                )
                                Text(
                                    text = strings.sync_synced,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                    color = colors.primary
                                )
                            }
                        }
                    }
                }

                // Row 2: Header Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surface,
                    border = BorderStroke(0.5.dp, colors.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Tooth Badge
                        Surface(
                            modifier = Modifier.size(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = colors.primary.copy(alpha = 0.10f)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (toothNumber > 0) "$toothNumber" else strings.general_badge,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                                    color = colors.primary
                                )
                                Text(
                                    text = toothTypeLabel,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                    color = colors.textMuted
                                )
                            }
                        }

                        // Middle Info Column
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = procedureName,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                                color = colors.text
                            )
                            Text(
                                text = String.format(Locale.getDefault(), strings.session_format, sessionNumber, totalSessionsCount, openDaysText),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = colors.textMuted
                            )
                            Text(
                                text = diagnosisText,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = colors.textMuted
                            )
                        }

                        // End Price Column
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = strings.procedure_value_label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                                color = colors.textMuted
                            )
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = priceText,
                                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                                    color = colors.text
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = colors.primary.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = resolvedMaterialLabel,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                        color = colors.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                matchedVariant?.let { v ->
                                    Text(
                                        text = String.format(Locale.getDefault(), strings.list_price_format, String.format(Locale.getDefault(), "%.0f", v.price)),
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                        color = colors.textMuted
                                    )
                                }
                            }

                            TextButton(
                                onClick = { showPriceDialog = true },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(12.dp), tint = colors.primary)
                                Spacer(Modifier.width(4.dp))
                                Text(strings.edit_price, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = colors.primary)
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (uiState.priceListWriteFailed) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = colors.danger.copy(alpha = 0.12f),
                        border = BorderStroke(0.5.dp, colors.danger)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.price_list_write_failed,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = colors.danger,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onClearPriceListFailure,
                                modifier = Modifier.size(20.dp)
                            ) {
                                Icon(Icons.Rounded.Close, null, modifier = Modifier.size(14.dp), tint = colors.danger)
                            }
                        }
                    }
                }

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
                            OutlinedButton(
                                onClick = {
                                    if (details.surfaces.isEmpty() || details.material.isBlank()) {
                                        val err = if (details.surfaces.isEmpty()) strings.validation_missing_surface else strings.validation_missing_material
                                        localError = err
                                    } else {
                                        val priceKey = details.material
                                        val hasPrice = MissingPricePrompt.hasPricedVariant(uiState.availableVariants.map { Pair(it.variant, it.price) }, priceKey)
                                        if (MissingPricePrompt.shouldAsk(hasPrice, uiState.currentRecord?.cost, uiState.manualCostOverride, details.material.isNotBlank())) {
                                            showMissingPriceDialog = true
                                        } else {
                                            onComplete()
                                        }
                                    }
                                },
                                enabled = canSaveOrComplete,
                                modifier = Modifier
                                    .widthIn(min = 132.dp)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.outline)
                            ) {
                                Text(
                                    text = strings.finish_treatment,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                    color = colors.text,
                                    maxLines = 1
                                )
                            }

                            Button(
                                onClick = onSaveActive,
                                enabled = canSaveOrComplete,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
            }
        }
    ) { paddingVals ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingVals)
                .background(colors.background)
        ) {
            if (uiState.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            WorkspaceContextBar(
                canEdit = uiState.canEdit,
                encounterConflict = uiState.encounterConflict,
                validationError = localError ?: uiState.validationError,
                showNextAppointmentPrompt = uiState.showNextAppointmentPrompt,
                onSelectAppointment = onSelectAppointment,
                onDismissNextAppointment = onDismissNextAppointment,
                onClearError = {
                    localError = null
                    onClearError()
                }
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
                            shape = RoundedCornerShape(16.dp),
                            color = colors.surfaceAlt
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp)
                                    .heightIn(min = 60.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val tabLabels = listOf(strings.tab_surfaces, strings.tab_material, strings.tab_steps, strings.tab_notes)
                                val tabNumbers = listOf("01", "02", "03", "04")

                                tabLabels.indices.forEach { idx ->
                                    val active = selectedTab == idx
                                    Surface(
                                        onClick = { selectedTab = idx },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (active) colors.surface else Color.Transparent,
                                        border = if (active) BorderStroke(0.5.dp, colors.outline) else null
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = tabNumbers[idx],
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                                color = if (active) colors.textMuted else colors.textMuted.copy(alpha = 0.6f)
                                            )
                                            Text(
                                                text = tabLabels[idx],
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                                ),
                                                color = if (active) colors.primary else colors.textMuted,
                                                maxLines = 2,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Meta Row under tab strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(Locale.getDefault(), strings.stage_format, selectedTab + 1),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = colors.textMuted
                            )
                            val counterText = when (selectedTab) {
                                0 -> String.format(Locale.getDefault(), strings.counter_format, details.surfaces.size, applicableSurfaces.size)
                                1 -> strings.material_hint
                                2 -> String.format(Locale.getDefault(), strings.steps_count_format, currentMaterialStepsCount, stepCodesFor(details.material).size)
                                3 -> String.format(Locale.getDefault(), strings.complications_format, details.complications.size)
                                else -> ""
                            }
                            Text(
                                text = counterText,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = colors.textMuted
                            )
                        }
                    }
                }

                if (!hasRealVisit) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.surfaceAlt,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.5.dp, colors.outline)
                        ) {
                            Text(
                                text = generalStrings.procedureGroup.no_open_visit,
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodySmall,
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
                            onUpdateDetails = customOnUpdateDetails,
                            matchedVariantLabel = matchedVariant?.label
                        )
                        1 -> RestorativeTabMaterial(
                            details = details,
                            availableVariants = uiState.availableVariants,
                            readOnly = readOnly,
                            strings = strings,
                            colors = colors,
                            onUpdateDetails = customOnUpdateDetails,
                            onOpenPicker = { field -> activePickerField = field }
                        )
                        2 -> RestorativeTabSteps(
                            details = details,
                            currentSession = currentSession,
                            readOnly = readOnly || !hasRealVisit,
                            strings = strings,
                            colors = colors,
                            onUpdateSteps = { updateCurrentSessionSteps(it) }
                        )
                        3 -> Column(
                            modifier = Modifier.fillParentMaxHeight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            RestorativeTabNotes(
                                details = details,
                                readOnly = readOnly,
                                strings = strings,
                                colors = colors,
                                onUpdateDetails = customOnUpdateDetails,
                                onOpenNotesDialog = { showNotesDialog = true }
                            )
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showMissingPriceDialog) {
        MissingPriceDialog(
            title = strings.missing_price_title,
            body = String.format(Locale.getDefault(), strings.missing_price_body_format, resolvedMaterialLabel),
            fieldLabel = strings.missing_price_field,
            saveAsDefaultLabel = strings.missing_price_save_default,
            confirmLabel = strings.missing_price_confirm,
            cancelLabel = strings.cancel,
            invalidLabel = strings.missing_price_invalid,
            currency = generalStrings.currency,
            canSaveAsDefault = uiState.canManagePrices,
            colors = colors,
            onDismiss = { showMissingPriceDialog = false },
            onConfirm = { price, saveAsDefault ->
                showMissingPriceDialog = false
                onCompleteWithPrice(price, saveAsDefault)
            }
        )
    }

    if (showPriceDialog) {
        PriceDialog(
            initialCost = resolvedPrice,
            variantLabel = materialLabelFor(details.material, matchedVariant?.label, strings),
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
            title = strings.notes,
            initialValue = details.notes,
            singleLine = false,
            maxLines = 8,
            strings = strings,
            colors = colors,
            onDismiss = { showNotesDialog = false },
            onSave = { newNotes ->
                onUpdateDetails(RestorativeWrites.setNotes(details, newNotes))
                showNotesDialog = false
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
                showCancelDialog = false
                onCancel(retained, note)
            }
        )
    }

    // Picker Dialogs for Shade, Base, Matrix
    activePickerField?.let { field ->
        val title = when (field) {
            "shade" -> strings.shade
            "base" -> strings.base_liner
            "matrix" -> strings.matrix
            else -> ""
        }
        val options = when (field) {
            "shade" -> listOf(
                "A1" to strings.shade_a1, "A2" to strings.shade_a2,
                "A3" to strings.shade_a3, "A3.5" to strings.shade_a3_5,
                "A4" to strings.shade_a4, "B1" to strings.shade_b1,
                "B2" to strings.shade_b2, "B3" to strings.shade_b3,
                "B4" to strings.shade_b4, "C1" to strings.shade_c1,
                "C2" to strings.shade_c2, "C3" to strings.shade_c3,
                "C4" to strings.shade_c4, "D2" to strings.shade_d2,
                "D3" to strings.shade_d3, "D4" to strings.shade_d4,
                "OTHER" to strings.option_other
            )
            "base" -> listOf(
                "RMGI" to strings.base_rmgi, "GI" to strings.base_gi,
                "CAOH" to strings.base_caoh, "ZOE" to strings.base_zoe,
                "FLOW" to strings.base_flow, "OTHER" to strings.option_other
            )
            "matrix" -> listOf(
                "SECTIONAL" to strings.matrix_sectional,
                "TOFFLEMIRE" to strings.matrix_tofflemire,
                "TRANSPARENT" to strings.matrix_transparent,
                "WEDGE" to strings.matrix_wedge,
                "OTHER" to strings.option_other
            )
            else -> emptyList()
        }
        val currentVal = when (field) {
            "shade" -> resolveShadeCode(details.shade, strings)
            "base" -> resolveBaseCode(details.baseUsed, strings)
            "matrix" -> resolveMatrixCode(details.matrix, strings)
            else -> ""
        }

        OptionPickerDialog(
            title = title,
            options = options,
            currentSelected = currentVal,
            strings = strings,
            colors = colors,
            onDismiss = { activePickerField = null },
            onSelect = { selectedVal ->
                val newDetails = when (field) {
                    "shade" -> RestorativeWrites.setShade(details, selectedVal)
                    "base" -> RestorativeWrites.setBase(details, selectedVal)
                    "matrix" -> RestorativeWrites.setMatrix(details, selectedVal)
                    else -> details
                }
                onUpdateDetails(newDetails)
                activePickerField = null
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
    onUpdateDetails: (ProcedureDetails) -> Unit,
    matchedVariantLabel: String? = null
) {
    val isAnterior = toothNumber > 0 && toothNumber % 10 <= 3
    val applicableSurfaces = if (isAnterior) listOf("M", "D", "B", "L", "I") else listOf("M", "O", "D", "B", "L")

    val findingSurfaces = remember(findings, applicableSurfaces) {
        findings.flatMap { f ->
            decodeFindingSurfaces(f.detailsJson) + extractSurfaceTokens(f.description, applicableSurfaces)
        }
    }
    val diagSurfaces = remember(diagnosisNames, applicableSurfaces) {
        diagnosisNames.flatMap { diag -> extractSurfaceTokens(diag, applicableSurfaces) }
    }
    val impliedSurfaces = (findingSurfaces + diagSurfaces).distinct()

    val surfaceNamesMap = mapOf(
        "M" to strings.surf_m,
        "O" to strings.surf_o,
        "D" to strings.surf_d,
        "B" to strings.surf_b,
        "L" to strings.surf_l,
        "I" to strings.surf_i
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Surfaces Card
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
                        text = strings.card_surfaces,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                        color = colors.textMuted
                    )
                    Text(
                        text = String.format(Locale.getDefault(), strings.counter_format, details.surfaces.size, applicableSurfaces.size),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = colors.textMuted
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    applicableSurfaces.forEach { surf ->
                        val isExplicit = details.surfaces.contains(surf)
                        val selected = isExplicit || impliedSurfaces.contains(surf)
                        Surface(
                            onClick = {
                                if (readOnly) return@Surface
                                val newSurfaces = if (isExplicit) details.surfaces - surf else details.surfaces + surf
                                onUpdateDetails(details.copy(surfaces = newSurfaces.distinct()))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(0.66f),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) colors.primary.copy(alpha = 0.10f) else colors.surface,
                            border = BorderStroke(1.dp, if (selected) colors.primary else colors.outline)
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(18.dp)
                                            .background(colors.primary, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Check, null, modifier = Modifier.size(12.dp), tint = colors.onPrimary)
                                    }
                                }
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = surf,
                                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                                        color = colors.primary
                                    )
                                    Text(
                                        text = surfaceNamesMap[surf] ?: surf,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                        color = colors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }

                val summaryText = if (details.surfaces.isEmpty() && impliedSurfaces.isEmpty()) {
                    strings.surfaces_summary_empty
                } else {
                    val activeSurfs = (details.surfaces + impliedSurfaces).distinct()
                    val lettersDot = activeSurfs.joinToString(" · ")
                    val namesComma = activeSurfs.map { surfaceNamesMap[it] ?: it }.joinToString(" · ")
                    val depthName = cariesDepthLabel(details.cariesDepth, strings)
                    String.format(Locale.getDefault(), strings.surfaces_summary_format, lettersDot, namesComma, depthName)
                }
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = colors.textMuted
                )
            }
        }

        // Caries Depth Card (DRAWN ONCE)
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
                        text = strings.card_caries_depth,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                        color = colors.textMuted
                    )
                    Text(
                        text = strings.caries_depth_hint,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = colors.textMuted
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CariesDepth.entries.forEach { depth ->
                        val selected = details.cariesDepth == depth
                        Surface(
                            onClick = { if (!readOnly) onUpdateDetails(details.copy(cariesDepth = depth)) },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) colors.primary.copy(alpha = 0.12f) else colors.surface,
                            border = if (selected) null else BorderStroke(1.dp, colors.outline)
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = cariesDepthLabel(depth, strings),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (selected) colors.primary else colors.text,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Caries Removal Card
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
                    text = strings.card_caries_method,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                    color = colors.textMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val methods = listOf(
                        "BUR" to strings.caries_bur,
                        "EXCAVATOR" to strings.caries_excavator,
                        "CHEMO_MECHANICAL" to strings.caries_chemo
                    )
                    methods.forEach { (code, label) ->
                        val selected = details.cariesRemovalMethod.equals(code, true)
                        Surface(
                            onClick = { if (!readOnly) onUpdateDetails(details.copy(cariesRemovalMethod = code)) },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) colors.primary.copy(alpha = 0.12f) else colors.surface,
                            border = if (selected) null else BorderStroke(1.dp, colors.outline)
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (selected) colors.primary else colors.text,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Existing Restoration Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.existing_restoration,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = colors.text
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (details.surfaces.isNotEmpty()) "${materialLabelFor(details.material, matchedVariantLabel, strings)} (${details.surfaces.joinToString("")})" else materialLabelFor(details.material, matchedVariantLabel, strings),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = colors.textMuted
                    )
                    Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp), tint = colors.textMuted)
                }
            }
        }
    }
}

@Composable
fun RestorativeTabMaterial(
    details: ProcedureDetails.FillingDetails,
    availableVariants: List<PriceListEntity>,
    readOnly: Boolean,
    strings: RestorativeStrings,
    colors: AppColors,
    onUpdateDetails: (ProcedureDetails) -> Unit,
    onOpenPicker: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Material Price List Card (Radio list)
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
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.material_price_list,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                        color = colors.textMuted
                    )
                    Text(
                        text = strings.material_hint,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = colors.textMuted
                    )
                }

                val variants = availableVariants.ifEmpty {
                    FillingMaterial.entries.map {
                        PriceListEntity(
                            id = it.name,
                            clinicId = "",
                            procedureType = ProcedureType.FILLING,
                            variant = it.name,
                            label = materialLabelFor(it.name, it.label, strings),
                            price = 0.0,
                            updatedAt = 0
                        )
                    }
                }

                variants.forEachIndexed { idx, v ->
                    val displayLabel = materialLabelFor(v.variant, v.label, strings)
                    val selected = details.material.equals(v.variant, true)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clickable(enabled = !readOnly) {
                                onUpdateDetails(RestorativeWrites.setMaterial(details, v.variant))
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { if (!readOnly) onUpdateDetails(RestorativeWrites.setMaterial(details, v.variant)) },
                                colors = RadioButtonDefaults.colors(selectedColor = colors.primary),
                                enabled = !readOnly,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = displayLabel,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (selected) colors.primary else colors.text
                            )
                        }
                        Text(
                            text = if (v.price > 0.0) String.format(Locale.getDefault(), "%.0f %s", v.price, LocalStrings.current.currency) else LocalStrings.current.unpriced,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                            color = colors.textMuted
                        )
                    }

                    if (idx < variants.size - 1) {
                        HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                    }
                }
            }
        }

        // Clinical Parameters Card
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
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = strings.card_parameters,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                    color = colors.textMuted
                )

                // Shade Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(enabled = !readOnly) { onOpenPicker("shade") },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.shade, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.text)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = renderShadeLabel(details.shade, strings),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = colors.textMuted
                        )
                        Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp), tint = colors.textMuted)
                    }
                }
                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)

                // Base / Liner Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(enabled = !readOnly) { onOpenPicker("base") },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.base_liner, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.text)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = renderBaseLabel(details.baseUsed, strings),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = colors.textMuted
                        )
                        Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp), tint = colors.textMuted)
                    }
                }
                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)

                // Matrix Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(enabled = !readOnly) { onOpenPicker("matrix") },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.matrix, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.text)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = renderMatrixLabel(details.matrix, strings),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = colors.textMuted
                        )
                        Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp), tint = colors.textMuted)
                    }
                }
                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)

                // DME Switch Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.dme, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.text)
                    Switch(
                        checked = details.dme,
                        onCheckedChange = { if (!readOnly) onUpdateDetails(details.copy(dme = it)) },
                        enabled = !readOnly,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.primary,
                            checkedTrackColor = colors.primary.copy(alpha = 0.3f)
                        )
                    )
                }
            }
        }

        // Isolation Card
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
                    text = strings.card_isolation,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                    color = colors.textMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isolations = listOf(
                        "RUBBER_DAM" to strings.iso_rubber_dam,
                        "COTTON_ROLL" to strings.iso_cotton_roll
                    )
                    isolations.forEach { (code, label) ->
                        val selected = details.isolation.equals(code, true)
                        Surface(
                            onClick = { if (!readOnly) onUpdateDetails(details.copy(isolation = code)) },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) colors.primary.copy(alpha = 0.12f) else colors.surface,
                            border = if (selected) null else BorderStroke(1.dp, colors.outline)
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (selected) colors.primary else colors.text,
                                    maxLines = 1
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
fun RestorativeTabSteps(
    details: ProcedureDetails.FillingDetails,
    currentSession: TreatmentSession,
    readOnly: Boolean,
    strings: RestorativeStrings,
    colors: AppColors,
    onUpdateSteps: (List<String>) -> Unit
) {
    val materialUpper = details.material.uppercase()

    val (prepSteps, restoSteps) = remember(materialUpper, strings) {
        val allCodes = stepCodesFor(materialUpper)
        val prepCount = when (materialUpper) {
            "AMALGAM" -> 2
            "GIC" -> 4
            "IRM" -> 3
            else -> 4
        }
        val prep = allCodes.take(prepCount).map { it to stepLabelFor(it, strings) }
        val resto = allCodes.drop(prepCount).map { it to stepLabelFor(it, strings) }
        Pair(prep, resto)
    }

    val currentSteps = currentSession.restorativeSteps
    val totalMaterialStepsCount = prepSteps.size + restoSteps.size
    val activeMaterialCodes = (prepSteps.map { it.first } + restoSteps.map { it.first }).toSet()
    val completedStepsForMaterialCount = currentSteps.count { it in activeMaterialCodes }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(0.5.dp, colors.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.chair_side_steps,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                    color = colors.textMuted
                )
                Text(
                    text = String.format(Locale.getDefault(), strings.steps_count_format, completedStepsForMaterialCount, totalMaterialStepsCount),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = colors.primary
                )
            }

            // Tooth Preparation Group
            Text(
                text = strings.group_preparation,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                color = colors.textMuted,
                modifier = Modifier.padding(top = 8.dp)
            )

            prepSteps.forEach { (code, label) ->
                val checked = code in currentSteps
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clickable(enabled = !readOnly) {
                            val updated = if (checked) currentSteps - code else currentSteps + code
                            onUpdateSteps(updated)
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                        color = if (checked) colors.textMuted else colors.text
                    )
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .background(if (checked) colors.primary else Color.Transparent, RoundedCornerShape(6.dp))
                            .border(if (checked) BorderStroke(0.dp, Color.Transparent) else BorderStroke(1.5.dp, colors.outline), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (checked) {
                            Icon(Icons.Rounded.Check, null, modifier = Modifier.size(14.dp), tint = colors.onPrimary)
                        }
                    }
                }
            }

            // Restoration Placement Group
            Text(
                text = strings.group_restoration,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                color = colors.textMuted,
                modifier = Modifier.padding(top = 8.dp)
            )

            restoSteps.forEach { (code, label) ->
                val checked = code in currentSteps
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clickable(enabled = !readOnly) {
                            val updated = if (checked) currentSteps - code else currentSteps + code
                            onUpdateSteps(updated)
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                        color = if (checked) colors.textMuted else colors.text
                    )
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .background(if (checked) colors.primary else Color.Transparent, RoundedCornerShape(6.dp))
                            .border(if (checked) BorderStroke(0.dp, Color.Transparent) else BorderStroke(1.5.dp, colors.outline), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (checked) {
                            Icon(Icons.Rounded.Check, null, modifier = Modifier.size(14.dp), tint = colors.onPrimary)
                        }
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
    onUpdateDetails: (ProcedureDetails) -> Unit,
    onOpenNotesDialog: () -> Unit
) {
    val context = LocalContext.current
    val complicationCodes = listOf(
        "SENSITIVITY" to strings.comp_sensitivity,
        "HIGH_SPOT" to strings.comp_high_spot,
        "OVERHANG" to strings.comp_overhang,
        "FRACTURE" to strings.comp_fracture,
        "PULPITIS" to strings.comp_pulpitis
    )

    var selectedTag by remember(details.complications) {
        mutableStateOf(details.complications.firstOrNull()?.tag ?: "")
    }
    var freeTagInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Complications Card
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
                        text = strings.card_complications,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                        color = colors.textMuted
                    )
                    Text(
                        text = strings.optional,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = colors.textMuted
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // None chip
                    val isNoneSelected = details.complications.isEmpty()
                    Surface(
                        onClick = {
                            if (!readOnly) {
                                selectedTag = ""
                                onUpdateDetails(details.copy(complications = emptyList()))
                            }
                        },
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier.height(36.dp),
                        color = if (isNoneSelected) colors.primary.copy(alpha = 0.15f) else colors.surface,
                        border = if (isNoneSelected) null else BorderStroke(1.dp, colors.outline)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = strings.none,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (isNoneSelected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (isNoneSelected) colors.primary else colors.text
                            )
                        }
                    }

                    // Fixed tag chips
                    complicationCodes.forEach { (code, label) ->
                        val isSelected = details.complications.any { it.tag.equals(code, true) }
                        Surface(
                            onClick = {
                                if (readOnly) return@Surface
                                val existingComp = details.complications.find { it.tag.equals(code, true) }
                                if (isSelected) {
                                    onUpdateDetails(details.copy(complications = details.complications.filter { !it.tag.equals(code, true) }))
                                    if (selectedTag.equals(code, true)) selectedTag = ""
                                } else {
                                    val newComps = details.complications + ProcedureDetails.FillingDetails.ComplicationTag(tag = code, detail = "")
                                    onUpdateDetails(details.copy(complications = newComps))
                                    selectedTag = code
                                }
                            },
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier.height(36.dp),
                            color = if (isSelected) colors.primary.copy(alpha = 0.15f) else colors.surface,
                            border = if (isSelected) null else BorderStroke(1.dp, colors.outline)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (isSelected) colors.primary else colors.text
                                )
                            }
                        }
                    }

                    // Free Tag chip
                    val isFreeSelected = selectedTag == "FREE" || (details.complications.any { comp -> complicationCodes.none { it.first.equals(comp.tag, true) } && comp.tag.isNotBlank() })
                    Surface(
                        onClick = {
                            if (!readOnly) selectedTag = "FREE"
                        },
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier.height(36.dp),
                        color = if (isFreeSelected) colors.primary.copy(alpha = 0.15f) else colors.surface,
                        border = if (isFreeSelected) null else BorderStroke(1.dp, colors.outline)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = strings.comp_free_tag,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (isFreeSelected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (isFreeSelected) colors.primary else colors.text
                            )
                        }
                    }
                }

                // Selected complication detail box
                if (details.complications.isNotEmpty() || selectedTag == "FREE") {
                    val activeComp = details.complications.find { it.tag.equals(selectedTag, true) }
                        ?: details.complications.lastOrNull()

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceAlt,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (selectedTag == "FREE") {
                                OutlinedTextField(
                                    value = freeTagInput,
                                    onValueChange = { tagInput ->
                                        freeTagInput = tagInput
                                        if (tagInput.isNotBlank()) {
                                            val otherComps = details.complications.filter { comp -> complicationCodes.any { it.first.equals(comp.tag, true) } }
                                            onUpdateDetails(details.copy(complications = otherComps + ProcedureDetails.FillingDetails.ComplicationTag(tag = tagInput, detail = activeComp?.detail ?: "")))
                                        }
                                    },
                                    enabled = !readOnly,
                                    label = { Text(strings.comp_free_tag) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp)
                                )
                            }

                            OutlinedTextField(
                                value = activeComp?.detail ?: "",
                                onValueChange = { newDetail ->
                                    activeComp?.let { comp ->
                                        val updatedComps = details.complications.map {
                                            if (it.tag.equals(comp.tag, true)) it.copy(detail = newDetail) else it
                                        }
                                        onUpdateDetails(details.copy(complications = updatedComps))
                                    }
                                },
                                enabled = !readOnly,
                                placeholder = { Text(strings.detail_optional) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                }
            }
        }

        // Follow-up Review Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clickable(enabled = !readOnly) {
                        val cal = Calendar.getInstance()
                        details.followUpReviewDate?.let { cal.timeInMillis = it }
                        DatePickerDialog(context, { _, y, m, d ->
                            cal.set(y, m, d, 0, 0, 0)
                            cal.set(Calendar.MILLISECOND, 0)
                            onUpdateDetails(details.copy(followUpReviewDate = cal.timeInMillis))
                        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                    }
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.follow_up,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = colors.text
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val dateText = details.followUpReviewDate?.let {
                        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(it))
                    } ?: strings.no_review_date

                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = colors.textMuted
                    )
                    if (details.followUpReviewDate != null && !readOnly) {
                        IconButton(
                            onClick = { onUpdateDetails(details.copy(followUpReviewDate = null)) },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Rounded.Close, null, modifier = Modifier.size(14.dp), tint = colors.danger)
                        }
                    } else {
                        Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp), tint = colors.textMuted)
                    }
                }
            }
        }

        // Shared Notes Card (Pinned / Weighted to fill bottom space)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(0.5.dp, colors.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(enabled = !readOnly) { onOpenNotesDialog() }
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onOpenNotesDialog,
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
                                    text = strings.shared,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                    color = colors.primary,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = strings.notes,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = colors.text
                            )
                        }
                    }

                    if (details.notes.isBlank()) {
                        Text(
                            text = strings.no_notes,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = colors.textMuted
                        )
                    } else {
                        Text(
                            text = details.notes,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            color = colors.text
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                    Text(
                        text = strings.notes_footnote,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = colors.textMuted,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun OptionPickerDialog(
    title: String,
    options: List<Pair<String, String>>,
    currentSelected: String,
    strings: RestorativeStrings,
    colors: AppColors,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    var showOtherInput by remember {
        mutableStateOf(currentSelected.isNotBlank() && options.none { it.first.equals(currentSelected, true) || it.second.equals(currentSelected, true) })
    }
    var otherText by remember { mutableStateOf(if (showOtherInput) currentSelected else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold, color = colors.text) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { (code, label) ->
                    val selected = currentSelected.equals(code, true) || (code.equals("OTHER", true) && showOtherInput)
                    Surface(
                        onClick = {
                            if (code.equals("OTHER", true)) {
                                showOtherInput = true
                                otherText = ""
                            } else {
                                showOtherInput = false
                                onSelect(code)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) colors.primary.copy(alpha = 0.12f) else colors.surfaceAlt
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, color = if (selected) colors.primary else colors.text)
                            if (selected) {
                                Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp), tint = colors.primary)
                            }
                        }
                    }
                }

                if (showOtherInput) {
                    OutlinedTextField(
                        value = otherText,
                        onValueChange = { otherText = it },
                        placeholder = { Text(strings.option_other) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                    val resolvedSelection = OptionPickerSelection.resolve(otherText, options, listOf(strings.unset))
                    Button(
                        onClick = {
                            if (resolvedSelection != null) {
                                onSelect(resolvedSelection)
                            }
                        },
                        enabled = resolvedSelection != null,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Text(strings.save, color = colors.onPrimary)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel, color = colors.textMuted)
            }
        },
        containerColor = colors.surface
    )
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
        title = { Text(strings.edit_price, fontWeight = FontWeight.Bold, color = colors.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                variantLabel?.let {
                    Text(String.format(Locale.getDefault(), strings.variant_format, it), style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.all { c -> c.isDigit() }) text = it },
                    label = { Text(strings.price) },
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

@Composable
fun CancelProcedureDialog(
    isLoading: Boolean,
    strings: RestorativeStrings,
    colors: AppColors,
    onDismiss: () -> Unit,
    onConfirm: (Double, String) -> Unit
) {
    var retainedText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.cancel_procedure_title, fontWeight = FontWeight.Bold, color = colors.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = retainedText,
                    onValueChange = { if (it.all { c -> c.isDigit() }) retainedText = it },
                    label = { Text(strings.retained_amount) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(strings.reason) },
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
                Text(strings.confirm, color = colors.onPrimary)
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

private fun stepCodesFor(material: String): List<String> {
    return when (material.uppercase()) {
        "AMALGAM" -> listOf("ANESTHESIA", "CARIES_REMOVAL", "CONDENSATION", "CARVING", "OCCLUSION", "FINISHING", "POLISH")
        "GIC" -> listOf("ANESTHESIA", "CARIES_REMOVAL", "CONDITIONER", "MIXING", "PLACEMENT", "FINISHING")
        "IRM" -> listOf("ANESTHESIA", "CARIES_REMOVAL", "MIXING", "PLACEMENT", "OCCLUSION")
        else -> listOf("ANESTHESIA", "CARIES_REMOVAL", "ETCH", "BOND", "INCREMENTS", "CURING", "OCCLUSION", "FINISHING", "POLISH")
    }
}

private fun cariesDepthLabel(depth: CariesDepth, strings: RestorativeStrings): String {
    return when (depth) {
        CariesDepth.ENAMEL -> strings.depth_enamel
        CariesDepth.DENTIN -> strings.depth_dentin
        CariesDepth.NEAR_PULP -> strings.depth_near_pulp
        CariesDepth.PULP_EXPOSURE -> strings.depth_pulp_exposure
    }
}

fun resolveShadeCode(stored: String, strings: RestorativeStrings): String {
    if (stored.isBlank()) return ""
    val options = listOf(
        "A1" to strings.shade_a1, "A2" to strings.shade_a2, "A3" to strings.shade_a3, "A3.5" to strings.shade_a3_5,
        "A4" to strings.shade_a4, "B1" to strings.shade_b1, "B2" to strings.shade_b2, "B3" to strings.shade_b3,
        "B4" to strings.shade_b4, "C1" to strings.shade_c1, "C2" to strings.shade_c2, "C3" to strings.shade_c3,
        "C4" to strings.shade_c4, "D2" to strings.shade_d2, "D3" to strings.shade_d3, "D4" to strings.shade_d4
    )
    if (options.any { it.first.equals(stored, true) }) return stored
    val match = options.find { it.second.equals(stored, true) }
    if (match != null) return match.first
    val enLabels = mapOf(
        "A1" to "A1", "A2" to "A2", "A3" to "A3", "A3.5" to "A3.5", "A4" to "A4",
        "B1" to "B1", "B2" to "B2", "B3" to "B3", "B4" to "B4",
        "C1" to "C1", "C2" to "C2", "C3" to "C3", "C4" to "C4",
        "D2" to "D2", "D3" to "D3", "D4" to "D4"
    )
    for ((code, label) in enLabels) {
        if (label.equals(stored, true)) return code
    }
    return stored
}

fun renderShadeLabel(stored: String, strings: RestorativeStrings): String {
    if (stored.isBlank()) return strings.unset
    val code = resolveShadeCode(stored, strings)
    val optionsMap = mapOf(
        "A1" to strings.shade_a1, "A2" to strings.shade_a2, "A3" to strings.shade_a3, "A3.5" to strings.shade_a3_5,
        "A4" to strings.shade_a4, "B1" to strings.shade_b1, "B2" to strings.shade_b2, "B3" to strings.shade_b3,
        "B4" to strings.shade_b4, "C1" to strings.shade_c1, "C2" to strings.shade_c2, "C3" to strings.shade_c3,
        "C4" to strings.shade_c4, "D2" to strings.shade_d2, "D3" to strings.shade_d3, "D4" to strings.shade_d4
    )
    return optionsMap[code] ?: stored
}

fun resolveBaseCode(stored: String, strings: RestorativeStrings): String {
    if (stored.isBlank()) return ""
    val options = listOf(
        "RMGI" to strings.base_rmgi, "GI" to strings.base_gi,
        "CAOH" to strings.base_caoh, "ZOE" to strings.base_zoe, "FLOW" to strings.base_flow
    )
    if (options.any { it.first.equals(stored, true) }) return stored
    val match = options.find { it.second.equals(stored, true) }
    if (match != null) return match.first
    val enLabels = mapOf(
        "RMGI" to "RMGI", "GI" to "Glass ionomer", "CAOH" to "Calcium hydroxide", "ZOE" to "Zinc oxide eugenol", "FLOW" to "Flowable composite"
    )
    for ((code, label) in enLabels) {
        if (label.equals(stored, true)) return code
    }
    return stored
}

fun renderBaseLabel(stored: String, strings: RestorativeStrings): String {
    if (stored.isBlank()) return strings.unset
    val code = resolveBaseCode(stored, strings)
    val optionsMap = mapOf(
        "RMGI" to strings.base_rmgi, "GI" to strings.base_gi, "CAOH" to strings.base_caoh, "ZOE" to strings.base_zoe, "FLOW" to strings.base_flow
    )
    return optionsMap[code] ?: stored
}

fun resolveMatrixCode(stored: String, strings: RestorativeStrings): String {
    if (stored.isBlank()) return ""
    val options = listOf(
        "SECTIONAL" to strings.matrix_sectional, "TOFFLEMIRE" to strings.matrix_tofflemire,
        "TRANSPARENT" to strings.matrix_transparent, "WEDGE" to strings.matrix_wedge
    )
    if (options.any { it.first.equals(stored, true) }) return stored
    val match = options.find { it.second.equals(stored, true) }
    if (match != null) return match.first
    val enLabels = mapOf(
        "SECTIONAL" to "Sectional metal", "TOFFLEMIRE" to "Tofflemire", "TRANSPARENT" to "Transparent matrix", "WEDGE" to "Wedge"
    )
    for ((code, label) in enLabels) {
        if (label.equals(stored, true)) return code
    }
    return stored
}

fun renderMatrixLabel(stored: String, strings: RestorativeStrings): String {
    if (stored.isBlank()) return strings.unset
    val code = resolveMatrixCode(stored, strings)
    val optionsMap = mapOf(
        "SECTIONAL" to strings.matrix_sectional, "TOFFLEMIRE" to strings.matrix_tofflemire, "TRANSPARENT" to strings.matrix_transparent, "WEDGE" to strings.matrix_wedge
    )
    return optionsMap[code] ?: stored
}

private fun stepLabelFor(code: String, strings: RestorativeStrings): String {
    return when (code) {
        "ANESTHESIA" -> strings.step_anesthesia
        "CARIES_REMOVAL" -> strings.step_caries_removal
        "ETCH" -> strings.step_etch
        "BOND" -> strings.step_bond
        "INCREMENTS" -> strings.step_increments
        "CURING" -> strings.step_curing
        "OCCLUSION" -> strings.step_occlusion
        "FINISHING" -> strings.step_finishing
        "POLISH" -> strings.step_polish
        "CONDENSATION" -> strings.step_condensation
        "CARVING" -> strings.step_carving
        "CONDITIONER" -> strings.step_conditioner
        "MIXING" -> strings.step_mixing
        "PLACEMENT" -> strings.step_placement
        else -> code
    }
}
