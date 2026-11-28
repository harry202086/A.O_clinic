package com.aoclinic.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.net.Uri
import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(onBack: () -> Unit, vm: AssistantAppointmentsVm = hiltViewModel()) {
    val L = LocalStrings.current
    val appointments by vm.upcomingAppointments.collectAsState()
    val userProfile by vm.userProfile.collectAsState()
    val isAssistant = userProfile?.role == UserRole.ASSISTANT || userProfile?.role == UserRole.RECEPTION
    
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val dayFormat = remember { SimpleDateFormat("EEEE", Locale.ENGLISH) }
    val fullDateFormat = remember { SimpleDateFormat("dd MMMM yyyy", Locale.ENGLISH) }
    val timeFormat = remember { SimpleDateFormat("h:mm", Locale.ENGLISH) }
    val periodFormat = remember { SimpleDateFormat("a", Locale.ENGLISH) }

    var editingAppointment by remember { mutableStateOf<AppointmentEntity?>(null) }

    val groupedAppointments = remember(appointments) {
        appointments.groupBy { 
            val cal = Calendar.getInstance().apply { timeInMillis = it.date }
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }.toSortedMap()
    }

    val todayMillis = remember {
        Calendar.getInstance().apply { 
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    Box(Modifier.fillMaxSize()) {
        GlassBackground {
            Scaffold(
                containerColor = Color.Transparent,
                topBar = { TopBar(title = L.calendar, subtitle = "Plan Your Workflow", onBack = onBack) }
            ) { pad ->
                if (appointments.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.EventBusy, null, modifier = Modifier.size(80.dp), tint = Color.White.copy(0.05f))
                            Spacer(Modifier.height(16.dp))
                            AOClinicText(L.no_apps_today, color = Color.Gray, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(pad),
                        contentPadding = PaddingValues(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        groupedAppointments.forEach { (dayMillis, dayList) ->
                            val isToday = dayMillis == todayMillis

                            item {
                                Row(
                                    verticalAlignment = Alignment.Bottom,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                                ) {
                                    AOClinicText(
                                        if (isToday) "TODAY" else dayFormat.format(Date(dayMillis)).uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Black,
                                        color = if (isToday) PrimaryBlue else Color.White.copy(0.9f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    AOClinicText(
                                        fullDateFormat.format(Date(dayMillis)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.Gray
                                    )
                                }
                            }

                            items(dayList, key = { it.id }) { appt ->
                                EnhancedAppointmentCard(
                                    appt = appt,
                                    timeStr = timeFormat.format(Date(appt.date)),
                                    periodStr = periodFormat.format(Date(appt.date)),
                                    isToday = isToday,
                                    showActions = !isAssistant,
                                    onDelete = { scope.launch { vm.deleteAppointment(appt.id) } },
                                    onEdit = { editingAppointment = appt },
                                    onRemind = { vm.sendReminder(appt) }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(100.dp)) }
                    }
                }
            }
        }

        editingAppointment?.let { appt ->
            EditAppointmentDialog(
                vm = vm,
                appointment = appt,
                onDismiss = { editingAppointment = null },
                onConfirm = { updatedAppt ->
                    scope.launch {
                        vm.upsertAppointment(updatedAppt)
                        editingAppointment = null
                    }
                }
            )
        }
    }
}

@Composable
fun EnhancedAppointmentCard(
    appt: AppointmentEntity, 
    timeStr: String, 
    periodStr: String,
    isToday: Boolean,
    showActions: Boolean = true, 
    onDelete: () -> Unit, 
    onEdit: () -> Unit, 
    onRemind: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(0.04f),
        border = BorderStroke(1.dp, Color.White.copy(0.08f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Time Badge
            Box(
                Modifier
                    .size(64.dp)
                    .background(
                        if (isToday) PrimaryBlue.copy(0.12f) else Color.White.copy(0.05f),
                        RoundedCornerShape(18.dp)
                    )
                    .border(
                        1.dp,
                        if (isToday) PrimaryBlue.copy(0.3f) else Color.White.copy(0.1f),
                        RoundedCornerShape(18.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        timeStr, 
                        fontSize = 17.sp, 
                        fontWeight = FontWeight.Black, 
                        color = if (isToday) Color.White else Color.White.copy(0.9f),
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        periodStr, 
                        fontSize = 9.sp, 
                        fontWeight = FontWeight.Bold, 
                        color = if (isToday) PrimaryBlue else Color.Gray
                    )
                }
            }

            // Info Section
            Column(Modifier.weight(1f)) {
                Text(
                    appt.patientName, 
                    fontSize = 16.sp, 
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                
                if (appt.nextStep.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.Notes, null, tint = Color.Gray, modifier = Modifier.size(10.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            appt.nextStep, 
                            fontSize = 10.sp, 
                            color = Color.Gray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Actions
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // WhatsApp Reminder
                Box(
                    modifier = Modifier.size(48.dp).wrapContentSize(Alignment.Center)
                ) {
                    IconButton(
                        onClick = onRemind, 
                        modifier = Modifier.size(36.dp).background(Color(0xFF25D366).copy(0.1f), CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "WhatsApp Reminder", tint = Color(0xFF25D366), modifier = Modifier.size(18.dp))
                    }
                }
                
                if (showActions) {
                    // Edit
                    Box(
                        modifier = Modifier.size(48.dp).wrapContentSize(Alignment.Center)
                    ) {
                        IconButton(
                            onClick = onEdit, 
                            modifier = Modifier.size(36.dp).background(Color.White.copy(0.05f), CircleShape)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit Appointment", tint = Color.White.copy(0.7f), modifier = Modifier.size(16.dp))
                        }
                    }
                    // Delete
                    Box(
                        modifier = Modifier.size(48.dp).wrapContentSize(Alignment.Center)
                    ) {
                        IconButton(
                            onClick = onDelete, 
                            modifier = Modifier.size(36.dp).background(Red.copy(0.1f), CircleShape)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Appointment", tint = Red.copy(0.7f), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun EditAppointmentDialog(vm: AssistantAppointmentsVm, appointment: AppointmentEntity, onDismiss: () -> Unit, onConfirm: (AppointmentEntity) -> Unit) {
    val L = LocalStrings.current
    val context = LocalContext.current
    var dateMillis by remember { mutableLongStateOf(appointment.date) }
    var nextStep by remember { mutableStateOf(appointment.nextStep) }
    
    val df = remember { SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH) }
    val tf = remember { SimpleDateFormat("hh:mm a", Locale.ENGLISH) }

    Dialog(onDismissRequest = onDismiss) {
        AOClinicCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AOClinicText("Edit Appointment", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)

                    AOClinicRow(
                        onClick = {
                            val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
                            DatePickerDialog(context, { _, y, m, d ->
                                cal.set(y, m, d)
                                TimePickerDialog(context, { _, hh, mm ->
                                    cal.set(Calendar.HOUR_OF_DAY, hh)
                                    cal.set(Calendar.MINUTE, mm)
                                    dateMillis = cal.timeInMillis
                                }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false).show()
                            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                        }
                    ) {
                        Icon(Icons.Rounded.Event, null, tint = PrimaryBlue)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            AOClinicText("Scheduled For", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                            AOClinicText("${df.format(Date(dateMillis))} at ${tf.format(Date(dateMillis))}", fontWeight = FontWeight.Bold)
                        }
                    }

                    // Appointment Checker for Edit Dialog
                    val appointmentsByDay by vm.getAppointmentsForDay(dateMillis).collectAsState(initial = emptyList())
                    val busySlots = appointmentsByDay.filter { it.id != appointment.id }
                    
                    if (busySlots.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().background(Color.White.copy(0.05f), RoundedCornerShape(8.dp)).padding(8.dp)
                        ) {
                            Text("مواعيد أخرى في هذا اليوم:", style = MaterialTheme.typography.labelMedium, color = Color(0xFFF59E0B))
                            busySlots.sortedBy { it.date }.forEach { slot ->
                                Text("• ${SimpleDateFormat("hh:mm a", Locale("ar")).format(Date(slot.date))} (${slot.patientName})", 
                                    style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.7f))
                            }
                        }
                    }
                
                AOClinicTextField(
                    value = nextStep,
                    onValueChange = { nextStep = it },
                    label = "Notes / Next Step"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AOClinicButton(
                        onClick = onDismiss,
                        text = L.cancel,
                        variant = ButtonVariant.GHOST,
                        modifier = Modifier.weight(1f)
                    )
                    AOClinicButton(
                        onClick = { 
                            onConfirm(appointment.copy(date = dateMillis, nextStep = nextStep, updatedAt = System.currentTimeMillis()))
                        },
                        text = L.save,
                        variant = ButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

