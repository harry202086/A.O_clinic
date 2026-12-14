package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.components.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AssistantDashboardScreen(
    onOpenPatientProfile: (String) -> Unit,
    onAddNewPatient: () -> Unit,
    onBookAppointment: () -> Unit,
    onViewDailySummary: () -> Unit,
    onViewAllAppointments: () -> Unit,
    onMenuClick: () -> Unit,
    vm: AssistantAppointmentsVm = hiltViewModel(),
) {
    val L = LocalStrings.current
    val scope = rememberCoroutineScope()
    val userProfile by vm.userProfile.collectAsState()
    val todayAppointments by vm.todayAppointments.collectAsState()
    val todayCollected by vm.todayCollected.collectAsState()
    val searchQuery by vm.searchQuery.collectAsState()
    val searchResults by vm.searchResults.collectAsState()

    var showQuickPayByPatient by remember { mutableStateOf<Triple<String, Double, String>?>(null) }
    var showWalkinDialog by remember { mutableStateOf(false) }

    val attendedCount = todayAppointments.count { it.appointment.isCompleted }
    val upcomingCount = todayAppointments.size - attendedCount

    GlassBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                val firstName = userProfile?.name?.split(' ')?.firstOrNull() ?: ""
                MainTopBar(
                    date = "مرحباً يا $firstName 👋",
                    title = L.reception,
                    isSynced = true,
                    onMenuClick = onMenuClick,
                    actions = {
                        IconButton(
                            onClick = { /* Could open global search for payment */ },
                            colors = IconButtonDefaults.iconButtonColors(containerColor = LocalAppColors.current.success.copy(alpha = 0.1f))
                        ) {
                            Text("💳", fontSize = 18.sp)
                        }
                    }
                )
            }

            // 2. SEARCH BAR
            stickyHeader {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(LocalAppColors.current.background.copy(alpha = 0.95f))
                        .padding(vertical = 8.dp)
                ) {
                    SmartTextField(
                        value = searchQuery,
                        onValueChange = vm::setSearchQuery,
                        label = L.search_patient,
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = LocalAppColors.current.primary) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (searchQuery.isNotEmpty()) {
                items(searchResults) { patient ->
                    PatientSearchResultRow(patient, onClick = { onOpenPatientProfile(patient.id) })
                }
            } else {
                // TODAY'S COLLECTED CARD
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = LocalAppColors.current.surfaceAlt,
                        border = BorderStroke(1.dp, LocalAppColors.current.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Collected today / المحصّل اليوم",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = LocalAppColors.current.textMuted
                            )
                            Text(
                                text = "$todayCollected EGP",
                                style = MonoStyle.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LocalAppColors.current.success
                                )
                            )
                        }
                    }
                }

                // 3. STATS STRIP
                item {
                    AssistantStatsStrip(
                        total = todayAppointments.size,
                        attended = attendedCount,
                        upcoming = upcomingCount
                    )
                }

                // 4. TODAY LIST
                item {
                    TodayAppointmentsCard(
                        appointments = todayAppointments,
                        onPatientClick = onOpenPatientProfile,
                        onPayClick = { name, debt, id -> showQuickPayByPatient = Triple(name, debt, id) }
                    )
                }

                // 5. QUICK ACTIONS grid
                item {
                    QuickActionsSection(
                        onAddPatient = onAddNewPatient,
                        onAddAppt = onBookAppointment,
                        onDaySummary = onViewDailySummary,
                        onAllAppts = onViewAllAppointments,
                        onWalkin = { showWalkinDialog = true }
                    )
                }
            }
        }
    }

    showQuickPayByPatient?.let { (name, debt, patientId) ->
        QuickPaymentSheet(
            patientName = name,
            debtRemaining = debt,
            onConfirm = { amount, source ->
                vm.recordQuickPayment(patientId, amount, 0.0, source)
                showQuickPayByPatient = null
            },
            onDismiss = { showQuickPayByPatient = null }
        )
    }

    if (showWalkinDialog) {
        WalkinArrivalDialog(
            vm = vm,
            onAddNewPatient = {
                showWalkinDialog = false
                onAddNewPatient()
            },
            onDismiss = { showWalkinDialog = false },
            onSuccess = {
                showWalkinDialog = false
            }
        )
    }
}

@Composable
fun AssistantStatsStrip(total: Int, attended: Int, upcoming: Int) {
    val L = LocalStrings.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = LocalAppColors.current.surfaceAlt,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistantStatItem(value = total.toString(), label = L.all_today, color = LocalAppColors.current.primary, modifier = Modifier.weight(1f))
            MetricDivider()
            AssistantStatItem(value = attended.toString(), label = L.attended, color = LocalAppColors.current.success, modifier = Modifier.weight(1f))
            MetricDivider()
            AssistantStatItem(value = upcoming.toString(), label = L.upcoming, color = LocalAppColors.current.warning, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun AssistantStatItem(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MonoStyle.copy(
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = LocalAppColors.current.text
            )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = color
        )
    }
}

@Composable
fun TodayAppointmentsCard(
    appointments: List<AppointmentWithPatient>,
    onPatientClick: (String) -> Unit,
    onPayClick: (String, Double, String) -> Unit
) {
    val L = LocalStrings.current
    AOClinicCard {
        Text(
            text = L.today_schedule,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = LocalAppColors.current.text,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (appointments.isEmpty()) {
            EmptyState(emoji = "📅", title = L.no_apps_today)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                appointments.forEach { item ->
                    AssistantAppointmentRowNew(
                        item = item,
                        onClick = { onPatientClick(item.appointment.patientId) },
                        onPayClick = { onPayClick(item.patient?.name ?: "", item.financeSummary?.remaining ?: 0.0, item.appointment.patientId) }
                    )
                }
            }
        }
    }
}

@Composable
fun AssistantAppointmentRowNew(
    item: AppointmentWithPatient,
    onClick: () -> Unit,
    onPayClick: () -> Unit
) {
    val appt = item.appointment
    val patient = item.patient
    val timeStr = remember(appt.date) { SimpleDateFormat("hh:mm a", Locale("en")).format(Date(appt.date)) }
    val isCompleted = appt.isCompleted

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Avatar
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Cyan.copy(0.1f), Purple.copy(0.1f)))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = (patient?.name ?: "P").take(2).uppercase(),
                color = LocalAppColors.current.primary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(text = patient?.name ?: "مريض غير معروف", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.ExtraBold, color = LocalAppColors.current.text)
            Text(
                text = "$timeStr • ${appt.nextStep}",
                style = MaterialTheme.typography.labelSmall,
                color = LocalAppColors.current.textMuted
            )
        }

        if (isCompleted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "خلص ✓",
                    color = LocalAppColors.current.success,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                // Pay pill button
                Surface(
                    onClick = onPayClick,
                    shape = CircleShape,
                    color = LocalAppColors.current.success.copy(alpha = 0.1f),
                    modifier = Modifier.height(30.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.success.copy(0.2f))
                ) {
                    Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text("دفع", color = LocalAppColors.current.success, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                    }
                }
            }
        } else {
            if (appt.contactStatus == "SEATED") {
                StatusBadge(
                    style = BadgeStyle.INSIDE,
                    label = "IN CHAIR"
                )
            } else {
                // Logic to determine if "Inside"
                val now = System.currentTimeMillis()
                val isInside = now in (appt.date - 15 * 60000)..(appt.date + 30 * 60000)
                StatusBadge(
                    style = if (isInside) BadgeStyle.INSIDE else BadgeStyle.UPCOMING
                )
            }
        }
    }
}

@Composable
fun QuickActionsSection(
    onAddPatient: () -> Unit,
    onAddAppt: () -> Unit,
    onDaySummary: () -> Unit,
    onAllAppts: () -> Unit,
    onWalkin: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AssistantQuickActionCard(Modifier.weight(1f), "مريض جديد", "👤", onAddPatient)
            AssistantQuickActionCard(Modifier.weight(1f), "حجز موعد", "⏰", onAddAppt)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AssistantQuickActionCard(Modifier.weight(1f), "وصول مفاجئ (Walk-in)", "⚡", onWalkin)
            AssistantQuickActionCard(Modifier.weight(1f), "ملخص اليوم", "📊", onDaySummary)
        }
    }
}

@Composable
fun WalkinArrivalDialog(
    vm: AssistantAppointmentsVm,
    onAddNewPatient: () -> Unit,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit
) {
    val searchQuery by vm.searchQuery.collectAsState()
    val searchResults by vm.searchResults.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface,
        title = { Text("تسجيل وصول مفاجئ (Walk-in)", color = LocalAppColors.current.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().height(350.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SmartTextField(
                    value = searchQuery,
                    onValueChange = vm::setSearchQuery,
                    label = "ابحث عن المريض للوصول المفاجئ",
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = LocalAppColors.current.primary) },
                    modifier = Modifier.fillMaxWidth()
                )

                if (searchQuery.isNotEmpty() && searchResults.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("لم يتم العثور على مريض بهذا الاسم", color = LocalAppColors.current.textMuted)
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    onDismiss()
                                    onAddNewPatient()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Cyan)
                            ) {
                                Text("تسجيل مريض جديد", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else if (searchResults.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text("اكتب حرفين على الأقل للبحث عن المريض", color = LocalAppColors.current.textMuted)
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(searchResults) { patient ->
                            Surface(
                                onClick = {
                                    vm.createWalkinAppointment(patient.id, patient.name)
                                    vm.setSearchQuery("")
                                    onSuccess()
                                    onDismiss()
                                },
                                color = LocalAppColors.current.surfaceAlt,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, LocalAppColors.current.outline)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(patient.name, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                                        Text(patient.phone, fontSize = 12.sp, color = LocalAppColors.current.textMuted)
                                    }
                                    Button(
                                        onClick = {
                                            vm.createWalkinAppointment(patient.id, patient.name)
                                            vm.setSearchQuery("")
                                            onSuccess()
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.success.copy(0.2f)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text("وصول ARRIVED", color = LocalAppColors.current.success, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = LocalAppColors.current.textMuted)
            }
        }
    )
}

@Composable
fun AssistantQuickActionCard(modifier: Modifier, title: String, emoji: String, onClick: () -> Unit) {
    Surface(
        modifier = modifier.height(84.dp),
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = LocalAppColors.current.surfaceAlt,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.outline)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally, 
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Text(emoji, fontSize = 24.sp)
            Spacer(Modifier.height(4.dp))
            Text(text = title, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun MetricDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(24.dp)
            .background(LocalAppColors.current.outline)
    )
}

@Composable
fun PatientSearchResultRow(patient: PatientEntity, onClick: () -> Unit) {
    AOClinicRow(onClick = onClick) {
        Column {
            Text(patient.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
            Text(patient.phone, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
        }
    }
}
