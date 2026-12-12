package com.aoclinic.ui.components.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.theme.Edge
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun MiniClinicalMap(
    representations: List<ClinicalProcedureRepresentation>,
    modifier: Modifier = Modifier,
    selectedTooth: Int? = null,
    chartType: ChartType = ChartType.PERMANENT,
    onToothSelect: (Int) -> Unit
) {
    val q1 = if (chartType == ChartType.PRIMARY) emptyList() else listOf(18, 17, 16, 15, 14, 13, 12, 11)
    val q2 = if (chartType == ChartType.PRIMARY) emptyList() else listOf(21, 22, 23, 24, 25, 26, 27, 28)
    val q4 = if (chartType == ChartType.PRIMARY) emptyList() else listOf(48, 47, 46, 45, 44, 43, 42, 41)
    val q3 = if (chartType == ChartType.PRIMARY) emptyList() else listOf(31, 32, 33, 34, 35, 36, 37, 38)

    val p1 = if (chartType == ChartType.PERMANENT) emptyList() else listOf(55, 54, 53, 52, 51)
    val p2 = if (chartType == ChartType.PERMANENT) emptyList() else listOf(61, 62, 63, 64, 65)
    val p4 = if (chartType == ChartType.PERMANENT) emptyList() else listOf(85, 84, 83, 82, 81)
    val p3 = if (chartType == ChartType.PERMANENT) emptyList() else listOf(71, 72, 73, 74, 75)

    val allTeeth = remember(q1, q2, q4, q3, p1, p2, p4, p3) {
        (q1 + q2 + q4 + q3 + p1 + p2 + p4 + p3).distinct()
    }

    val isDark = LocalAppColors.current.background.luminance() < 0.5f

    val (toothVisualStates, _) = remember(representations, allTeeth, isDark) {
        ClinicalMapVisualStateResolver.resolve(representations, allTeeth, isDark)
    }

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

    val toothWidth = if (chartType == ChartType.MIXED) 12.dp else 14.dp
    val toothHeight = if (chartType == ChartType.MIXED) 22.dp else 26.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Upper Jaw
        DentalArchLayout(
            modifier = Modifier.fillMaxWidth().height(52.dp),
            toothCount = upperTeeth.size,
            toothWidth = toothWidth,
            toothHeight = toothHeight,
            isUpper = true
        ) { index, rotation ->
            val num = upperTeeth[index]
            val state = toothVisualStates[num] ?: ToothVisualState(num, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER)
            AnatomicalTooth(
                state = state,
                isSelected = selectedTooth == num,
                onClick = { onToothSelect(num) },
                width = toothWidth,
                height = toothHeight,
                rotationZ = rotation
            )
        }

        Spacer(Modifier.height(6.dp))

        // Center Separator
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(LocalAppColors.current.outline.copy(alpha = 0.3f)))
            Box(Modifier.size(3.dp).clip(CircleShape).background(LocalAppColors.current.outline.copy(alpha = 0.6f)))
        }

        Spacer(Modifier.height(6.dp))

        // Lower Jaw
        DentalArchLayout(
            modifier = Modifier.fillMaxWidth().height(52.dp),
            toothCount = lowerTeeth.size,
            toothWidth = toothWidth,
            toothHeight = toothHeight,
            isUpper = false
        ) { index, rotation ->
            val num = lowerTeeth[index]
            val state = toothVisualStates[num] ?: ToothVisualState(num, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER)
            AnatomicalTooth(
                state = state,
                isSelected = selectedTooth == num,
                onClick = { onToothSelect(num) },
                width = toothWidth,
                height = toothHeight,
                rotationZ = rotation
            )
        }
    }
}

@Composable
fun MiniClinicalMapFromRecords(
    records: List<ToothRecordEntity>,
    modifier: Modifier = Modifier,
    selectedTooth: Int? = null,
    chartType: ChartType = ChartType.PERMANENT,
    onToothSelect: (Int) -> Unit
) {
    val representations = remember(records) {
        ClinicalRepresentationBuilder.build(records)
    }
    MiniClinicalMap(
        representations = representations,
        modifier = modifier,
        selectedTooth = selectedTooth,
        chartType = chartType,
        onToothSelect = onToothSelect
    )
}
