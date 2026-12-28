package com.aoclinic.ui.screens.appointments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.ui.theme.AppointmentStrings
import com.aoclinic.ui.theme.v2.LocalAppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClosePreviousVisitBottomSheet(
    olderPatientName: String,
    visitDateStr: String?,
    isOlderDay: Boolean,
    appointmentStrings: AppointmentStrings,
    onCloseIt: () -> Unit,
    onLeaveOpen: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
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
                text = if (olderPatientName == "unknown_patient") appointmentStrings.unknown_patient else olderPatientName,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = colors.text
            )
            Text(
                text = appointmentStrings.close_previous_visit_title,
                fontSize = 14.sp,
                color = colors.text
            )
            val subtitleText = if (isOlderDay && !visitDateStr.isNullOrBlank()) {
                "$visitDateStr · ${appointmentStrings.close_previous_visit_subtitle}"
            } else {
                appointmentStrings.close_previous_visit_subtitle
            }
            Text(
                text = subtitleText,
                fontSize = 13.sp,
                color = colors.textMuted
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onCloseIt,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(appointmentStrings.action_close_it, fontWeight = FontWeight.Bold, color = colors.onPrimary)
            }
            OutlinedButton(
                onClick = onLeaveOpen,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.outline)
            ) {
                Text(appointmentStrings.action_leave_open, fontWeight = FontWeight.Bold, color = colors.text)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
