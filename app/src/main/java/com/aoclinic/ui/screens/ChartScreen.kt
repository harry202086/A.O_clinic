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
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.ui.components.clinical.ToothDiagnosisSection
import com.aoclinic.ui.components.clinical.ToothFindingsSection
import com.aoclinic.ui.components.clinical.findingBelongsToTooth
import com.aoclinic.domain.*
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

private val multiUnitProcedureTypes = listOf(
    ProcedureType.BRIDGE to "Bridge",
    ProcedureType.RPD to "Removable Partial Denture (RPD)",
    ProcedureType.CROWN to "Crowns (Multiple Units)",
    ProcedureType.SPLINTING to "Splinting",
    ProcedureType.COMPLETE_DENTURE to "Complete Denture",
    ProcedureType.PERIODONTAL_CHART to "Periodontal Treatment"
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
    val L = LocalStrings.current
    val (background, surface, surfaceAlt, primary, onPrimary, text, textMuted, success, warning, danger, outline) = LocalAppColors.current
    val vm: ChartVm = hiltViewModel()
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
    
    var manualChartType by remember { mutableStateOf<ChartType?>(null) }
    val chartType = remember(patient?.age, manualChartType) {
        manualChartType ?: if (patient == null) ChartType.PERMANENT else getChartTypeByAge(patient!!.age)
    }

    val selectedRecord = remember(selectedTooth, allRecords) {
        allRecords.find { it.toothNumber == selectedTooth }
    }

    val groupSiblings = remember(selectedRecord, allRecords) {
        selectedRecord?.groupId?.let { gid ->
            allRecords.filter { it.groupId == gid }.map { it.toothNumber }.distinct().sorted()
        } ?: emptyList()
    }

    if (patient == null) {
        LoadingScreen()
    } else {
        Scaffold(
            containerColor = Color.Transparent,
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
                        visible = selectedTooth != null,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut()
                    ) {
                        val tNum = selectedTooth ?: 0
                        val findingsFlow = remember(patientId) { vm.observeFindings(patientId) }
                        val allFindings = findingsFlow.collectAsState(emptyList()).value
                        val toothFindings = remember(allFindings, tNum) { allFindings.filter { findingBelongsToTooth(it.siteJson, tNum) } }
                        val toothStatesFlow = remember(patientId) { vm.observeToothStates(patientId) }
                        val allStates = toothStatesFlow.collectAsState(emptyList()).value
                        val catalog = vm.catalog.collectAsState().value
                        val diagnosesFlow = remember(patientId, tNum) { vm.observeToothDiagnoses(patientId, tNum) }
                        val toothDiagnoses = diagnosesFlow.collectAsState(emptyList()).value
                        val savedDiagNames = remember(toothDiagnoses) { toothDiagnoses.filter { !it.isDeleted }.map { it.diagnosisName }.toSet() }

                        var localDiagNames by remember(tNum, savedDiagNames) { mutableStateOf(savedDiagNames) }

                        SelectedToothPanel(
                            toothNumber = tNum,
                            record = selectedRecord,
                            historicalRecords = allRecords.filter { it.toothNumber == selectedTooth && !it.isDeleted && it.id != selectedRecord?.id },
                            groupTeeth = groupSiblings,
                            findings = toothFindings,
                            toothStates = allStates,
                            catalog = catalog,
                            selectedDiagnoses = localDiagNames,
                            onToggleDiagnosis = { name ->
                                localDiagNames = if (localDiagNames.contains(name)) localDiagNames - name else localDiagNames + name
                            },
                            onAddDiagnosisToCatalog = { name ->
                                vm.addDiagnosisToCatalog(name)
                            },
                            onOpenProcedure = { type -> 
                                selectedRecord?.let { onEditProcedure(it.visitId, it.toothNumber, type) }
                            },
                            onAddProcedure = { typeStr ->
                                if (typeStr == null) {
                                    showProcedurePicker = true
                                } else {
                                    val typeEnum = try { ProcedureType.valueOf(typeStr) } catch (_: Exception) { ProcedureType.FILLING }
                                    if (localDiagNames.isNotEmpty()) {
                                        vm.setToothDiagnoses(patientId, tNum, localDiagNames.toList(), typeEnum)
                                    }
                                    val contextId = vm.registerContext(typeEnum, listOf(tNum))
                                    onAddProcedure(tNum, typeStr, contextId)
                                }
                            }
                        )
                    }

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
                    multiUnitProcedureTypes.forEach { (type, label) ->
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
                                text = if (L.app_name == "AO Clinic") label else getLocalizedProcedureName(type, L),
                                color = text,
                                fontSize = 14.sp
                            )
                        }
                        if (type != multiUnitProcedureTypes.last().first) {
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
                        text = if (L.app_name == "AO Clinic") "Select Procedure" else "اختر الإجراء",
                        modifier = Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp),
                        color = text,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp
                    )
                    Text(
                        text = "Tooth #${selectedTooth}",
                        modifier = Modifier.padding(20.dp, 0.dp, 20.dp, 16.dp),
                        color = textMuted,
                        fontSize = 12.sp
                    )

                    val categories = listOf(
                        (if (L.app_name == "AO Clinic") "Endodontics" else "علاج العصب") to listOf(ProcedureType.RCT, ProcedureType.ENDO_REtreatment, ProcedureType.APEXIFICATION),
                        (if (L.app_name == "AO Clinic") "Restorative" else "الحشو والترميم") to listOf(ProcedureType.FILLING, ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.SEALANT),
                        (if (L.app_name == "AO Clinic") "Prosthodontics" else "التركيبات") to listOf(ProcedureType.CROWN, ProcedureType.BRIDGE, ProcedureType.VENEER),
                        (if (L.app_name == "AO Clinic") "Surgery" else "الجراحة") to listOf(ProcedureType.EXTRACTION, ProcedureType.IMPACTED_SURGERY, ProcedureType.ABSESS_DRAINAGE)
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

@Composable
fun SelectedToothPanel(
    toothNumber: Int,
    record: ToothRecordEntity?,
    historicalRecords: List<ToothRecordEntity> = emptyList(),
    groupTeeth: List<Int> = emptyList(),
    findings: List<CanonicalClinicalFindingEntity> = emptyList(),
    toothStates: List<CanonicalToothStateEntity> = emptyList(),
    catalog: List<ClinicDiagnosisCatalogEntity> = emptyList(),
    selectedDiagnoses: Set<String> = emptySet(),
    onToggleDiagnosis: (String) -> Unit = {},
    onAddDiagnosisToCatalog: (String) -> Unit = {},
    onOpenProcedure: (String) -> Unit,
    onAddProcedure: (String?) -> Unit
) {
    val L = LocalStrings.current
    val (background, surface, surfaceAlt, primary, onPrimary, text, textMuted, success, warning, danger, outline) = LocalAppColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(surfaceAlt)
            .border(0.5.dp, outline, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "${if (L.app_name == "AO Clinic") "TOOTH" else "سن"} $toothNumber",
            style = MonoStyle.copy(fontSize = 10.sp, color = textMuted)
        )

        ToothFindingsSection(
            findings = findings,
            toothStates = toothStates,
            toothNumber = toothNumber
        )

        ToothDiagnosisSection(
            catalog = catalog,
            selectedNames = selectedDiagnoses,
            onToggle = onToggleDiagnosis,
            onAddOther = onAddDiagnosisToCatalog
        )

        if (record != null) {
            Text(
                text = L.current_clinical_state,
                style = MonoStyle.copy(fontSize = 9.sp, color = textMuted, letterSpacing = 1.5.sp)
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column {
                    StatusBadge(
                        style = when(record.status) {
                            RecordStatus.COMPLETED -> BadgeStyle.COMPLETED
                            RecordStatus.ACTIVE -> BadgeStyle.IN_PROGRESS
                            else -> BadgeStyle.PLANNED
                        },
                        label = when(record.status) {
                            RecordStatus.COMPLETED -> L.completed
                            RecordStatus.ACTIVE -> L.in_progress
                            else -> L.planned
                        }
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = getLocalizedProcedureName(record.procedureType, L),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = text
                    )
                }
                
                Column(horizontalAlignment = Alignment.End) {
                    MoneyText(record.cost, style = androidx.compose.ui.text.TextStyle(color = success, fontSize = 15.sp, fontWeight = FontWeight.Bold))
                    Text(
                        text = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(if (record.creationTimestamp > 0L) record.creationTimestamp else record.updatedAt)),
                        fontSize = 9.sp,
                        color = textMuted
                    )
                }
            }
            
            if (groupTeeth.size > 1) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = surfaceAlt,
                    border = BorderStroke(1.dp, outline)
                ) {
                    val procName = getLocalizedProcedureName(record.procedureType, L)
                    Text(
                        text = if (L.app_name == "AO Clinic") {
                            "🔗 Part of a ${groupTeeth.size}-unit $procName: teeth ${groupTeeth.joinToString(", ")}"
                        } else {
                            "🔗 جزء من $procName مكون من ${groupTeeth.size} وحدات: الأسنان ${groupTeeth.joinToString(", ")}"
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        fontSize = 11.sp,
                        color = primary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AOClinicButton(
                    text = L.edit_procedure,
                    variant = ButtonVariant.GHOST,
                    onClick = { onOpenProcedure(record.procedureType.name) },
                    modifier = Modifier.weight(1f)
                )
                AOClinicButton(
                    text = L.add_procedure,
                    variant = ButtonVariant.PRIMARY,
                    onClick = { onAddProcedure(null) },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (L.app_name == "AO Clinic") "Quick Add:" else "إضافة سريعة:",
                    color = textMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val common = listOf(ProcedureType.FILLING, ProcedureType.RCT, ProcedureType.EXTRACTION)
                    common.forEach { type ->
                        Surface(
                            onClick = { onAddProcedure(type.name) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = surfaceAlt,
                            border = BorderStroke(0.5.dp, outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(Modifier.size(8.dp).background(type.toChartCategory().resolvedColor(), CircleShape))
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = getLocalizedProcedureName(type, L),
                                    color = text,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                
                AOClinicButton(
                    text = if (L.app_name == "AO Clinic") "+ More Procedures" else "+ باقي الإجراءات",
                    variant = ButtonVariant.PRIMARY,
                    onClick = { onAddProcedure(null) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (historicalRecords.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = L.historical_procedures,
                style = MonoStyle.copy(fontSize = 9.sp, color = textMuted, letterSpacing = 1.5.sp)
            )
            historicalRecords.forEach { hist ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(surfaceAlt)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = getLocalizedProcedureName(hist.procedureType, L),
                            color = text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${hist.status.name} • ${SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(if (hist.creationTimestamp > 0L) hist.creationTimestamp else hist.updatedAt))}",
                            color = textMuted,
                            fontSize = 10.sp
                        )
                    }
                    MoneyText(hist.cost, style = TextStyle(color = textMuted, fontSize = 12.sp))
                }
            }
        }
    }
}

fun getLocalizedProcedureName(type: ProcedureType, L: AppStrings): String {
    return when (type) {
        ProcedureType.FILLING -> L.filling
        ProcedureType.RCT -> L.root_canal
        ProcedureType.CROWN -> L.crown
        ProcedureType.EXTRACTION -> if (L.app_name == "AO Clinic") "Extraction" else "خلع"
        ProcedureType.BRIDGE -> if (L.app_name == "AO Clinic") "Bridge" else "كوبري / جسر"
        ProcedureType.VENEER -> if (L.app_name == "AO Clinic") "Veneer" else "فينير"
        ProcedureType.SCALING -> if (L.app_name == "AO Clinic") "Scaling" else "تنظيف"
        ProcedureType.ENDO_REtreatment -> if (L.app_name == "AO Clinic") "Endo Retreatment" else "إعادة علاج عصب"
        ProcedureType.IMPACTED_SURGERY -> if (L.app_name == "AO Clinic") "Impacted Surgery" else "جراحة ضرس عقل"
        ProcedureType.ABSESS_DRAINAGE -> if (L.app_name == "AO Clinic") "Abscess Drainage" else "فتح خراج"
        ProcedureType.IMPLANT_PLACEMENT -> if (L.app_name == "AO Clinic") "Implant" else "زراعة"
        else -> type.name.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }
    }
}
