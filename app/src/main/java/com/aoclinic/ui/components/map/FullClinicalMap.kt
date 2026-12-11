package com.aoclinic.ui.components.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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

    val (toothVisualStates, overlays) = remember(representations, allTeeth) {
        ClinicalMapVisualStateResolver.resolve(representations, allTeeth)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LocalAppColors.current.surfaceAlt)
            .border(0.5.dp, LocalAppColors.current.outline, RoundedCornerShape(20.dp))
            .padding(vertical = 14.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = L.upper_jaw.uppercase(),
            style = MonoStyle.copy(fontSize = 8.sp, color = LocalAppColors.current.textMuted, letterSpacing = 3.sp)
        )

        Spacer(Modifier.height(10.dp))

        // Upper Teeth Row(s)
        val toothWidth = 14.5.dp
        val toothHeight = 28.dp

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (q1.isNotEmpty() || q2.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        q1.forEach { num ->
                            val visualState = toothVisualStates[num] ?: ToothVisualState(num, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER)
                            AnatomicalTooth(
                                state = visualState,
                                isSelected = selectedTooth == num || num in selectedTeeth,
                                onClick = { onToothSelect(num) },
                                onLongClick = { onToothLongPress(num) },
                                width = toothWidth,
                                height = toothHeight
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp)) // Center Gap
                    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        q2.forEach { num ->
                            val visualState = toothVisualStates[num] ?: ToothVisualState(num, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER)
                            AnatomicalTooth(
                                state = visualState,
                                isSelected = selectedTooth == num || num in selectedTeeth,
                                onClick = { onToothSelect(num) },
                                onLongClick = { onToothLongPress(num) },
                                width = toothWidth,
                                height = toothHeight
                            )
                        }
                    }
                }
            }

            if (p1.isNotEmpty() || p2.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        p1.forEach { num ->
                            val visualState = toothVisualStates[num] ?: ToothVisualState(num, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER)
                            AnatomicalTooth(
                                state = visualState,
                                isSelected = selectedTooth == num || num in selectedTeeth,
                                onClick = { onToothSelect(num) },
                                onLongClick = { onToothLongPress(num) },
                                width = toothWidth,
                                height = toothHeight
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp)) // Center Gap
                    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        p2.forEach { num ->
                            val visualState = toothVisualStates[num] ?: ToothVisualState(num, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER)
                            AnatomicalTooth(
                                state = visualState,
                                isSelected = selectedTooth == num || num in selectedTeeth,
                                onClick = { onToothSelect(num) },
                                onLongClick = { onToothLongPress(num) },
                                width = toothWidth,
                                height = toothHeight
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Center Separator & Bridge/Arch Active Indicators
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, LocalAppColors.current.outline.copy(0.4f), Color.Transparent))))
            
            if (overlays.bridgeSpans.isNotEmpty() || overlays.rpdArchs.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LocalAppColors.current.surfaceAlt.copy(alpha = 0.9f),
                    border = androidx.compose.foundation.BorderStroke(0.5.dp, LocalAppColors.current.primary.copy(0.3f))
                ) {
                    val count = overlays.bridgeSpans.size + overlays.rpdArchs.size
                    Text(
                        text = "🔗 $count Multi-Unit / Arch Spans Active",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        fontSize = 9.sp,
                        color = LocalAppColors.current.primary
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = L.lower_jaw.uppercase(),
            style = MonoStyle.copy(fontSize = 8.sp, color = LocalAppColors.current.textMuted, letterSpacing = 3.sp)
        )

        Spacer(Modifier.height(12.dp))

        // Lower Teeth Row(s)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (p4.isNotEmpty() || p3.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        p4.forEach { num ->
                            val visualState = toothVisualStates[num] ?: ToothVisualState(num, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER)
                            AnatomicalTooth(
                                state = visualState,
                                isSelected = selectedTooth == num || num in selectedTeeth,
                                onClick = { onToothSelect(num) },
                                onLongClick = { onToothLongPress(num) },
                                width = toothWidth,
                                height = toothHeight
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp)) // Center Gap
                    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        p3.forEach { num ->
                            val visualState = toothVisualStates[num] ?: ToothVisualState(num, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER)
                            AnatomicalTooth(
                                state = visualState,
                                isSelected = selectedTooth == num || num in selectedTeeth,
                                onClick = { onToothSelect(num) },
                                onLongClick = { onToothLongPress(num) },
                                width = toothWidth,
                                height = toothHeight
                            )
                        }
                    }
                }
            }

            if (q4.isNotEmpty() || q3.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        q4.forEach { num ->
                            val visualState = toothVisualStates[num] ?: ToothVisualState(num, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER)
                            AnatomicalTooth(
                                state = visualState,
                                isSelected = selectedTooth == num || num in selectedTeeth,
                                onClick = { onToothSelect(num) },
                                onLongClick = { onToothLongPress(num) },
                                width = toothWidth,
                                height = toothHeight
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp)) // Center Gap
                    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        q3.forEach { num ->
                            val visualState = toothVisualStates[num] ?: ToothVisualState(num, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER)
                            AnatomicalTooth(
                                state = visualState,
                                isSelected = selectedTooth == num || num in selectedTeeth,
                                onClick = { onToothSelect(num) },
                                onLongClick = { onToothLongPress(num) },
                                width = toothWidth,
                                height = toothHeight
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Clinical Map Legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MapLegendItem("Existing", Color.White.copy(alpha = 0.2f))
            MapLegendItem("Planned", Cyan.copy(alpha = 0.6f))
            MapLegendItem("Active", Cyan)
            MapLegendItem("Done", ToothFilling)
            MapLegendItem("Selected", ToothSelected)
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
