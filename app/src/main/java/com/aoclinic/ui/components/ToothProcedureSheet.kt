package com.aoclinic.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.CanonicalClinicalFindingEntity
import com.aoclinic.data.db.CanonicalToothStateEntity
import com.aoclinic.data.db.ClinicDiagnosisCatalogEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.*
import com.aoclinic.domain.anatomy.FdiAnatomyRegistry
import com.aoclinic.ui.components.clinical.SectionCard
import com.aoclinic.ui.components.clinical.ToothDiagnosisSection
import com.aoclinic.ui.components.clinical.ToothFindingsSection
import com.aoclinic.ui.components.clinical.decodeFindingSurfaces
import com.aoclinic.ui.components.map.CariesChartingSheet
import com.aoclinic.ui.components.map.ExistingRestoChartingSheet
import com.aoclinic.ui.components.map.MarkMissingDialog
import com.aoclinic.ui.components.map.ToothInspectorIndex
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.getChartColors
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToothProcedureSheet(
    toothNumber: Int,
    findings: List<CanonicalClinicalFindingEntity>,
    canonicalToothStates: List<CanonicalToothStateEntity>,
    toothRecords: List<ToothRecordEntity>,
    catalog: List<ClinicDiagnosisCatalogEntity>,
    onDismiss: () -> Unit,
    onPickProcedure: (ProcedureType, String) -> Unit,
    onOpenExistingRecord: (ToothRecordEntity) -> Unit,
    initialDiagnosisNames: List<String>? = null,
    onSaveDiagnoses: (toothNumber: Int, names: List<String>) -> Unit = { _, _ -> },
    onRecordPickedLink: (name: String, procedure: ProcedureType) -> Unit = { _, _ -> },
    onAddDiagnosisToCatalog: (name: String) -> Unit = {},
    suggestedProcedureProvider: suspend (Set<String>) -> ProcedureType? = { null },
    loadPriceFor: (ProcedureType) -> Unit = {},
    priceForProc: Map<ProcedureType, Double> = emptyMap(),
    onRetrySeedCatalog: () -> Unit = {},
    onChartCaries: (Int, List<String>, String) -> Unit = { _, _, _ -> },
    onChartExistingResto: (Int, FillingMaterial, List<String>, String) -> Unit = { _, _, _, _ -> },
    onChartMissing: (Int) -> Unit = {}
) {
    var selectedNames by remember(initialDiagnosisNames) { mutableStateOf(initialDiagnosisNames?.toSet() ?: emptySet()) }
    val isInitialized = initialDiagnosisNames != null
    LaunchedEffect(initialDiagnosisNames) {
        if (initialDiagnosisNames != null) {
            selectedNames = initialDiagnosisNames.toSet()
        }
    }
    var complaint by remember { mutableStateOf("") }
    var selectedSheetTab by remember(toothNumber) { mutableStateOf(if (toothNumber == 0) 1 else 0) }
    var suggestedProc by remember { mutableStateOf<ProcedureType?>(null) }
    var suggestedProcMap by remember { mutableStateOf<Map<String, ProcedureType?>>(emptyMap()) }
    var procSearchQuery by remember { mutableStateOf("") }

    var showCariesSheet by remember { mutableStateOf(false) }
    var showExistingRestoSheet by remember { mutableStateOf(false) }
    var showMissingDialog by remember { mutableStateOf(false) }

    var expandedCategory by remember { mutableStateOf<DentalChartCategory?>(null) }
    val openRecords = toothRecords.filter { it.status == RecordStatus.ACTIVE && !it.isClosed }
    val historyRecords = toothRecords.filter { !(it.status == RecordStatus.ACTIVE && !it.isClosed) }

    val spec = remember(toothNumber) { FdiAnatomyRegistry.getSpec(toothNumber) }
    val L = LocalStrings.current

    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    // Rule: Use the highest linkCount across the selected diagnoses, breaking ties by the most recently used.
    LaunchedEffect(selectedNames) {
        if (selectedNames.isNotEmpty()) {
            suggestedProc = suggestedProcedureProvider(selectedNames)
            suggestedProc?.let { loadPriceFor(it) }
        } else {
            suggestedProc = null
        }
    }

    LaunchedEffect(catalog) {
        val map = mutableMapOf<String, ProcedureType?>()
        catalog.forEach { item ->
            map[item.name] = suggestedProcedureProvider(setOf(item.name))
        }
        suggestedProcMap = map
    }

    fun handlePick(type: ProcedureType) {
        if (selectedNames.isNotEmpty()) {
            onSaveDiagnoses(toothNumber, selectedNames.toList())
            selectedNames.forEach { name ->
                onRecordPickedLink(name, type)
            }
        }
        onPickProcedure(type, complaint)
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = {
            if (isInitialized) {
                onSaveDiagnoses(toothNumber, selectedNames.toList())
            }
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = LocalAppColors.current.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // a) HEADER
                item {
                    val isGeneral = toothNumber == 0
                    val toothName = remember(toothNumber) { if (isGeneral) L.procedureGroup.general_procedure else ToothInspectorIndex.getToothDisplayName(toothNumber) }
                    val currentState = toothRecords.firstOrNull { !it.isDeleted }?.procedureType?.name ?: if (isGeneral) "GENERAL" else "INTACT"
                    val stateChip = @Composable {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = LocalAppColors.current.chipNeutral
                        ) {
                            Text(
                                text = currentState,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = LocalAppColors.current.text,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Surface(shape = RoundedCornerShape(16.dp), color = LocalAppColors.current.surfaceAlt, border = BorderStroke(1.dp, LocalAppColors.current.outline)) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(Modifier.size(56.dp).background(LocalAppColors.current.primary.copy(alpha = 0.12f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                                Text(if (isGeneral) L.procedureGroup.general_badge else "$toothNumber", fontSize = if (isGeneral) 16.sp else 22.sp, fontWeight = FontWeight.ExtraBold, color = LocalAppColors.current.primary)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(toothName, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                                Text(if (isGeneral) L.procedureGroup.general_procedure_subtitle else "FDI $toothNumber · QUADRANT ${spec.quadrant} · ${if (spec.isDeciduous) "PRIMARY" else "PERMANENT"}", fontSize = 10.sp, color = LocalAppColors.current.textMuted)
                            }
                            stateChip()
                        }
                    }
                }

                if (toothNumber != 0) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f).clickable { selectedSheetTab = 0 },
                                shape = RoundedCornerShape(10.dp),
                                color = LocalAppColors.current.surfaceAlt,
                                border = BorderStroke(1.dp, if (selectedSheetTab == 0) LocalAppColors.current.primary else LocalAppColors.current.outline)
                            ) {
                                val locale = remember { Locale.getDefault() }
                                val diagText = if (selectedNames.isNotEmpty()) {
                                    String.format(locale, L.chartGroup.diagnosis_count, selectedNames.size)
                                } else {
                                    L.chartGroup.diagnosis_title
                                }
                                Text(
                                    text = diagText,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                    textAlign = TextAlign.Center,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selectedSheetTab == 0) LocalAppColors.current.primary else LocalAppColors.current.textMuted
                                )
                            }
                            Surface(
                                modifier = Modifier.weight(1f).clickable { selectedSheetTab = 1 },
                                shape = RoundedCornerShape(10.dp),
                                color = LocalAppColors.current.surfaceAlt,
                                border = BorderStroke(1.dp, if (selectedSheetTab == 1) LocalAppColors.current.primary else LocalAppColors.current.outline)
                            ) {
                                Text(
                                    text = L.chartGroup.procedures,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                textAlign = TextAlign.Center,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selectedSheetTab == 1) LocalAppColors.current.primary else LocalAppColors.current.textMuted
                            )
                        }
                    }
                }
                }

                if (selectedSheetTab == 0 && toothNumber != 0) {
                    // Charting Actions Row (Caries, Existing Resto, Missing)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showCariesSheet = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(L.chartGroup.caries, fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = { showExistingRestoSheet = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(L.chartGroup.existing_resto, fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = { showMissingDialog = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(L.chartGroup.missing, fontSize = 11.sp)
                            }
                        }
                    }

                    // b) FINDINGS (Read-Only)
                    item {
                        ToothFindingsSection(
                            findings = findings,
                            toothStates = canonicalToothStates,
                            toothNumber = toothNumber
                        )
                    }

                    // c) DIAGNOSIS (Multi-Select)
                    item {
                        if (!isInitialized) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            }
                        } else {
                            ToothDiagnosisSection(
                                catalog = catalog,
                                selectedNames = selectedNames,
                                onToggle = { name ->
                                    val next = if (selectedNames.contains(name)) selectedNames - name else selectedNames + name
                                    selectedNames = next
                                    if (isInitialized) {
                                        onSaveDiagnoses(toothNumber, next.toList())
                                    }
                                },
                                onAddOther = { customName ->
                                    val next = selectedNames + customName
                                    selectedNames = next
                                    onAddDiagnosisToCatalog(customName)
                                    if (isInitialized) {
                                        onSaveDiagnoses(toothNumber, next.toList())
                                    }
                                },
                                suggestedProcMap = suggestedProcMap,
                                onRetrySeedCatalog = onRetrySeedCatalog
                            )
                        }
                    }

                    // d) SUGGESTED PROCEDURE
                    item {
                        val sProc = suggestedProc
                        if (sProc != null) {
                            val catColor = sProc.toChartCategory().getChartColors().second
                            val price = priceForProc[sProc] ?: 0.0
                            val priceStr = if (price > 0) "EGP ${price.toInt()}" else "—"
                            val categoryName = sProc.toChartCategory().name

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "SUGGESTED PROCEDURE",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LocalAppColors.current.textMuted,
                                    letterSpacing = 1.sp
                                )

                                Card(
                                    onClick = { handlePick(sProc) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt),
                                    border = BorderStroke(1.dp, catColor.copy(alpha = 0.4f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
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
                                                        .size(8.dp)
                                                        .background(catColor, CircleShape)
                                                )
                                                Text(
                                                    text = categoryName.uppercase(),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = LocalAppColors.current.textMuted
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = catColor.copy(alpha = 0.15f)
                                            ) {
                                                Text(
                                                    text = "SUGGESTED",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = catColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        Text(
                                            text = getLocalizedProcedureName(sProc, L),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = LocalAppColors.current.text
                                        )

                                        Box(
                                            modifier = Modifier.fillMaxWidth(),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = priceStr,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = LocalAppColors.current.text
                                                )
                                                Text(
                                                    text = "PRICE LIST",
                                                    fontSize = 10.sp,
                                                    color = LocalAppColors.current.textMuted
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Spacer(modifier = Modifier.width(1.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "Open workspace",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = LocalAppColors.current.primary
                                                )
                                                Icon(
                                                    Icons.Rounded.ArrowForward,
                                                    contentDescription = "Go",
                                                    tint = LocalAppColors.current.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // e) ALL PROCEDURES
                    item {
                        SectionCard(title = "ALL PROCEDURES") {
                            OutlinedTextField(
                                value = procSearchQuery,
                                onValueChange = { procSearchQuery = it },
                                placeholder = { Text(L.chartGroup.search_procedure, fontSize = 13.sp) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                singleLine = true
                            )

                            val allTypes = remember {
                                ProcedureType.entries.filter {
                                    it != ProcedureType.CARIES && it != ProcedureType.MISSING &&
                                    it != ProcedureType.EXISTING_PROSTHO && it != ProcedureType.EXISTING_RESTO
                                }
                            }

                            val filteredTypes = allTypes.filter { type ->
                                val locName = getLocalizedProcedureName(type, L)
                                matchArabicOrEnglish(locName, procSearchQuery) || matchArabicOrEnglish(type.name, procSearchQuery)
                            }

                            val grouped = filteredTypes.groupBy { it.toChartCategory() }
                            val isSearching = procSearchQuery.isNotBlank()

                            grouped.forEach { (category, types) ->
                                val isExpanded = isSearching || expandedCategory == category

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            if (!isSearching) {
                                                expandedCategory = if (expandedCategory == category) null else category
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = LocalAppColors.current.surfaceAlt,
                                        border = BorderStroke(0.5.dp, LocalAppColors.current.outline)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = category.name,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = LocalAppColors.current.text
                                            )
                                            Text(
                                                text = if (isExpanded) "▲" else "▼",
                                                fontSize = 10.sp,
                                                color = LocalAppColors.current.textMuted
                                            )
                                        }
                                    }

                                    if (isExpanded) {
                                        types.forEach { type ->
                                            val price = priceForProc[type] ?: 0.0
                                            val priceStr = if (price > 0) "EGP ${price.toInt()}" else "-"
                                            Surface(
                                                onClick = { handlePick(type) },
                                                shape = RoundedCornerShape(8.dp),
                                                color = LocalAppColors.current.surfaceAlt,
                                                border = BorderStroke(0.5.dp, LocalAppColors.current.outline)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(8.dp)
                                                                .background(category.getChartColors().second, CircleShape)
                                                        )
                                                        Text(
                                                            text = getLocalizedProcedureName(type, L),
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = LocalAppColors.current.text
                                                        )
                                                    }
                                                    Text(
                                                        text = priceStr,
                                                        fontSize = 12.sp,
                                                        color = LocalAppColors.current.textMuted
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (selectedSheetTab == 1) {
                    // d) SUGGESTED PROCEDURE
                    item {
                        val sProc = suggestedProc
                        if (sProc != null) {
                            val catColor = sProc.toChartCategory().getChartColors().second
                            val price = priceForProc[sProc] ?: 0.0
                            val priceStr = if (price > 0) "EGP ${price.toInt()}" else "—"
                            val categoryName = sProc.toChartCategory().name

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "SUGGESTED PROCEDURE",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LocalAppColors.current.textMuted,
                                    letterSpacing = 1.sp
                                )

                                Card(
                                    onClick = { handlePick(sProc) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt),
                                    border = BorderStroke(1.dp, catColor.copy(alpha = 0.4f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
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
                                                        .size(8.dp)
                                                        .background(catColor, CircleShape)
                                                )
                                                Text(
                                                    text = categoryName.uppercase(),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = LocalAppColors.current.textMuted
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = catColor.copy(alpha = 0.15f)
                                            ) {
                                                Text(
                                                    text = "SUGGESTED",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = catColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        Text(
                                            text = getLocalizedProcedureName(sProc, L),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = LocalAppColors.current.text
                                        )

                                        Box(
                                            modifier = Modifier.fillMaxWidth(),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = priceStr,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = LocalAppColors.current.text
                                                )
                                                Text(
                                                    text = "PRICE LIST",
                                                    fontSize = 10.sp,
                                                    color = LocalAppColors.current.textMuted
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Spacer(modifier = Modifier.width(1.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "Open workspace",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = LocalAppColors.current.primary
                                                )
                                                Icon(
                                                    Icons.Rounded.ArrowForward,
                                                    contentDescription = "Go",
                                                    tint = LocalAppColors.current.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // e) ALL PROCEDURES
                    item {
                        SectionCard(title = "ALL PROCEDURES") {
                            OutlinedTextField(
                                value = procSearchQuery,
                                onValueChange = { procSearchQuery = it },
                                placeholder = { Text(L.chartGroup.search_procedure, fontSize = 13.sp) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                singleLine = true
                            )

                            val allTypes = remember {
                                ProcedureType.entries.filter {
                                    it != ProcedureType.CARIES && it != ProcedureType.MISSING &&
                                    it != ProcedureType.EXISTING_PROSTHO && it != ProcedureType.EXISTING_RESTO
                                }
                            }

                            val filteredTypes = allTypes.filter { type ->
                                val locName = getLocalizedProcedureName(type, L)
                                matchArabicOrEnglish(locName, procSearchQuery) || matchArabicOrEnglish(type.name, procSearchQuery)
                            }

                            val grouped = filteredTypes.groupBy { it.toChartCategory() }
                            val isSearching = procSearchQuery.isNotBlank()

                            grouped.forEach { (category, types) ->
                                val isExpanded = isSearching || expandedCategory == category

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            if (!isSearching) {
                                                expandedCategory = if (expandedCategory == category) null else category
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = LocalAppColors.current.surfaceAlt,
                                        border = BorderStroke(0.5.dp, LocalAppColors.current.outline)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = category.name,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = LocalAppColors.current.text
                                            )
                                            Text(
                                                text = if (isExpanded) "▲" else "▼",
                                                fontSize = 10.sp,
                                                color = LocalAppColors.current.textMuted
                                            )
                                        }
                                    }

                                    if (isExpanded) {
                                        types.forEach { type ->
                                            val price = priceForProc[type] ?: 0.0
                                            val priceStr = if (price > 0) "EGP ${price.toInt()}" else "-"
                                            Surface(
                                                onClick = { handlePick(type) },
                                                shape = RoundedCornerShape(8.dp),
                                                color = LocalAppColors.current.surfaceAlt,
                                                border = BorderStroke(0.5.dp, LocalAppColors.current.outline)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(8.dp)
                                                                .background(category.getChartColors().second, CircleShape)
                                                        )
                                                        Text(
                                                            text = getLocalizedProcedureName(type, L),
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = LocalAppColors.current.text
                                                        )
                                                    }
                                                    Text(
                                                        text = priceStr,
                                                        fontSize = 12.sp,
                                                        color = LocalAppColors.current.textMuted
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SectionCard(title = "OPEN PROCEDURES") {
                            if (openRecords.isEmpty()) {
                                Text(
                                    text = L.chartGroup.no_open_procedures,
                                    fontSize = 12.sp,
                                    color = LocalAppColors.current.textMuted
                                )
                            } else {
                                openRecords.forEach { record ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).clickable { onOpenExistingRecord(record) },
                                        shape = RoundedCornerShape(8.dp),
                                        color = LocalAppColors.current.surfaceAlt
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = getLocalizedProcedureName(record.procedureType, L),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = LocalAppColors.current.text
                                            )
                                            Text(
                                                text = dateFormat.format(Date(record.updatedAt)),
                                                fontSize = 10.sp,
                                                color = LocalAppColors.current.textMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SectionCard(title = "HISTORY") {
                            if (historyRecords.isEmpty()) {
                                Text(
                                    text = L.chartGroup.no_history_records,
                                    fontSize = 12.sp,
                                    color = LocalAppColors.current.textMuted
                                )
                            } else {
                                historyRecords.forEach { record ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        color = LocalAppColors.current.surfaceAlt
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    text = getLocalizedProcedureName(record.procedureType, L),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = LocalAppColors.current.text
                                                )
                                                Text(
                                                    text = record.status.name,
                                                    fontSize = 10.sp,
                                                    color = LocalAppColors.current.textMuted
                                                )
                                            }
                                            Text(
                                                text = dateFormat.format(Date(record.updatedAt)),
                                                fontSize = 10.sp,
                                                color = LocalAppColors.current.textMuted
                                            )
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

    if (showCariesSheet) {
        CariesChartingSheet(
            toothNumber = toothNumber,
            onDismiss = { showCariesSheet = false },
            onSave = { surfaces, notes ->
                onChartCaries(toothNumber, surfaces, notes)
                showCariesSheet = false
            }
        )
    }

    if (showExistingRestoSheet) {
        ExistingRestoChartingSheet(
            toothNumber = toothNumber,
            onDismiss = { showExistingRestoSheet = false },
            onSave = { mat, surfaces, notes ->
                onChartExistingResto(toothNumber, mat, surfaces, notes)
                showExistingRestoSheet = false
            }
        )
    }

    if (showMissingDialog) {
        MarkMissingDialog(
            toothNumber = toothNumber,
            onDismiss = { showMissingDialog = false },
            onConfirm = {
                onChartMissing(toothNumber)
                showMissingDialog = false
            }
        )
    }
}

private fun matchArabicOrEnglish(text: String, query: String): Boolean {
    if (query.isBlank()) return true
    val normText = normalizeArabic(text).lowercase()
    val normQuery = normalizeArabic(query).lowercase()
    return normText.contains(normQuery)
}

private fun normalizeArabic(str: String): String {
    return str
        .replace(Regex("[أإآ]"), "ا")
        .replace("ة", "ه")
        .replace("ى", "ي")
        .replace(Regex("[\u064B-\u0652\u0640]"), "")
}
