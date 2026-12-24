package com.aoclinic.ui.screens.workspace.surgical

import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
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
import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.domain.*
import com.aoclinic.domain.anatomy.FdiAnatomyRegistry
import com.aoclinic.domain.pricing.ExtractionPricing
import com.aoclinic.domain.pricing.MissingPricePrompt
import com.aoclinic.domain.workspace.ExtractionWrites
import com.aoclinic.ui.components.map.ToothAnatomyType
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceUiState
import com.aoclinic.ui.screens.workspace.components.MissingPriceDialog
import com.aoclinic.ui.screens.workspace.components.WorkspaceContextBar
import com.aoclinic.ui.screens.workspace.components.cancelEnabled
import com.aoclinic.ui.screens.workspace.restorative.PriceDialog
import com.aoclinic.ui.screens.workspace.restorative.TextEditDialog
import com.aoclinic.ui.theme.AppStrings
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.SurgicalStrings
import com.aoclinic.ui.theme.v2.AppColors
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SurgicalWorkspaceScreen(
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
    val strings = LocalStrings.current.surgical
    val generalStrings = LocalStrings.current
    val restorativeStrings = LocalStrings.current.restorative
    val details = (uiState.procedureDetails as? ProcedureDetails.ExtractionDetails) ?: ProcedureDetails.ExtractionDetails()
    val readOnly = !uiState.canEdit

    var selectedTab by remember { mutableIntStateOf(0) }
    var showPriceDialog by remember { mutableStateOf(false) }
    var showNotesDialog by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var showMissingPriceDialog by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    var showFractureNoteEditDialog by remember { mutableStateOf(false) }

    val customOnUpdateDetails: (ProcedureDetails) -> Unit = { newDetails ->
        val ext = newDetails as? ProcedureDetails.ExtractionDetails
        if (ext != null && ext.extractionType.isNotBlank()) {
            localError = null
        }
        onUpdateDetails(newDetails)
    }

    var activePickerField by remember { mutableStateOf<String?>(null) }
    var showCustomCartridgesDialog by remember { mutableStateOf(false) }

    val currentVisitId = uiState.canonicalContext?.visitId?.takeIf { it.isNotBlank() } ?: uiState.visit?.id?.takeIf { it.isNotBlank() } ?: ""
    val hasRealVisit = currentVisitId.isNotBlank()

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

    val createdAt = uiState.visit?.visitDate ?: System.currentTimeMillis()
    val daysOpen = ((System.currentTimeMillis() - createdAt) / (1000 * 60 * 60 * 24)).toInt()
    val openDaysText = if (daysOpen <= 0) strings.open_today else String.format(Locale.US, strings.open_for_days_format, daysOpen)

    val diagnosisText = if (uiState.diagnosisNames.isEmpty()) {
        strings.no_diagnosis
    } else {
        String.format(Locale.US, strings.diagnosis_format, uiState.diagnosisNames.joinToString(", "))
    }

    val procedureType = uiState.canonicalContext?.procedureType ?: ProcedureType.EXTRACTION
    val procedureName = getLocalizedProcedureName(procedureType, generalStrings)

    val matchedVariant = when {
        details.extractionType.equals("SURGICAL", true) -> uiState.availableVariants.find { it.variant.equals("SURGICAL", true) }
        details.extractionType.equals("SIMPLE", true) -> uiState.availableVariants.find { it.variant.equals("DEFAULT", true) }
        else -> uiState.selectedVariant
    }
    val resolvedPrice = uiState.manualCostOverride ?: matchedVariant?.price ?: uiState.resolvedCost
    val priceText = if (matchedVariant != null || uiState.manualCostOverride != null || resolvedPrice > 0.0) {
        String.format(Locale.getDefault(), "%.0f %s", resolvedPrice, generalStrings.currency)
    } else {
        generalStrings.unpriced
    }

    val resolvedTypeLabel = when {
        details.extractionType.equals("SURGICAL", true) -> strings.type_surgical
        details.extractionType.equals("SIMPLE", true) -> strings.type_simple
        else -> details.extractionType.ifBlank { strings.unset }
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
                                text = String.format(Locale.getDefault(), restorativeStrings.visit_subtitle_format, visitDateFormatted),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = colors.textMuted
                            )
                        }
                    }

                    // Sync Status Badge
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = colors.surfaceAlt,
                        border = BorderStroke(0.5.dp, colors.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(if (uiState.syncStatus == "SYNCED") colors.success else colors.primary, CircleShape)
                            )
                            Text(
                                text = if (uiState.syncStatus == "SYNCED") generalStrings.synced else generalStrings.syncing,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = colors.textMuted
                            )
                        }
                    }
                }

                // Row 2: Filling Header Card format with extraction type badge
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surface,
                    border = BorderStroke(0.5.dp, colors.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Tooth Badge with Type Badge
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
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

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surfaceAlt,
                                border = BorderStroke(0.5.dp, colors.outline)
                            ) {
                                Text(
                                    text = resolvedTypeLabel,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = colors.textMuted,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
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
                                text = openDaysText,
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

                            matchedVariant?.let { v ->
                                Text(
                                    text = String.format(Locale.getDefault(), strings.list_price_format, String.format(Locale.getDefault(), "%.0f", v.price)),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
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
                                    if (details.extractionType.isBlank()) {
                                        localError = strings.validation_missing_type
                                    } else {
                                        val priceKey = ExtractionPricing.priceKeyFor(details.extractionType)
                                        val hasPrice = MissingPricePrompt.hasPricedVariant(uiState.availableVariants.map { Pair(it.variant, it.price) }, priceKey)
                                        if (MissingPricePrompt.shouldAsk(hasPrice, uiState.currentRecord?.cost, uiState.manualCostOverride, details.extractionType.isNotBlank())) {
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
                if (uiState.isFromHistoricalLookup && uiState.historicalVisitDate != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceAlt,
                            border = BorderStroke(0.5.dp, colors.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val dateStr = SimpleDateFormat(strings.history_date_pattern, Locale.US).format(Date(uiState.historicalVisitDate))
                            val msg = String.format(Locale.US, generalStrings.recorded_on_closed_visit, dateStr)
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = colors.textMuted,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                if (onOpenPrescription != null) {
                    item {
                        OutlinedButton(
                            onClick = onOpenPrescription,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Medication, null, modifier = Modifier.size(16.dp), tint = colors.primary)
                            Spacer(Modifier.width(6.dp))
                            Text(generalStrings.prescription, style = MaterialTheme.typography.bodySmall, color = colors.primary)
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
                                val tabLabels = listOf(strings.tab_extraction, strings.tab_socket, strings.tab_after_care, strings.tab_notes)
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
                                0 -> resolvedTypeLabel
                                1 -> renderSocketStateLabel(details.socketState, strings)
                                2 -> String.format(Locale.getDefault(), strings.instructions_counter_format, details.instructionsSent.size, 6)
                                3 -> String.format(Locale.getDefault(), strings.complications_count_format, details.complications.size)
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
                if (selectedTab == 3) {
                    item {
                        Column(
                            modifier = Modifier.fillParentMaxHeight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SurgicalTabComplications(
                                details = details,
                                readOnly = readOnly,
                                strings = strings,
                                colors = colors,
                                onUpdateDetails = customOnUpdateDetails
                            )
                            SurgicalSharedNotesCard(
                                modifier = Modifier.weight(1f),
                                details = details,
                                readOnly = readOnly,
                                strings = strings,
                                colors = colors,
                                onOpenNotesDialog = { showNotesDialog = true }
                            )
                        }
                    }
                } else {
                    item {
                        when (selectedTab) {
                            0 -> SurgicalTabExtraction(
                                details = details,
                                availableVariants = uiState.availableVariants,
                                readOnly = readOnly,
                                strings = strings,
                                colors = colors,
                                onUpdateDetails = customOnUpdateDetails,
                                onOpenPicker = { field -> activePickerField = field },
                                onOpenFractureNote = { showFractureNoteEditDialog = true }
                            )
                            1 -> SurgicalTabSocket(
                                details = details,
                                readOnly = readOnly,
                                strings = strings,
                                colors = colors,
                                onUpdateDetails = customOnUpdateDetails,
                                onOpenPicker = { field -> activePickerField = field }
                            )
                            2 -> SurgicalTabAfterCare(
                                details = details,
                                uiState = uiState,
                                readOnly = readOnly,
                                strings = strings,
                                generalStrings = generalStrings,
                                colors = colors,
                                onUpdateDetails = customOnUpdateDetails,
                                onError = { localError = it }
                            )
                        }
                    }

                    item {
                        SurgicalSharedNotesCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 170.dp),
                            details = details,
                            readOnly = readOnly,
                            strings = strings,
                            colors = colors,
                            onOpenNotesDialog = { showNotesDialog = true }
                        )
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showMissingPriceDialog) {
        MissingPriceDialog(
            title = strings.missing_price_title,
            body = String.format(Locale.getDefault(), strings.missing_price_body_format, resolvedTypeLabel),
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
            variantLabel = matchedVariant?.label ?: resolvedTypeLabel,
            strings = restorativeStrings,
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
            strings = restorativeStrings,
            colors = colors,
            onDismiss = { showNotesDialog = false },
            onSave = { newNotes ->
                customOnUpdateDetails(ExtractionWrites.setNotes(details, newNotes))
                showNotesDialog = false
            }
        )
    }

    if (showFractureNoteEditDialog) {
        TextEditDialog(
            title = strings.card_fractured,
            initialValue = details.fracturedRootNote,
            singleLine = false,
            maxLines = 4,
            strings = restorativeStrings,
            colors = colors,
            onDismiss = { showFractureNoteEditDialog = false },
            onSave = { newNote ->
                customOnUpdateDetails(ExtractionWrites.setFractureNote(details, newNote))
                showFractureNoteEditDialog = false
            }
        )
    }

    if (showCustomCartridgesDialog) {
        TextEditDialog(
            title = strings.cartridges,
            initialValue = details.anesthesiaCartridges,
            singleLine = true,
            maxLines = 1,
            strings = restorativeStrings,
            colors = colors,
            onDismiss = { showCustomCartridgesDialog = false },
            onSave = { typedCartridges ->
                customOnUpdateDetails(ExtractionWrites.setCartridges(details, typedCartridges))
                showCustomCartridgesDialog = false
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

    activePickerField?.let { field ->
        val title = when (field) {
            "agent" -> strings.agent
            "cartridges" -> strings.cartridges
            "packing" -> strings.packed_with
            else -> ""
        }
        val options = when (field) {
            "agent" -> listOf(
                "ARTICAINE_100" to strings.agent_articaine_100,
                "ARTICAINE_200" to strings.agent_articaine_200,
                "LIDO_80" to strings.agent_lido_80,
                "LIDO_100" to strings.agent_lido_100,
                "MEPI_PLAIN" to strings.agent_mepi_plain,
                "BUPI" to strings.agent_bupi,
                "PRILO" to strings.agent_prilo,
                "OTHER" to strings.agent_other
            )
            "cartridges" -> listOf(
                "1" to String.format(Locale.getDefault(), strings.cartridges_value_format, "1"),
                "1.5" to String.format(Locale.getDefault(), strings.cartridges_value_format, "1.5"),
                "2" to String.format(Locale.getDefault(), strings.cartridges_value_format, "2"),
                "2.5" to String.format(Locale.getDefault(), strings.cartridges_value_format, "2.5"),
                "3" to String.format(Locale.getDefault(), strings.cartridges_value_format, "3"),
                "3.5" to String.format(Locale.getDefault(), strings.cartridges_value_format, "3.5"),
                "4" to String.format(Locale.getDefault(), strings.cartridges_value_format, "4"),
                "OTHER" to strings.agent_other
            )
            "packing" -> listOf(
                "GELATIN" to strings.pack_gelatin,
                "COLLAGEN" to strings.pack_collagen,
                "OXIDISED" to strings.pack_oxidised,
                "GRAFT" to strings.pack_graft,
                "PRF" to strings.pack_prf,
                "OTHER" to strings.pack_other
            )
            else -> emptyList()
        }
        val currentVal = when (field) {
            "agent" -> resolveAgentCode(details.anesthesiaAgent, strings)
            "cartridges" -> details.anesthesiaCartridges
            "packing" -> resolvePackCode(details.socketPackingMaterial, strings)
            else -> ""
        }

        SurgicalOptionPickerDialog(
            title = title,
            options = options,
            currentSelected = currentVal,
            strings = strings,
            restorativeStrings = restorativeStrings,
            colors = colors,
            onDismiss = { activePickerField = null },
            onSelect = { selectedVal ->
                if (field == "cartridges" && selectedVal.equals("OTHER", true)) {
                    activePickerField = null
                    showCustomCartridgesDialog = true
                } else {
                    val newDetails = when (field) {
                        "agent" -> ExtractionWrites.setAgent(details, selectedVal)
                        "cartridges" -> ExtractionWrites.setCartridges(details, selectedVal)
                        "packing" -> ExtractionWrites.setPackingMaterial(details, selectedVal)
                        else -> details
                    }
                    customOnUpdateDetails(newDetails)
                    activePickerField = null
                }
            }
        )
    }
}

@Composable
fun SurgicalTabExtraction(
    details: ProcedureDetails.ExtractionDetails,
    availableVariants: List<PriceListEntity>,
    readOnly: Boolean,
    strings: SurgicalStrings,
    colors: AppColors,
    onUpdateDetails: (ProcedureDetails) -> Unit,
    onOpenPicker: (String) -> Unit,
    onOpenFractureNote: () -> Unit
) {
    val defaultVariant = availableVariants.find { it.variant.equals("DEFAULT", true) }
    val surgicalVariant = availableVariants.find { it.variant.equals("SURGICAL", true) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Extraction Type Card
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
                        text = strings.card_extraction_type,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                        color = colors.textMuted
                    )
                    Text(
                        text = strings.hint_sets_value,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = colors.textMuted
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isSimple = details.extractionType.equals("SIMPLE", true)
                    Surface(
                        onClick = { if (!readOnly) onUpdateDetails(ExtractionWrites.setType(details, ExtractionWrites.TYPE_SIMPLE)) },
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSimple) colors.primary.copy(alpha = 0.12f) else colors.surface,
                        border = BorderStroke(0.5.dp, if (isSimple) colors.primary else colors.outline)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = strings.type_simple,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (isSimple) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (isSimple) colors.primary else colors.text
                            )
                            val simplePrice = defaultVariant?.price ?: 0.0
                            if (simplePrice > 0.0) {
                                Text(
                                    text = String.format(Locale.getDefault(), "%.0f", simplePrice),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = colors.textMuted
                                )
                            }
                        }
                    }

                    val isSurgical = details.extractionType.equals("SURGICAL", true)
                    Surface(
                        onClick = { if (!readOnly) onUpdateDetails(ExtractionWrites.setType(details, ExtractionWrites.TYPE_SURGICAL)) },
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSurgical) colors.primary.copy(alpha = 0.12f) else colors.surface,
                        border = BorderStroke(0.5.dp, if (isSurgical) colors.primary else colors.outline)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = strings.type_surgical,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (isSurgical) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (isSurgical) colors.primary else colors.text
                            )
                            val surgicalPrice = surgicalVariant?.price ?: 0.0
                            if (surgicalPrice > 0.0) {
                                Text(
                                    text = String.format(Locale.getDefault(), "%.0f", surgicalPrice),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        // Local Anesthesia Card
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
                    text = strings.card_anesthesia,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                    color = colors.textMuted
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(enabled = !readOnly) { onOpenPicker("agent") },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.agent, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.text)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = renderAgentLabel(details.anesthesiaAgent, strings),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = colors.textMuted
                        )
                        Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp), tint = colors.textMuted)
                    }
                }
                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(enabled = !readOnly) { onOpenPicker("cartridges") },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.cartridges, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.text)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        val cartridgesText = if (details.anesthesiaCartridges.isNotBlank()) {
                            String.format(Locale.getDefault(), strings.cartridges_value_format, details.anesthesiaCartridges)
                        } else {
                            renderAgentLabel("", strings)
                        }
                        Text(
                            text = cartridgesText,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = colors.textMuted
                        )
                        Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp), tint = colors.textMuted)
                    }
                }
                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.medical_alerts_checked, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.text)
                    Switch(
                        checked = details.medicalAlertsChecked,
                        onCheckedChange = { if (!readOnly) onUpdateDetails(ExtractionWrites.setMedicalAlertsChecked(details, it)) },
                        enabled = !readOnly,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.primary,
                            checkedTrackColor = colors.primary.copy(alpha = 0.3f)
                        )
                    )
                }
            }
        }

        // Outcome & Technique Card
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
                        text = strings.card_outcome,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                        color = colors.textMuted
                    )
                    Text(
                        text = strings.hint_tap_all,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = colors.textMuted
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val techItems = listOf(
                        "ELEVATION" to strings.technique_elevation,
                        "FORCEPS" to strings.technique_forceps,
                        "ROOT_DIVISION" to strings.technique_root_division
                    )
                    techItems.forEach { (code, label) ->
                        val isSelected = details.technique.any { it.equals(code, true) }
                        Surface(
                            onClick = {
                                if (readOnly) return@Surface
                                onUpdateDetails(ExtractionWrites.toggleTechnique(details, code))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) colors.primary.copy(alpha = 0.12f) else colors.surface,
                            border = BorderStroke(1.dp, if (isSelected) colors.primary else colors.outline)
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (isSelected) colors.primary else colors.text,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (details.technique.isNotEmpty()) {
                    val summaryText = details.technique.map { code ->
                        when (code.uppercase()) {
                            "ELEVATION" -> strings.technique_elevation
                            "FORCEPS" -> strings.technique_forceps
                            "ROOT_DIVISION" -> strings.technique_root_division
                            else -> code
                        }
                    }.joinToString(" · ")
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = colors.textMuted
                    )
                }
            }
        }

        // Fractured Root Card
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.card_fractured, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp), color = colors.textMuted)
                    Switch(
                        checked = details.fracturedRoot,
                        onCheckedChange = { if (!readOnly) onUpdateDetails(ExtractionWrites.setFracturedRoot(details, it)) },
                        enabled = !readOnly,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.primary,
                            checkedTrackColor = colors.primary.copy(alpha = 0.3f)
                        )
                    )
                }

                if (details.fracturedRoot) {
                    HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !readOnly) { onOpenFractureNote() }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = details.fracturedRootNote.ifBlank { strings.fractured_note_hint },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = if (details.fracturedRootNote.isNotBlank()) colors.text else colors.textMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp), tint = colors.textMuted)
                    }
                }
            }
        }
    }
}

@Composable
fun SurgicalTabSocket(
    details: ProcedureDetails.ExtractionDetails,
    readOnly: Boolean,
    strings: SurgicalStrings,
    colors: AppColors,
    onUpdateDetails: (ProcedureDetails) -> Unit,
    onOpenPicker: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Bleeding Control Card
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
                        text = strings.card_bleeding,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                        color = colors.textMuted
                    )
                    Text(
                        text = strings.hint_tap_all,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = colors.textMuted
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val bleedingItems = listOf(
                        "PRESSURE" to strings.bleeding_pressure,
                        "SUTURE" to strings.bleeding_suture,
                        "HAEMOSTATIC" to strings.bleeding_haemostatic
                    )
                    bleedingItems.forEach { (code, label) ->
                        val isSelected = details.bleedingControl.any { it.equals(code, true) }
                        Surface(
                            onClick = {
                                if (readOnly) return@Surface
                                onUpdateDetails(ExtractionWrites.toggleBleeding(details, code))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) colors.primary.copy(alpha = 0.12f) else colors.surface,
                            border = BorderStroke(1.dp, if (isSelected) colors.primary else colors.outline)
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (isSelected) colors.primary else colors.text,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (details.bleedingControl.isNotEmpty()) {
                    val summaryText = details.bleedingControl.map { code ->
                        when (code.uppercase()) {
                            "PRESSURE" -> strings.bleeding_pressure
                            "SUTURE" -> strings.bleeding_suture
                            "HAEMOSTATIC" -> strings.bleeding_haemostatic
                            else -> code
                        }
                    }.joinToString(" · ")
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = colors.textMuted
                    )
                }
            }
        }

        // Socket Management Card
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
                    text = strings.card_socket,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                    color = colors.textMuted
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.packed, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.text)
                    Switch(
                        checked = details.socketPacked,
                        onCheckedChange = { if (!readOnly) onUpdateDetails(ExtractionWrites.setSocketPacked(details, it)) },
                        enabled = !readOnly,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.primary,
                            checkedTrackColor = colors.primary.copy(alpha = 0.3f)
                        )
                    )
                }

                if (details.socketPacked) {
                    HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clickable(enabled = !readOnly) { onOpenPicker("packing") },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.packed_with, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.text)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = renderPackLabel(details.socketPackingMaterial, strings),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = colors.textMuted
                            )
                            Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp), tint = colors.textMuted)
                        }
                    }
                }

                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)

                Text(
                    text = strings.socket_at_end,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = colors.text,
                    modifier = Modifier.padding(top = 4.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val socketStates = listOf(
                        "DRY" to strings.state_dry,
                        "OOZING" to strings.state_oozing,
                        "CONTROLLED" to strings.state_controlled
                    )
                    socketStates.forEach { (code, label) ->
                        val isSelected = details.socketState.equals(code, true)
                        Surface(
                            onClick = { if (!readOnly) onUpdateDetails(ExtractionWrites.setSocketState(details, code)) },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) colors.primary.copy(alpha = 0.12f) else colors.surface,
                            border = BorderStroke(0.5.dp, if (isSelected) colors.primary else colors.outline)
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (isSelected) colors.primary else colors.text,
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

fun labelForInstruction(code: String, strings: SurgicalStrings): String {
    return when (code.uppercase()) {
        "NO_RINSING_24H" -> strings.instruction_no_rinsing
        "SOFT_DIET" -> strings.instruction_soft_diet
        "COLD_COMPRESS" -> strings.instruction_cold_compress
        "PAIN_RELIEF" -> strings.instruction_pain_relief
        "NO_SMOKING" -> strings.instruction_no_smoking
        "CALL_IF_BLEEDING" -> strings.instruction_call_bleeding
        else -> code
    }
}

@Composable
fun SurgicalTabAfterCare(
    details: ProcedureDetails.ExtractionDetails,
    uiState: ProcedureWorkspaceUiState,
    readOnly: Boolean,
    strings: SurgicalStrings,
    generalStrings: AppStrings,
    colors: AppColors,
    onUpdateDetails: (ProcedureDetails) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current

    val sendAfterCare: () -> Unit = {
        val phone = uiState.patient?.phone.orEmpty()
        val normalized = validateAndBuildWhatsAppNumber(phone)
        if (normalized == null) {
            onError(strings.validation_missing_phone)
        } else {
            val body = ExtractionWrites.buildAfterCareWhatsAppMessage(
                details.instructionsSent,
                { code -> labelForInstruction(code, strings) },
                uiState.patient?.name.orEmpty(),
                generalStrings.whatsapp_post_op
            )
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=$normalized&text=${Uri.encode(body)}"))
            runCatching {
                context.startActivity(intent)
            }.onSuccess {
                onUpdateDetails(ExtractionWrites.markSent(details, System.currentTimeMillis()))
            }.onFailure {
                onError(strings.validation_send_failed)
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Post-Op Instructions Card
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
                        text = strings.card_instructions,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                        color = colors.textMuted
                    )
                    Text(
                        text = String.format(Locale.getDefault(), strings.instructions_counter_format, details.instructionsSent.size, 6),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = colors.primary
                    )
                }

                ExtractionWrites.INSTRUCTION_CODES.forEach { code ->
                    val label = labelForInstruction(code, strings)
                    val checked = details.instructionsSent.any { it.equals(code, true) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clickable(enabled = !readOnly) {
                                onUpdateDetails(ExtractionWrites.toggleInstruction(details, code))
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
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

                Spacer(Modifier.height(4.dp))

                if (details.instructionsSentAt == null) {
                    Button(
                        onClick = sendAfterCare,
                        enabled = !readOnly && details.instructionsSent.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Icon(Icons.Rounded.Send, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.send_to_patient, color = colors.onPrimary)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(16.dp), tint = colors.success)
                            val sentTimeStr = SimpleDateFormat("HH:mm, dd/MM/yyyy", Locale.getDefault()).format(Date(details.instructionsSentAt))
                            val sentFormatted = String.format(Locale.getDefault(), strings.sent_at_format, sentTimeStr)
                            Text(
                                text = String.format(Locale.getDefault(), strings.sent_with_time_format, strings.sent, sentFormatted),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = colors.textMuted
                            )
                        }

                        TextButton(
                            onClick = sendAfterCare,
                            enabled = !readOnly && details.instructionsSent.isNotEmpty()
                        ) {
                            Text(strings.send_again, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = colors.primary)
                        }
                    }
                }
            }
        }

        // Follow-Up & Review Card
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
                    text = strings.card_review,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                    color = colors.textMuted
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(enabled = !readOnly) {
                            val cal = Calendar.getInstance()
                            details.reviewDate?.let { cal.timeInMillis = it }
                            DatePickerDialog(context, { _, y, m, d ->
                                cal.set(y, m, d, 0, 0, 0)
                                cal.set(Calendar.MILLISECOND, 0)
                                onUpdateDetails(ExtractionWrites.setReviewDate(details, cal.timeInMillis))
                            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.review_date, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.text)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        val dateText = details.reviewDate?.let {
                            SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(it))
                        } ?: strings.no_review_date

                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = colors.textMuted
                        )
                        if (details.reviewDate != null && !readOnly) {
                            IconButton(
                                onClick = { onUpdateDetails(ExtractionWrites.clearReviewDate(details)) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Rounded.Close, null, modifier = Modifier.size(14.dp), tint = colors.danger)
                            }
                        } else {
                            Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp), tint = colors.textMuted)
                        }
                    }
                }

                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.suture_removal, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = colors.text)
                    Switch(
                        checked = details.sutureRemovalRequired,
                        onCheckedChange = { if (!readOnly) onUpdateDetails(ExtractionWrites.setSutureRemovalRequired(details, it)) },
                        enabled = !readOnly,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.primary,
                            checkedTrackColor = colors.primary.copy(alpha = 0.3f)
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun SurgicalTabComplications(
    details: ProcedureDetails.ExtractionDetails,
    readOnly: Boolean,
    strings: SurgicalStrings,
    colors: AppColors,
    onUpdateDetails: (ProcedureDetails) -> Unit
) {
    val complicationCodes = listOf(
        "NONE" to strings.comp_none,
        "DRY_SOCKET" to strings.comp_dry_socket,
        "BLEEDING" to strings.comp_bleeding,
        "SWELLING" to strings.comp_swelling,
        "TRISMUS" to strings.comp_trismus,
        "FRACTURE" to strings.comp_fracture
    )

    val activeComp = details.complications.firstOrNull()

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
                complicationCodes.forEach { (code, label) ->
                    val isSelected = if (code == "NONE") details.complications.isEmpty() else activeComp?.tag.equals(code, true)
                    Surface(
                        onClick = {
                            if (readOnly) return@Surface
                            val newDetails = ExtractionWrites.setComplication(details, if (code == "NONE") "" else code, activeComp?.detail ?: "")
                            onUpdateDetails(newDetails)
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
            }

            if (details.complications.isNotEmpty() && activeComp != null && !activeComp.tag.equals("NONE", true)) {
                OutlinedTextField(
                    value = activeComp.detail,
                    onValueChange = { newDetail ->
                        val newDetails = ExtractionWrites.setComplication(details, activeComp.tag, newDetail)
                        onUpdateDetails(newDetails)
                    },
                    enabled = !readOnly,
                    placeholder = { Text(strings.optional) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    maxLines = 4
                )
            }
        }
    }
}

@Composable
fun SurgicalSharedNotesCard(
    modifier: Modifier = Modifier,
    details: ProcedureDetails.ExtractionDetails,
    readOnly: Boolean,
    strings: SurgicalStrings,
    colors: AppColors,
    onOpenNotesDialog: () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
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

                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = colors.primary.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = strings.shared,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = details.notes.ifBlank { strings.no_notes },
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = if (details.notes.isNotBlank()) colors.text else colors.textMuted,
                    maxLines = 4
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                Text(
                    text = strings.notes_footnote,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = colors.textMuted
                )
            }
        }
    }
}

@Composable
fun SurgicalOptionPickerDialog(
    title: String,
    options: List<Pair<String, String>>,
    currentSelected: String,
    strings: SurgicalStrings,
    restorativeStrings: com.aoclinic.ui.theme.RestorativeStrings,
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
                        placeholder = { Text(strings.agent_other) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                    val resolvedSelection = ExtractionWrites.resolvePickerSelection(otherText, options, listOf(strings.unset, restorativeStrings.unset))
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
                        Text(restorativeStrings.save, color = colors.onPrimary)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(restorativeStrings.cancel, color = colors.textMuted)
            }
        },
        containerColor = colors.surface
    )
}

@Composable
fun CancelProcedureDialog(
    isLoading: Boolean,
    strings: SurgicalStrings,
    colors: AppColors,
    onDismiss: () -> Unit,
    onConfirm: (Double, String) -> Unit
) {
    var retainedText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.cancel, fontWeight = FontWeight.Bold, color = colors.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = retainedText,
                    onValueChange = { if (it.all { c -> c.isDigit() }) retainedText = it },
                    label = { Text(strings.procedure_value_label) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(strings.notes) },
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
                Text(strings.cancel, color = colors.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.keep_open, color = colors.textMuted)
            }
        },
        containerColor = colors.surface
    )
}

fun resolveAgentCode(stored: String, strings: SurgicalStrings): String {
    if (stored.isBlank()) return ""
    val options = listOf(
        "ARTICAINE_100" to strings.agent_articaine_100,
        "ARTICAINE_200" to strings.agent_articaine_200,
        "LIDO_80" to strings.agent_lido_80,
        "LIDO_100" to strings.agent_lido_100,
        "MEPI_PLAIN" to strings.agent_mepi_plain,
        "BUPI" to strings.agent_bupi,
        "PRILO" to strings.agent_prilo
    )
    if (options.any { it.first.equals(stored, true) }) return stored
    val match = options.find { it.second.equals(stored, true) }
    if (match != null) return match.first
    return stored
}

fun renderAgentLabel(stored: String, strings: SurgicalStrings): String {
    if (stored.isBlank()) return strings.unset
    val code = resolveAgentCode(stored, strings)
    val optionsMap = mapOf(
        "ARTICAINE_100" to strings.agent_articaine_100,
        "ARTICAINE_200" to strings.agent_articaine_200,
        "LIDO_80" to strings.agent_lido_80,
        "LIDO_100" to strings.agent_lido_100,
        "MEPI_PLAIN" to strings.agent_mepi_plain,
        "BUPI" to strings.agent_bupi,
        "PRILO" to strings.agent_prilo
    )
    return optionsMap[code] ?: stored
}

fun resolvePackCode(stored: String, strings: SurgicalStrings): String {
    if (stored.isBlank()) return ""
    val options = listOf(
        "GELATIN" to strings.pack_gelatin,
        "COLLAGEN" to strings.pack_collagen,
        "OXIDISED" to strings.pack_oxidised,
        "GRAFT" to strings.pack_graft,
        "PRF" to strings.pack_prf
    )
    if (options.any { it.first.equals(stored, true) }) return stored
    val match = options.find { it.second.equals(stored, true) }
    if (match != null) return match.first
    return stored
}

fun renderPackLabel(stored: String, strings: SurgicalStrings): String {
    if (stored.isBlank()) return strings.unset
    val code = resolvePackCode(stored, strings)
    val optionsMap = mapOf(
        "GELATIN" to strings.pack_gelatin,
        "COLLAGEN" to strings.pack_collagen,
        "OXIDISED" to strings.pack_oxidised,
        "GRAFT" to strings.pack_graft,
        "PRF" to strings.pack_prf
    )
    return optionsMap[code] ?: stored
}

fun renderSocketStateLabel(stored: String, strings: SurgicalStrings): String {
    return when (stored.uppercase()) {
        "DRY" -> strings.state_dry
        "OOZING" -> strings.state_oozing
        "CONTROLLED" -> strings.state_controlled
        else -> stored.ifBlank { strings.unset }
    }
}
