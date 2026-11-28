package com.aoclinic.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.screens.procedure.ProcedureFormDispatcher
import com.aoclinic.ui.screens.procedure.components.LinkedLabOrderSection
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProcedureScreen(
    visitId: String,
    toothNumber: Int,
    procedureTypeName: String,
    units: String = "none",
    patientId: String? = null,
    appointmentId: String? = null,
    onBack: () -> Unit,
) {
    val L = LocalStrings.current
    val vm: ProcedureVm = hiltViewModel()
    val haptic = LocalHapticFeedback.current
    
    val currentType = remember { try { ProcedureType.valueOf(procedureTypeName) } catch(_: Exception) { ProcedureType.FOLLOW_UP } }
    val selectedUnits = remember(units) {
        if (units.isBlank() || units == "none") emptyList()
        else units.split(",").mapNotNull { it.trim().toIntOrNull() }
    }
    var effectiveUnits by remember { mutableStateOf<List<Int>>(selectedUnits) }
    
    val uiState by vm.uiState.collectAsState()
    val resolvedCost by vm.resolvedCost.collectAsState()
    val availableVariants by vm.availableVariants.collectAsState()
    val selectedVariant by vm.selectedVariant.collectAsState()
    val patient by vm.patient.collectAsState()
    val debt by vm.debt.collectAsState()
    val templates by vm.noteTemplates.collectAsState(emptyList())
    val patientLabOrders by vm.patientLabOrders.collectAsState()
    val selectedLabOrderId by vm.selectedLabOrderId.collectAsState()
    val totalLabFee = uiState.procedureDetails.sessions.sumOf { it.labFee }

    var showAddSession by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showChangeTypeDialog by remember { mutableStateOf(false) }
    var pendingBulkAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showBulkConfirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var isReady by remember(toothNumber, currentType, visitId) { mutableStateOf(false) }

    LaunchedEffect(toothNumber, currentType, visitId, patientId, appointmentId) {
        if (patientId != null) {
            vm.initContext(patientId, visitId, appointmentId)
        } else {
            vm.loadPatientByVisit(visitId)
        }
        val record = vm.loadRecordAndDetails(visitId, toothNumber, currentType)
        vm.loadVariantsForProcedure(currentType, toothNumber)
        effectiveUnits = if (selectedUnits.isNotEmpty()) {
            selectedUnits
        } else if (record?.groupId != null) {
            vm.getGroupUnits(record.groupId, visitId)
        } else {
            emptyList()
        }
        isReady = true
    }


    if (!isReady) {
        LoadingScreen()
        return
    }

    // USER CHOICE SHEET FOR AMBIGUITY / CONFLICT (CASE_SELECTION_REQUIRED)
    uiState.conflictState?.let { conflict ->
        ModalBottomSheet(
            onDismissRequest = { vm.dismissConflict() },
            containerColor = Layer1
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Warning, null, tint = Cyan)
                    Text("🦷 توجد أكثر من حالة علاجية محتملة", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp)
                }
                Text(conflict.message, color = TextSecondary, fontSize = 14.sp)

                Text("اختر حالة علاجية قائمة أو ابدأ حالة جديدة:", fontWeight = FontWeight.SemiBold, color = Cyan, fontSize = 14.sp)

                LazyColumn(
                    modifier = Modifier.heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(conflict.candidates) { case ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Ink)
                                .border(1.dp, Edge, RoundedCornerShape(12.dp))
                                .clickable { vm.resolveConflictWithExistingCase(case.id) }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(case.procedureType.name.replace("_", " "), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                val scopeText = when {
                                    case.toothNumber != null -> "السن: #${case.toothNumber}"
                                    case.targetTeethJson != null -> "النطاق: ${case.targetTeethJson}"
                                    else -> "عام / الفم بالكامل"
                                }
                                Text(scopeText, color = TextSecondary, fontSize = 12.sp)
                            }
                            StatusBadge(style = BadgeStyle.IN_PROGRESS)
                        }
                    }
                }

                OutlinedButton(
                    onClick = { vm.resolveConflictWithNewCase() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Cyan)
                ) {
                    Icon(Icons.Rounded.Add, null, tint = Cyan)
                    Spacer(Modifier.width(8.dp))
                    Text("بدء حالة علاجية جديدة", color = Cyan, fontWeight = FontWeight.Bold)
                }

                TextButton(
                    onClick = { vm.dismissConflict() },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("إلغاء", color = TextTertiary)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // VALIDATION ERROR DIALOG
    uiState.validationError?.let { err ->
        AlertDialog(
            onDismissRequest = { vm.clearValidationError() },
            title = { Text("⚠️ تنبيه (Action Required)") },
            text = { Text(err) },
            confirmButton = {
                TextButton(onClick = { vm.clearValidationError() }) {
                    Text("حسناً", color = Cyan, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    Scaffold(
        containerColor = Ink,
        topBar = {
            DetailTopBar(
                title = currentType.name.replace("_", " "),
                onBack = onBack,
                badge = {
                    StatusBadge(
                        style = when (uiState.currentRecord?.status ?: RecordStatus.ACTIVE) {
                            RecordStatus.ACTIVE -> BadgeStyle.IN_PROGRESS
                            RecordStatus.COMPLETED -> BadgeStyle.COMPLETED
                            RecordStatus.PROPOSED -> BadgeStyle.PLANNED
                            else -> BadgeStyle.PLANNED
                        }
                    )
                },
                actions = {
                    if (uiState.currentRecord != null) {
                        IconButton(onClick = { showChangeTypeDialog = true }) {
                            Icon(Icons.Rounded.SwapHoriz, null, tint = Cyan)
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Rounded.Delete, null, tint = Red)
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // PATIENT STRIP
            patient?.let { p ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Layer1)
                        .border(1.dp, Edge, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Cyan.copy(0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(p.name.take(1).uppercase(), color = Cyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = p.name,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            color = TextPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    if (debt > 0.1) {
                        MoneyText(debt, colorBySign = true, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // FORM AREA
            AOClinicCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    ProcedureFormDispatcher(
                        type = currentType,
                        vm = vm,
                        visitId = visitId,
                        currentTooth = toothNumber,
                        selectedUnits = effectiveUnits,
                        patient = patient,
                        templates = templates,
                        initialDetails = uiState.procedureDetails,
                        initialCost = uiState.currentRecord?.cost ?: 0.0,
                        currentDetails = uiState.procedureDetails,
                        resolvedCost = resolvedCost,
                        haptic = haptic,
                        onBack = onBack,
                        onSaveSuccess = onBack,
                        onSetPendingBulkAction = { action -> pendingBulkAction = action },
                        onShowBulkConfirm = { showBulkConfirm = true },
                        onShowNextAppointmentPrompt = {},
                        onSetFullscreenImage = {},
                        onSetHasUnsavedChanges = {}
                    )
                }
            }

            // COST DISPLAY
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(GreenDim)
                    .border(1.dp, GreenBorder, RoundedCornerShape(13.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("💰 ${L.procedure_cost}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    MoneyText(resolvedCost, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, color = Green, fontSize = 22.sp))
                }

                if (availableVariants.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(availableVariants) { variant ->
                            val isSelected = selectedVariant?.id == variant.id
                            Surface(
                                onClick = { vm.selectVariant(variant) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) CyanDim else Layer2,
                                border = BorderStroke(1.dp, if (isSelected) CyanBorder else Color.Transparent)
                            ) {
                                Text(
                                    text = "${variant.variant}: ${variant.price.toInt()}",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) Cyan else TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // LINKED LAB ORDER SECTION
            LinkedLabOrderSection(
                patientLabOrders = patientLabOrders,
                selectedLabOrderId = selectedLabOrderId,
                totalLabFee = totalLabFee,
                onSelectLabOrder = { id -> vm.setSelectedLabOrderId(id) },
                onCreateAndLinkLabOrder = {
                    scope.launch {
                        val workType = currentType.name.replace("_", " ")
                        val teethStr = if (effectiveUnits.isNotEmpty()) effectiveUnits.joinToString(",") else toothNumber.toString()
                        vm.createAndSelectLabOrder(
                            workType = workType,
                            toothNumbers = teethStr,
                            cost = totalLabFee
                        )
                    }
                }
            )

            // SESSIONS SECTION
            AOClinicCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(L.sessions, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                        IconButton(
                            onClick = { showAddSession = true },
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(CyanDim)
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = Cyan, modifier = Modifier.size(16.dp))
                        }
                    }

                    if (uiState.procedureDetails.sessions.isEmpty()) {
                        Text(L.no_transactions, style = MaterialTheme.typography.bodySmall, color = TextTertiary, modifier = Modifier.padding(vertical = 8.dp))
                    } else {
                        uiState.procedureDetails.sessions.forEachIndexed { index, session ->
                            SessionListItem(index + 1, session) { vm.deleteSession(session.id) }
                        }
                    }
                }
            }

            Spacer(Modifier.height(40.dp))
        }
    }

    if (showAddSession) {
        AddSessionBottomSheet(
            onDismiss = { showAddSession = false },
            onConfirm = { desc ->
                vm.addSession(desc, vm.currentUserUid ?: "")
                showAddSession = false
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Procedure") },
            text = { Text("This will permanently delete this procedure and reverse any related charges. Are you sure?") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    scope.launch {
                        vm.deleteProcedure(visitId, toothNumber, currentType, effectiveUnits)
                        onBack()
                    }
                }) { Text("Delete", color = Red) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showChangeTypeDialog) {
        AlertDialog(
            onDismissRequest = { showChangeTypeDialog = false },
            title = { Text("Change Procedure Type") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Current: ${currentType.name.replace("_", " ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        "Current clinical data will be lost.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Red
                    )
                    Spacer(Modifier.height(8.dp))
                    val commonTypes = listOf(
                        ProcedureType.FOLLOW_UP,
                        ProcedureType.RCT,
                        ProcedureType.EXTRACTION,
                        ProcedureType.FILLING,
                        ProcedureType.CROWN,
                        ProcedureType.BRIDGE,
                        ProcedureType.SCALING,
                        ProcedureType.IMPLANT_PLACEMENT,
                        ProcedureType.IMPLANT_RESTORATION,
                        ProcedureType.VITAL_PULP_THERAPY,
                        ProcedureType.APEXIFICATION,
                        ProcedureType.REVASCULARIZATION,
                        ProcedureType.ENDO_REtreatment
                    ).filter { it != currentType }

                    commonTypes.forEach { type ->
                        Surface(
                            onClick = {
                                showChangeTypeDialog = false
                                scope.launch {
                                    vm.changeProcedureType(type, visitId, toothNumber)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Transparent
                        ) {
                            Text(
                                type.name.replace("_", " "),
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                color = Color.White
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showChangeTypeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showBulkConfirm) {
        val unitCount = effectiveUnits.size.coerceAtLeast(1)
        AlertDialog(
            onDismissRequest = { showBulkConfirm = false; pendingBulkAction = null },
            title = { Text("Confirm Bulk Save") },
            text = {
                Column {
                    Text("This will save records for ${effectiveUnits.size} teeth: ${effectiveUnits.joinToString(", ")}")
                    Spacer(Modifier.height(8.dp))
                    Text("Total cost: ${"%.2f".format(resolvedCost)}")
                    Text("Per tooth: ${"%.2f".format(resolvedCost / unitCount)}")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showBulkConfirm = false
                    pendingBulkAction?.invoke()
                    pendingBulkAction = null
                }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkConfirm = false; pendingBulkAction = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun SessionListItem(number: Int, session: TreatmentSession, onDelete: () -> Unit) {
    val dateStr = remember(session.date) { SimpleDateFormat("dd/MM", Locale.US).format(Date(session.date)) }
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(CyanDim),
            contentAlignment = Alignment.Center
        ) {
            Text(number.toString(), style = MaterialTheme.typography.labelSmall.copy(fontFamily = SpaceMonoFont, color = Cyan))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(session.title, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            Text(dateStr, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.Delete, null, tint = RedDim, modifier = Modifier.size(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSessionBottomSheet(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val L = LocalStrings.current
    var description by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Layer1,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Layer3) }
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .padding(bottom = 32.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(L.add_session, style = MaterialTheme.typography.headlineSmall, color = TextPrimary)

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text(L.session_desc) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Cyan,
                    unfocusedBorderColor = Edge
                )
            )

            AOClinicButton(
                text = L.add_session,
                variant = ButtonVariant.SUCCESS,
                onClick = {
                    onConfirm(description)
                }
            )
        }
    }
}
