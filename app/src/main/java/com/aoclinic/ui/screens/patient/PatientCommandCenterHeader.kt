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
import com.aoclinic.domain.model.v2.PatientGender
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.theme.v2.*

@Composable
fun PatientCommandCenterHeader(
    patient: PatientEntity,
    onOpenChart: () -> Unit,
    onScheduleVisit: () -> Unit,
    onAddPayment: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current

    AoCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PatientAvatar(
                    gender = if (patient.gender.equals("FEMALE", true)) PatientGender.FEMALE else PatientGender.MALE,
                    ageYears = patient.age,
                    size = 48.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = patient.name,
                        style = AoSectionStyle,
                        fontWeight = FontWeight.Bold,
                        color = colors.text
                    )
                    Text(
                        text = "${patient.age}y · ${patient.gender}",
                        style = AoCaptionStyle,
                        color = colors.textMuted
                    )
                }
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
                        text = "Call",
                        onClick = {
                            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${patient.phone}"))
                            context.startActivity(intent)
                        },
                        style = AoButtonStyle.Secondary,
                        modifier = Modifier.height(36.dp)
                    )
                    AoButton(
                        text = "WhatsApp",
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
                AoButton(
                    text = "New Visit",
                    onClick = onOpenChart,
                    style = AoButtonStyle.Primary,
                    modifier = Modifier.height(36.dp)
                )
                AoButton(
                    text = "Schedule Appointment",
                    onClick = onScheduleVisit,
                    style = AoButtonStyle.Secondary,
                    modifier = Modifier.height(36.dp)
                )
                AoButton(
                    text = "Payment",
                    onClick = onAddPayment,
                    style = AoButtonStyle.Secondary,
                    modifier = Modifier.height(36.dp)
                )
                AoButton(
                    text = "Chart",
                    onClick = onOpenChart,
                    style = AoButtonStyle.Secondary,
                    modifier = Modifier.height(36.dp)
                )
            }
        }
    }
}
