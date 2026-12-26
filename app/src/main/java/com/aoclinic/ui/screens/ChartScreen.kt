package com.aoclinic.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.data.db.CanonicalClinicalFindingEntity
import com.aoclinic.data.db.CanonicalToothStateEntity
import com.aoclinic.data.db.ClinicDiagnosisCatalogEntity
import com.aoclinic.data.db.ToothDiagnosisEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.ui.components.clinical.findingBelongsToTooth
import com.aoclinic.domain.*
import com.aoclinic.domain.pricing.PriceVariantResolver
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.RefusalScreen
import java.text.SimpleDateFormat
import java.util.*

private val multiUnitProcedureTypes = listOf(
    ProcedureType.BRIDGE,
    ProcedureType.RPD,
    ProcedureType.CROWN,
    ProcedureType.SPLINTING,
    ProcedureType.COMPLETE_DENTURE,
    ProcedureType.PERIODONTAL_CHART
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartScreen(
    patientId: String,
    visitId: String,
    appointmentId: String? = null,
    onBack: () -> Unit,
    onEditProcedure: (String, Int, String) -> Unit,
    onAddProcedure: (Int, String, String?) -> Unit,
    onMultiAddProcedure: (List<Int>, ProcedureType, String?) -> Unit = { _, _, _ -> }
) {
    val vm: ChartVm = hiltViewModel()
    val userProfile by vm.userProfile.collectAsState()
    val isOwner = userProfile?.role == UserRole.OWNER
    if (!isOwner) {
        RefusalScreen(
            message = LocalStrings.current.general.access_refused,
            onBack = onBack
        )
        return
    }
    val L = LocalStrings.current
    val (background, surface, surfaceAlt, primary, onPrimary, text, textMuted, success, warning, danger, outline) = LocalAppColors.current
    LaunchedEffect(patientId, visitId, appointmentId) { vm.init(patientId, visitId, appointmentId) }

    val patient by vm.patient.collectAsState()
    val allRecords by vm.allPatientRecords.collectAsState()
    
    var selectedTooth by remember { mutableStateOf<Int?>(null) }
    var multiSelectMode by remember { mutableStateOf(false) }
    val selectedTeeth = remember { mutableStateListOf<Int>() }
    var showTypeSheet by remember { mutableStateOf(false) }
    var showProcedurePicker by remember { mutableStateOf(false) }
    var pendingTeeth by remember { mutableStateOf<List<Int>>(emptyList()) }
    
    val typeSheetState = rememberModalBottomSheetState()
    val pickerSheetState = rememberModalBottomSheetState()

    val handleToothClick: (Int) -> Unit = { num ->
        if (multiSelectMode) {
            if (selectedTeeth.contains(num)) selectedTeeth.remove(num) else selectedTeeth.add(num)
        } else {
            selectedTooth = num
        }
    }

    val handleToothLongPress: (Int) -> Unit = { num ->
        multiSelectMode = true
        selectedTooth = null
        if (!selectedTeeth.contains(num)) selectedTeeth.add(num)
    }
    
    val error by vm.error.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(error) {
        error?.let {
            vm.clearError()
            try {
                snackbarHostState.showSnackbar(it.message ?: "Database Error")
            } catch (_: Exception) {}
        }
    }

    var manualChartType by remember { mutableStateOf<ChartType?>(null) }
    val chartType = remember(patient?.age, manualChartType) {
        resolveChartType(patient, manualChartType)
    }

    if (patient == null) {
        LoadingScreen()
    } else {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                DetailTopBar(
                    title = L.dental_chart,
                    onBack = onBack,
                    actions = {
                        TextButton(onClick = {
                            multiSelectMode = !multiSelectMode
                            if (multiSelectMode) {
                                selectedTooth = null
                            } else {
                                selectedTeeth.clear()
                            }
                        }) {
                            Text(
                                if (multiSelectMode) "Done" else "Multi-Select",
                                color = if (multiSelectMode) primary else textMuted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        
                        var showTypeMenu by remember { mutableStateOf(false) }
                        TextButton(onClick = { showTypeMenu = true }) {
                            Text(
                                text = chartType.name,
                                color = primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        DropdownMenu(
                            expanded = showTypeMenu,
                            onDismissRequest = { showTypeMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(L.permanent, color = LocalAppColors.current.text) },
                                onClick = { manualChartType = ChartType.PERMANENT; showTypeMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Mixed", color = LocalAppColors.current.text) },
                                onClick = { manualChartType = ChartType.MIXED; showTypeMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text(L.deciduous, color = LocalAppColors.current.text) },
                                onClick = { manualChartType = ChartType.PRIMARY; showTypeMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Auto (By Age)", color = textMuted) },
                                onClick = { manualChartType = null; showTypeMenu = false }
                            )
                        }
                    }
                )
            }
        ) { pad ->
            GlassBackground {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(pad)
                        .padding(horizontal = 16.dp)
                ) {
                    PatientStrip(patient = patient!!, debt = 0.0)

                    Spacer(Modifier.height(16.dp))

                    FullDentalChart(
                        records = allRecords,
                        selectedTooth = selectedTooth,
                        selectedTeeth = selectedTeeth.toSet(),
                        chartType = chartType,
                        onToothSelect = handleToothClick,
                        onToothLongPress = handleToothLongPress
                    )

                    Spacer(Modifier.weight(1f))

                    AnimatedVisibility(
                        visible = multiSelectMode,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut()
                    ) {
                        com.aoclinic.ui.components.map.ContextSelectorBar(
                            selectedCount = selectedTeeth.size,
                            onClear = { selectedTeeth.clear() },
                            onCancel = { multiSelectMode = false; selectedTeeth.clear() },
                            onDone = {
                                pendingTeeth = selectedTeeth.toList().sorted()
                                multiSelectMode = false
                                selectedTeeth.clear()
                                showTypeSheet = true
                            }
                        )
                    }
                }
            }
        }

        if (selectedTooth != null) {
            val tNum = selectedTooth!!
            val findingsFlow = remember(patientId) { vm.observeFindings(patientId) }
            val allFindings = findingsFlow.collectAsState(emptyList()).value
            val toothFindings = remember(allFindings, tNum) { allFindings.filter { findingBelongsToTooth(it.siteJson, tNum) } }
            val toothStatesFlow = remember(patientId) { vm.observeToothStates(patientId) }
            val allStates = toothStatesFlow.collectAsState(emptyList()).value
            val catalog = vm.catalog.collectAsState().value
            val priceMap = vm.priceForProc.collectAsState().value
            val diagnosesFlowState = remember(patientId, tNum) { vm.observeToothDiagnoses(patientId, tNum) }.collectAsState(initial = null as List<ToothDiagnosisEntity>?)
            val toothDiagnoses = diagnosesFlowState.value
            val savedDiagNames = remember(toothDiagnoses) {
                if (toothDiagnoses == null) null
                else toothDiagnoses.filter { !it.isDeleted }.map { it.diagnosisName }
            }

            ToothProcedureSheet(
                toothNumber = tNum,
                findings = toothFindings,
                canonicalToothStates = allStates,
                toothRecords = allRecords.filter { it.toothNumber == tNum },
                catalog = catalog,
                onDismiss = { selectedTooth = null },
                initialDiagnosisNames = savedDiagNames,
                onSaveDiagnoses = { tNumArg, names ->
                    vm.setToothDiagnoses(patientId, tNumArg, names)
                },
                onRecordPickedLink = { name, proc ->
                    vm.recordPickedLink(name, proc)
                },
                onPickProcedure = { type, complaint ->
                    selectedTooth = null
                    val contextId = vm.registerContext(type, listOf(tNum))
                    onAddProcedure(tNum, type.name, contextId)
                },
                onOpenExistingRecord = { record ->
                    selectedTooth = null
                    onEditProcedure(record.visitId, record.toothNumber, record.procedureType.name)
                },
                onAddDiagnosisToCatalog = { name ->
                    vm.addDiagnosisToCatalog(name)
                },
                suggestedProcedureProvider = { names ->
                    vm.getBestSuggestedProcedure(names)
                },
                loadPriceFor = { type ->
                    vm.loadPriceFor(type, PriceVariantResolver.forTooth(type, tNum))
                },
                priceForProc = priceMap,
                onRetrySeedCatalog = { vm.retrySeedDiagnoses() },
                onChartCaries = { tn, surfaces, notes -> vm.chartCariesFinding(tn, surfaces, notes) },
                onChartExistingResto = { tn, mat, surfaces, notes -> vm.chartExistingRestorationCondition(tn, mat, surfaces, notes) },
                onChartMissing = { tn -> vm.chartMissingCondition(tn) }
            )
        }

        if (showTypeSheet) {
            ModalBottomSheet(
                onDismissRequest = { showTypeSheet = false },
                sheetState = typeSheetState,
                containerColor = surface,
                dragHandle = { BottomSheetDefaults.DragHandle(color = outline) }
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
                    Text(
                        "Select Procedure Type",
                        color = text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        "${pendingTeeth.size} teeth selected: ${pendingTeeth.joinToString(", ")}",
                        color = textMuted,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    multiUnitProcedureTypes.forEach { type ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showTypeSheet = false
                                    val contextId = vm.registerContext(type, pendingTeeth)
                                    onMultiAddProcedure(pendingTeeth, type, contextId)
                                }
                                .padding(vertical = 14.dp, horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = getLocalizedProcedureName(type, L),
                                color = text,
                                fontSize = 14.sp
                            )
                        }
                        if (type != multiUnitProcedureTypes.last()) {
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(outline))
                        }
                    }
                }
            }
        }

        if (showProcedurePicker) {
            ModalBottomSheet(
                onDismissRequest = { showProcedurePicker = false },
                sheetState = pickerSheetState,
                containerColor = surface,
                dragHandle = { BottomSheetDefaults.DragHandle(color = outline) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 32.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = L.select_procedure,
                        modifier = Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp),
                        color = text,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp
                    )
                    Text(
                        text = String.format(Locale.getDefault(), L.tooth_label, selectedTooth),
                        modifier = Modifier.padding(20.dp, 0.dp, 20.dp, 16.dp),
                        color = textMuted,
                        fontSize = 12.sp
                    )

                    val categories = listOf(
                        L.endodontics_category to listOf(ProcedureType.RCT, ProcedureType.ENDO_REtreatment, ProcedureType.APEXIFICATION),
                        L.restorative_category to listOf(ProcedureType.FILLING, ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.SEALANT),
                        L.prosthodontics_category to listOf(ProcedureType.CROWN, ProcedureType.BRIDGE, ProcedureType.VENEER),
                        L.surgery_category to listOf(ProcedureType.EXTRACTION, ProcedureType.IMPACTED_SURGERY, ProcedureType.ABSESS_DRAINAGE)
                    )

                    categories.forEach { (cat, types) ->
                        Text(
                            cat.uppercase(),
                            Modifier.padding(20.dp, 12.dp, 20.dp, 6.dp),
                            color = textMuted, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp
                        )
                        types.forEach { type ->
                            Surface(
                                onClick = {
                                    showProcedurePicker = false
                                    val tNum = selectedTooth ?: 0
                                    val contextId = vm.registerContext(type, listOf(tNum))
                                    onAddProcedure(tNum, type.name, contextId)
                                },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = surfaceAlt,
                                border = BorderStroke(0.5.dp, outline)
                            ) {
                                Row(
                                    Modifier.padding(16.dp, 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    val col = type.toChartCategory().resolvedColor()
                                    Box(Modifier.size(10.dp).background(col, RoundedCornerShape(3.dp)))
                                    Text(
                                        text = getLocalizedProcedureName(type, L),
                                        color = text,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(Icons.Rounded.ChevronRight, null, tint = textMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PatientStrip(patient: com.aoclinic.data.db.PatientEntity, debt: Double) {
    val (background, surface, surfaceAlt, primary, onPrimary, text, textMuted, success, warning, danger, outline) = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(surfaceAlt)
            .border(0.5.dp, outline, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val initials = patient.name.split(" ").filter { it.isNotBlank() }.take(2).map { it.first() }.joinToString("").uppercase()
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(primary.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) {
            Text(initials, color = primary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        
        Spacer(Modifier.width(12.dp))
        
        Column(Modifier.weight(1f)) {
            Text(patient.name, color = text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("${patient.age}y", color = textMuted, fontSize = 11.sp)
        }
        
        if (debt > 0.1) {
            MoneyText(debt, style = androidx.compose.ui.text.TextStyle(color = danger, fontWeight = FontWeight.Black, fontSize = 16.sp))
        }
    }
}

@Composable
fun FullDentalChart(
    records: List<ToothRecordEntity>,
    selectedTooth: Int?,
    selectedTeeth: Set<Int> = emptySet(),
    chartType: ChartType,
    onToothSelect: (Int) -> Unit,
    onToothLongPress: (Int) -> Unit = {}
) {
    com.aoclinic.ui.components.map.FullClinicalMapFromRecords(
        records = records,
        selectedTooth = selectedTooth,
        selectedTeeth = selectedTeeth,
        chartType = chartType,
        onToothSelect = onToothSelect,
        onToothLongPress = onToothLongPress
    )
}

@Composable
fun MultiToothActionBar(count: Int, onClear: () -> Unit, onProceed: () -> Unit) {
    val (background, surface, surfaceAlt, primary, onPrimary, text, textMuted, success, warning, danger, outline) = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(surfaceAlt)
            .border(0.5.dp, outline, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text("$count teeth selected", color = text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onClear) {
                Text("Clear", color = textMuted)
            }
            Button(
                onClick = onProceed,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Choose Procedure")
            }
        }
    }
}

@Composable
fun ToothItem(
    number: Int,
    record: ToothRecordEntity?,
    isSelected: Boolean,
    isSmall: Boolean = false,
    onClick: () -> Unit
) {
    val (background, surface, surfaceAlt, primary, onPrimary, text, textMuted, success, warning, danger, outline) = LocalAppColors.current
    val status = record?.status ?: RecordStatus.ACTIVE
    val shadowGlow = primary.copy(alpha = 0.35f)
    
    val (bgColor, borderColor) = when {
        isSelected -> primary.copy(alpha = 0.2f) to primary
        record == null -> surfaceAlt to outline
        else -> record.procedureType.toChartCategory().getChartColors()
    }

    val width = if (isSmall) 15.dp else 17.dp
    val height = if (isSmall) 22.dp else 26.dp

    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .then(
                if (isSelected) Modifier.shadow(8.dp, RoundedCornerShape(4.dp), spotColor = shadowGlow, ambientColor = shadowGlow)
                else Modifier
            )
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .border(0.5.dp, borderColor, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (number > 50) getToothDisplayName(number, true) else (number % 10).toString(),
            fontSize = if (isSmall) 7.sp else 8.sp,
            color = if (record == null && !isSelected) textMuted else text,
            fontWeight = FontWeight.Bold
        )

        if (record?.groupId != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(primary)
            )
        }
    }
}

@Composable
fun ChartLegendItem(label: String, color: Color) {
    val (background, surface, surfaceAlt, primary, onPrimary, text, textMuted, success, warning, danger, outline) = LocalAppColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 9.sp, color = textMuted)
    }
}

fun getLocalizedProcedureName(type: ProcedureType, L: AppStrings): String = getLocalizedProcedureName(type, L.chartGroup)

fun getLocalizedProcedureName(type: ProcedureType, L: ChartStrings): String {
    return when (type) {
        ProcedureType.FILLING -> L.filling
        ProcedureType.RCT -> L.root_canal
        ProcedureType.EXTRACTION -> L.extraction
        ProcedureType.PULPOTOMY -> L.pulpotomy
        ProcedureType.PULPECTOMY -> L.pulpectomy
        ProcedureType.SCALING -> L.scaling
        ProcedureType.CROWN -> L.crown
        ProcedureType.BRIDGE -> L.bridge
        ProcedureType.RPD -> L.rpd
        ProcedureType.COMPLETE_DENTURE -> L.complete_denture
        ProcedureType.ENDO_REtreatment -> L.endo_retreatment
        ProcedureType.FOLLOW_UP -> L.follow_up
        ProcedureType.VENEER -> L.veneer
        ProcedureType.BLEACHING -> L.bleaching
        ProcedureType.GINGIVECTOMY -> L.gingivectomy
        ProcedureType.DEEP_SCALING -> L.deep_scaling
        ProcedureType.IMPACTED_SURGERY -> L.impacted_surgery
        ProcedureType.ABSESS_DRAINAGE -> L.abscess_drainage
        ProcedureType.FLUORIDE -> L.fluoride
        ProcedureType.SEALANT -> L.sealant
        ProcedureType.RECEMENTATION -> L.recementation
        ProcedureType.SPLINTING -> L.splinting
        ProcedureType.NIGHT_GUARD -> L.night_guard
        ProcedureType.APEXIFICATION -> L.apexification
        ProcedureType.VITAL_PULP_THERAPY -> L.vital_pulp_therapy
        ProcedureType.REVASCULARIZATION -> L.revascularization
        ProcedureType.PEDO_GEN -> L.pedo_gen
        ProcedureType.INLAY -> L.inlay
        ProcedureType.ONLAY -> L.onlay
        ProcedureType.OVERLAY -> L.overlay
        ProcedureType.ENDOCROWN -> L.endocrown
        ProcedureType.PERIODONTAL_CHART -> L.periodontal_chart
        ProcedureType.CARIES -> L.caries
        ProcedureType.MISSING -> L.missing
        ProcedureType.EXISTING_RESTO -> L.existing_resto
        ProcedureType.EXISTING_PROSTHO -> L.existing_prostho
        ProcedureType.BIOPSY -> L.biopsy
        ProcedureType.ORAL_LESION_DX -> L.oral_lesion_dx
        ProcedureType.TMJ_THERAPY -> L.tmj_therapy
        ProcedureType.JAW_FRACTURE_FIX -> L.jaw_fracture_fix
        ProcedureType.HOSPITAL_REFERRAL -> L.hospital_referral
        ProcedureType.BITE_RAISING -> L.bite_raising
        ProcedureType.OCCLUSAL_SPLINT -> L.occlusal_splint
        ProcedureType.SPACE_MAINTAINER -> L.space_maintainer
        ProcedureType.BONE_GRAFT -> L.bone_graft
        ProcedureType.INTACT -> L.intact
        ProcedureType.FRACTURED -> L.fractured
        ProcedureType.GUM_GRAFT -> L.gum_graft
        ProcedureType.DRUG_PRESCRIPTION -> L.drug_prescription
        ProcedureType.IMPLANT_PLACEMENT -> L.implant_placement
        ProcedureType.IMPLANT_RESTORATION -> L.implant_restoration
        ProcedureType.SINUS_LIFT -> L.sinus_lift
        ProcedureType.PERIODONTAL_POCKET -> L.periodontal_pocket
        ProcedureType.PERIAPICAL_LESION -> L.periapical_lesion
        ProcedureType.TOOTH_WEAR -> L.tooth_wear
        ProcedureType.OTHER -> L.other_procedure
    }
}
