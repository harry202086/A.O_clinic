package com.aoclinic.ui.components.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun FullClinicalMap(
    representations: List<ClinicalProcedureRepresentation>,
    modifier: Modifier = Modifier,
    selectedTooth: Int? = null,
    selectedTeeth: Set<Int> = emptySet(),
    chartType: ChartType = ChartType.PERMANENT,
    onToothSelect: (Int) -> Unit,
    onToothLongPress: (Int) -> Unit = {}
) {
    val L = LocalStrings.current
    val isDark = LocalAppColors.current.background.luminance() < 0.5f

    // Permanent Quadrants (FDI)
    val q1 = if (chartType == ChartType.PRIMARY) emptyList() else listOf(18, 17, 16, 15, 14, 13, 12, 11)
    val q2 = if (chartType == ChartType.PRIMARY) emptyList() else listOf(21, 22, 23, 24, 25, 26, 27, 28)
    val q4 = if (chartType == ChartType.PRIMARY) emptyList() else listOf(48, 47, 46, 45, 44, 43, 42, 41)
    val q3 = if (chartType == ChartType.PRIMARY) emptyList() else listOf(31, 32, 33, 34, 35, 36, 37, 38)

    // Deciduous Quadrants (FDI)
    val p1 = if (chartType == ChartType.PERMANENT) emptyList() else listOf(55, 54, 53, 52, 51)
    val p2 = if (chartType == ChartType.PERMANENT) emptyList() else listOf(61, 62, 63, 64, 65)
    val p4 = if (chartType == ChartType.PERMANENT) emptyList() else listOf(85, 84, 83, 82, 81)
    val p3 = if (chartType == ChartType.PERMANENT) emptyList() else listOf(71, 72, 73, 74, 75)

    val allTeeth = remember(q1, q2, q4, q3, p1, p2, p4, p3) {
        (q1 + q2 + q4 + q3 + p1 + p2 + p4 + p3).distinct()
    }

    val (toothVisualStates, overlays) = remember(representations, allTeeth, isDark) {
        ClinicalMapVisualStateResolver.resolve(representations, allTeeth, isDark)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(LocalAppColors.current.surfaceAlt)
            .border(0.5.dp, LocalAppColors.current.outline, RoundedCornerShape(20.dp))
            .padding(vertical = 14.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Multi-Unit / Arch Spans Active Indicator
        val activeSpansCount = overlays.bridgeSpans.size + overlays.rpdArchs.size + overlays.dentures.size
        if (activeSpansCount > 0) {
            Text(
                text = "🔗 $activeSpansCount Multi-Unit / Arch Spans Active",
                style = MaterialTheme.typography.labelSmall,
                color = LocalAppColors.current.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        Text(
            text = L.upper_jaw.uppercase(),
            style = MonoStyle.copy(fontSize = 8.sp, color = LocalAppColors.current.textMuted, letterSpacing = 3.sp)
        )
        Spacer(Modifier.height(6.dp))

        val upperTeeth = remember(chartType, q1, q2, p1, p2) {
            val q1List = if (chartType == ChartType.PRIMARY) emptyList() else q1
            val p1List = if (chartType == ChartType.PERMANENT) emptyList() else p1
            val p2List = if (chartType == ChartType.PERMANENT) emptyList() else p2
            val q2List = if (chartType == ChartType.PRIMARY) emptyList() else q2
            (q1List + p1List + p2List + q2List).distinct()
        }

        val lowerTeeth = remember(chartType, q4, q3, p4, p3) {
            val q4List = if (chartType == ChartType.PRIMARY) emptyList() else q4
            val p4List = if (chartType == ChartType.PERMANENT) emptyList() else p4
            val p3List = if (chartType == ChartType.PERMANENT) emptyList() else p3
            val q3List = if (chartType == ChartType.PRIMARY) emptyList() else q3
            (q4List + p4List + p3List + q3List).distinct()
        }

        // Upper Arch Render
        DentalArchLayout(
            modifier = Modifier.fillMaxWidth().height(74.dp),
            toothCount = upperTeeth.size,
            toothWidth = 19.dp,
            toothHeight = 34.dp,
            isUpper = true
        ) { index, rotation ->
            val num = upperTeeth[index]
            val state = toothVisualStates[num] ?: ToothVisualState(num, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER)
            val isSelected = num == selectedTooth || num in selectedTeeth
            AnatomicalTooth(
                state = state,
                isSelected = isSelected,
                onClick = { onToothSelect(num) },
                onLongClick = { onToothLongPress(num) },
                width = 19.dp,
                height = 34.dp,
                rotationZ = rotation
            )
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(modifier = Modifier.padding(horizontal = 24.dp), color = LocalAppColors.current.outline, thickness = 0.5.dp)
        Spacer(Modifier.height(16.dp))

        // Lower Arch Render
        DentalArchLayout(
            modifier = Modifier.fillMaxWidth().height(74.dp),
            toothCount = lowerTeeth.size,
            toothWidth = 19.dp,
            toothHeight = 34.dp,
            isUpper = false
        ) { index, rotation ->
            val num = lowerTeeth[index]
            val state = toothVisualStates[num] ?: ToothVisualState(num, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER)
            val isSelected = num == selectedTooth || num in selectedTeeth
            AnatomicalTooth(
                state = state,
                isSelected = isSelected,
                onClick = { onToothSelect(num) },
                onLongClick = { onToothLongPress(num) },
                width = 19.dp,
                height = 34.dp,
                rotationZ = rotation
            )
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = L.lower_jaw.uppercase(),
            style = MonoStyle.copy(fontSize = 8.sp, color = LocalAppColors.current.textMuted, letterSpacing = 3.sp)
        )

        Spacer(Modifier.height(20.dp))

        // Clinical Map Legend (7 rows)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val legendEntries = listOf(
                "Existing" to ClinicalMapVisualStateResolver.resolveColors(VisualClinicalStatus.EXISTING, null, isDark).second,
                "Planned" to ClinicalMapVisualStateResolver.resolveColors(VisualClinicalStatus.PLANNED, DentalChartCategory.RESTORATIVE, isDark).second,
                "Active" to ClinicalMapVisualStateResolver.resolveColors(VisualClinicalStatus.ACTIVE, DentalChartCategory.ENDODONTIC, isDark).second,
                "Completed" to ClinicalMapVisualStateResolver.resolveColors(VisualClinicalStatus.COMPLETED, DentalChartCategory.PROSTHODONTIC, isDark).second,
                "Missing" to ClinicalMapVisualStateResolver.resolveColors(VisualClinicalStatus.MISSING, null, isDark).second,
                "Cancelled" to ClinicalMapVisualStateResolver.resolveColors(VisualClinicalStatus.CANCELLED, null, isDark).second,
                "Selected" to (if (isDark) Color(0xFFF1F5F9) else Color(0xFF111827))
            )
            legendEntries.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowItems.forEach { (label, color) ->
                        MapLegendItem(label, color)
                    }
                }
            }
        }
    }
}

@Composable
fun FullClinicalMapFromRecords(
    records: List<ToothRecordEntity>,
    modifier: Modifier = Modifier,
    selectedTooth: Int? = null,
    selectedTeeth: Set<Int> = emptySet(),
    chartType: ChartType = ChartType.PERMANENT,
    onToothSelect: (Int) -> Unit,
    onToothLongPress: (Int) -> Unit = {}
) {
    val representations = remember(records) {
        ClinicalRepresentationBuilder.build(records)
    }
    FullClinicalMap(
        representations = representations,
        modifier = modifier,
        selectedTooth = selectedTooth,
        selectedTeeth = selectedTeeth,
        chartType = chartType,
        onToothSelect = onToothSelect,
        onToothLongPress = onToothLongPress
    )
}

@Composable
private fun MapLegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 9.sp, color = LocalAppColors.current.textMuted)
    }
}
