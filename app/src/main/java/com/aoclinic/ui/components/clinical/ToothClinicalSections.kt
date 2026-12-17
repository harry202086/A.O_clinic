package com.aoclinic.ui.components.clinical

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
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
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.getChartColors
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ToothFindingsSection(
    findings: List<CanonicalClinicalFindingEntity>,
    toothStates: List<CanonicalToothStateEntity>,
    toothNumber: Int
) {
    val strings = LocalStrings.current
    val L = strings
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    val statesForTooth = remember(toothStates, toothNumber) {
        toothStates.filter { it.toothNumber == toothNumber }
    }
    val locale = remember { Locale.getDefault() }
    val totalFindings = findings.size + statesForTooth.size
    SectionCard(title = String.format(locale, L.chartGroup.findings_title, totalFindings)) {
        if (findings.isEmpty() && statesForTooth.isEmpty()) {
            Text(
                text = L.chartGroup.no_active_findings,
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

@Composable
fun ToothDiagnosisSection(
    catalog: List<ClinicDiagnosisCatalogEntity> = emptyList(),
    selectedNames: Set<String> = emptySet(),
    onToggle: (String) -> Unit = {},
    onAddOther: (String) -> Unit = {},
    suggestedProcMap: Map<String, ProcedureType?> = emptyMap(),
    onRetrySeedCatalog: () -> Unit = {},
    readOnly: Boolean = false,
    loadError: Boolean = false
) {
    val strings = LocalStrings.current
    val L = strings
    var showAllDiagnoses by remember { mutableStateOf(false) }
    var showOtherDialog by remember { mutableStateOf(false) }
    var otherDiagnosisText by remember { mutableStateOf("") }

    if (readOnly) {
        SectionCard(title = L.chartGroup.diagnosis_title) {
            if (loadError) {
                Text(
                    text = L.chartGroup.diagnosis_load_error,
                    fontSize = 13.sp,
                    color = LocalAppColors.current.danger,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else if (selectedNames.isEmpty()) {
                Text(
                    text = L.chartGroup.no_diagnoses_recorded,
                    fontSize = 13.sp,
                    color = LocalAppColors.current.textMuted,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    selectedNames.forEach { name ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = LocalAppColors.current.surfaceAlt,
                            border = BorderStroke(0.5.dp, LocalAppColors.current.outline)
                        ) {
                            Text(
                                text = name,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = LocalAppColors.current.text,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
        return
    }

    if (showOtherDialog) {
        AlertDialog(
            onDismissRequest = {
                showOtherDialog = false
                otherDiagnosisText = ""
            },
            title = { Text(L.chartGroup.add_other_diagnosis) },
            text = {
                OutlinedTextField(
                    value = otherDiagnosisText,
                    onValueChange = { otherDiagnosisText = it },
                    label = { Text(L.chartGroup.diagnosis_name) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = otherDiagnosisText.trim()
                        if (trimmed.isNotBlank()) {
                            onAddOther(trimmed)
                        }
                        showOtherDialog = false
                        otherDiagnosisText = ""
                    }
                ) {
                    Text(L.chartGroup.add_label)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showOtherDialog = false
                        otherDiagnosisText = ""
                    }
                ) {
                    Text(L.chartGroup.cancel_label)
                }
            }
        )
    }

    SectionCard(
        title = L.chartGroup.diagnosis_title,
        trailing = {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = LocalAppColors.current.chipNeutral
            ) {
                Text(
                    text = L.chartGroup.most_used_first,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LocalAppColors.current.textMuted,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    ) {
        if (loadError) {
            Text(
                text = L.chartGroup.diagnosis_load_error,
                fontSize = 13.sp,
                color = LocalAppColors.current.danger,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else if (catalog.isEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = L.chartGroup.catalog_not_seeded,
                    fontSize = 12.sp,
                    color = LocalAppColors.current.danger
                )
                TextButton(onClick = onRetrySeedCatalog) {
                    Text(L.chartGroup.retry, fontSize = 12.sp)
                }
            }
        } else {
            val visibleCatalog = if (showAllDiagnoses) catalog else catalog.take(5)

            visibleCatalog.forEach { item ->
                val isSelected = selectedNames.contains(item.name)
                val suggested = suggestedProcMap[item.name]

                Surface(
                    onClick = { onToggle(item.name) },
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
                                    text = "${L.chartGroup.usually}${getLocalizedProcedureName(suggested, L)}",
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
                val locale = remember { Locale.getDefault() }
                TextButton(
                    onClick = { showAllDiagnoses = !showAllDiagnoses },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = if (showAllDiagnoses) {
                            L.chartGroup.less
                        } else {
                            String.format(locale, L.chartGroup.view_all, catalog.size - 5)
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
                    contentDescription = L.chartGroup.other_procedure,
                    tint = LocalAppColors.current.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = L.chartGroup.other_diagnosis_hint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LocalAppColors.current.primary
                )
            }
        }
    }
}

@Composable
fun SectionCard(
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

fun decodeFindingSurfaces(detailsJson: String): List<String> {
    if (detailsJson.isBlank() || detailsJson == "{}") return emptyList()
    return runCatching {
        val decoded = ProcedureDetails.parse(detailsJson, ProcedureType.FILLING)
        (decoded as? ProcedureDetails.FillingDetails)?.surfaces ?: emptyList()
    }.getOrDefault(emptyList())
}

fun findingBelongsToTooth(siteJson: String, toothNum: Int): Boolean {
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
