package com.aoclinic.ui.screens.appointments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.domain.CancelReason
import com.aoclinic.ui.theme.AppointmentStrings
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppointmentCancelSheet(
    appointment: AppointmentEntity,
    strings: AppointmentStrings,
    errorMessage: String? = null,
    onClearError: () -> Unit = {},
    onDismiss: () -> Unit,
    onConfirm: (CancelReason, String) -> Unit
) {
    val colors = LocalAppColors.current
    val generalStrings = LocalStrings.current.general

    var selectedReason by remember { mutableStateOf<CancelReason?>(null) }
    var noteText by remember { mutableStateOf("") }

    val timeStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(appointment.date))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = strings.action_cancel_booking,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.text
            )

            if (errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.danger.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        fontSize = 12.sp,
                        color = colors.danger,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            Text(
                text = "${appointment.patientName} · $timeStr",
                fontSize = 12.sp,
                color = colors.textMuted,
                modifier = Modifier.padding(top = 0.dp)
            )

            // Reason Row 1: Patient
            val isPatientSelected = selectedReason == CancelReason.PATIENT
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clickable { selectedReason = CancelReason.PATIENT; onClearError() },
                shape = RoundedCornerShape(12.dp),
                color = if (isPatientSelected) colors.danger.copy(alpha = 0.06f) else colors.surface,
                border = BorderStroke(1.dp, if (isPatientSelected) colors.danger else colors.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = strings.cancel_reason_patient,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.text
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = strings.cancel_reason_consequence,
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                }
            }

            // Reason Row 2: Doctor
            val isDoctorSelected = selectedReason == CancelReason.DOCTOR
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clickable { selectedReason = CancelReason.DOCTOR; onClearError() },
                shape = RoundedCornerShape(12.dp),
                color = if (isDoctorSelected) colors.danger.copy(alpha = 0.06f) else colors.surface,
                border = BorderStroke(1.dp, if (isDoctorSelected) colors.danger else colors.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = strings.cancel_reason_doctor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.text
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = strings.cancel_reason_consequence,
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                }
            }

            // Note field
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it; onClearError() },
                label = { Text(strings.cancel_note_label, fontSize = 13.sp) },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                shape = RoundedCornerShape(10.dp),
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.outline,
                    focusedLabelColor = colors.primary,
                    unfocusedLabelColor = colors.textMuted
                )
            )

            // Confirm Button
            Button(
                onClick = {
                    selectedReason?.let { reason ->
                        onConfirm(reason, noteText)
                    }
                },
                enabled = selectedReason != null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.danger,
                    disabledContainerColor = colors.danger.copy(alpha = 0.3f)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = strings.confirm_cancel_action,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.surface
                )
            }

            // Back Button
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
            ) {
                Text(
                    text = generalStrings.back,
                    fontSize = 13.sp,
                    color = colors.textMuted
                )
            }
        }
    }
}
