package com.aoclinic.ui.screens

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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.theme.v2.LocalAppColors
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.PatientFinance
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.system.SyncStatus
import com.aoclinic.ui.components.*
import com.aoclinic.ui.nav.Routes
import com.aoclinic.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DashboardScreen(
    onOpenPatientProfile: (String) -> Unit,
    onOpenTodaySchedule: () -> Unit,
    onNavigate: (String) -> Unit, // Add this parameter
    drawerState: DrawerState? = null,
    viewModel: DashboardVm = hiltViewModel(),
    assistantVm: AssistantAppointmentsVm = hiltViewModel()
) {
    val L = LocalStrings.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val actionErrorMessage by assistantVm.errorMessage.collectAsState()

    var showQuickPayByPatient by remember { mutableStateOf<Triple<String, Double, String>?>(null) }

    if (uiState.isLoading) {
        LoadingScreen()
        return
    }

    if (uiState.errorMessage != null) {
        ErrorState(message = uiState.errorMessage!!, onRetry = { viewModel.clearError() })
        return
    }

    val userProfileState by viewModel.userProfile.collectAsState()
    val lastBackupTime by viewModel.lastBackupTime.collectAsState()
    val hasBackupPassword = viewModel.hasBackupPassword()
    val backupTreeUri = viewModel.getBackupTreeUri()

    GlassBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                val dateStr = remember { SimpleDateFormat("EEEE, dd MMMM", Locale.ENGLISH).format(Date()) }
                MainTopBar(
                    date = dateStr,
                    title = "${L.today} 👋",
                    isSynced = syncStatus == SyncStatus.SYNCED,
                    onMenuClick = { scope.launch { drawerState?.open() } }
                )
            }

            // BACKUP WARNING BANNER (For OWNER)
            val isOwner = userProfileState?.role == com.aoclinic.system.UserRole.OWNER
            val isBackupSetupComplete = hasBackupPassword && backupTreeUri != null
            val nowMs = System.currentTimeMillis()
            val threeDaysMs = 3L * 24 * 60 * 60 * 1000L
            val isBackupStale = lastBackupTime == 0L || (nowMs - lastBackupTime > threeDaysMs)

            if (isOwner && isBackupSetupComplete && isBackupStale) {
                item {
                    val daysAgo = if (lastBackupTime == 0L) -1 else ((nowMs - lastBackupTime) / (24 * 60 * 60 * 1000L)).toInt()
                    val warningText = if (daysAgo < 0) {
                        if (L.save == "حفظ") "تنبيه: لم يتم عمل أي نسخة احتياطية بعد!"
                        else "Warning: No backup has been created yet!"
                    } else {
                        if (L.save == "حفظ") "تنبيه: آخر نسخة احتياطية كانت منذ $daysAgo يوم"
                        else "Warning: Last backup was $daysAgo days ago"
                    }

                    Surface(
                        color = LocalAppColors.current.warning.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.warning),
                        modifier = Modifier.fillMaxWidth().clickable { onNavigate(Routes.SETTINGS_BACKUP) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = LocalAppColors.current.warning, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = warningText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = LocalAppColors.current.warning
                                )
                            }
                            Text(
                                text = if (L.save == "حفظ") "نسخ الآن ➔" else "Backup Now ➔",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.warning
                            )
                        }
                    }
                }
            }

            // 2. METRICS STRIP
            item {
                MetricsStrip(
                    todayPatients = uiState.todayAppts.size,
                    remainingVisits = uiState.activeVisits.count { !it.isClosed },
                    todayRevenue = uiState.financialSummary.totalIncome.toInt(),
                    pendingLabs = uiState.labOrders.count { it.status == "SENT" }
                )
            }

            // 3. TODAY SCHEDULE
            item {
                TodayScheduleCard(
                    appointments = uiState.todayAppts,
                    onViewAll = onOpenTodaySchedule,
                    onPatientClick = onOpenPatientProfile,
                    onMarkArrived = { assistantVm.markArrived(it) },
                    onMarkCompleted = { assistantVm.markAppointmentStatus(it, "COMPLETED") }
                )
            }

            // 4. REVENUE PANEL
            item {
                RevenuePanel(
                    totalToday = uiState.financialSummary.totalIncome,
                    dailyData = uiState.financialSummary.dailyData,
                    changePct = uiState.revenueChangePct,
                    onMoreClick = { onNavigate(Routes.STATISTICS) }
                )
            }

            // 5. NEEDS FOLLOW-UP
            if (uiState.debtorsList.isNotEmpty()) {
                item {
                    Text(
                        text = "⚠️ ${L.needs_followup}".uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.danger,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp)
                    )
                }
                items(uiState.debtorsList.take(3)) { debtor ->
                    FollowUpRow(
                        patientName = debtor.patientName,
                        debtAmount = debtor.debt,
                        onPayClick = { showQuickPayByPatient = Triple(debtor.patientName, debtor.debt, debtor.patientId) }
                    )
                }
            }

            // 6. SEARCH BAR (Sticky-ish in LazyColumn)
            stickyHeader {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(LocalAppColors.current.background.copy(alpha = 0.95f))
                        .padding(vertical = 8.dp)
                ) {
                    SmartTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.onSearchQueryChange(it) },
                        label = L.search_patient,
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = LocalAppColors.current.primary) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (searchQuery.isNotEmpty()) {
                items(uiState.searchResults) { patient ->
                    PatientSearchResultRow(patient, onClick = { onOpenPatientProfile(patient.id) })
                }
            }
        }
    }

    showQuickPayByPatient?.let { (name, debt, patientId) ->
        QuickPaymentSheet(
            patientName = name,
            debtRemaining = debt,
            onConfirm = { amount, source ->
                viewModel.recordQuickPayment(patientId, amount, 0.0, source)
                showQuickPayByPatient = null
            },
            onDismiss = { showQuickPayByPatient = null }
        )
    }
}

@Composable
fun MetricsStrip(
    todayPatients: Int,
    remainingVisits: Int,
    todayRevenue: Int,
    pendingLabs: Int
) {
    val L = LocalStrings.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = LocalAppColors.current.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.outline)
    ) {
        Box {
            // Subtle gradient overlay
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(LocalAppColors.current.primary.copy(alpha = 0.04f), Color.Transparent),
                            radius = 100f
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetricItem(value = todayPatients.toString(), label = L.today_patients, color = LocalAppColors.current.primary, modifier = Modifier.weight(1f))
                MetricDivider()
                MetricItem(value = remainingVisits.toString(), label = L.remaining, color = LocalAppColors.current.success, modifier = Modifier.weight(1f))
                MetricDivider()
                MetricItem(value = todayRevenue.toString(), label = L.today_revenue, color = LocalAppColors.current.success, modifier = Modifier.weight(1f))
                MetricDivider()
                MetricItem(value = pendingLabs.toString(), label = L.pending, color = LocalAppColors.current.warning, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun MetricItem(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = value,
            style = MonoStyle.copy(
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                color = LocalAppColors.current.text
            )
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            ),
            color = color.copy(alpha = 0.8f)
        )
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
fun TodayScheduleCard(
    appointments: List<AppointmentEntity>,
    onViewAll: () -> Unit,
    onPatientClick: (String) -> Unit,
    onMarkArrived: (String) -> Unit,
    onMarkCompleted: (String) -> Unit
) {
    val L = LocalStrings.current
    AOClinicCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = L.today_schedule,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = LocalAppColors.current.text
            )
            TextButton(onClick = onViewAll) {
                Text(text = L.see_all, color = LocalAppColors.current.primary, style = MaterialTheme.typography.labelSmall)
            }
        }

        if (appointments.isEmpty()) {
            EmptyState(emoji = "📅", title = L.no_apps_today)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                appointments.take(4).forEach { appt ->
                    AppointmentRowNew(
                        appt = appt,
                        onClick = onPatientClick,
                        onMarkArrived = onMarkArrived,
                        onMarkCompleted = onMarkCompleted
                    )
                }
            }
        }
    }
}

@Composable
fun AppointmentRowNew(
    appt: AppointmentEntity,
    onClick: (String) -> Unit,
    onMarkArrived: (String) -> Unit,
    onMarkCompleted: (String) -> Unit
) {
    val timeStr = remember(appt.date) { SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(appt.date)) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick(appt.patientId) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Avatar initials
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Cyan.copy(0.1f), Purple.copy(0.1f)))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = appt.patientName.take(2).uppercase(),
                color = LocalAppColors.current.primary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(text = appt.patientName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.ExtraBold, color = LocalAppColors.current.text)
            Text(
                text = "$timeStr • ${appt.nextStep}",
                style = MaterialTheme.typography.labelSmall,
                color = LocalAppColors.current.textMuted
            )
        }

        StatusBadge(
            style = when (appt.contactStatus) {
                "ARRIVED" -> BadgeStyle.PRESENT
                "COMPLETED" -> BadgeStyle.DONE
                "CANCELLED" -> BadgeStyle.CANCELLED
                "NO_SHOW" -> BadgeStyle.WARNING
                else -> BadgeStyle.UPCOMING
            }
        )

        if (appt.contactStatus != "COMPLETED" && appt.contactStatus != "CANCELLED" && appt.contactStatus != "NO_SHOW") {
            Spacer(Modifier.width(8.dp))
            if (appt.contactStatus != "ARRIVED") {
                IconButton(
                    onClick = { onMarkArrived(appt.id) },
                    modifier = Modifier.size(32.dp).background(SuccessEmerald.copy(0.15f), CircleShape)
                ) {
                    Icon(Icons.Rounded.HowToReg, null, tint = SuccessEmerald, modifier = Modifier.size(16.dp))
                }
            } else {
                IconButton(
                    onClick = { onMarkCompleted(appt.id) },
                    modifier = Modifier.size(32.dp).background(LocalAppColors.current.primary.copy(alpha = 0.15f), CircleShape)
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
fun RevenuePanel(totalToday: Double, dailyData: List<Double>, changePct: Int, onMoreClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = LocalAppColors.current.surface
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Text(
                        text = totalToday.toInt().toString(),
                        style = MonoStyle.copy(
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                            brush = Brush.verticalGradient(listOf(LocalAppColors.current.text, LocalAppColors.current.text.copy(0.6f)))
                        )
                    )
                    Text(
                        text = "TODAY'S REVENUE · EGP",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = LocalAppColors.current.textMuted
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val isPositive = changePct >= 0
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background((if (isPositive) LocalAppColors.current.success else LocalAppColors.current.danger).copy(alpha = 0.1f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (isPositive) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                null,
                                tint = if (isPositive) LocalAppColors.current.success else LocalAppColors.current.danger,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                "${Math.abs(changePct)}%",
                                color = if (isPositive) LocalAppColors.current.success else LocalAppColors.current.danger,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    IconButton(onClick = onMoreClick, modifier = Modifier.size(24.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More",
                            tint = LocalAppColors.current.textMuted
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            // 7-bar mini chart
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                val data = dailyData.takeIf { it.size >= 7 } ?: listOf(0.4, 0.6, 0.8, 0.5, 0.9, 0.7, 1.0)
                val maxVal = data.maxOf { it }.coerceAtLeast(1.0)
                
                data.takeLast(7).forEachIndexed { index, value ->
                    val isToday = index == 6
                    val heightFactor = (value / maxVal).toFloat().coerceIn(0.1f, 1f)
                    
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(heightFactor)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(
                                    if (isToday) Brush.verticalGradient(listOf(LocalAppColors.current.primary, LocalAppColors.current.primary.copy(alpha = 0.6f)))
                                    else Brush.verticalGradient(listOf(LocalAppColors.current.surface, LocalAppColors.current.surfaceAlt))
                                )
                                .then(
                                    if (isToday) Modifier.shadow(8.dp, RoundedCornerShape(4.dp), ambientColor = LocalAppColors.current.primary, spotColor = LocalAppColors.current.primary)
                                    else Modifier
                                )
                        )
                        Spacer(Modifier.height(4.dp))
                        val dayLabel = remember(index) {
                            val cal = java.util.Calendar.getInstance()
                            cal.add(java.util.Calendar.DAY_OF_YEAR, index - 6)
                            cal.get(java.util.Calendar.DAY_OF_MONTH).toString()
                        }
                        Text(
                            text = dayLabel,
                            style = MonoStyle.copy(fontSize = 7.sp),
                            color = if (isToday) LocalAppColors.current.primary else LocalAppColors.current.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FollowUpRow(patientName: String, debtAmount: Double, onPayClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = LocalAppColors.current.danger.copy(alpha = 0.05f),
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.danger.copy(alpha = 0.1f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(LocalAppColors.current.danger.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Text(patientName.take(1).uppercase(), color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(patientName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.danger)
                Text("${debtAmount.toInt()} EGP", style = MonoStyle.copy(fontSize = 12.sp), color = LocalAppColors.current.danger.copy(alpha = 0.8f))
            }
            
            // Pay-pill button
            Surface(
                onClick = onPayClick,
                shape = CircleShape,
                color = LocalAppColors.current.danger,
                modifier = Modifier.height(32.dp)
            ) {
                Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text("PAY", color = LocalAppColors.current.background, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                }
            }
        }
    }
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
