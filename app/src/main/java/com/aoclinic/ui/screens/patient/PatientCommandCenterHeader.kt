package com.aoclinic.ui.screens.patient

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.theme.AppStrings
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.*

internal fun genderDisplayLabel(value: String?, strings: AppStrings): String? = when (value?.trim()?.lowercase()) {
    "male", "m", "ذكر" -> strings.patientGroup.male
    "female", "f", "أنثى", "انثى", "انثي", "أنثي" -> strings.patientGroup.female
    else -> null
}

@Composable
fun PatientCommandCenterHeader(
    patient: PatientEntity,
    isOwner: Boolean,
    onOpenChart: () -> Unit,
    onScheduleVisit: () -> Unit,
    onAddPayment: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenMedicalHistory: () -> Unit = {}
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val L = LocalStrings.current

    AoCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = patient.name,
                    style = AoSectionStyle,
                    fontWeight = FontWeight.Bold,
                    color = colors.text
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = listOfNotNull("${patient.age}y", genderDisplayLabel(patient.gender, L)).joinToString(" · "),
                    style = AoCaptionStyle,
                    color = colors.textMuted
                )
            }

            HorizontalDivider(color = colors.outline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AoButton(
                        text = L.call,
                        onClick = {
                            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${patient.phone}"))
                            context.startActivity(intent)
                        },
                        style = AoButtonStyle.Secondary,
                        modifier = Modifier.height(36.dp)
                    )
                    AoButton(
                        text = L.whatsapp,
                        onClick = {
                            val cleanPhone = patient.phone.replace("+", "").replace(" ", "")
                            val formattedPhone = if (cleanPhone.startsWith("0")) "2" + cleanPhone else if (cleanPhone.startsWith("20")) cleanPhone else "20$cleanPhone"
                            val whatsappUrl = "https://wa.me/$formattedPhone"
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(whatsappUrl))
                            context.startActivity(intent)
                        },
                        style = AoButtonStyle.Secondary,
                        modifier = Modifier.height(36.dp)
                    )
                }
                Text(
                    text = patient.phone,
                    style = AoCaptionStyle,
                    color = colors.text,
                    fontWeight = FontWeight.SemiBold
                )
            }

            HorizontalDivider(color = colors.outline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isOwner) {
                    AoButton(
                        text = L.new_visit,
                        onClick = onOpenChart,
                        style = AoButtonStyle.Primary,
                        modifier = Modifier.height(36.dp)
                    )
                }
                AoButton(
                    text = L.schedule_appointment,
                    onClick = onScheduleVisit,
                    style = AoButtonStyle.Secondary,
                    modifier = Modifier.height(36.dp)
                )
                AoButton(
                    text = L.payment,
                    onClick = onAddPayment,
                    style = AoButtonStyle.Secondary,
                    modifier = Modifier.height(36.dp)
                )
                AoButton(
                    text = L.patientGroup.account,
                    onClick = onOpenFinance,
                    style = AoButtonStyle.Secondary,
                    modifier = Modifier.height(36.dp)
                )
                if (isOwner) {
                    AoButton(
                        text = L.chart,
                        onClick = onOpenChart,
                        style = AoButtonStyle.Secondary,
                        modifier = Modifier.height(36.dp)
                    )
                }
                AoButton(
                    text = LocalStrings.current.patientGroup.medical_history_row,
                    onClick = onOpenMedicalHistory,
                    style = AoButtonStyle.Secondary,
                    modifier = Modifier.height(36.dp)
                )
            }
        }
    }
}
