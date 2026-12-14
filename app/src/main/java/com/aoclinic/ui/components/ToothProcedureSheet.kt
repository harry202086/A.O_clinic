package com.aoclinic.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.CanonicalClinicalFindingEntity
import com.aoclinic.data.db.CanonicalToothStateEntity
import com.aoclinic.data.db.ClinicDiagnosisCatalogEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.*
import com.aoclinic.domain.anatomy.FdiAnatomyRegistry
import com.aoclinic.ui.components.map.ToothInspectorIndex
import com.aoclinic.ui.components.map.CariesChartingSheet
import com.aoclinic.ui.components.map.ExistingRestoChartingSheet
import com.aoclinic.ui.components.map.MarkMissingDialog
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.theme.ArabicStrings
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
    initialDiagnosisName: String? = null,
    onDiagnosisSelected: (String?) -> Unit = {},
    onSaveDiagnosis: (toothNumber: Int, diagnosisName: String, procedure: ProcedureType) -> Unit,
    onAddDiagnosisToCatalog: (name: String) -> Unit,
    suggestedProcedureProvider: suspend (diagnosisName: String) -> ProcedureType?,
    loadPriceFor: (ProcedureType) -> Unit,
    priceForProc: Map<ProcedureType, Double>,
    onRetrySeedCatalog: () -> Unit,
    onChartCaries: (Int, List<String>, String) -> Unit,
    onChartExistingResto: (Int, FillingMaterial, List<String>, String) -> Unit,
    onChartMissing: (Int) -> Unit
) {
    var selectedDiagnosisName by remember(initialDiagnosisName) { mutableStateOf(initialDiagnosisName) }
    var complaint by remember { mutableStateOf("") }
    var selectedSheetTab by remember { mutableStateOf(0) }
    var suggestedProc by remember { mutableStateOf<ProcedureType?>(null) }
    var suggestedProcMap by remember { mutableStateOf<Map<String, ProcedureType?>>(emptyMap()) }
    var procSearchQuery by remember { mutableStateOf("") }
    var showOtherDialog by remember { mutableStateOf(false) }
    var otherDiagnosisInput by remember { mutableStateOf("") }

    var showCariesSheet by remember { mutableStateOf(false) }
    var showExistingRestoSheet by remember { mutableStateOf(false) }
    var showMissingDialog by remember { mutableStateOf(false) }

    var showAllDiagnoses by remember { mutableStateOf(false) }
    var expandedCategory by remember { mutableStateOf<DentalChartCategory?>(null) }
    val openRecords = toothRecords.filter { it.status == RecordStatus.ACTIVE && !it.isClosed }
    val historyRecords = toothRecords.filter { !(it.status == RecordStatus.ACTIVE && !it.isClosed) }
    val lastChartedAt = remember(toothRecords, findings) {
        (toothRecords.map { it.updatedAt } + findings.map { it.timestamp }).maxOrNull()
    }

    val spec = remember(toothNumber) { FdiAnatomyRegistry.getSpec(toothNumber) }
    val isArabic = LocalStrings.current == ArabicStrings
    val L = LocalStrings.current

    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    LaunchedEffect(selectedDiagnosisName) {
        val diag = selectedDiagnosisName
        if (!diag.isNullOrBlank()) {
            suggestedProc = suggestedProcedureProvider(diag)
            suggestedProc?.let { loadPriceFor(it) }
        } else {
            suggestedProc = null
        }
    }

    LaunchedEffect(catalog) {
        val map = mutableMapOf<String, ProcedureType?>()
        catalog.forEach { item ->
            map[item.name] = suggestedProcedureProvider(item.name)
        }
        suggestedProcMap = map
    }

    fun handlePick(type: ProcedureType) {
        val diag = selectedDiagnosisName
        if (!diag.isNullOrBlank()) {
            onSaveDiagnosis(toothNumber, diag, type)
        }
        onPickProcedure(type, complaint)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                    .weight(1f, fill = false)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // a) HEADER
                item {
                    val toothName = remember(toothNumber) { ToothInspectorIndex.getToothDisplayName(toothNumber) }
                    val currentState = toothRecords.firstOrNull { !it.isDeleted }?.procedureType?.name ?: "INTACT"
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
                                Text("$toothNumber", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = LocalAppColors.current.primary)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(toothName, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                                Text("FDI $toothNumber · QUADRANT ${spec.quadrant} · ${if (spec.isDeciduous) "PRIMARY" else "PERMANENT"}", fontSize = 10.sp, color = LocalAppColors.current.textMuted)
                            }
                            stateChip()
                        }
                    }
                }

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
                            Text(
                                text = if (isArabic) "التشخيص" else "Diagnosis",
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
                                text = if (isArabic) "الإجراءات" else "Procedures",
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                textAlign = TextAlign.Center,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selectedSheetTab == 1) LocalAppColors.current.primary else LocalAppColors.current.textMuted
                            )
                        }
                    }
                }

                if (selectedSheetTab == 0) {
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
                            Text(if (isArabic) "تسوس" else "Caries", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { showExistingRestoSheet = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(if (isArabic) "حشو سابق" else "Resto", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { showMissingDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(if (isArabic) "مفقود" else "Missing", fontSize = 11.sp)
                        }
                    }
                }

                // b) FINDINGS (Read-Only)
                item {
                    val statesForTooth = remember(canonicalToothStates, toothNumber) {
                        canonicalToothStates.filter { it.toothNumber == toothNumber }
                    }
                    SectionCard(title = "FINDINGS (${findings.size + statesForTooth.size})") {
                        if (findings.isEmpty() && statesForTooth.isEmpty()) {
                            Text(
                                text = if (isArabic) "لا توجد نتائج مسجلة" else "No active findings",
                                fontSize = 13.sp,
                                color = LocalAppColors.current.textMuted,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        } else {
                            findings.forEach { finding ->
                                val surfaces = remember(finding.detailsJson) {
                                    decodeFindingSurfaces(finding.detailsJson)
                                }
                                val dotColor = findingCategoryColor(finding.findingType)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = LocalAppColors.current.surfaceAlt,
                                    border = BorderStroke(0.5.dp, LocalAppColors.current.outline)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 6.dp)
                                                .size(8.dp)
                                                .background(dotColor, CircleShape)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = finding.findingType.name.replace("_", " "),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = LocalAppColors.current.text
                                                )
                                                surfaces.forEach { surface ->
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = LocalAppColors.current.surfaceAlt,
                                                        border = BorderStroke(0.5.dp, LocalAppColors.current.outline)
                                                    ) {
                                                        Text(
                                                            text = surface,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = LocalAppColors.current.textMuted,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (finding.description.isNotBlank()) {
                                                Text(
                                                    text = finding.description,
                                                    fontSize = 11.sp,
                                                    color = LocalAppColors.current.textMuted
                                                )
                                            }
                                        }
                                        Text(
                                            text = dateFormat.format(Date(finding.timestamp)),
                                            fontSize = 10.sp,
                                            color = LocalAppColors.current.textMuted
                                        )
                                    }
                                }
                            }
                            statesForTooth.forEach { state ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = LocalAppColors.current.surfaceAlt,
                                    border = BorderStroke(0.5.dp, LocalAppColors.current.outline)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(LocalAppColors.current.textMuted, CircleShape)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = state.status.name.replace("_", " "),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = LocalAppColors.current.text
                                            )
                                        }
                                        Text(
                                            text = dateFormat.format(Date(state.updatedAt)),
                                            fontSize = 10.sp,
                                            color = LocalAppColors.current.textMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // c) DIAGNOSIS
                item {
                    SectionCard(
                        title = "DIAGNOSIS",
                        trailing = {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = LocalAppColors.current.chipNeutral
                            ) {
                                Text(
                                    text = if (isArabic) "الأكثر استخدامًا" else "most used first",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = LocalAppColors.current.textMuted,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    ) {
                        if (catalog.isEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isArabic) "الكتالوج مش متزرع" else "Diagnosis catalog is not seeded",
                                    fontSize = 12.sp,
                                    color = LocalAppColors.current.danger
                                )
                                TextButton(onClick = onRetrySeedCatalog) {
                                    Text(if (isArabic) "إعادة المحاولة" else "Retry", fontSize = 12.sp)
                                }
                            }
                        } else {
                            val visibleCatalog = if (showAllDiagnoses) catalog else catalog.take(5)

                            visibleCatalog.forEach { item ->
                                val isSelected = selectedDiagnosisName == item.name
                                val suggested = suggestedProcMap[item.name]

                                Surface(
                                    onClick = {
                                        val next = if (isSelected) null else item.name
                                        selectedDiagnosisName = next
                                        onDiagnosisSelected(next)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) LocalAppColors.current.primary.copy(alpha = 0.08f) else LocalAppColors.current.surfaceAlt,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 0.5.dp,
                                        color = if (isSelected) LocalAppColors.current.primary else LocalAppColors.current.outline
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (isSelected) LocalAppColors.current.primary else LocalAppColors.current.textMuted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = item.name,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 13.sp,
                                            color = LocalAppColors.current.text,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (suggested != null) {
                                                Text(
                                                    text = "usually ${getLocalizedProcedureName(suggested, L)}",
                                                    fontSize = 11.sp,
                                                    color = LocalAppColors.current.textMuted
                                                )
                                            }
                                            Text(
                                                text = "${item.usageCount}×",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = LocalAppColors.current.textMuted
                                            )
                                        }
                                    }
                                }
                            }

                            if (catalog.size > 5) {
                                TextButton(
                                    onClick = { showAllDiagnoses = !showAllDiagnoses },
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                ) {
                                    Text(
                                        text = if (isArabic) {
                                            if (showAllDiagnoses) "أقل" else "عرض الكل (${catalog.size - 5})"
                                        } else {
                                            if (showAllDiagnoses) "Less" else "View all (${catalog.size - 5})"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LocalAppColors.current.primary
                                    )
                                }
                            }
                        }

                        // Dashed "+ Other" row
                        Surface(
                            onClick = { showOtherDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, LocalAppColors.current.primary.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = "Other",
                                    tint = LocalAppColors.current.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isArabic) "+ تشخيص آخر..." else "+ Other diagnosis...",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = LocalAppColors.current.primary
                                )
                            }
                        }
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
                            placeholder = { Text(if (isArabic) "بحث عن إجراء..." else "Search procedure...", fontSize = 13.sp) },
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
                    item {
                        SectionCard(title = "OPEN PROCEDURES") {
                            if (openRecords.isEmpty()) {
                                Text(
                                    text = if (isArabic) "لا يوجد إجراءات مفتوحة" else "No open procedures",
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
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = getLocalizedProcedureName(record.procedureType, L),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = LocalAppColors.current.text
                                            )
                                            Text(
                                                text = dateFormat.format(Date(record.creationTimestamp)),
                                                fontSize = 11.sp,
                                                color = LocalAppColors.current.textMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                // f) EXISTING WORK & HISTORY
                item {
                    SectionCard(title = "HISTORY") {
                        if (historyRecords.isEmpty()) {
                            Text(
                                text = "No records for this tooth",
                                fontSize = 12.sp,
                                color = LocalAppColors.current.textMuted
                            )
                        } else {
                            historyRecords.forEach { record ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth().clickable { onOpenExistingRecord(record) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = LocalAppColors.current.surfaceAlt
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = getLocalizedProcedureName(record.procedureType, L),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = LocalAppColors.current.text
                                        )
                                        Text(
                                            text = dateFormat.format(Date(record.creationTimestamp)),
                                            fontSize = 11.sp,
                                            color = LocalAppColors.current.textMuted
                                        )
                                    }
                                }
                            }
                        }

                        val hasEndo = toothRecords.any { it.procedureType == ProcedureType.RCT || it.procedureType == ProcedureType.ENDO_REtreatment }
                        if (!hasEndo) {
                            Text(
                                text = "No endodontic treatment on this tooth — none",
                                fontSize = 11.sp,
                                color = LocalAppColors.current.textMuted
                            )
                        }

                        val hasProstho = toothRecords.any {
                            it.procedureType in listOf(
                                ProcedureType.CROWN, ProcedureType.BRIDGE, ProcedureType.RPD,
                                ProcedureType.COMPLETE_DENTURE, ProcedureType.VENEER, ProcedureType.INLAY,
                                ProcedureType.ONLAY, ProcedureType.OVERLAY, ProcedureType.ENDOCROWN,
                                ProcedureType.EXISTING_PROSTHO
                            )
                        }
                        if (!hasProstho) {
                            Text(
                                text = "No crown or prosthesis on this tooth — none",
                                fontSize = 11.sp,
                                color = LocalAppColors.current.textMuted
                            )
                        }
                    }
                }
                }

                if (selectedSheetTab == 0) {
                item {
                    SectionCard("CHIEF COMPLAINT") {
                        OutlinedTextField(
                            value = complaint,
                            onValueChange = { complaint = it },
                            label = { Text(if (isArabic) "الشكوى الرئيسية (اختياري)" else "Chief complaint (optional)") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2
                        )
                    }
                }
                }
            }

            // FOOTER
            if (selectedSheetTab == 0) {
                if (lastChartedAt != null) {
                    Text(
                        text = (if (isArabic) "آخر تسجيل " else "Charted ") + dateFormat.format(Date(lastChartedAt)),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        textAlign = TextAlign.End,
                        fontSize = 11.sp,
                        color = LocalAppColors.current.textMuted
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(text = if (isArabic) "إغلاق" else "Close")
                    }

                    val suggested = suggestedProc
                    Button(
                        onClick = {
                            if (suggested != null) {
                                handlePick(suggested)
                            }
                        },
                        enabled = suggested != null,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(text = if (isArabic) "فتح منطقة العمل ←" else "Open workspace →")
                    }
                }
            }
        }
    }

    if (showOtherDialog) {
        AlertDialog(
            onDismissRequest = { showOtherDialog = false },
            title = { Text(if (isArabic) "إضافة تشخيص جديد" else "Add New Diagnosis") },
            text = {
                OutlinedTextField(
                    value = otherDiagnosisInput,
                    onValueChange = { otherDiagnosisInput = it },
                    label = { Text(if (isArabic) "اسم التشخيص" else "Diagnosis Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = otherDiagnosisInput.trim()
                        if (name.isNotBlank()) {
                            onAddDiagnosisToCatalog(name)
                            selectedDiagnosisName = name
                        }
                        showOtherDialog = false
                        otherDiagnosisInput = ""
                    }
                ) {
                    Text(if (isArabic) "إضافة وتحديد" else "Add & Select")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOtherDialog = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
            }
        )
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

@Composable
private fun SectionCard(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = LocalAppColors.current.surfaceAlt,
        border = BorderStroke(1.dp, LocalAppColors.current.outline)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = LocalAppColors.current.textMuted, letterSpacing = 1.sp)
                trailing?.invoke()
            }
            content()
        }
    }
}

private fun decodeFindingSurfaces(detailsJson: String): List<String> {
    if (detailsJson.isBlank() || detailsJson == "{}") return emptyList()
    return runCatching {
        val decoded = ProcedureDetails.parse(detailsJson, ProcedureType.FILLING)
        (decoded as? ProcedureDetails.FillingDetails)?.surfaces ?: emptyList()
    }.getOrDefault(emptyList())
}

@Composable
private fun findingCategoryColor(type: FindingType): Color {
    val procType = when (type) {
        FindingType.CARIES -> ProcedureType.CARIES
        FindingType.ORAL_LESION -> ProcedureType.ORAL_LESION_DX
        FindingType.PERIODONTAL_POCKET -> ProcedureType.PERIODONTAL_POCKET
        FindingType.PERIAPICAL_LESION -> ProcedureType.PERIAPICAL_LESION
        FindingType.TOOTH_WEAR -> ProcedureType.TOOTH_WEAR
        FindingType.OTHER -> ProcedureType.OTHER
    }
    return procType.toChartCategory().getChartColors().second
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
