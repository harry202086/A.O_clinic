package com.aoclinic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun AllAppointmentsScreen(
    onBack: () -> Unit,
    onOpenPatientProfile: (String) -> Unit,
    vm: AssistantAppointmentsVm = hiltViewModel()
) {
    val L = LocalStrings.current
    
    val groupedAppointments by vm.allAppointmentsGrouped.collectAsState()
    val searchQuery by vm.searchQuery.collectAsState()
    
    // We filter locally or use VM search if available. 
    // The current VM has a searchQuery but it seems used for patient search, 
    // not necessarily for the appointment list itself in allAppointmentsGrouped.
    // However, I'll use it to filter the list if needed, or just display the UI.

    Scaffold(
        containerColor = Ink,
        topBar = {
            DetailTopBar(
                title = L.appointments,
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { /* showAddSheet - logic to be implemented or handled by parent */ },
                        colors = IconButtonDefaults.iconButtonColors(containerColor = Layer2)
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = Cyan)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            // 2. Date selector row
            DateSelectorRow()

            // 3. Search bar
            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                SmartTextField(
                    value = searchQuery,
                    onValueChange = { vm.setSearchQuery(it) },
                    label = L.search_patient,
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Cyan) }
                )
            }

            // 4. APPOINTMENTS LIST
            if (groupedAppointments.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(emoji = "📅", title = L.no_appointments)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    groupedAppointments.forEach { (dateHeader, list) ->
                        item {
                            Text(
                                text = dateHeader.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp, start = 4.dp)
                            )
                        }
                        
                        items(list) { item ->
                            AppointmentCard(
                                appt = item.appointment,
                                patientName = item.patient?.name ?: "Unknown",
                                procedureType = item.appointment.nextStep,
                                onClick = { item.patient?.id?.let { onOpenPatientProfile(it) } }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DateSelectorRow() {
    val L = LocalStrings.current
    val dates = listOf(L.today, L.yesterday, "This Week", "This Month") // Simplified for demo
    var selectedIndex by remember { mutableIntStateOf(0) }

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(dates.size) { index ->
            val isSelected = index == selectedIndex
            Surface(
                onClick = { selectedIndex = index },
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) Cyan else Layer1,
                border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, Edge)
            ) {
                Text(
                    text = dates[index],
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) Color.Black else TextPrimary,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
fun AppointmentCard(
    appt: AppointmentEntity,
    patientName: String,
    procedureType: String,
    onClick: () -> Unit
) {
    val timeStr = remember(appt.date) { SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(appt.date)) }
    val now = System.currentTimeMillis()
    
    val badgeStyle = when {
        appt.isCompleted -> BadgeStyle.DONE
        appt.date < now - 3600000 -> BadgeStyle.PRESENT
        appt.date in (now - 3600000)..(now + 3600000) -> BadgeStyle.INSIDE
        else -> BadgeStyle.UPCOMING
    }

    AOClinicCard(
        onClick = onClick,
        containerColor = Layer1
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Time badge
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Layer2,
                modifier = Modifier.padding(end = 12.dp)
            ) {
                Text(
                    text = timeStr,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MonoStyle.copy(fontSize = 10.sp, color = TextPrimary)
                )
            }

            // Avatar
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(ShapeAvatar)
                    .background(Brush.linearGradient(listOf(Cyan.copy(0.2f), Purple.copy(0.2f)))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = patientName.take(1).uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    text = patientName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                if (procedureType.isNotBlank()) {
                    Text(
                        text = procedureType,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            StatusBadge(style = badgeStyle)
        }
    }
}
