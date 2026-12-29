package com.aoclinic.ui.screens.workspace.preventive

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.pricing.MissingPricePrompt
import com.aoclinic.domain.pricing.PriceVariantCatalog
import com.aoclinic.domain.workspace.PreventiveWrites
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceUiState
import com.aoclinic.ui.screens.workspace.components.MissingPriceDialog
import com.aoclinic.ui.screens.workspace.components.WorkspaceActionBar
import com.aoclinic.ui.screens.workspace.components.WorkspaceContextBar
import com.aoclinic.ui.screens.workspace.components.WorkspaceNotesCard
import com.aoclinic.ui.screens.workspace.restorative.PriceDialog
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PedoWorkspaceScreen(
    uiState: ProcedureWorkspaceUiState,
    onBack: () -> Unit,
    onSaveActive: () -> Unit,
    onComplete: () -> Unit,
    onCompleteWithPrice: (Double, Boolean) -> Unit,
    onClearPriceListFailure: () -> Unit,
    onCancel: (Double, String) -> Unit,
    onOverrideCost: (Double?) -> Unit,
    onUpdateDetails: (ProcedureDetails) -> Unit,
    onClearError: () -> Unit,
    onSelectAppointment: (String) -> Unit,
    onDismissNextAppointment: () -> Unit,
    onReactivate: () -> Unit,
    onOpenPrescription: (() -> Unit)? = null
) {
    val colors = LocalAppColors.current
    val strings = LocalStrings.current
    val generalStrings = strings.general
    val preventiveStrings = strings.preventive
    val restorativeStrings = strings.restorativeGroup
    val surgicalStrings = strings.surgicalGroup

    val details = uiState.procedureDetails as? ProcedureDetails.PedoVisitDetails ?: ProcedureDetails.PedoVisitDetails()
    val readOnly = !uiState.canEdit

    var showPriceOverrideDialog by remember { mutableStateOf(false) }
    var showMissingPriceDialog by remember { mutableStateOf(false) }
    var showTeethPicker by remember { mutableStateOf(false) }
    var showRecallPicker by remember { mutableStateOf(false) }
    var showAgePicker by remember { mutableStateOf(false) }

    val toothNumber = details.linkedTeeth.firstOrNull() ?: 0
    val toothTypeLabel = surgicalStrings.general_badge
    val procedureName = preventiveStrings.procedureName(ProcedureType.PEDO_GEN)

    val visitDateFormatted = uiState.visit?.visitDate?.let {
        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(it))
    } ?: ""
    val openDaysText = surgicalStrings.open_today
    val diagnosisText = if (uiState.diagnosisNames.isEmpty()) {
        surgicalStrings.no_diagnosis
    } else {
        String.format(Locale.US, surgicalStrings.diagnosis_format, uiState.diagnosisNames.joinToString(", "))
    }

    val matchedVariant = uiState.availableVariants.find { it.variant.equals(PriceVariantCatalog.DEFAULT_KEY, true) }
    val resolvedPrice = uiState.manualCostOverride ?: matchedVariant?.price ?: uiState.resolvedCost
    val priceText = String.format(Locale.getDefault(), "%.0f %s", resolvedPrice, generalStrings.currency)

    fun handleFinish() {
        if (MissingPricePrompt.shouldAsk(
                hasPricedVariant = MissingPricePrompt.hasPricedVariant(uiState.availableVariants.map { it.variant to it.price }, PriceVariantCatalog.DEFAULT_KEY),
                savedCost = uiState.resolvedCost,
                override = uiState.manualCostOverride,
                selectionChosen = true
            )
        ) {
            showMissingPriceDialog = true
        } else {
            onComplete()
        }
    }

    val preventionCodes = listOf("cleaning_polish", "fluoride_varnish", "sealant", "brushing_instruction", "dietary_advice", "silver_nitrate")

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
                            Text(
                                text = String.format(Locale.getDefault(), restorativeStrings.visit_subtitle_format, visitDateFormatted),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = colors.textMuted
                            )
                        }
                    }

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
                                        text = if (toothNumber > 0) "$toothNumber" else surgicalStrings.general_badge,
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
                        }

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

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = surgicalStrings.procedure_value_label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                                color = colors.textMuted
                            )
                            Text(
                                text = priceText,
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                                color = colors.text
                            )

                            matchedVariant?.let { v ->
                                Text(
                                    text = String.format(Locale.getDefault(), surgicalStrings.list_price_format, String.format(Locale.getDefault(), "%.0f", v.price)),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = colors.textMuted
                                )
                            }

                            TextButton(
                                onClick = { showPriceOverrideDialog = true },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(12.dp), tint = colors.primary)
                                Spacer(Modifier.width(4.dp))
                                Text(surgicalStrings.edit_price, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = colors.primary)
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .border(BorderStroke(0.5.dp, colors.outline))
                    .padding(16.dp)
            ) {
                if (uiState.priceListWriteFailed) {
                    Surface(
                        color = colors.danger.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clickable { onClearPriceListFailure() }
                    ) {
                        Text(
                            text = surgicalStrings.price_list_write_failed,
                            color = colors.danger,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(8.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                WorkspaceActionBar(
                    recordStatus = uiState.currentRecord?.status,
                    procedureType = ProcedureType.PEDO_GEN,
                    canCreate = uiState.canCreate,
                    canEdit = uiState.canEdit,
                    canDelete = uiState.canDelete,
                    canCancelCompleted = uiState.canCancelCompleted,
                    isLoading = uiState.isLoading,
                    onSaveActive = onSaveActive,
                    onComplete = { handleFinish() },
                    onCancel = { refund, note -> onCancel(refund, note) },
                    onReactivate = onReactivate
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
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

            // Card 1: CHILD AND BEHAVIOUR
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(0.5.dp, colors.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Age row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !readOnly) { showAgePicker = true }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(preventiveStrings.pedo_age, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.text)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            val ageText = String.format(Locale.getDefault(), preventiveStrings.pedo_age_value_format, details.ageYears, details.ageMonths)
                            Text(ageText, fontSize = 13.sp, color = colors.primary, fontWeight = FontWeight.Bold)
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.textMuted, modifier = Modifier.size(20.dp))
                        }
                    }

                    HorizontalDivider(color = colors.outline.copy(alpha = 0.5f), thickness = 0.5.dp)

                    // Teeth treated row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !readOnly) { showTeethPicker = true }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(preventiveStrings.pedo_teeth, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.text)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            val teethText = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth.joinToString(", ") else strings.all
                            Text(teethText, fontSize = 13.sp, color = colors.primary, fontWeight = FontWeight.Bold)
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.textMuted, modifier = Modifier.size(20.dp))
                        }
                    }

                    HorizontalDivider(color = colors.outline.copy(alpha = 0.5f), thickness = 0.5.dp)

                    // Cooperation segment
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(preventiveStrings.pedo_cooperation, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.text)
                        val coops = listOf(
                            "COOPERATIVE" to preventiveStrings.coop_cooperative,
                            "ANXIOUS" to preventiveStrings.coop_anxious,
                            "UNCOOPERATIVE" to preventiveStrings.coop_uncooperative
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .border(BorderStroke(1.dp, colors.outline), RoundedCornerShape(10.dp))
                        ) {
                            coops.forEachIndexed { index, (code, label) ->
                                val selected = details.cooperation == code
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(
                                            if (selected) colors.primary else colors.surface,
                                            when (index) {
                                                0 -> RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp)
                                                coops.size - 1 -> RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)
                                                else -> RoundedCornerShape(0.dp)
                                            }
                                        )
                                        .clickable(enabled = !readOnly) {
                                            onUpdateDetails(PreventiveWrites.setCooperation(details, code))
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) colors.surface else colors.text
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = colors.outline.copy(alpha = 0.5f), thickness = 0.5.dp)

                    // Parent in room switch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(preventiveStrings.pedo_parent_in_room, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.text)
                        Switch(
                            checked = details.parentInRoom,
                            onCheckedChange = if (!readOnly) { { checked -> onUpdateDetails(PreventiveWrites.setParentInRoom(details, checked)) } } else null,
                            colors = SwitchDefaults.colors(checkedThumbColor = colors.surface, checkedTrackColor = colors.primary)
                        )
                    }
                }
            }

            // Card 2: WHAT WAS DONE THIS VISIT
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(0.5.dp, colors.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = preventiveStrings.pedo_prevention,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            color = colors.text
                        )
                        val completedCount = preventionCodes.count { details.preventionDone.contains(it) }
                        val countText = String.format(Locale.getDefault(), preventiveStrings.sealant_step_count_format, completedCount, preventionCodes.size)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = colors.primary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = countText,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = colors.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    val preventionLabels = mapOf(
                        "cleaning_polish" to preventiveStrings.prevention_cleaning_polish,
                        "fluoride_varnish" to preventiveStrings.prevention_fluoride_varnish,
                        "sealant" to preventiveStrings.prevention_sealant,
                        "brushing_instruction" to preventiveStrings.prevention_brushing_instruction,
                        "dietary_advice" to preventiveStrings.prevention_dietary_advice,
                        "silver_nitrate" to preventiveStrings.prevention_silver_nitrate
                    )

                    ContextualFlowRow(
                        itemCount = preventionCodes.size,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { index ->
                        val code = preventionCodes[index]
                        val label = preventionLabels[code] ?: code
                        val isSelected = details.preventionDone.contains(code)
                        FilterChip(
                            selected = isSelected,
                            onClick = { if (!readOnly) onUpdateDetails(PreventiveWrites.togglePrevention(details, code)) },
                            label = { Text(label, fontSize = 12.sp) },
                            leadingIcon = if (isSelected) {
                                { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(14.dp)) }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary.copy(alpha = 0.15f),
                                selectedLabelColor = colors.primary
                            )
                        )
                    }
                }
            }

            // Card 3: FOLLOW-UP AND RISK
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(0.5.dp, colors.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = preventiveStrings.pedo_caries_risk,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                        color = colors.text
                    )

                    val risks = listOf(
                        "LOW" to preventiveStrings.risk_low,
                        "MODERATE" to preventiveStrings.risk_moderate,
                        "HIGH" to preventiveStrings.risk_high
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .border(BorderStroke(1.dp, colors.outline), RoundedCornerShape(10.dp))
                    ) {
                        risks.forEachIndexed { index, (code, label) ->
                            val selected = details.cariesRisk == code
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(
                                        if (selected) colors.primary else colors.surface,
                                        when (index) {
                                            0 -> RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp)
                                            risks.size - 1 -> RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)
                                            else -> RoundedCornerShape(0.dp)
                                        }
                                    )
                                    .clickable(enabled = !readOnly) {
                                        onUpdateDetails(PreventiveWrites.setCariesRisk(details, code))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) colors.surface else colors.text
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = colors.outline.copy(alpha = 0.5f), thickness = 0.5.dp)

                    // Next visit row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !readOnly) { showRecallPicker = true }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(preventiveStrings.pedo_next_visit, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.text)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            val recallLabel = when (details.recallMonths) {
                                3 -> preventiveStrings.recall_3_months
                                6 -> preventiveStrings.recall_6_months
                                12 -> preventiveStrings.recall_12_months
                                else -> preventiveStrings.recall_none
                            }
                            Text(recallLabel, fontSize = 13.sp, color = colors.primary, fontWeight = FontWeight.Bold)
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.textMuted, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // Shared Notes Card
            WorkspaceNotesCard(
                title = surgicalStrings.notes,
                sharedBadge = surgicalStrings.shared,
                editLabel = surgicalStrings.edit_notes,
                footnote = surgicalStrings.notes_footnote,
                noNotesLabel = surgicalStrings.no_notes,
                notes = details.notes,
                readOnly = readOnly,
                strings = restorativeStrings,
                onNotesChange = { newNotes -> onUpdateDetails(PreventiveWrites.setNotes(details, newNotes)) }
            )
        }
    }

    if (showPriceOverrideDialog) {
        PriceDialog(
            initialCost = resolvedPrice,
            variantLabel = matchedVariant?.label ?: procedureName,
            strings = restorativeStrings,
            colors = colors,
            onDismiss = { showPriceOverrideDialog = false },
            onOverride = { newPrice ->
                onOverrideCost(newPrice)
                showPriceOverrideDialog = false
            }
        )
    }

    if (showMissingPriceDialog) {
        MissingPriceDialog(
            title = surgicalStrings.missing_price_title,
            body = String.format(Locale.getDefault(), surgicalStrings.missing_price_body_format, procedureName),
            fieldLabel = surgicalStrings.missing_price_field,
            saveAsDefaultLabel = surgicalStrings.missing_price_save_default,
            confirmLabel = surgicalStrings.missing_price_confirm,
            cancelLabel = generalStrings.cancel,
            invalidLabel = surgicalStrings.missing_price_invalid,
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

    if (showTeethPicker) {
        TeethPickerDialog(
            initialSelectedTeeth = details.linkedTeeth,
            onDismiss = { showTeethPicker = false },
            onConfirm = { newTeeth ->
                onUpdateDetails(PreventiveWrites.setLinkedTeeth(details, newTeeth))
                showTeethPicker = false
            }
        )
    }

    if (showRecallPicker) {
        val recalls = listOf(
            0 to preventiveStrings.recall_none,
            3 to preventiveStrings.recall_3_months,
            6 to preventiveStrings.recall_6_months,
            12 to preventiveStrings.recall_12_months
        )
        AlertDialog(
            onDismissRequest = { showRecallPicker = false },
            title = { Text(preventiveStrings.pedo_next_visit) },
            text = {
                Column {
                    recalls.forEach { (months, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateDetails(PreventiveWrites.setRecallMonths(details, months))
                                    showRecallPicker = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, fontSize = 15.sp, color = colors.text)
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }

    if (showAgePicker) {
        var tempYears by remember { mutableStateOf(details.ageYears.toString()) }
        var tempMonths by remember { mutableStateOf(details.ageMonths.toString()) }
        AlertDialog(
            onDismissRequest = { showAgePicker = false },
            title = { Text(preventiveStrings.pedo_age) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tempYears,
                        onValueChange = { tempYears = it },
                        label = { Text(preventiveStrings.pedo_age_years) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = tempMonths,
                        onValueChange = { tempMonths = it },
                        label = { Text(preventiveStrings.pedo_age_months) },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val y = tempYears.toIntOrNull() ?: details.ageYears
                    val m = tempMonths.toIntOrNull() ?: details.ageMonths
                    onUpdateDetails(PreventiveWrites.setAge(details, y, m))
                    showAgePicker = false
                }) {
                    Text(generalStrings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAgePicker = false }) {
                    Text(generalStrings.cancel)
                }
            }
        )
    }
}
