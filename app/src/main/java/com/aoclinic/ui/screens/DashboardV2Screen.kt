package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.system.SyncStatus
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.ErrorState
import com.aoclinic.ui.components.LoadingScreen
import com.aoclinic.ui.nav.Routes
import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardV2Screen(
    onOpenPatientProfile: (String) -> Unit,
    onOpenTodaySchedule: () -> Unit,
    onNavigate: (String) -> Unit,
    drawerState: DrawerState? = null,
    viewModel: DashboardVm = hiltViewModel(),
    assistantVm: AssistantAppointmentsVm = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val userProfileState by viewModel.userProfile.collectAsState()
    val lastBackupTime by viewModel.lastBackupTime.collectAsState()
    val hasBackupPassword = viewModel.hasBackupPassword()
    val backupTreeUri = viewModel.getBackupTreeUri()

    val scope = rememberCoroutineScope()
    val isArabic = LocalStrings.current === ArabicStrings
    val strings = LocalStrings.current

    if (uiState.isLoading) {
        LoadingScreen()
        return
    }

    if (uiState.errorMessage != null) {
        ErrorState(message = uiState.errorMessage!!, onRetry = { viewModel.clearError() })
        return
    }

    ScreenTheme {
        val colors = LocalAppColors.current

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = colors.background
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // a) Header Section
                item {
                    HeaderSectionV2(
                        userName = userProfileState?.name ?: strings.dashboard.hello_doc,
                        roleName = userProfileState?.role?.name ?: "",
                        syncStatus = syncStatus,
                        isArabic = isArabic,
                        strings = strings,
                        colors = colors,
                        onMenuClick = { scope.launch { drawerState?.open() } }
                    )
                }

                // b) Backup Warning Banner (for Owner)
                val isOwner = userProfileState?.role == UserRole.OWNER
                val isBackupSetupComplete = hasBackupPassword && backupTreeUri != null
                val nowMs = System.currentTimeMillis()
                val threeDaysMs = 3L * 24 * 60 * 60 * 1000L
                val isBackupStale = lastBackupTime == 0L || (nowMs - lastBackupTime > threeDaysMs)

                if (isOwner && isBackupSetupComplete && isBackupStale) {
                    item {
                        val daysAgo = if (lastBackupTime == 0L) -1 else ((nowMs - lastBackupTime) / (24 * 60 * 60 * 1000L)).toInt()
                        val warningText = if (daysAgo < 0) {
                            if (isArabic) "تنبيه: لم يتم عمل أي نسخة احتياطية بعد!"
                            else "Warning: No backup has been created yet!"
                        } else {
                            if (isArabic) "تنبيه: آخر نسخة احتياطية كانت منذ $daysAgo يوم"
                            else "Warning: Last backup was $daysAgo days ago"
                        }

                        BackupWarningBannerV2(
                            warningText = warningText,
                            isArabic = isArabic,
                            colors = colors,
                            onOpenBackup = { onNavigate(Routes.SETTINGS_BACKUP) }
                        )
                    }
                }

                // c) Big Primary Card: Collected Today & Still Owed
                item {
                    val totalDebt = uiState.debtorsList.sumOf { it.debt }
                    CollectedTodayCardV2(
                        collectedAmount = uiState.financialSummary.totalIncome.toLong(),
                        stillOwedAmount = totalDebt.toLong(),
                        isArabic = isArabic,
                        strings = strings,
                        colors = colors,
                        onClick = { onNavigate(Routes.DAILY_SETTLEMENT) }
                    )
                }

                // d) Three Small Cards: Appointments Today, Remaining, Done
                item {
                    val (total, remaining, done) = homeCounters(uiState.todayAppts)
                    AppointmentCountersRowV2(
                        total = total,
                        remaining = remaining,
                        done = done,
                        isArabic = isArabic,
                        strings = strings,
                        colors = colors
                    )
                }

                // e) Coming Next Section
                item {
                    val nextAppts = comingNext(uiState.todayAppts).take(4)
                    ComingNextSectionV2(
                        appts = nextAppts,
                        isArabic = isArabic,
                        strings = strings,
                        colors = colors,
                        onSeeAll = onOpenTodaySchedule,
                        onOpenPatient = onOpenPatientProfile
                    )
                }

                // f) Needs Follow-Up Section
                item {
                    val topDebtors = uiState.debtorsList.take(3)
                    NeedsFollowUpSectionV2(
                        debtors = topDebtors,
                        isArabic = isArabic,
                        strings = strings,
                        colors = colors,
                        onOpenPatient = onOpenPatientProfile
                    )
                }

                // g) Action Buttons: New Visit (primary) & Book Appointment (outline)
                item {
                    ActionButtonsV2(
                        strings = strings,
                        colors = colors,
                        onNewVisit = { onNavigate(Routes.ADD_PATIENT) },
                        onBookAppointment = { onNavigate(Routes.APPOINTMENT_HUB) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderSectionV2(
    userName: String,
    roleName: String,
    syncStatus: SyncStatus,
    isArabic: Boolean,
    strings: com.aoclinic.ui.theme.AppStrings,
    colors: AppColors,
    onMenuClick: () -> Unit
) {
    val locale = if (isArabic) Locale("ar") else Locale("en")
    val dateFormat = SimpleDateFormat("EEEE, d MMMM", locale)
    val formattedDate = dateFormat.format(Date())

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconButton(onClick = onMenuClick) {
                Icon(Icons.Rounded.Menu, contentDescription = "Menu", tint = colors.text)
            }

            Column {
                Text(
                    text = userName,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.text
                )
                Text(
                    text = formattedDate,
                    fontSize = 12.sp,
                    color = colors.textMuted
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // Online/Offline Chip
            val isOnline = syncStatus == SyncStatus.SYNCED
            val syncText = if (isOnline) strings.homeV2.online else strings.homeV2.offline
            val syncColor = if (isOnline) colors.success else colors.textMuted

            Surface(
                shape = CircleShape,
                color = syncColor.copy(alpha = 0.15f),
                border = BorderStroke(1.dp, syncColor.copy(alpha = 0.3f))
            ) {
                Text(
                    text = syncText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = syncColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            if (roleName.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = colors.chipNeutral,
                    border = BorderStroke(1.dp, colors.outline)
                ) {
                    Text(
                        text = roleName,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textMuted,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BackupWarningBannerV2(
    warningText: String,
    isArabic: Boolean,
    colors: AppColors,
    onOpenBackup: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenBackup() },
        shape = RoundedCornerShape(20.dp),
        color = colors.warning.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Rounded.Warning, contentDescription = "Warning", tint = colors.warning)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = warningText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = colors.text
                )
            }
            Text(
                text = if (isArabic) "نسخ الآن ➔" else "Backup Now ➔",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = colors.warning
            )
        }
    }
}

@Composable
private fun CollectedTodayCardV2(
    collectedAmount: Long,
    stillOwedAmount: Long,
    isArabic: Boolean,
    strings: com.aoclinic.ui.theme.AppStrings,
    colors: AppColors,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        color = colors.primary,
        border = BorderStroke(1.dp, colors.outline)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = strings.homeV2.collected_today,
                fontSize = 14.sp,
                color = colors.onPrimary.copy(alpha = 0.8f)
            )
            Text(
                text = "${formatMoney(collectedAmount, isArabic)} ${strings.homeV2.currency_short}",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${strings.homeV2.still_owed} ${formatMoney(stillOwedAmount, isArabic)} ${strings.homeV2.currency_short}",
                fontSize = 13.sp,
                color = colors.onPrimary.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun AppointmentCountersRowV2(
    total: Int,
    remaining: Int,
    done: Int,
    isArabic: Boolean,
    strings: com.aoclinic.ui.theme.AppStrings,
    colors: AppColors
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CounterCardV2(
            modifier = Modifier.weight(1f),
            label = strings.homeV2.appointments_today,
            count = formatCount(total, isArabic),
            colors = colors
        )
        CounterCardV2(
            modifier = Modifier.weight(1f),
            label = strings.homeV2.remaining,
            count = formatCount(remaining, isArabic),
            colors = colors
        )
        CounterCardV2(
            modifier = Modifier.weight(1f),
            label = strings.homeV2.done,
            count = formatCount(done, isArabic),
            colors = colors
        )
    }
}

@Composable
private fun CounterCardV2(
    modifier: Modifier = Modifier,
    label: String,
    count: String,
    colors: AppColors
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                color = colors.textMuted
            )
            Text(
                text = count,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = colors.text
            )
        }
    }
}

@Composable
private fun ComingNextSectionV2(
    appts: List<AppointmentEntity>,
    isArabic: Boolean,
    strings: com.aoclinic.ui.theme.AppStrings,
    colors: AppColors,
    onSeeAll: () -> Unit,
    onOpenPatient: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.homeV2.coming_next,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.text
            )
            TextButton(onClick = onSeeAll) {
                Text(text = strings.homeV2.see_all, color = colors.primary, fontSize = 13.sp)
            }
        }

        if (appts.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outline)
            ) {
                Text(
                    text = strings.dashboard.no_apps_today,
                    fontSize = 13.sp,
                    color = colors.textMuted,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                appts.forEach { appt ->
                    ComingNextRowV2(
                        appt = appt,
                        isArabic = isArabic,
                        strings = strings,
                        colors = colors,
                        onClick = { onOpenPatient(appt.patientId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ComingNextRowV2(
    appt: AppointmentEntity,
    isArabic: Boolean,
    strings: com.aoclinic.ui.theme.AppStrings,
    colors: AppColors,
    onClick: () -> Unit
) {
    val locale = if (isArabic) Locale("ar") else Locale("en")
    val timeFormat = SimpleDateFormat("hh:mm a", locale)
    val timeStr = timeFormat.format(Date(appt.date))

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appt.patientName.ifBlank { "Patient #${appt.patientId.take(4)}" },
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = colors.text
                )
                Text(
                    text = "$timeStr ${if (appt.nextStep.isNotBlank()) "• ${appt.nextStep}" else ""}",
                    fontSize = 12.sp,
                    color = colors.textMuted
                )
            }

            val isArrived = appt.contactStatus == "ARRIVED"
            val chipText = if (isArrived) strings.homeV2.arrived else strings.homeV2.coming
            val chipColor = if (isArrived) colors.success else colors.textMuted

            Surface(
                shape = CircleShape,
                color = chipColor.copy(alpha = 0.15f),
                border = BorderStroke(1.dp, chipColor.copy(alpha = 0.3f))
            ) {
                Text(
                    text = chipText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = chipColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun NeedsFollowUpSectionV2(
    debtors: List<DebtorInfo>,
    isArabic: Boolean,
    strings: com.aoclinic.ui.theme.AppStrings,
    colors: AppColors,
    onOpenPatient: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = strings.homeV2.needs_followup,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = colors.text
        )

        if (debtors.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outline)
            ) {
                Text(
                    text = strings.homeV2.nothing_followup,
                    fontSize = 13.sp,
                    color = colors.textMuted,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                debtors.forEach { debtor ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPatient(debtor.patientId) },
                        shape = RoundedCornerShape(20.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = debtor.patientName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = colors.text
                            )
                            Text(
                                text = "${formatMoney(debtor.debt.toLong(), isArabic)} ${strings.homeV2.currency_short}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = colors.danger
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionButtonsV2(
    strings: com.aoclinic.ui.theme.AppStrings,
    colors: AppColors,
    onNewVisit: () -> Unit,
    onBookAppointment: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = onNewVisit,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = colors.onPrimary
            )
        ) {
            Text(text = strings.homeV2.new_visit, fontWeight = FontWeight.Bold)
        }

        OutlinedButton(
            onClick = onBookAppointment,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, colors.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = colors.primary
            )
        ) {
            Text(text = strings.homeV2.book_appointment, fontWeight = FontWeight.Bold)
        }
    }
}
