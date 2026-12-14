package com.aoclinic.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppointmentHubScreen(
    onBack: () -> Unit,
    onOpenPatientProfile: (String, String?) -> Unit,
    onOpenChart: (String, String?) -> Unit,
    vm: AssistantAppointmentsVm = hiltViewModel()
) {
    val userProfile by vm.userProfile.collectAsState()
    val isAssistant = userProfile?.role == UserRole.ASSISTANT || userProfile?.role == UserRole.RECEPTION

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Today, 1: Upcoming, 2: Calendar, 3: History
    val tabs = listOf(
        if (isAssistant) "اليوم" else "Today",
        if (isAssistant) "القادمة" else "Upcoming",
        if (isAssistant) "التقويم" else "Calendar",
        if (isAssistant) "الأرشيف" else "History"
    )

    val todayApps by vm.todayAppointments.collectAsState()
    val upcomingApps by vm.upcomingAppointments.collectAsState()
    val actionErrorMessage by vm.errorMessage.collectAsState()

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth().background(LocalAppColors.current.background)) {
                DetailTopBar(
                    title = if (isAssistant) "إدارة المواعيد" else "Appointment Hub",
                    onBack = onBack
                )
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = LocalAppColors.current.surface,
                    edgePadding = 16.dp,
                    indicator = { tabPositions ->
                        if (tabPositions.indices.contains(selectedTab)) {
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                color = LocalAppColors.current.primary
                            )
                        }
                    }
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title, fontWeight = FontWeight.Bold, color = if (selectedTab == index) LocalAppColors.current.primary else LocalAppColors.current.textMuted) }
                        )
                    }
                }
            }
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (selectedTab) {
                0 -> TodayModeContent(todayApps, vm, onOpenPatientProfile, onOpenChart, isAssistant)
                1 -> UpcomingModeContent(upcomingApps, vm, onOpenPatientProfile)
                2 -> CalendarModeContent(upcomingApps, vm, onOpenPatientProfile)
                3 -> HistoryModeContent(vm, onOpenPatientProfile)
            }

            actionErrorMessage?.let { msg ->
                AlertDialog(
                    onDismissRequest = { vm.clearErrorMessage() },
                    title = { Text("تنبيه", color = LocalAppColors.current.text, fontWeight = FontWeight.Bold) },
                    text = { Text(msg, color = LocalAppColors.current.text) },
                    confirmButton = {
                        TextButton(onClick = { vm.clearErrorMessage() }) {
                            Text("موافق", color = LocalAppColors.current.primary)
                        }
                    },
                    containerColor = LocalAppColors.current.surface
                )
            }
        }
    }
}

@Composable
fun TodayModeContent(
    todayApps: List<AppointmentWithPatient>,
    vm: AssistantAppointmentsVm,
    onOpenPatientProfile: (String, String?) -> Unit,
    onOpenChart: (String, String?) -> Unit,
    isAssistant: Boolean
) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (todayApps.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(emoji = "📅", title = "لا توجد مواعيد اليوم")
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(todayApps, key = { it.appointment.id }) { item ->
                    HubAppointmentCard(
                        item = item,
                        vm = vm,
                        isAssistant = isAssistant,
                        onOpenChart = onOpenChart,
                        onClick = { onOpenPatientProfile(item.appointment.patientId, item.appointment.id) }
                    )
                }
            }
        }
    }
}

@Composable
fun UpcomingModeContent(
    upcomingApps: List<AppointmentEntity>,
    vm: AssistantAppointmentsVm,
    onOpenPatientProfile: (String, String?) -> Unit
) {
    val futureList = remember(upcomingApps) {
        val now = System.currentTimeMillis()
        upcomingApps.filter { it.date > now && it.contactStatus != "CANCELLED" && it.contactStatus != "NO_SHOW" }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (futureList.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(emoji = "📅", title = "لا توجد مواعيد قادمة")
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(futureList, key = { it.id }) { appt ->
                    FutureAppointmentCard(appt = appt, vm = vm, onClick = { onOpenPatientProfile(appt.patientId, appt.id) })
                }
            }
        }
    }
}

@Composable
fun CalendarModeContent(
    appointments: List<AppointmentEntity>,
    vm: AssistantAppointmentsVm,
    onOpenPatientProfile: (String, String?) -> Unit
) {
    val grouped = remember(appointments) {
        appointments.filter { it.contactStatus != "CANCELLED" && it.contactStatus != "NO_SHOW" }
            .groupBy { 
                val cal = Calendar.getInstance().apply { timeInMillis = it.date }
                cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis
            }.toSortedMap()
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (grouped.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(emoji = "🗓️", title = "التقويم فارغ")
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                grouped.forEach { (dayMillis, list) ->
                    item {
                        Text(
                            text = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.ENGLISH).format(Date(dayMillis)).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = LocalAppColors.current.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(list, key = { it.id }) { appt ->
                        FutureAppointmentCard(appt = appt, vm = vm, onClick = { onOpenPatientProfile(appt.patientId, appt.id) })
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryModeContent(
    vm: AssistantAppointmentsVm,
    onOpenPatientProfile: (String, String?) -> Unit
) {
    val allApps by vm.allAppointmentsFlow().collectAsState(initial = emptyList())
    val historyList = remember(allApps) {
        allApps.filter { it.contactStatus == "COMPLETED" || it.contactStatus == "CANCELLED" || it.contactStatus == "NO_SHOW" || it.isCompleted }
            .sortedByDescending { it.date }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (historyList.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(emoji = "📜", title = "لا توجد سجلات تاريخية للمواعيد")
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(historyList, key = { it.id }) { appt ->
                    HistoryAppointmentCard(appt = appt, onClick = { onOpenPatientProfile(appt.patientId, appt.id) })
                }
            }
        }
    }
}

@Composable
fun HubAppointmentCard(
    item: AppointmentWithPatient,
    vm: AssistantAppointmentsVm,
    isAssistant: Boolean,
    onOpenChart: (String, String?) -> Unit,
    onClick: () -> Unit
) {
    val appt = item.appointment
    val timeStr = SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(appt.date))

    AOClinicCard(onClick = onClick) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = LocalAppColors.current.surfaceAlt,
                    modifier = Modifier.padding(end = 12.dp)
                ) {
                    Text(
                        text = timeStr,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MonoStyle.copy(fontSize = 11.sp, color = LocalAppColors.current.text)
                    )
                }

                Column(Modifier.weight(1f)) {
                    Text(text = appt.patientName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                    if (appt.nextStep.isNotBlank()) {
                        Text(text = appt.nextStep, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                    }
                }

                StatusBadge(
                    style = when (appt.contactStatus) {
                        "SEATED" -> BadgeStyle.INSIDE
                        "ARRIVED" -> BadgeStyle.PRESENT
                        "COMPLETED" -> BadgeStyle.DONE
                        "CANCELLED" -> BadgeStyle.CANCELLED
                        "NO_SHOW" -> BadgeStyle.WARNING
                        else -> BadgeStyle.UPCOMING
                    },
                    label = if (appt.contactStatus == "SEATED") "IN CHAIR" else null
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (appt.contactStatus == "SEATED") {
                    OutlinedButton(
                        onClick = { onOpenChart(appt.patientId, appt.id) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        Text("Open Visit", fontSize = 11.sp, color = LocalAppColors.current.primary)
                    }
                } else if (appt.contactStatus == "ARRIVED") {
                    OutlinedButton(
                        onClick = { vm.markSeated(appt.id) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        Text("Seated", fontSize = 11.sp, color = LocalAppColors.current.primary)
                    }
                } else if (appt.contactStatus != "COMPLETED") {
                    OutlinedButton(
                        onClick = { vm.markAppointmentStatus(appt.id, "ARRIVED") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        Text("Arrived", fontSize = 11.sp, color = LocalAppColors.current.success)
                    }
                }

                OutlinedButton(
                    onClick = { vm.markAppointmentStatus(appt.id, "CANCELLED") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    Text("Cancel", fontSize = 11.sp, color = LocalAppColors.current.danger)
                }

                OutlinedButton(
                    onClick = { vm.markAppointmentStatus(appt.id, "NO_SHOW") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    Text("No Show", fontSize = 11.sp, color = LocalAppColors.current.warning)
                }

                if (!isAssistant) {
                    OutlinedButton(
                        onClick = { vm.markAppointmentStatus(appt.id, "COMPLETED") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        Text("Done", fontSize = 11.sp, color = LocalAppColors.current.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun FutureAppointmentCard(
    appt: AppointmentEntity,
    vm: AssistantAppointmentsVm,
    onClick: () -> Unit
) {
    val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(appt.date))

    AOClinicCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(text = appt.patientName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                Text(text = dateStr, style = MonoStyle.copy(fontSize = 11.sp, color = LocalAppColors.current.primary))
                if (appt.nextStep.isNotBlank()) {
                    Text(text = appt.nextStep, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                }
            }

            IconButton(onClick = { vm.markAppointmentStatus(appt.id, "CANCELLED") }) {
                Icon(Icons.Rounded.Cancel, "Cancel", tint = LocalAppColors.current.danger, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { vm.deleteAppointment(appt.id) }) {
                Icon(Icons.Rounded.DeleteOutline, "Delete", tint = LocalAppColors.current.textMuted, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun HistoryAppointmentCard(
    appt: AppointmentEntity,
    onClick: () -> Unit
) {
    val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(appt.date))
    AOClinicCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(text = appt.patientName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                Text(text = dateStr, style = MonoStyle.copy(fontSize = 11.sp, color = LocalAppColors.current.textMuted))
            }
            StatusBadge(
                style = when (appt.contactStatus) {
                    "COMPLETED" -> BadgeStyle.DONE
                    "CANCELLED" -> BadgeStyle.CANCELLED
                    "NO_SHOW" -> BadgeStyle.WARNING
                    else -> BadgeStyle.UPCOMING
                }
            )
        }
    }
}
