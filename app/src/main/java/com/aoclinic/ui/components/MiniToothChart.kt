package com.aoclinic.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.TreatmentCaseEntity
import com.aoclinic.domain.ChartType
import com.aoclinic.ui.components.map.MiniClinicalMapFromRecords

@Composable
fun MiniToothChart(
    records: List<ToothRecordEntity>,
    activeCases: List<TreatmentCaseEntity> = emptyList(),
    onToothClick: (toothNumber: Int) -> Unit,
    selectedTooth: Int? = null,
    chartType: ChartType = ChartType.PERMANENT,
    modifier: Modifier = Modifier
) {
    MiniClinicalMapFromRecords(
        records = records,
        modifier = modifier,
        selectedTooth = selectedTooth,
        chartType = chartType,
        onToothSelect = onToothClick
    )
}
