package com.aoclinic.ui.screens.patient

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.PatientAllergyEntity
import com.aoclinic.data.db.PatientConditionEntity
import com.aoclinic.ui.screens.PatientProfileUiEvent
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientFinance
import com.aoclinic.domain.*
import com.aoclinic.domain.pricing.PriceVariantResolver
import com.aoclinic.system.IdGenerator
import com.aoclinic.ui.screens.ActiveEncounterUiModel
import com.aoclinic.ui.screens.patient.components.LegacyIntakeCard
import com.aoclinic.ui.screens.EncounterResolutionStatus
import com.aoclinic.ui.screens.PatientProfileVm
import com.aoclinic.ui.components.*
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.*
import kotlinx.serialization.json.Json
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Tooth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClinicalTab(
    vm: PatientProfileVm,
    isDoctor: Boolean = true,
    onOpenChart: () -> Unit,
    onOpenProcedure: (String, Int, String, String?) -> Unit,
    onOpenPrescription: () -> Unit = {},
    onAddPayment: () -> Unit
) {
    val strings = LocalStrings.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isArabic = com.aoclinic.ui.theme.v2.resolveIsArabic(com.aoclinic.LocalAppLanguage.current, configuration.locales[0].language)
    val uiState by vm.uiState.collectAsState()
    val patient by vm.patient.collectAsState()
    val allRecords by vm.allRecords.collectAsState()
    val longitudinalSummary by vm.longitudinalSummary.collectAsState()
    val longitudinalAvailable by vm.longitudinalAvailable.collectAsState()
    val canEditClinical by vm.canEditClinical.collectAsState()
    val isConditionSubmitting by vm.isConditionSubmitting.collectAsState()
    val isAllergySubmitting by vm.isAllergySubmitting.collectAsState()
    val scope = rememberCoroutineScope()
    
    var showAddAllergy by remember { mutableStateOf(false) }
    var showAddMedication by remember { mutableStateOf(false) }
    var showAddCondition by remember { mutableStateOf(false) }
    var showAddRisk by remember { mutableStateOf(false) }
    var showAddSurgery by remember { mutableStateOf(false) }
    var editingAllergy by remember { mutableStateOf<PatientAllergyEntity?>(null) }
    var editingCondition by remember { mutableStateOf<PatientConditionEntity?>(null) }

    var showVisitDialog by remember { mutableStateOf(false) }
    var selectedEncounterForDetails by remember { mutableStateOf<VisitWithCalculatedFinance?>(null) }
    var encounterDetailsSheetOpen by remember { mutableStateOf(false) }

    var selectedTooth by remember { mutableStateOf<Int?>(null) }
    var procedureSheetTooth by remember { mutableStateOf<Int?>(null) }
    var chartSymptomsSheetOpen by remember { mutableStateOf(false) }

    var pendingTooth by remember { mutableStateOf<Int?>(null) }
    var pendingProcType by remember { mutableStateOf<ProcedureType?>(null) }
    var complaintText by remember { mutableStateOf("") }

    val proceedWithProcedure: () -> Unit = proceed@{
        val tooth = pendingTooth ?: return@proceed
        val type = pendingProcType ?: return@proceed
        Log.d("AO_FORENSIC_B1_VISIT", "proceedWithProcedure CANONICAL RESOLVER START tooth=$tooth type=${type.name} timestamp=${System.currentTimeMillis()}")
        
        scope.launch(Dispatchers.IO) {
            val res = vm.resolveOrCreateActiveVisit()
            if (res is AppResult.Success) {
                val visit = res.data
                if (complaintText.isNotBlank()) {
                    vm.upsertVisit(visit.copy(complaint = complaintText, updatedAt = System.currentTimeMillis()))
                }
                withContext(Dispatchers.Main) {
                    Log.d("AO_FORENSIC_B1_VISIT", "proceedWithProcedure onOpenProcedure WITH CANONICAL RESOLVED VISIT: ${visit.id}")
                    complaintText = ""
                    onOpenProcedure(visit.id, tooth, type.name, null)
                }
            } else {
                Log.e("AO_FORENSIC_B1_VISIT", "proceedWithProcedure CANONICAL RESOLVER FAILED")
            }
        }
    }

    Log.d("AO_FORENSIC_B1_UI", "PatientClinicalTab compose allRecords.size=${allRecords.size} Tooth#16 match=${allRecords.find { it.toothNumber == 16 }?.id} procedureType=${allRecords.find { it.toothNumber == 16 }?.procedureType} timestamp=${System.currentTimeMillis()}")

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 100.dp)
        ) {
            // -1.5 SMART MEDICAL RISK ALERT BANNER
            item {
                SmartRiskBannerBar(
                    summary = longitudinalSummary,
                    patientName = patient?.name ?: "",
                    patientPhone = patient?.phone ?: ""
                )
            }

            // -1. LONGITUDINAL SUMMARY CARD
            item {
                PatientLongitudinalSummaryCard(
                    summary = longitudinalSummary,
                    canEdit = canEditClinical && isDoctor,
                    available = longitudinalAvailable,
                    onAddAllergy = { showAddAllergy = true },
                    onAddMedication = { showAddMedication = true },
                    onAddCondition = { showAddCondition = true },
                    onAddRisk = { showAddRisk = true },
                    onAddSurgery = { showAddSurgery = true },
                    onVerifyAllergy = { allergyId -> vm.verifyAllergy(allergyId) },
                    onRefuteAllergy = { allergyId -> vm.refuteAllergy(allergyId) },
                    onDeactivateAllergy = { allergyId -> vm.deactivateAllergy(allergyId) },
                    onReactivateAllergy = { allergyId -> vm.reactivateAllergy(allergyId) },
                    onEditAllergy = { alg -> editingAllergy = alg },
                    onVerifyCondition = { condId -> vm.verifyCondition(condId) },
                    onRefuteCondition = { condId -> vm.refuteCondition(condId) },
                    onResolveCondition = { condId -> vm.resolveCondition(condId) },
                    onInactivateCondition = { condId -> vm.inactivateCondition(condId) },
                    onReactivateCondition = { condId -> vm.reactivateCondition(condId) },
                    onEditCondition = { cond -> editingCondition = cond }
                )
            }

            // -0.5. LEGACY INTAKE INFORMATION — UNVERIFIED
            item {
                LegacyIntakeCard(patient = patient, isDoctor = isDoctor)
            }

            // 0. TODAY'S ACTIVE ENCOUNTER CARD
            item {
                ActiveEncounterCard(
                    activeEncounter = uiState.activeEncounter,
                    patientFinance = uiState.finance,
                    isDoctor = isDoctor,
                    allRecords = allRecords,
                    visitsWithFinance = uiState.visitsWithFinance,
                    onEditComplaint = { newText ->
                        uiState.activeEncounter.activeVisitWithFinance?.visit?.let { visit ->
                            vm.upsertVisit(visit.copy(complaint = newText, updatedAt = System.currentTimeMillis()))
                        }
                    },
                    onOpenProcedure = onOpenProcedure,
                    onOpenDetails = { encounter ->
                        selectedEncounterForDetails = encounter
                        encounterDetailsSheetOpen = true
                    },
                    onFinalizeEncounter = { visitId ->
                        vm.finalizeVisit(visitId)
                    },
                    onOpenPrescription = onOpenPrescription
                )
            }

            // A. MINI TOOTH CHART
            if (isDoctor) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(LocalAppColors.current.surface)
                            .border(0.5.dp, LocalAppColors.current.outline, RoundedCornerShape(20.dp))
                            .padding(horizontal = 8.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = strings.dental_chart, fontWeight = FontWeight.ExtraBold, color = LocalAppColors.current.text, fontSize = 14.sp)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isDoctor) {
                                    Text(
                                        text = strings.procedureGroup.add_general_procedure,
                                        color = LocalAppColors.current.primary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable {
                                            procedureSheetTooth = 0
                                        }
                                    )
                                    Text(
                                        text = strings.new_prescription,
                                        color = LocalAppColors.current.primary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable {
                                            onOpenPrescription()
                                        }
                                    )
                                }
                                Text(
                                    text = strings.open_chart,
                                    color = LocalAppColors.current.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { onOpenChart() }
                                )
                            }
                        }
                        
                        Spacer(Modifier.height(16.dp))
                        
                        val chartType = getChartTypeByAge(uiState.patient?.age ?: 30)
                        
                        MiniToothChart(
                            records = allRecords,
                            activeCases = uiState.treatmentCases,
                            selectedTooth = selectedTooth,
                            chartType = chartType,
                            onToothClick = { toothNum -> 
                                selectedTooth = toothNum
                                procedureSheetTooth = toothNum
                            }
                        )
                    }
                }
            }

            // C. PROCEDURES LIST
            if (allRecords.isEmpty()) {
                item {
                    if (isDoctor) {
                        EmptyState(emoji = "🦷", title = strings.no_procedures,
                            actionLabel = strings.no_procedures_action, onAction = onOpenChart)
                    } else {
                        EmptyState(emoji = "🦷", title = strings.no_procedures)
                    }
                }
            } else {
                val recordsByVisit = allRecords.groupBy { it.visitId }
                recordsByVisit.forEach { (visitId, records) ->
                    item {
                        val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(records.firstOrNull()?.updatedAt ?: 0L))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                            Text(text = dateStr, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                            Spacer(Modifier.width(8.dp))
                            Text(text = "Visit #${visitId.take(4)}", fontSize = 10.sp, color = LocalAppColors.current.textMuted)
                        }
                    }
                    items(records) { record ->
                        Surface(
                            onClick = {
                                if (isDoctor) {
                                    onOpenProcedure(record.visitId, record.toothNumber, record.procedureType.name, record.id)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = LocalAppColors.current.surface,
                            border = BorderStroke(0.5.dp, LocalAppColors.current.outline),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val procColor = record.procedureType.toChartCategory().resolvedColor()
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .background(procColor, CircleShape)
                                    )
                                    Column {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (record.toothNumber == 0) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = LocalAppColors.current.primary.copy(alpha = 0.15f)
                                                ) {
                                                    Text(
                                                        text = strings.procedureGroup.general_badge,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = LocalAppColors.current.primary,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                    )
                                                }
                                            } else {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = LocalAppColors.current.surfaceAlt
                                                ) {
                                                    Text(
                                                        text = "${strings.procedureGroup.tooth_number} ${record.toothNumber}",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = LocalAppColors.current.textMuted,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = record.procedureType.name.replace("_", " "),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = LocalAppColors.current.text
                                            )
                                        }
                                        val summaryText = formatRecordDetailsSummary(record, isArabic)
                                        if (summaryText.isNotBlank()) {
                                            Text(
                                                text = summaryText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = LocalAppColors.current.textMuted,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    StatusBadge(
                                        style = when (record.status) {
                                            RecordStatus.COMPLETED -> BadgeStyle.COMPLETED
                                            RecordStatus.CANCELLED -> BadgeStyle.CANCELLED
                                            else -> BadgeStyle.IN_PROGRESS
                                        },
                                        label = record.status.name
                                    )
                                    if (record.status == RecordStatus.CANCELLED) {
                                        Spacer(Modifier.height(4.dp))
                                        TextButton(
                                            onClick = { vm.onEvent(PatientProfileUiEvent.ReactivateProcedure(record.id)) },
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Text(strings.medicalHistoryGroup.reactivate, color = LocalAppColors.current.primary, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ── ENCOUNTER DETAILS SHEET ──
    if (encounterDetailsSheetOpen && selectedEncounterForDetails != null) {
        EncounterDetailsBottomSheet(
            encounterWithFinance = selectedEncounterForDetails!!,
            patientFinance = uiState.finance,
            matchedAppointment = uiState.activeEncounter.matchedAppointment,
            isDoctor = isDoctor,
            onDismiss = { encounterDetailsSheetOpen = false },
            onSave = { updatedVisit ->
                vm.upsertVisit(updatedVisit)
            }
        )
    }

    if (showVisitDialog) {
        val procL = strings.procedureGroup
        AlertDialog(
            onDismissRequest = { showVisitDialog = false },
            containerColor = LocalAppColors.current.surface,
            title = { Text(procL.open_visit_exists, color = LocalAppColors.current.text) },
            text = { Text(procL.open_visit_exists_msg, color = LocalAppColors.current.textMuted) },
            confirmButton = {
                TextButton(onClick = {
                    showVisitDialog = false
                    onOpenChart()
                }) {
                    Text(procL.continue_visit, color = LocalAppColors.current.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showVisitDialog = false
                    val openVisit = uiState.visitsWithFinance.firstOrNull { !it.visit.isClosed }
                    if (openVisit != null) {
                        scope.launch(Dispatchers.IO) {
                            vm.finalizeVisit(openVisit.visit.id)
                            val res = vm.resolveOrCreateActiveVisit()
                            if (res is AppResult.Success) {
                                withContext(Dispatchers.Main) {
                                    onOpenChart()
                                }
                            }
                        }
                    } else {
                        onOpenChart()
                    }
                }) {
                    Text(procL.start_new, color = LocalAppColors.current.danger)
                }
            }
        )
    }

    // ── SHEET 1: TOOTH INSPECTOR SHEET REMOVED ──

    // ── SHEET 2: SYMPTOMS / DIAGNOSIS ──
    if (chartSymptomsSheetOpen && selectedTooth != null) {
        val toothNum = selectedTooth!!
        val currentSymptoms = remember(toothNum) { vm.getSymptomsForTooth(toothNum) }
        var painLevel by remember { mutableStateOf(currentSymptoms.painLevel) }
        var diagnosisText by remember { mutableStateOf(currentSymptoms.diagnosis) }

        ModalBottomSheet(
            onDismissRequest = { chartSymptomsSheetOpen = false },
            containerColor = LocalAppColors.current.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            tonalElevation = 0.dp
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val procL = strings.procedureGroup
                Text(
                    String.format(Locale.getDefault(), procL.tooth_symptoms_format, toothNum),
                    fontWeight = FontWeight.ExtraBold, color = LocalAppColors.current.text, fontSize = 18.sp
                )

                // Pain Level Slider
                Text(
                    String.format(Locale.getDefault(), procL.pain_level_format, painLevel),
                    color = if (painLevel > 6) LocalAppColors.current.danger else LocalAppColors.current.textMuted,
                    fontWeight = FontWeight.Bold, fontSize = 13.sp
                )
                Slider(
                    value = painLevel.toFloat(),
                    onValueChange = { painLevel = it.toInt() },
                    valueRange = 0f..10f,
                    steps = 9,
                    colors = SliderDefaults.colors(
                        thumbColor = if (painLevel > 6) LocalAppColors.current.danger else LocalAppColors.current.primary,
                        activeTrackColor = if (painLevel > 6) LocalAppColors.current.danger else LocalAppColors.current.primary
                    )
                )

                // Diagnosis Input
                SmartTextField(
                    value = diagnosisText,
                    onValueChange = { diagnosisText = it },
                    label = strings.procedureGroup.diagnosis
                )

                AOClinicButton(
                    text = strings.save,
                    icon = Icons.Rounded.Check,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        vm.saveToothSymptoms(toothNum, ToothSymptoms(painLevel = painLevel, diagnosis = diagnosisText))
                        chartSymptomsSheetOpen = false
                    }
                )
            }
        }
    }

    // ── SHEET 3: PROCEDURE PICKER ──
    if (procedureSheetTooth != null) {
        val toothNum = procedureSheetTooth!!
        var savedDiagnosisNames by remember { mutableStateOf<List<String>?>(null) }
        LaunchedEffect(procedureSheetTooth) {
            savedDiagnosisNames = null
            savedDiagnosisNames = procedureSheetTooth?.let { vm.toothDiagnosisNames(it) }
        }
        val findings = remember(uiState.canonicalFindings, toothNum) {
            uiState.canonicalFindings.filter { findingBelongsToTooth(it.siteJson, toothNum) }
        }
        val recordsForTooth = allRecords.filter { it.toothNumber == toothNum }
        val catalogItems = vm.catalog.collectAsState().value
        val priceMap = vm.priceForProc.collectAsState().value

        ToothProcedureSheet(
            toothNumber = toothNum,
            findings = findings,
            canonicalToothStates = uiState.canonicalToothStates,
            toothRecords = recordsForTooth,
            catalog = catalogItems,
            onDismiss = { procedureSheetTooth = null },
            initialDiagnosisNames = savedDiagnosisNames,
            onSaveDiagnoses = { tNum, names ->
                vm.setToothDiagnoses(tNum, names)
            },
            onRecordPickedLink = { name, proc ->
                vm.recordPickedLink(name, proc)
            },
            onPickProcedure = { type, complaint ->
                procedureSheetTooth = null
                complaintText = complaint
                pendingTooth = toothNum
                pendingProcType = type
                proceedWithProcedure()
            },
            onOpenExistingRecord = { record ->
                procedureSheetTooth = null
                onOpenProcedure(record.visitId, record.toothNumber, record.procedureType.name, record.id)
            },
            onAddDiagnosisToCatalog = { name ->
                vm.addDiagnosisToCatalog(name)
            },
            suggestedProcedureProvider = { names ->
                vm.getBestSuggestedProcedure(names)
            },
            loadPriceFor = { type ->
                vm.loadPriceFor(type, PriceVariantResolver.forTooth(type, procedureSheetTooth))
            },
            priceForProc = priceMap,
            onRetrySeedCatalog = { vm.retrySeedDiagnoses() },
            onChartCaries = { tNum, surfaces, notes -> vm.chartCariesFinding(tNum, surfaces, notes) },
            onChartExistingResto = { tNum, mat, surfaces, notes -> vm.chartExistingRestorationCondition(tNum, mat, surfaces, notes) },
            onChartMissing = { tNum -> vm.chartMissingCondition(tNum) }
        )
    }


    if (showAddAllergy) {
        AddAllergyDialog(
            isSubmitting = isAllergySubmitting,
            onDismiss = { if (!isAllergySubmitting) showAddAllergy = false }
        ) { allergen, type, severity, reaction, onsetDate ->
            scope.launch {
                val res = vm.addAllergy(allergen, type, severity, reaction, onsetDate)
                if (res is AppResult.Success) {
                    showAddAllergy = false
                }
            }
        }
    }
    if (showAddMedication) {
        AddMedicationDialog(onDismiss = { showAddMedication = false }) { name, dose, freq, ind ->
            vm.addMedication(name, dose, freq, ind)
            showAddMedication = false
        }
    }
    if (showAddCondition) {
        AddConditionDialog(
            isSubmitting = isConditionSubmitting,
            onDismiss = { if (!isConditionSubmitting) showAddCondition = false }
        ) { name, severity, notes ->
            vm.addCondition(name, severity, notes)
            showAddCondition = false
        }
    }
    if (editingCondition != null) {
        EditConditionDialog(
            condition = editingCondition!!,
            isSubmitting = isConditionSubmitting,
            onDismiss = { if (!isConditionSubmitting) editingCondition = null }
        ) { name, severity, notes, onsetDate ->
            vm.modifyCondition(editingCondition!!.id, name, severity, notes, onsetDate)
            editingCondition = null
        }
    }
    if (showAddRisk) {
        AddRiskDialog(onDismiss = { showAddRisk = false }) { name, severity, notes ->
            vm.addRisk(name, severity, notes)
            showAddRisk = false
        }
    }
    if (showAddSurgery) {
        AddSurgeryDialog(onDismiss = { showAddSurgery = false }) { procName, age, facility, notes ->
            vm.addSurgery(procName, age, facility, notes)
            showAddSurgery = false
        }
    }
    if (editingAllergy != null) {
        EditAllergyDialog(
            allergy = editingAllergy!!,
            isSubmitting = isAllergySubmitting,
            onDismiss = { if (!isAllergySubmitting) editingAllergy = null }
        ) { allergen, type, severity, reaction, onsetDate ->
            scope.launch {
                val res = vm.updateAllergy(editingAllergy!!.id, allergen, type, severity, reaction, onsetDate)
                if (res is AppResult.Success) {
                    editingAllergy = null
                }
            }
        }
    }
}

fun formatRecordDetailsSummary(record: ToothRecordEntity, isArabic: Boolean): String {
    if (record.detailsJson.isBlank() || record.detailsJson == "{}") return ""
    return try {
        val details = ProcedureDetails.parse(record.detailsJson, record.procedureType)
        when (details) {
            is ProcedureDetails.RctDetails -> {
                when (record.procedureType) {
                    ProcedureType.VITAL_PULP_THERAPY -> {
                        val vptMat = details.vptMaterial.takeIf { it.isNotBlank() } ?: ""
                        val expType = details.exposureType.takeIf { it.isNotBlank() } ?: ""
                        listOf(vptMat, expType, details.notes).filter { it.isNotBlank() }.joinToString(" · ")
                    }
                    ProcedureType.APEXIFICATION -> {
                        val statusStr = details.apexStatus.takeIf { it.isNotBlank() } ?: ""
                        val protocolStr = details.apexProtocol.takeIf { it.isNotBlank() } ?: ""
                        val mtaStr = if (details.mtaPlacementDone) "MTA Plug" else ""
                        listOf(statusStr, protocolStr, mtaStr, details.notes).filter { it.isNotBlank() }.joinToString(" · ")
                    }
                    else -> { // RCT & Retreatment
                        val canalsStr = if (details.canals.isNotEmpty()) {
                            val activeCanals = details.canals.filter { it.workingLengthMm.isNotBlank() }
                            if (activeCanals.isNotEmpty()) {
                                activeCanals.joinToString(", ") { "${it.name}: ${it.workingLengthMm}mm" }
                            } else {
                                details.canals.joinToString(", ") { it.name }
                            }
                        } else ""
                        val postStr = details.postAndCore?.takeIf { it.done && it.postType.isNotBlank() }?.let { "Post: ${it.postType}" } ?: ""
                        listOf(canalsStr, postStr, details.notes).filter { it.isNotBlank() }.joinToString(" · ")
                    }
                }
            }
            is ProcedureDetails.FillingDetails -> {
                val surfStr = if (details.surfaces.isNotEmpty()) details.surfaces.joinToString("") else ""
                val matStr = details.material.name
                val shadeStr = details.shade.takeIf { it.isNotBlank() }?.let { "Shade $it" } ?: ""
                listOf(matStr, surfStr, shadeStr, details.notes).filter { it.isNotBlank() }.joinToString(" · ")
            }
            is ProcedureDetails.ExtractionDetails -> {
                details.notes
            }
            is ProcedureDetails.ProsthodonticDetails -> {
                val matStr = details.material.name
                val shadeStr = details.shade.takeIf { it.isNotBlank() }?.let { "Shade $it" } ?: ""
                listOf(matStr, shadeStr, details.notes).filter { it.isNotBlank() }.joinToString(" · ")
            }
            is ProcedureDetails.ScalingDetails -> {
                details.notes
            }
            is ProcedureDetails.PrescriptionDetails -> {
                val drugsStr = details.drugs.joinToString(", ") { "${it.name} (${it.dose})" }
                listOf(drugsStr, details.notes).filter { it.isNotBlank() }.joinToString(" · ")
            }
            else -> ""
        }
    } catch (_: Exception) {
        ""
    }
}

@Composable
fun ToothActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = LocalAppColors.current.surfaceAlt,
        border = BorderStroke(1.dp, LocalAppColors.current.outline)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text, fontSize = 14.sp)
                Text(subtitle, color = LocalAppColors.current.textMuted, fontSize = 11.sp)
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = LocalAppColors.current.textMuted, modifier = Modifier.size(16.dp))
        }
    }
}

private fun encounterRows(records: List<ToothRecordEntity>, openVisitId: String): List<Pair<ToothRecordEntity, Boolean>> {
    val own = records.filter { it.visitId == openVisitId && !it.isDeleted }.map { it to false }
    val carried = records.filter { it.visitId != openVisitId && !it.isDeleted && !it.isClosed && it.status == RecordStatus.ACTIVE }.map { it to true }
    return (carried + own).sortedWith(
        compareByDescending<Pair<ToothRecordEntity, Boolean>> { it.second }
            .thenByDescending { it.first.updatedAt }
    )
}

@Composable
fun ActiveEncounterCard(
    activeEncounter: ActiveEncounterUiModel,
    patientFinance: PatientFinance,
    isDoctor: Boolean,
    allRecords: List<ToothRecordEntity>,
    visitsWithFinance: List<VisitWithCalculatedFinance>,
    onEditComplaint: (String) -> Unit,
    onOpenProcedure: (String, Int, String, String?) -> Unit,
    onOpenDetails: (VisitWithCalculatedFinance) -> Unit,
    onFinalizeEncounter: (String) -> Unit,
    onOpenPrescription: () -> Unit = {}
) {
    val strings = LocalStrings.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isArabic = com.aoclinic.ui.theme.v2.resolveIsArabic(com.aoclinic.LocalAppLanguage.current, configuration.locales[0].language)
    val addL = strings.additionalGroup
    val sdf = remember { SimpleDateFormat("hh:mm a", Locale.ENGLISH) }
    val carriedDateFormat = remember { SimpleDateFormat("d MMM", Locale.getDefault()) }

    when (activeEncounter.status) {
        EncounterResolutionStatus.ACTIVE -> {
            val encounter = activeEncounter.activeVisitWithFinance ?: return
            val visit = encounter.visit
            val rows = encounterRows(allRecords, visit.id)

            var showComplaintDialog by remember { mutableStateOf(false) }
            var complaintInput by remember(visit.id, visit.complaint) { mutableStateOf(visit.complaint) }

            if (showComplaintDialog) {
                AlertDialog(
                    onDismissRequest = { showComplaintDialog = false },
                    title = { Text(addL.chief_complaint_header, color = LocalAppColors.current.text) },
                    text = {
                        SmartTextField(
                            value = complaintInput,
                            onValueChange = { complaintInput = it },
                            label = addL.chief_complaint_header,
                            minLines = 2
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            onEditComplaint(complaintInput)
                            showComplaintDialog = false
                        }) {
                            Text(strings.general.save, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showComplaintDialog = false }) {
                            Text(strings.general.cancel, color = LocalAppColors.current.textMuted)
                        }
                    },
                    containerColor = LocalAppColors.current.surface
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(LocalAppColors.current.surface)
                    .border(0.5.dp, LocalAppColors.current.outline, RoundedCornerShape(20.dp)),
                color = Color.Transparent
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // a. Status row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(LocalAppColors.current.primary)
                            )
                            Text(
                                text = addL.visit_open,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = LocalAppColors.current.primary
                            )
                        }
                        Text(
                            text = "${addL.since} ${sdf.format(Date(visit.visitDate))}",
                            fontSize = 11.sp,
                            color = LocalAppColors.current.textMuted
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    // b. Sub line, muted
                    val subText = if (activeEncounter.matchedAppointment != null) {
                        String.format(addL.from_appointment, sdf.format(Date(activeEncounter.matchedAppointment.date)))
                    } else {
                        addL.no_appointment
                    }
                    Text(
                        text = subText,
                        fontSize = 11.sp,
                        color = LocalAppColors.current.textMuted
                    )

                    Spacer(Modifier.height(12.dp))

                    // c. Chief complaint block
                    Surface(
                        onClick = { showComplaintDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        color = LocalAppColors.current.surfaceAlt,
                        border = BorderStroke(0.5.dp, LocalAppColors.current.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Notes,
                                contentDescription = null,
                                tint = LocalAppColors.current.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = addL.chief_complaint_header,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LocalAppColors.current.textMuted,
                                    letterSpacing = 0.5.sp
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (visit.complaint.isNotBlank()) visit.complaint else addL.add_complaint_prompt,
                                    fontSize = 13.sp,
                                    color = if (visit.complaint.isNotBlank()) LocalAppColors.current.text else LocalAppColors.current.textMuted,
                                    fontWeight = if (visit.complaint.isNotBlank()) FontWeight.Medium else FontWeight.Normal
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = LocalAppColors.current.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // d. "IN THIS VISIT" label with row count on the right, then one row per procedure, then actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = addL.in_this_visit,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = LocalAppColors.current.textMuted,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = rows.size.toString(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = LocalAppColors.current.text,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    if (rows.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LocalAppColors.current.surfaceAlt,
                            border = BorderStroke(0.5.dp, LocalAppColors.current.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = addL.nothing_in_visit,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LocalAppColors.current.text
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = addL.nothing_in_visit_sub,
                                    fontSize = 11.sp,
                                    color = LocalAppColors.current.textMuted
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            rows.forEach { (record, isCarried) ->
                                Surface(
                                    onClick = { if (isDoctor) { onOpenProcedure(visit.id, record.toothNumber, record.procedureType.name, record.id) } },
                                    shape = RoundedCornerShape(10.dp),
                                    color = LocalAppColors.current.surfaceAlt,
                                    border = BorderStroke(0.5.dp, LocalAppColors.current.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (record.procedureType == ProcedureType.DRUG_PRESCRIPTION) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.width(60.dp)
                                            ) {
                                                Text(strings.procedureGroup.rx_marker, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.primary)
                                                Text(strings.procedureGroup.prescription_label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                                            }
                                        } else {
                                            Text(
                                                text = record.toothNumber.toString(),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace,
                                                color = LocalAppColors.current.primary,
                                                modifier = Modifier.width(32.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            val procName = if (record.procedureType == ProcedureType.DRUG_PRESCRIPTION) strings.chartGroup.drug_prescription else record.procedureType.name.replace("_", " ").lowercase()
                                            Text(
                                                text = procName,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = LocalAppColors.current.text
                                            )
                                            Spacer(Modifier.height(1.dp))
                                            val subLineText = if (isCarried) {
                                                String.format(addL.carried_from, carriedDateFormat.format(Date(record.updatedAt)))
                                            } else {
                                                addL.today_label
                                            }
                                            Text(
                                                text = subLineText,
                                                fontSize = 11.sp,
                                                color = LocalAppColors.current.textMuted
                                            )
                                        }

                                        // Pill on the right
                                        val (pillText, pillColor) = when (record.status) {
                                            RecordStatus.ACTIVE -> addL.open_status to LocalAppColors.current.warning
                                            RecordStatus.COMPLETED -> addL.done_status to LocalAppColors.current.primary
                                            else -> record.status.name to LocalAppColors.current.textMuted
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = pillColor.copy(0.12f),
                                            border = BorderStroke(0.5.dp, pillColor.copy(0.3f))
                                        ) {
                                            Text(
                                                text = pillText,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = pillColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // e. Action row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AoButton(
                            text = addL.open_chart_btn,
                            onClick = { onOpenDetails(encounter) },
                            style = AoButtonStyle.Primary,
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                        )
                        if (isDoctor) {
                            AoButton(
                                text = addL.close_visit_btn,
                                onClick = { onFinalizeEncounter(visit.id) },
                                style = AoButtonStyle.Secondary,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                            )
                        }
                    }
                }
            }
        }

        EncounterResolutionStatus.MULTIPLE_OPEN_AMBIGUOUS -> {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(LocalAppColors.current.warning.copy(0.06f))
                    .border(0.5.dp, LocalAppColors.current.warning.copy(0.25f), RoundedCornerShape(20.dp)),
                color = Color.Transparent
            ) {
                Column(Modifier.padding(16.dp)) {
                    val procL = strings.procedureGroup
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = LocalAppColors.current.warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = procL.multiple_open_encounters,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = LocalAppColors.current.warning
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = procL.multiple_open_encounters_msg,
                        fontSize = 11.sp,
                        color = LocalAppColors.current.textMuted
                    )
                    Spacer(Modifier.height(12.dp))
                    activeEncounter.ambiguousVisits.forEach { encounter ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(LocalAppColors.current.surfaceAlt)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Encounter #${encounter.visit.id.take(4)} · ${encounter.visit.complaint.ifBlank { strings.profileGroup.general_visit }}",
                                fontSize = 12.sp,
                                color = LocalAppColors.current.text
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { onOpenDetails(encounter) }) {
                                    Text(
                                        text = strings.general.view_all,
                                        color = LocalAppColors.current.primary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (isDoctor) {
                                    TextButton(onClick = { onFinalizeEncounter(encounter.visit.id) }) {
                                        Text(
                                            text = strings.general.close,
                                            color = LocalAppColors.current.danger,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        EncounterResolutionStatus.NO_ACTIVE_ENCOUNTER -> {
            val stillOpen = allRecords.filter { !it.isDeleted && !it.isClosed && it.status == RecordStatus.ACTIVE }
            val visitPairs = stillOpen.groupBy { it.visitId }.map { (visitId, records) ->
                val visitWithFinance = visitsWithFinance.firstOrNull { it.visit.id == visitId }
                Triple(visitId, records, visitWithFinance)
            }.sortedByDescending { (_, records, visitWithFinance) ->
                visitWithFinance?.visit?.visitDate ?: records.maxOfOrNull { it.updatedAt } ?: 0L
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (visitPairs.isNotEmpty()) {
                    Text(
                        text = addL.still_open_from_earlier,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = LocalAppColors.current.textMuted,
                        letterSpacing = 1.sp
                    )

                    Spacer(Modifier.height(2.dp))

                    val visibleVisits = visitPairs.take(3)
                    val extraCount = visitPairs.size - 3

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        visibleVisits.forEach { (visitId, records, visitWithFinance) ->
                            val visitDateMs = visitWithFinance?.visit?.visitDate
                                ?: records.maxOfOrNull { it.updatedAt }
                                ?: records.firstOrNull()?.updatedAt
                                ?: 0L
                            val dateStr = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(visitDateMs))
                            val subLine = String.format(Locale.getDefault(), addL.procedures_count, records.size)

                            if (visitWithFinance != null) {
                                Surface(
                                    onClick = { onOpenDetails(visitWithFinance) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = LocalAppColors.current.surfaceAlt,
                                    border = BorderStroke(0.5.dp, LocalAppColors.current.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = dateStr,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = LocalAppColors.current.text
                                            )
                                            Spacer(Modifier.height(1.dp))
                                            Text(
                                                text = subLine,
                                                fontSize = 11.sp,
                                                color = LocalAppColors.current.textMuted
                                            )
                                        }
                                        Text(
                                            text = "›",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = LocalAppColors.current.textMuted
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = LocalAppColors.current.surfaceAlt,
                                    border = BorderStroke(0.5.dp, LocalAppColors.current.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = dateStr,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = LocalAppColors.current.text
                                            )
                                            Spacer(Modifier.height(1.dp))
                                            Text(
                                                text = subLine,
                                                fontSize = 11.sp,
                                                color = LocalAppColors.current.textMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (extraCount > 0) {
                            Text(
                                text = String.format(Locale.getDefault(), addL.more_visits, extraCount),
                                fontSize = 11.sp,
                                color = LocalAppColors.current.textMuted,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(LocalAppColors.current.surfaceAlt)
                        .border(0.5.dp, LocalAppColors.current.outline, RoundedCornerShape(16.dp)),
                    color = Color.Transparent
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(LocalAppColors.current.surfaceAlt),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = LocalAppColors.current.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Column {
                            Text(
                                text = strings.procedureGroup.no_visits,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.text
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EncounterDetailsBottomSheet(
    encounterWithFinance: VisitWithCalculatedFinance,
    patientFinance: PatientFinance,
    matchedAppointment: AppointmentEntity?,
    isDoctor: Boolean,
    onDismiss: () -> Unit,
    onSave: (VisitEntity) -> Unit
) {
    val strings = LocalStrings.current
    val procL = strings.procedureGroup
    val visit = encounterWithFinance.visit
    val isReadOnly = visit.isClosed || !isDoctor

    var complaint by remember(visit.id) { mutableStateOf(visit.complaint) }
    var notes by remember(visit.id) { mutableStateOf(visit.notes) }
    var treatmentPlan by remember(visit.id) { mutableStateOf(visit.treatmentPlan) }
    var prescription by remember(visit.id) { mutableStateOf(visit.prescription) }

    val sdf = remember { SimpleDateFormat("dd/MM/yyyy · hh:mm a", Locale.ENGLISH) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 0.dp,
        dragHandle = { BottomSheetDefaults.DragHandle(color = LocalAppColors.current.outline) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(LocalAppColors.current.primary.copy(0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MedicalServices,
                            contentDescription = null,
                            tint = LocalAppColors.current.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = procL.encounter_details,
                            fontWeight = FontWeight.ExtraBold,
                            color = LocalAppColors.current.text,
                            fontSize = 18.sp
                        )
                        Text(
                            text = sdf.format(Date(visit.visitDate)),
                            color = LocalAppColors.current.textMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                StatusBadge(
                    style = if (visit.isClosed) BadgeStyle.COMPLETED else BadgeStyle.IN_PROGRESS,
                    label = if (visit.isClosed) procL.completed else procL.in_progress
                )
            }

            HorizontalDivider(color = LocalAppColors.current.outline)

            if (matchedAppointment != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.EventNote,
                        contentDescription = null,
                        tint = LocalAppColors.current.warning,
                        modifier = Modifier.size(16.dp)
                    )
                    val apptTimeStr = SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(matchedAppointment.date)) + if (matchedAppointment.notes.isNotBlank()) " (${matchedAppointment.notes})" else ""
                    Text(
                        text = String.format(Locale.getDefault(), procL.appointment_format, apptTimeStr),
                        color = LocalAppColors.current.warning,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Chief Complaint (Read-only)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(LocalAppColors.current.surfaceAlt)
                    .border(0.5.dp, LocalAppColors.current.outline, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = strings.procedureGroup.chief_complaint,
                    fontSize = 11.sp,
                    color = LocalAppColors.current.textMuted,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = complaint.ifBlank { "—" },
                    fontSize = 14.sp,
                    color = LocalAppColors.current.text
                )
            }

            // Clinical Notes
            SmartTextField(
                value = notes,
                onValueChange = { notes = it },
                label = strings.procedureGroup.notes,
                readOnly = isReadOnly,
                minLines = 3
            )

            // Treatment Plan
            SmartTextField(
                value = treatmentPlan,
                onValueChange = { treatmentPlan = it },
                label = strings.settingGroup.treatment_plan,
                readOnly = isReadOnly,
                minLines = 2
            )

            // Prescription
            SmartTextField(
                value = prescription,
                onValueChange = { prescription = it },
                label = strings.procedureGroup.prescription,
                readOnly = isReadOnly,
                minLines = 2
            )

            // Financial Summary Section (Factual & Distinct Boundaries)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = LocalAppColors.current.surfaceAlt,
                border = BorderStroke(0.5.dp, LocalAppColors.current.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Encounter Services
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = procL.encounter_services,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalAppColors.current.textMuted
                        )
                        Text(
                            text = "${encounterWithFinance.calculatedCost.toInt()} EGP",
                            style = MonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                        )
                    }

                    // 2. Explicit Encounter Payments
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = procL.explicit_visit_payments,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalAppColors.current.textMuted
                        )
                        if (encounterWithFinance.calculatedPaid > 0) {
                            Text(
                                text = "${encounterWithFinance.calculatedPaid.toInt()} EGP",
                                style = MonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.success)
                            )
                        } else {
                            Text(
                                text = procL.none_explicitly_attributed,
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalAppColors.current.textMuted
                            )
                        }
                    }

                    HorizontalDivider(color = LocalAppColors.current.outline)

                    // 3. Patient Overall Account Balance
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = procL.patient_account_status,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = LocalAppColors.current.text
                        )
                        if (patientFinance.debt <= 0.01) {
                            Text(
                                text = procL.fully_settled,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.success
                            )
                        } else {
                            Text(
                                text = String.format(Locale.getDefault(), procL.remaining_patient_debt_format, patientFinance.debt.toInt()),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.warning
                            )
                        }
                    }
                }
            }

            // Action Buttons
            if (!isReadOnly) {
                AOClinicButton(
                    text = procL.save_changes,
                    icon = Icons.Rounded.Check,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val updated = visit.copy(
                            complaint = complaint,
                            notes = notes,
                            treatmentPlan = treatmentPlan,
                            prescription = prescription,
                            updatedAt = System.currentTimeMillis()
                        )
                        onSave(updated)
                        onDismiss()
                    }
                )
            } else {
                Text(
                    text = procL.encounter_closed_readonly,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAppColors.current.textMuted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun LegacyIntakeCard(patient: PatientEntity?, isDoctor: Boolean) {
    if (!isDoctor || patient == null) return

    val legacyItems = remember(patient) {
        mutableListOf<String>().apply {
            if (patient.hasDiabetes) add("Diabetes history reported in legacy intake.")
            if (patient.hasHeartDisease) add("Heart disease history reported in legacy intake.")
            if (patient.hasHepatitis) add("Hepatitis history reported in legacy intake; subtype unspecified.")
            if (patient.hasPregnancy) add("Pregnancy was reported in legacy intake; current status not established.")
            if (patient.hasAllergy) add("Allergy history reported in legacy intake; allergen details unavailable.")
            if (patient.isOnBloodThinners) add("Blood thinner use reported in legacy intake; current medication status not established.")

            if (patient.medicalHistory.isNotBlank()) add("Medical History: ${patient.medicalHistory}")
            if (patient.chronicMeds.isNotBlank()) add("Chronic Medications: ${patient.chronicMeds}")
            if (patient.forbiddenDrugs.isNotBlank()) add("Forbidden Drugs / Contraindications: ${patient.forbiddenDrugs}")
            if (patient.otherChronicConditions.isNotBlank()) add("Other Chronic Conditions: ${patient.otherChronicConditions}")
            if (patient.surgicalHistory.isNotBlank()) add("Surgical History: ${patient.surgicalHistory}")
        }
    }

    if (legacyItems.isEmpty()) return

    AOClinicCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.History, null, tint = LocalAppColors.current.warning, modifier = Modifier.size(20.dp))
                Text(
                    text = "Legacy Intake Information — Unverified",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )
            }
            HorizontalDivider(color = LocalAppColors.current.outline)
            Text(
                text = "The following information comes from historical intake records and has not been clinically verified or reconciled into canonical domain records.",
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppColors.current.textMuted
            )
            Spacer(Modifier.height(4.dp))
            legacyItems.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LocalAppColors.current.surfaceAlt)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(LocalAppColors.current.warning)
                    )
                    Text(
                        text = item,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalAppColors.current.text,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

private fun findingBelongsToTooth(siteJson: String, toothNum: Int): Boolean {
    val sites = runCatching {
        Json.decodeFromString<List<ProcedureSite>>(siteJson)
    }.getOrNull() ?: return siteJson.contains(toothNum.toString())
    if (sites.isEmpty()) return siteJson.contains(toothNum.toString())
    return sites.any {
        when (it) {
            is ProcedureSite.Tooth -> it.toothNumber == toothNum
            is ProcedureSite.MultiTooth -> it.toothNumbers.contains(toothNum)
            is ProcedureSite.Arch -> false
            is ProcedureSite.Localized -> false
        }
    }
}
