package com.aoclinic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.nav.Routes
import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.HomeV2Strings
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.*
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

    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isArabic = com.aoclinic.ui.theme.v2.resolveIsArabic(com.aoclinic.LocalAppLanguage.current, configuration.locales[0].language)
    val strings = LocalStrings.current
    val h2 = strings.homeV2

    if (uiState.isLoading) {
        LoadingScreen()
        return
    }

    if (uiState.errorMessage != null) {
        ErrorState(message = uiState.errorMessage!!, onRetry = { viewModel.clearError() })
        return
    }

    val colors = LocalAppColors.current

    AoScreenContainer {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Greeting Header
                HeaderSectionV2(
                    userName = userProfileState?.name ?: strings.dashboard.hello_doc,
                    roleName = userProfileState?.role?.name ?: "",
                    syncStatus = syncStatus,
                    isArabic = isArabic,
                    h2 = h2,
                    colors = colors
                )

                // 2. Backup Warning Banner (for Owner)
                val isOwner = userProfileState?.role == UserRole.OWNER
                val isBackupSetupComplete = hasBackupPassword && backupTreeUri != null
                val nowMs = System.currentTimeMillis()
                val threeDaysMs = 3L * 24 * 60 * 60 * 1000L
                val isBackupStale = lastBackupTime == 0L || (nowMs - lastBackupTime > threeDaysMs)

                if (isOwner && isBackupSetupComplete && isBackupStale) {
                    val daysAgo = if (lastBackupTime == 0L) -1 else ((nowMs - lastBackupTime) / (24 * 60 * 60 * 1000L)).toInt()
                    val warningText = if (daysAgo < 0) {
                        h2.backup_warning_title
                    } else {
                        if (isArabic) "تنبيه: آخر نسخة احتياطية كانت منذ $daysAgo يوم"
                        else "Warning: Last backup was $daysAgo days ago"
                    }

                    BackupWarningBannerV2(
                        warningText = warningText,
                        subText = h2.backup_warning_body,
                        actionText = h2.backup_now,
                        colors = colors,
                        onOpenBackup = { onNavigate(Routes.SETTINGS_BACKUP) }
                    )
                }

                // 3. Collected Today Card (Primary Teal background)
                val totalDebt = uiState.debtorsList.sumOf { it.debt }
                CollectedTodayCardV2(
                    collectedAmount = uiState.financialSummary.totalIncome.toLong(),
                    stillOwedAmount = totalDebt.toLong(),
                    isArabic = isArabic,
                    h2 = h2,
                    colors = colors,
                    onClick = { onNavigate(Routes.DAILY_SETTLEMENT) }
                )

                // 4. Three Counters in one row (never wrap, equal heights)
                val (total, remaining, done) = homeCounters(uiState.todayAppts)
                AppointmentCountersRowV2(
                    total = total,
                    remaining = remaining,
                    done = done,
                    isArabic = isArabic,
                    h2 = h2,
                    colors = colors
                )

                // 5. Coming Next (ONE AoCard containing rows separated by dividers)
                val nextAppts = comingNext(uiState.todayAppts).take(4)
                ComingNextSectionV2(
                    appts = nextAppts,
                    isArabic = isArabic,
                    h2 = h2,
                    colors = colors,
                    onSeeAll = onOpenTodaySchedule,
                    onOpenPatient = onOpenPatientProfile
                )

                // 6. Needs Follow-Up (ONE AoCard with red accent, debtor rows separated by dividers)
                val topDebtors = uiState.debtorsList.take(3)
                NeedsFollowUpSectionV2(
                    debtors = topDebtors,
                    isArabic = isArabic,
                    h2 = h2,
                    colors = colors,
                    onOpenPatient = onOpenPatientProfile
                )

                // 7. Actions Row: two AoButtons (New Visit, Book Appointment)
                ActionButtonsV2(
                    h2 = h2,
                    onNewVisit = { onNavigate(Routes.ADD_PATIENT) },
                    onBookAppointment = { onNavigate(Routes.APPOINTMENT_HUB) }
                )
            }
        }
}

@Composable
private fun HeaderSectionV2(
    userName: String,
    roleName: String,
    syncStatus: SyncStatus,
    isArabic: Boolean,
    h2: HomeV2Strings,
    colors: AppColors
) {
    val locale = if (isArabic) Locale("ar") else Locale("en")
    val dateFormat = SimpleDateFormat("EEEE, d MMMM", locale)
    val formattedDate = dateFormat.format(Date())

    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greeting = if (hour < 12) h2.greeting_morning else h2.greeting_evening

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formattedDate,
                style = AoCaptionStyle,
                color = colors.textMuted
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$greeting, $userName",
                style = AoTitleStyle,
                fontWeight = FontWeight.Bold,
                color = colors.text
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            val isOnline = syncStatus == SyncStatus.SYNCED
            AoPill(
                text = if (isOnline) h2.online else h2.offline,
                tone = if (isOnline) AoPillTone.Success else AoPillTone.Neutral
            )
            if (roleName.isNotBlank()) {
                AoPill(
                    text = roleName,
                    tone = AoPillTone.Info
                )
            }
        }
    }
}

@Composable
private fun BackupWarningBannerV2(
    warningText: String,
    subText: String,
    actionText: String,
    colors: AppColors,
    onOpenBackup: () -> Unit
) {
    AoCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenBackup() }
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
                    style = AoSectionStyle,
                    fontWeight = FontWeight.Bold,
                    color = colors.text
                )
                Text(
                    text = subText,
                    style = AoCaptionStyle,
                    color = colors.textMuted
                )
            }
            Text(
                text = actionText,
                style = AoCaptionStyle,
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
    h2: HomeV2Strings,
    colors: AppColors,
    onClick: () -> Unit
) {
    AoCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.primary)
                .padding(20.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = h2.collected_today,
                    style = AoLabelStyle,
                    color = colors.onPrimary.copy(alpha = 0.8f)
                )
                Text(
                    text = "${formatMoney(collectedAmount, isArabic)} ${h2.currency_short}",
                    style = AoDisplayStyle,
                    fontWeight = FontWeight.Bold,
                    color = colors.onPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${h2.still_owed} ${formatMoney(stillOwedAmount, isArabic)} ${h2.currency_short}",
                    style = AoBodyStyle,
                    color = colors.onPrimary.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun AppointmentCountersRowV2(
    total: Int,
    remaining: Int,
    done: Int,
    isArabic: Boolean,
    h2: HomeV2Strings,
    colors: AppColors
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CounterCardV2(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            label = h2.appointments_today,
            count = formatCount(total, isArabic),
            colors = colors
        )
        CounterCardV2(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            label = h2.remaining,
            count = formatCount(remaining, isArabic),
            colors = colors
        )
        CounterCardV2(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            label = h2.done,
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
    AoCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(14.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                style = AoCaptionStyle,
                color = colors.textMuted,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = count,
                style = AoTitleStyle,
                fontWeight = FontWeight.Bold,
                color = colors.text,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ComingNextSectionV2(
    appts: List<AppointmentEntity>,
    isArabic: Boolean,
    h2: HomeV2Strings,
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
                text = h2.coming_next,
                style = AoTitleStyle,
                fontWeight = FontWeight.Bold,
                color = colors.text
            )
            TextButton(onClick = onSeeAll) {
                Text(text = h2.see_all, style = AoLabelStyle, color = colors.primary)
            }
        }

        AoCard(modifier = Modifier.fillMaxWidth()) {
            if (appts.isEmpty()) {
                Text(
                    text = "No appointments today",
                    style = AoBodyStyle,
                    color = colors.textMuted,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    appts.forEachIndexed { index, appt ->
                        if (index > 0) {
                            HorizontalDivider(color = colors.outline.copy(alpha = 0.5f))
                        }
                        ComingNextRowV2(
                            appt = appt,
                            isArabic = isArabic,
                            h2 = h2,
                            colors = colors,
                            onClick = { onOpenPatient(appt.patientId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComingNextRowV2(
    appt: AppointmentEntity,
    isArabic: Boolean,
    h2: HomeV2Strings,
    colors: AppColors,
    onClick: () -> Unit
) {
    val locale = if (isArabic) Locale("ar") else Locale("en")
    val timeFormat = SimpleDateFormat("hh:mm a", locale)
    val timeStr = timeFormat.format(Date(appt.date))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = appt.patientName.ifBlank { "Patient #${appt.patientId.take(4)}" },
                style = AoSectionStyle,
                fontWeight = FontWeight.Bold,
                color = colors.text
            )
            Text(
                text = "$timeStr ${if (appt.nextStep.isNotBlank()) "• ${appt.nextStep}" else ""}",
                style = AoCaptionStyle,
                color = colors.textMuted
            )
        }

        val isArrived = appt.contactStatus == "ARRIVED" || appt.contactStatus == "SEATED"
        AoPill(
            text = if (isArrived) h2.arrived else h2.coming,
            tone = if (isArrived) AoPillTone.Success else AoPillTone.Neutral
        )
    }
}

@Composable
private fun NeedsFollowUpSectionV2(
    debtors: List<DebtorInfo>,
    isArabic: Boolean,
    h2: HomeV2Strings,
    colors: AppColors,
    onOpenPatient: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = h2.needs_followup,
            style = AoTitleStyle,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error
        )

        AoCard(modifier = Modifier.fillMaxWidth()) {
            if (debtors.isEmpty()) {
                Text(
                    text = h2.nothing_followup,
                    style = AoBodyStyle,
                    color = colors.textMuted,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    debtors.forEachIndexed { index, debtor ->
                        if (index > 0) {
                            HorizontalDivider(color = colors.outline.copy(alpha = 0.5f))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPatient(debtor.patientId) }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = debtor.patientName,
                                style = AoSectionStyle,
                                fontWeight = FontWeight.Bold,
                                color = colors.text
                            )
                            Text(
                                text = "${formatMoney(debtor.debt.toLong(), isArabic)} ${h2.currency_short}",
                                style = AoSectionStyle,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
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
    h2: HomeV2Strings,
    onNewVisit: () -> Unit,
    onBookAppointment: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AoButton(
            text = h2.new_visit,
            onClick = onNewVisit,
            style = AoButtonStyle.Primary,
            modifier = Modifier.weight(1f)
        )

        AoButton(
            text = h2.book_appointment,
            onClick = onBookAppointment,
            style = AoButtonStyle.Secondary,
            modifier = Modifier.weight(1f)
        )
    }
}
