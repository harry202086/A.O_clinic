package com.aoclinic.ui.screens.appointments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.LocalAppLanguage
import com.aoclinic.ui.screens.AppointmentsBoardVm
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.theme.AppointmentStrings
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.theme.v2.resolveIsArabic
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaleVisitSheet(
    stale: AppointmentsBoardVm.StaleVisitPrompt,
    strings: AppointmentStrings,
    onOpenChart: (patientId: String, visitId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val allStrings = LocalStrings.current
    val isArabic = resolveIsArabic(LocalAppLanguage.current, LocalConfiguration.current.locales[0].language)
    val locale = if (isArabic) Locale("ar", "EG") else Locale.ENGLISH
    val formattedVisitDate = remember(stale.visitDateMillis, isArabic) {
        SimpleDateFormat("dd MMM yyyy · HH:mm", locale).format(Date(stale.visitDateMillis))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = strings.stale_visit_sheet_title,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = colors.text
            )
            Text(
                text = stale.patientName.ifBlank { strings.unknown_patient },
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = colors.text
            )
            Text(
                text = String.format(locale, strings.stale_visit_sheet_desc, stale.patientName, formattedVisitDate),
                fontSize = 14.sp,
                color = colors.text
            )
            if (stale.openItems.isNotEmpty()) {
                Text(
                    text = strings.stale_visit_open_work_header,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = colors.textMuted
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    stale.openItems.forEach { item ->
                        val procName = getLocalizedProcedureName(item.procedureType, allStrings)
                        val toothPart = if (item.toothNumber > 0) "${allStrings.procedureGroup.tooth_number} ${item.toothNumber}" else strings.tooth_general
                        Text(
                            text = "• $toothPart: $procName",
                            fontSize = 13.sp,
                            color = colors.text
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = {
                    onDismiss()
                    onOpenChart(stale.patientId, stale.visitId)
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(strings.stale_visit_open_action, fontWeight = FontWeight.Bold, color = colors.onPrimary)
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.outline)
            ) {
                Text(strings.stale_visit_cancel_action, fontWeight = FontWeight.Bold, color = colors.text)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
