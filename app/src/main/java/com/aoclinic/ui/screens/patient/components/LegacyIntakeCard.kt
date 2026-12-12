package com.aoclinic.ui.screens.patient.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun LegacyIntakeCard(
    patient: PatientEntity?,
    modifier: Modifier = Modifier,
    isDoctor: Boolean = true
) {
    if (patient == null) return
    val hasLegacyData = patient.medicalHistory.isNotBlank() || patient.forbiddenDrugs.isNotBlank() || patient.chronicMeds.isNotBlank()
    if (!hasLegacyData) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(LocalAppColors.current.surfaceAlt)
            .border(1.dp, LocalAppColors.current.warning.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("📜", fontSize = 14.sp)
            Text(
                text = "بيانات استبيان قديمة غير موثقة (Legacy Unverified)",
                color = LocalAppColors.current.warning,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        if (patient.forbiddenDrugs.isNotBlank()) {
            Text(
                text = "أدوية ممنوعة/حساسية: ${patient.forbiddenDrugs}",
                color = LocalAppColors.current.text.copy(alpha = 0.9f),
                fontSize = 12.sp
            )
        }
        if (patient.medicalHistory.isNotBlank()) {
            Text(
                text = "تاريخ مرضي سابق: ${patient.medicalHistory}",
                color = LocalAppColors.current.textMuted,
                fontSize = 12.sp
            )
        }
        if (patient.chronicMeds.isNotBlank()) {
            Text(
                text = "أدوية مزمنة سابقة: ${patient.chronicMeds}",
                color = LocalAppColors.current.textMuted,
                fontSize = 12.sp
            )
        }
    }
}
