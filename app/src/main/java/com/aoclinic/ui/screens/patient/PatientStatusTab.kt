package com.aoclinic.ui.screens.patient

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.ui.screens.EncounterResolutionStatus
import com.aoclinic.ui.screens.PatientProfileUiState
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.util.Locale

@Composable
fun PatientStatusTab(
    uiState: PatientProfileUiState,
    isDoctor: Boolean,
    onEditComplaint: (String) -> Unit,
    onOpenChart: () -> Unit,
    onOpenProcedure: (String, Int, String, String?) -> Unit,
    onFinalizeVisit: (String) -> Unit
) {
    val c = LocalAppColors.current
    val L = LocalStrings.current
    val charged = uiState.finance.totalCharged
    val paid = uiState.finance.totalPaid
    val due = uiState.finance.debt
    val unfinished = uiState.records.filter { !it.isDeleted && isUnfinished(it) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 200.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surface)
                    .border(0.5.dp, c.outline, RoundedCornerShape(16.dp))
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StatusMoneyCell("CHARGED", charged, c.text)
                StatusMoneyCell("PAID", paid, c.text)
                StatusMoneyCell("DUE", due, c.text)
            }
        }

        if (uiState.complications.isNotEmpty()) {
            item { StatusListCard("WATCH", uiState.complications) }
        }

        item {
            ActiveEncounterCard(
                activeEncounter = uiState.activeEncounter,
                patientFinance = uiState.finance,
                isDoctor = isDoctor,
                allRecords = uiState.records,
                visitsWithFinance = uiState.visitsWithFinance,
                onEditComplaint = onEditComplaint,
                onOpenProcedure = onOpenProcedure,
                onOpenDetails = { onOpenChart() },
                onFinalizeEncounter = onFinalizeVisit
            )
        }

        if (unfinished.isNotEmpty()) {
            item { StatusNeedsWorkCard(unfinished, onOpenProcedure) }
        } else if (uiState.activeEncounter.status == EncounterResolutionStatus.NO_ACTIVE_ENCOUNTER) {
            item {
                Text(
                    text = "Nothing open.",
                    color = c.textMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusMoneyCell(label: String, value: Double, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = LocalAppColors.current.textMuted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = String.format(Locale.US, "%,.0f", value),
            color = color,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun StatusListCard(label: String, lines: List<String>) {
    val c = LocalAppColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .border(0.5.dp, c.outline, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(label, color = c.textMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        lines.forEach { Text(it, color = c.text, fontSize = 13.sp) }
    }
}

@Composable
private fun StatusNeedsWorkCard(
    records: List<ToothRecordEntity>,
    onOpenProcedure: (String, Int, String, String?) -> Unit
) {
    val c = LocalAppColors.current
    val L = LocalStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .border(0.5.dp, c.outline, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(L.patientGroup.needs_work, color = c.textMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(
                text = records.size.toString(),
                color = c.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
        records.take(4).forEach { r ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenProcedure(r.visitId, r.toothNumber, r.procedureType.name, r.id) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = r.toothNumber.toString(),
                    color = c.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.size(width = 30.dp, height = 18.dp)
                )
                Text(getLocalizedProcedureName(r.procedureType, L), color = c.textMuted, fontSize = 13.sp)
            }
        }
        if (records.size > 4) {
            Text(String.format(L.patientGroup.more_count_format, records.size - 4), color = c.textMuted, fontSize = 11.sp)
        }
    }
}

internal fun isUnfinished(r: ToothRecordEntity): Boolean {
    return r.status == RecordStatus.ACTIVE && !r.isClosed && r.procedureType != ProcedureType.DRUG_PRESCRIPTION
}
