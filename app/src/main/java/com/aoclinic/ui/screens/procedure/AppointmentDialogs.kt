package com.aoclinic.ui.screens.procedure

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun NextAppointmentPromptDialog(
    isSaveSuccess: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalStrings.current.appointmentGroup
    AlertDialog(
        onDismissRequest = { 
            onDismiss()
            if (isSaveSuccess) onBack() 
        },
        containerColor = LocalAppColors.current.surface,
        title = { AOClinicText(strings.next_appointment_reminder_title, isTitle = true) },
        text = { AOClinicText(strings.schedule_next_prompt_message) },
        confirmButton = {
            AOClinicButton(
                onClick = onConfirm,
                text = strings.schedule_next_confirm_btn
            )
        },
        dismissButton = {
            TextButton(onClick = { 
                onDismiss()
                onBack() 
            }) {
                Text(strings.not_now, color = LocalAppColors.current.textMuted)
            }
        }
    )
}

@Composable
fun ScheduleNextAppointmentDialog(
    nextAppointmentTime: Long,
    onTimeChange: (Long) -> Unit,
    nextAppointmentNote: String,
    onNoteChange: (String) -> Unit,
    busySlots: List<AppointmentEntity>,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onConfirm: () -> Unit
) {
    val localContext = LocalContext.current
    val strings = LocalStrings.current
    val appointmentStrings = strings.appointmentGroup
    val generalStrings = strings.general
    
    Dialog(onDismissRequest = { 
        onDismiss()
        onBack()
    }) {
        AOClinicCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    appointmentStrings.schedule_next_session_title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )

                AOClinicRow(onClick = {
                    val cal = Calendar.getInstance().apply { timeInMillis = nextAppointmentTime }
                    android.app.DatePickerDialog(localContext, { _, y, m, d ->
                        cal.set(y, m, d)
                        android.app.TimePickerDialog(localContext, { _, hh, mm ->
                            cal.set(Calendar.HOUR_OF_DAY, hh)
                            cal.set(Calendar.MINUTE, mm)
                            onTimeChange(cal.timeInMillis)
                        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false).show()
                    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                }) {
                    Icon(Icons.Rounded.CalendarToday, null, tint = LocalAppColors.current.warning)
                    Spacer(Modifier.width(12.dp))
                    val sdf = SimpleDateFormat("EEEE, dd MMMM - hh:mm a", Locale("ar"))
                    Text(sdf.format(Date(nextAppointmentTime)), color = LocalAppColors.current.text)
                }

                if (busySlots.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().background(LocalAppColors.current.surfaceAlt, RoundedCornerShape(8.dp)).padding(8.dp)
                    ) {
                        Text(appointmentStrings.busy_slots_today, style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.warning)
                        busySlots.sortedBy { it.date }.forEach { slot ->
                            Text("• ${SimpleDateFormat("hh:mm a", Locale("ar")).format(Date(slot.date))} (${slot.patientName})", 
                                style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                        }
                    }
                }

                AOClinicTextField(
                    value = nextAppointmentNote,
                    onValueChange = onNoteChange,
                    label = appointmentStrings.next_appointment_notes_label
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(
                        onClick = { 
                            onDismiss()
                            onBack()
                        },
                        text = generalStrings.cancel,
                        variant = ButtonVariant.GHOST,
                        modifier = Modifier.weight(1f)
                    )
                    AOClinicButton(
                        onClick = onConfirm,
                        text = appointmentStrings.confirm_appointment_btn,
                        variant = ButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
