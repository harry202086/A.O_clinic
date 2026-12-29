package com.aoclinic.ui.screens.appointments

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import kotlinx.coroutines.delay
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.LocalAppLanguage
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.TreatmentCaseEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.AppointmentSchedule
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.scheduledEnd
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.DetailTopBar
import com.aoclinic.ui.screens.AppointmentsBoardVm
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.theme.AppointmentStrings
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.AppColors
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.theme.v2.resolveIsArabic
import kotlinx.coroutines.launch
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

fun statusColor(status: BoardStatus, colors: AppColors): Color {
    return when (status) {
        BoardStatus.BOOKED -> colors.surfaceAlt
        BoardStatus.ARRIVED -> colors.warning
        BoardStatus.CHAIR -> colors.primary
        BoardStatus.DONE -> colors.textMuted
    }
}

@Composable
fun RenderAppointmentCard(
    appt: AppointmentEntity,
    topDp: Float,
    heightDp: Float,
    colWidth: Dp,
    xOffset: Dp,
    isOverlapping: Boolean,
    openVisitApptIds: Set<String>,
    patients: List<PatientEntity>,
    toothRecords: List<ToothRecordEntity>,
    balances: Map<String, Double>,
    isDoctor: Boolean,
    now: Long,
    colors: AppColors,
    appointmentStrings: AppointmentStrings,
    generalStrings: com.aoclinic.ui.theme.GeneralStrings,
    strings: com.aoclinic.ui.theme.AppStrings,
    longPressedAppt: AppointmentEntity?,
    onDismissShortcutMenu: () -> Unit,
    onNoShowShortcut: () -> Unit,
    onCancelShortcut: () -> Unit,
    onRescheduleShortcut: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val status = AppointmentsBoardLogic.statusOf(appt.contactStatus) ?: return
    val lateMins = AppointmentsBoardLogic.lateMinutes(appt, now)
    val isOpenVisit = openVisitApptIds.contains(appt.id)
    val isLongPressed = longPressedAppt?.id == appt.id

    val bgColor = when (status) {
        BoardStatus.BOOKED -> colors.surfaceAlt
        BoardStatus.ARRIVED -> colors.warning.copy(alpha = 0.12f)
        BoardStatus.CHAIR -> colors.primary
        BoardStatus.DONE -> colors.surface
    }

    val blockBorder = when {
        isLongPressed -> BorderStroke(0.5.dp, colors.outline)
        status == BoardStatus.DONE -> BorderStroke(0.5.dp, colors.outline)
        isOpenVisit -> BorderStroke(3.dp, colors.primary)
        lateMins > 0 -> BorderStroke(1.dp, colors.danger)
        isOverlapping -> BorderStroke(1.dp, colors.warning)
        status == BoardStatus.ARRIVED -> BorderStroke(1.dp, colors.warning)
        status == BoardStatus.CHAIR -> BorderStroke(1.dp, colors.primary)
        else -> BorderStroke(0.5.dp, colors.outline)
    }

    val startBorderColor = statusColor(status, colors)
    val textColor = when (status) {
        BoardStatus.CHAIR -> colors.onPrimary
        BoardStatus.DONE -> colors.textMuted
        else -> colors.text
    }
    val blockAlpha = if (status == BoardStatus.DONE) 0.55f else 1f

    Surface(
        modifier = Modifier
            .offset(x = xOffset, y = topDp.dp)
            .width(colWidth)
            .height(heightDp.dp)
            .then(if (isLongPressed) Modifier.shadow(6.dp, RoundedCornerShape(10.dp)) else Modifier)
            .alpha(blockAlpha)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    if (status == BoardStatus.BOOKED) {
                        onLongClick()
                    }
                }
            ),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = blockBorder
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(4.dp)
                        .background(startBorderColor)
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    val pName = patients.find { it.id == appt.patientId }?.name ?: appt.patientName
                    val tagLabel = when {
                        lateMins > 0 && status != BoardStatus.DONE -> String.format(Locale.getDefault(), appointmentStrings.late_format, lateMins)
                        else -> when (status) {
                            BoardStatus.BOOKED -> appointmentStrings.stat_booked
                            BoardStatus.ARRIVED -> appointmentStrings.stat_arrived
                            BoardStatus.CHAIR -> appointmentStrings.stat_chair
                            BoardStatus.DONE -> appointmentStrings.stat_done
                        }
                    }
                    val tagColor = if (lateMins > 0 && status != BoardStatus.DONE) colors.danger else textColor

                    if (isOverlapping) {
                        Text(
                            text = pName,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tagLabel,
                            fontSize = 10.sp,
                            color = tagColor,
                            maxLines = 1
                        )
                    } else {
                        val duration = AppointmentSchedule.effectiveDuration(appt.durationMinutes)
                        if (duration < 60) {
                            Text(
                                text = pName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = pName,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = tagLabel,
                                    fontSize = 11.sp,
                                    color = tagColor,
                                    maxLines = 1
                                )
                            }

                            if (duration > 90) {
                                Spacer(modifier = Modifier.height(2.dp))

                                val record = toothRecords.find { it.id == appt.procedureId }
                                val procLabel = if (record != null) getLocalizedProcedureName(record.procedureType, strings) else appt.nextStep
                                val painPart = if (record != null && AppointmentsBoardLogic.hasPain(record)) appointmentStrings.pain_flag else null
                                val toothPart = if (record != null) {
                                    if (record.toothNumber > 0) "#${record.toothNumber}" else appointmentStrings.tooth_general
                                } else null
                                val doctorText = if (isDoctor) {
                                    AppointmentsBoardLogic.blockLine(listOf(procLabel.ifBlank { appt.nextStep }, toothPart, painPart))
                                } else {
                                    val due = balances[appt.patientId] ?: 0.0
                                    val balText = if (due > 0.0) {
                                        String.format(Locale.getDefault(), appointmentStrings.balance_due, String.format(Locale.getDefault(), "%.0f %s", due, generalStrings.currency))
                                    } else {
                                        appointmentStrings.balance_paid
                                    }
                                    AppointmentsBoardLogic.blockLine(listOf(appt.nextStep.ifBlank { null }, balText))
                                }

                                if (!doctorText.isNullOrBlank()) {
                                    Text(
                                        text = doctorText,
                                        fontSize = 12.sp,
                                        color = if (status == BoardStatus.CHAIR) textColor else colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (isOpenVisit && status != BoardStatus.DONE) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = appointmentStrings.visit_open,
                                    fontSize = 10.sp,
                                    color = colors.primary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (status == BoardStatus.BOOKED) {
                AppointmentShortcutMenu(
                    expanded = isLongPressed,
                    onDismiss = onDismissShortcutMenu,
                    onNoShow = onNoShowShortcut,
                    onCancel = onCancelShortcut,
                    onReschedule = onRescheduleShortcut
                )
            }
        }
    }
}

@Composable
fun RenderOverflowTile(
    count: Int,
    topDp: Float,
    heightDp: Float,
    colWidth: Dp,
    xOffset: Dp,
    colors: AppColors,
    appointmentStrings: AppointmentStrings,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .offset(x = xOffset, y = topDp.dp)
            .width(colWidth)
            .height(heightDp.dp)
            .drawBehind {
                val cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                drawRoundRect(
                    color = colors.warning.copy(alpha = 0.08f),
                    cornerRadius = cornerRadius
                )
                drawRoundRect(
                    color = colors.warning,
                    cornerRadius = cornerRadius,
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                    )
                )
            }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = String.format(Locale.getDefault(), appointmentStrings.board_overlap_more, count),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = colors.warning
            )
        }
    }
}

private @Composable fun AppointmentShortcutMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onNoShow: () -> Unit,
    onCancel: () -> Unit,
    onReschedule: () -> Unit
) {
    val colors = LocalAppColors.current
    val strings = LocalStrings.current
    val appointmentStrings = strings.appointmentGroup

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        DropdownMenuItem(
            text = {
                Column {
                    Text(
                        text = appointmentStrings.shortcut_noshow,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.danger
                    )
                    Text(
                        text = appointmentStrings.shortcut_noshow_desc,
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                }
            },
            onClick = {
                onDismiss()
                onNoShow()
            }
        )
        DropdownMenuItem(
            text = {
                Column {
                    Text(
                        text = appointmentStrings.shortcut_cancel,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.warning
                    )
                    Text(
                        text = appointmentStrings.shortcut_cancel_desc,
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                }
            },
            onClick = {
                onDismiss()
                onCancel()
            }
        )
        DropdownMenuItem(
            text = {
                Column {
                    Text(
                        text = appointmentStrings.shortcut_reschedule,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.text
                    )
                    Text(
                        text = appointmentStrings.shortcut_reschedule_desc,
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                }
            },
            onClick = {
                onDismiss()
                onReschedule()
            }
        )
    }
}

private @Composable fun NowOnChairCard(
    patientName: String?,
    seatedAt: Long?,
    bookedMinutes: Int,
    nextCaseText: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val strings = LocalStrings.current
    val appointmentStrings = strings.appointmentGroup

    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(seatedAt) {
        if (seatedAt != null) {
            while (true) {
                delay(30_000)
                tick++
            }
        }
    }

    val currentTick = tick
    val elapsedMs = if (seatedAt != null) (System.currentTimeMillis() - seatedAt).coerceAtLeast(0L) else 0L
    val elapsedMins = (elapsedMs / 60_000L).toInt()

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(0.5.dp, colors.outline)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = appointmentStrings.now_on_chair_label.uppercase(Locale.getDefault()),
                        fontSize = 10.sp,
                        letterSpacing = 0.08.em,
                        color = colors.textMuted
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    if (seatedAt != null) {
                        Text(
                            text = patientName ?: appointmentStrings.unknown_patient,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.text
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val seatTimeStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(seatedAt))
                        val sinceText = String.format(Locale.getDefault(), appointmentStrings.in_chair_since_format, seatTimeStr, bookedMinutes)
                        Text(
                            text = sinceText,
                            fontSize = 12.sp,
                            color = colors.textMuted
                        )
                    } else {
                        Text(
                            text = appointmentStrings.chair_free_label,
                            fontSize = 14.sp,
                            color = colors.text
                        )
                        if (!nextCaseText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = nextCaseText,
                                fontSize = 12.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (seatedAt != null) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = elapsedMins.toString(),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = colors.text
                            )
                            Text(
                                text = appointmentStrings.short_minute_unit,
                                fontSize = 10.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = colors.textMuted
                    )
                }
            }

            if (seatedAt != null) {
                if (bookedMinutes > 0) {
                    val fraction = (elapsedMins / bookedMinutes.toFloat()).coerceIn(0f, 1f)
                    val animatedFraction by animateFloatAsState(
                        targetValue = fraction,
                        animationSpec = tween(300),
                        label = "chairProgress"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.surfaceAlt)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animatedFraction)
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors.primary)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.surfaceAlt)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppointmentsBoardScreen(
    onBack: () -> Unit,
    onOpenPatientProfile: (patientId: String, appointmentId: String?) -> Unit,
    onOpenProcedure: (patientId: String, appointmentId: String?) -> Unit,
    onOpenChart: (patientId: String, visitId: String) -> Unit,
    vm: AppointmentsBoardVm = hiltViewModel()
) {
    val colors = LocalAppColors.current
    val strings = LocalStrings.current
    val appointmentStrings = strings.appointmentGroup
    val generalStrings = strings.general

    val isArabic = resolveIsArabic(LocalAppLanguage.current, LocalConfiguration.current.locales[0].language)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage by vm.errorMessage.collectAsState()

    var activeApptForSheet by remember { mutableStateOf<AppointmentEntity?>(null) }
    var overflowClusterSheetAppts by remember { mutableStateOf<Pair<List<AppointmentEntity>, Int>?>(null) }
    var longPressedAppt by remember { mutableStateOf<AppointmentEntity?>(null) }
    val closePrompt by vm.closePreviousVisitPrompt.collectAsState()
    val stalePrompt by vm.staleOpenVisitPrompt.collectAsState()
    var bookingDraft by remember { mutableStateOf<BookingDraft?>(null) }
    var cancelSheetAppt by remember { mutableStateOf<AppointmentEntity?>(null) }
    var rescheduleDraft by remember { mutableStateOf<RescheduleDraft?>(null) }
    var rescheduleError by remember { mutableStateOf<String?>(null) }
    var pendingUndo by remember { mutableStateOf<Pair<String, String>?>(null) }
    var confirmDeleteDialogAppt by remember { mutableStateOf<AppointmentEntity?>(null) }

    LaunchedEffect(rescheduleDraft) {
        rescheduleError = null
    }

    LaunchedEffect(errorMessage, activeApptForSheet, bookingDraft, cancelSheetAppt, rescheduleDraft) {
        if (activeApptForSheet != null || bookingDraft != null || cancelSheetAppt != null || rescheduleDraft != null) return@LaunchedEffect
        errorMessage?.let { snackbarHostState.showSnackbar(it); vm.clearErrorMessage() }
    }

    val userProfile by vm.userProfile.collectAsState()
    val isDoctor = userProfile?.role == UserRole.OWNER || userProfile?.role == UserRole.SPECIALIST

    val allApps by vm.allAppointments.collectAsState()
    val visitById by vm.visitById.collectAsState()
    val caseById by vm.caseById.collectAsState()
    val toothRecords by vm.toothRecords.collectAsState()
    val planItemRecords by vm.planItemRecords.collectAsState()
    val patients by vm.patients.collectAsState()
    val balances by vm.balances.collectAsState()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }

    val todayStart = AppointmentsBoardLogic.dayStartOf(now)
    var selectedDayStart by remember { mutableLongStateOf(todayStart) }

    val days = remember(todayStart) {
        AppointmentsBoardLogic.dayStarts(todayStart)
    }

    val selectedDayApps = remember(allApps, selectedDayStart) {
        AppointmentsBoardLogic.dayAppointments(allApps, selectedDayStart)
    }

    val timelineApps = remember(selectedDayApps) {
        selectedDayApps.filter { !(it.nextStep == "Walk-in" && it.contactStatus == "ARRIVED") }
    }

    val window = remember(timelineApps) {
        AppointmentsBoardLogic.windowFor(timelineApps)
    }

    val freeIndexes = AppointmentsBoardLogic.freeSlotIndexes(timelineApps, window)
    val bookableIndexes = AppointmentsBoardLogic.bookableIndexes(freeIndexes, selectedDayStart, window, now, selectedDayStart == todayStart)
    val freeSlotStarts = bookableIndexes.map { AppointmentsBoardLogic.slotStartMillis(selectedDayStart, it, window) }

    val counters = remember(selectedDayApps) {
        AppointmentsBoardLogic.counters(selectedDayApps)
    }

    val waitingApps = remember(selectedDayApps, selectedDayStart, todayStart) {
        if (selectedDayStart == todayStart) {
            AppointmentsBoardLogic.waitingOrder(selectedDayApps)
        } else {
            emptyList()
        }
    }

    val planItems = remember(planItemRecords, allApps, now) {
        AppointmentsBoardLogic.planItems(planItemRecords, allApps, now)
    }

    val needsBookingEntries = remember(allApps, planItemRecords, visitById, caseById, now) {
        AppointmentsBoardLogic.needsBooking(allApps, planItemRecords, now, visitById, caseById)
    }

    val openVisitApptIds = remember(visitById) {
        AppointmentsBoardLogic.openVisitAppointmentIds(visitById.values.toList())
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            DetailTopBar(
                title = appointmentStrings.board_title,
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = innerPadding.calculateBottomPadding() + 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 2. Day strip (7 chips)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                days.forEach { dayStart ->
                    val isSelected = dayStart == selectedDayStart
                    val count = AppointmentsBoardLogic.dayAppointments(allApps, dayStart).size
                    val isToday = dayStart == todayStart

                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 58.dp)
                            .clickable { selectedDayStart = dayStart },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) colors.primary else colors.surface,
                        border = BorderStroke(1.dp, if (isSelected) colors.primary else colors.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            val locale = if (isArabic) Locale("ar", "EG") else Locale.ENGLISH
                            val topText = if (isToday) appointmentStrings.today else SimpleDateFormat("EEE d", locale).format(Date(dayStart))
                            Text(
                                text = topText,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) colors.onPrimary else colors.text
                            )
                            Text(
                                text = count.toString(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) colors.onPrimary else colors.textMuted
                            )
                        }
                    }
                }
            }

            // 3. Subtitle line: Selected day & appointment count
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val locale = if (isArabic) Locale("ar", "EG") else Locale.ENGLISH
                val dateStr = SimpleDateFormat("EEEE, dd MMMM", locale).format(Date(selectedDayStart))
                val countStr = AppointmentsBoardLogic.dayCountText(selectedDayApps.size, appointmentStrings, isArabic)
                Text(
                    text = "$dateStr · $countStr",
                    fontSize = 13.sp,
                    color = colors.textMuted
                )
            }

            // 4. Four counters in one row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val statItems = listOf(
                    counters.booked to appointmentStrings.stat_booked,
                    counters.arrived to appointmentStrings.stat_arrived,
                    counters.chair to appointmentStrings.stat_chair,
                    counters.done to appointmentStrings.stat_done
                )
                statItems.forEach { (count, label) ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surface,
                        border = BorderStroke(0.5.dp, colors.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = count.toString(),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.text
                            )
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }

            // 5. Waiting room card (Only when selected day is today)
            if (selectedDayStart == todayStart) {
                var queueTick by remember { mutableIntStateOf(0) }
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(30_000)
                        queueTick++
                    }
                }
                val currentQueueTick = queueTick
                val currentNow = System.currentTimeMillis()

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(0.5.dp, colors.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(Locale.getDefault(), appointmentStrings.waiting_room_header_format, waitingApps.size),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.text
                            )
                            Text(
                                text = appointmentStrings.longest_wait_first_label,
                                fontSize = 10.sp,
                                color = colors.textMuted
                            )
                        }

                        if (waitingApps.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surfaceAlt
                            ) {
                                Text(
                                    text = appointmentStrings.nobody_waiting,
                                    fontSize = 12.sp,
                                    color = colors.textMuted,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                waitingApps.forEach { appt ->
                                    val patientName = patients.find { it.id == appt.patientId }?.name ?: appt.patientName
                                    val procedureLabel = appt.nextStep.ifBlank {
                                        val type = runCatching { ProcedureType.valueOf(appt.procedureId ?: "") }.getOrNull()
                                        if (type != null) getLocalizedProcedureName(type, strings) else ""
                                    }
                                    val waitedMin = AppointmentsBoardLogic.minutesWaited(appt.arrivedAt, currentNow)
                                    val thresholdLevel = AppointmentsBoardLogic.waitingThresholdLevel(waitedMin)
                                    val edgeColor = when (thresholdLevel) {
                                        2 -> colors.warningStrong
                                        1 -> colors.warning
                                        else -> colors.outline
                                    }
                                    val arrTimeStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(appt.arrivedAt ?: appt.date))
                                    val subText = if (procedureLabel.isNotBlank()) "$arrTimeStr · $procedureLabel" else arrTimeStr

                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { activeApptForSheet = appt },
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.surfaceAlt
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(3.dp)
                                                        .height(36.dp)
                                                        .clip(RoundedCornerShape(1.5.dp))
                                                        .background(edgeColor)
                                                )
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = patientName,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = colors.text,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = subText,
                                                        fontSize = 11.5.sp,
                                                        color = colors.textMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }

                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(
                                                    modifier = Modifier.widthIn(min = 40.dp),
                                                    horizontalAlignment = Alignment.End,
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Text(
                                                        text = waitedMin.toString(),
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        fontFamily = FontFamily.Monospace,
                                                        color = colors.text,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                    Text(
                                                        text = appointmentStrings.short_minute_unit,
                                                        fontSize = 9.sp,
                                                        color = colors.textMuted,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }

                                                Button(
                                                    onClick = { vm.markSeated(appt.id) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    modifier = Modifier.height(32.dp)
                                                ) {
                                                    Text(appointmentStrings.start_now, fontSize = 12.sp, color = colors.onPrimary, maxLines = 1, softWrap = false)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. Needs-booking card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(0.5.dp, colors.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = appointmentStrings.needs_booking,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.text
                        )
                        Text(
                            text = appointmentStrings.needs_booking_hint,
                            fontSize = 12.sp,
                            color = colors.textMuted
                        )
                    }

                    if (needsBookingEntries.isNotEmpty()) {
                        needsBookingEntries.forEachIndexed { index, entry ->
                            val pName = entry.patientName.ifBlank {
                                patients.find { it.id == entry.patientId }?.name ?: appointmentStrings.unknown_patient
                            }
                            val record = planItemRecords.find { it.id == entry.procedureId }

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .clickable {
                                        bookingDraft = BookingDraft(null, record, entry.patientId.takeIf { it.isNotBlank() })
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = colors.surfaceAlt
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pName,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.text
                                        )

                                        if (entry.originalDate != null) {
                                            val timeStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(entry.originalDate))
                                            Text(
                                                text = String.format(Locale.getDefault(), appointmentStrings.was_at_format, timeStr),
                                                fontSize = 11.sp,
                                                color = colors.textMuted
                                            )
                                        } else if (record != null) {
                                            val procName = getLocalizedProcedureName(record.procedureType, strings)
                                            val sessionText = AppointmentsBoardLogic.formatSessionLine(record, null, procName, appointmentStrings)
                                            val painPart = if (AppointmentsBoardLogic.hasPain(record)) appointmentStrings.pain_flag else null
                                            val detailText = if (isDoctor) {
                                                AppointmentsBoardLogic.blockLine(listOf(sessionText, painPart))
                                            } else {
                                                sessionText
                                            }
                                            Text(
                                                text = detailText,
                                                fontSize = 12.sp,
                                                color = colors.textMuted
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (entry.cancelReasonCode != null) {
                                            val tagLabel = if (entry.cancelReasonCode == "PATIENT") {
                                                appointmentStrings.cancel_tag_patient
                                            } else {
                                                appointmentStrings.cancel_tag_doctor
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = colors.danger.copy(alpha = 0.1f),
                                                modifier = Modifier.height(20.dp)
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 6.dp)
                                                ) {
                                                    Text(
                                                        text = tagLabel,
                                                        fontSize = 10.sp,
                                                        color = colors.danger
                                                    )
                                                }
                                            }
                                        }

                                        Button(
                                            onClick = { bookingDraft = BookingDraft(null, record, entry.patientId.takeIf { it.isNotBlank() }) },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text(appointmentStrings.book, fontSize = 12.sp, color = colors.onPrimary)
                                        }
                                    }
                                }
                            }

                            if (index < needsBookingEntries.size - 1) {
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }
                    }
                }
            }

            // 7. Colour legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val legendItems = listOf(
                    BoardStatus.BOOKED to appointmentStrings.stat_booked,
                    BoardStatus.ARRIVED to appointmentStrings.stat_arrived,
                    BoardStatus.CHAIR to appointmentStrings.stat_chair,
                    BoardStatus.DONE to appointmentStrings.stat_done
                )
                legendItems.forEach { (status, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val dotColor = statusColor(status, colors)
                        if (status == BoardStatus.BOOKED || status == BoardStatus.DONE) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, colors.outline, CircleShape)
                                    .background(dotColor)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    }
                }
            }

            val seatedAppt = remember(selectedDayApps) {
                selectedDayApps.filter { it.contactStatus == "SEATED" }
                    .maxByOrNull { it.seatedAt ?: 0L }
            }
            val seatedPatientName = seatedAppt?.let { appt ->
                patients.find { it.id == appt.patientId }?.name ?: appt.patientName
            }
            val nextAppt = remember(selectedDayApps, now) {
                AppointmentsBoardLogic.nextCase(selectedDayApps, now)
            }
            val nextCaseText = nextAppt?.let { appt ->
                val pName = patients.find { it.id == appt.patientId }?.name ?: appt.patientName
                val timeStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(appt.date))
                String.format(Locale.getDefault(), appointmentStrings.chair_next_format, pName, timeStr)
            }

            NowOnChairCard(
                patientName = seatedPatientName,
                seatedAt = seatedAppt?.seatedAt,
                bookedMinutes = seatedAppt?.durationMinutes ?: 30,
                nextCaseText = nextCaseText,
                onClick = {
                    val target = seatedAppt ?: nextAppt
                    if (target != null) {
                        activeApptForSheet = target
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            // 8. Timeline card (Grid, Now Line & Blocks)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(0.5.dp, colors.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((window.slotCount * AppointmentsBoardLogic.SLOT_HEIGHT_DP + 14).dp)
                ) {
                    // Column 1: Time labels (46.dp)
                    Column(
                        modifier = Modifier
                            .width(46.dp)
                            .fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(14.dp))
                        (0 until window.slotCount).forEach { idx ->
                            val slotStart = AppointmentsBoardLogic.slotStartMillis(selectedDayStart, idx, window)
                            val timeStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(slotStart))
                            Box(
                                modifier = Modifier
                                    .height(AppointmentsBoardLogic.SLOT_HEIGHT_DP.dp)
                                    .padding(start = 4.dp),
                                contentAlignment = Alignment.TopStart
                            ) {
                                Text(
                                    text = timeStr,
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }

                    // Column 2: Cards, free slots, now line (weight(1f).padding(end = 12.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(end = 12.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.height(14.dp)) {
                                if (selectedDayStart == todayStart) {
                                    Surface(
                                        modifier = Modifier.offset(x = 2.dp, y = (-2).dp),
                                        color = colors.surface,
                                        shape = RoundedCornerShape(2.dp)
                                    ) {
                                        Text(
                                            text = appointmentStrings.now_label,
                                            fontSize = 10.sp,
                                            color = colors.danger,
                                            modifier = Modifier.padding(horizontal = 2.dp)
                                        )
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((window.slotCount * AppointmentsBoardLogic.SLOT_HEIGHT_DP).dp)
                            ) {
                                // Grid lines & Free slot outlines (NO offset x = 46.dp)
                                (0 until window.slotCount).forEach { idx ->
                                    val topOffset = (idx * AppointmentsBoardLogic.SLOT_HEIGHT_DP).dp
                                    val slotStart = AppointmentsBoardLogic.slotStartMillis(selectedDayStart, idx, window)

                                    // Boundary line
                                    HorizontalDivider(
                                        modifier = Modifier.offset(y = topOffset),
                                        color = colors.outline.copy(alpha = 0.6f),
                                        thickness = 1.dp
                                    )

                                    // Free slot outline & label
                                    if (bookableIndexes.contains(idx)) {
                                        Box(
                                            modifier = Modifier
                                                .offset(y = topOffset + 2.dp)
                                                .fillMaxWidth()
                                                .height((AppointmentsBoardLogic.SLOT_HEIGHT_DP - 4).dp)
                                                .drawBehind {
                                                    val cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                                                    drawRoundRect(
                                                        color = colors.outline,
                                                        cornerRadius = cornerRadius,
                                                        style = Stroke(
                                                            width = 1.dp.toPx(),
                                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                                                        )
                                                    )
                                                }
                                                .clickable {
                                                    bookingDraft = BookingDraft(slotStart, null)
                                                },
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text(
                                                text = "${appointmentStrings.free_slot} · ${appointmentStrings.tap_to_book}",
                                                fontSize = 11.sp,
                                                color = colors.textMuted,
                                                modifier = Modifier.padding(start = 12.dp)
                                            )
                                        }
                                    }
                                }

                                // 9. Now Line (Only when selected day is today)
                                if (selectedDayStart == todayStart) {
                                    val nowY = AppointmentsBoardLogic.nowTopDp(now, window)
                                    Box(
                                        modifier = Modifier
                                            .offset(y = nowY.dp)
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(colors.danger)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .offset(x = (-AppointmentsBoardLogic.NOW_DOT_DP / 2f).dp, y = (nowY - AppointmentsBoardLogic.NOW_DOT_DP / 2f).dp)
                                            .size(AppointmentsBoardLogic.NOW_DOT_DP.dp)
                                            .clip(CircleShape)
                                            .background(colors.danger)
                                    )
                                }

                                // Empty day indicator
                                if (selectedDayApps.isEmpty()) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = appointmentStrings.no_appointments_day,
                                            fontSize = 12.sp,
                                            color = colors.textMuted
                                        )
                                    }
                                }

                                // Appointment Blocks with Overlap Clustering
                                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                    val totalWidth = maxWidth
                                    val clusters = remember(timelineApps) { AppointmentsBoardLogic.clusterAppointments(timelineApps) }

                                    clusters.forEach { cluster ->
                                        val N = cluster.size
                                        val geometry = AppointmentsBoardLogic.clusterGeometry(N)
                                        if (geometry.hasRail) {
                                            val minTop = cluster.minOf { AppointmentsBoardLogic.topDp(AppointmentsBoardLogic.effectiveStart(it), selectedDayStart, window) }
                                            val maxBottom = cluster.maxOf {
                                                val top = AppointmentsBoardLogic.topDp(AppointmentsBoardLogic.effectiveStart(it), selectedDayStart, window)
                                                val h = AppointmentsBoardLogic.heightDp(it.durationMinutes)
                                                top + h
                                            }
                                            val railHeight = maxBottom - minTop
                                            Box(
                                                modifier = Modifier
                                                    .offset(x = 40.dp, y = minTop.dp)
                                                    .width(3.dp)
                                                    .height(railHeight.dp)
                                                    .background(colors.warning, RoundedCornerShape(2.dp))
                                            )
                                        }

                                        if (N <= 2) {
                                            val sortedCluster = cluster.sortedWith(compareBy({ it.date }, { it.id }))
                                            val laneW = if (N == 1) totalWidth - 46.dp - 12.dp else 149.dp
                                            sortedCluster.forEachIndexed { i, appt ->
                                                val topDp = AppointmentsBoardLogic.topDp(AppointmentsBoardLogic.effectiveStart(appt), selectedDayStart, window)
                                                val heightDp = AppointmentsBoardLogic.heightDp(appt.durationMinutes)
                                                val xOffset = if (N == 1) 46.dp else 46.dp + (149.dp + 4.dp) * i
                                                RenderAppointmentCard(
                                                    appt = appt,
                                                    topDp = topDp,
                                                    heightDp = heightDp,
                                                    colWidth = laneW,
                                                    xOffset = xOffset,
                                                    isOverlapping = N >= 2,
                                                    openVisitApptIds = openVisitApptIds,
                                                    patients = patients,
                                                    toothRecords = toothRecords,
                                                    balances = balances,
                                                    isDoctor = isDoctor,
                                                    now = now,
                                                    colors = colors,
                                                    appointmentStrings = appointmentStrings,
                                                    generalStrings = generalStrings,
                                                    strings = strings,
                                                    longPressedAppt = longPressedAppt,
                                                    onDismissShortcutMenu = { longPressedAppt = null },
                                                    onNoShowShortcut = {
                                                        longPressedAppt = null
                                                        vm.markAppointmentStatus(appt.id, "NO_SHOW")
                                                    },
                                                    onCancelShortcut = {
                                                        longPressedAppt = null
                                                        cancelSheetAppt = appt
                                                    },
                                                    onRescheduleShortcut = {
                                                        longPressedAppt = null
                                                        val pName = patients.find { it.id == appt.patientId }?.name ?: appt.patientName
                                                        rescheduleDraft = RescheduleDraft(
                                                            appointmentId = appt.id,
                                                            patientId = appt.patientId,
                                                            patientName = pName,
                                                            procedureId = appt.procedureId,
                                                            originalDate = appt.date,
                                                            durationMinutes = appt.durationMinutes
                                                        )
                                                    },
                                                    onClick = { activeApptForSheet = appt },
                                                    onLongClick = {
                                                        if (AppointmentsBoardLogic.isShortcutMenuAllowed(appt.contactStatus)) {
                                                            longPressedAppt = appt
                                                        }
                                                    }
                                                )
                                            }
                                        } else {
                                            val sortedCluster = cluster.sortedWith(compareBy({ it.date }, { it.id }))
                                            val laneW = 127.dp
                                            for (i in 0 until 2) {
                                                val appt = sortedCluster[i]
                                                val topDp = AppointmentsBoardLogic.topDp(AppointmentsBoardLogic.effectiveStart(appt), selectedDayStart, window)
                                                val heightDp = AppointmentsBoardLogic.heightDp(appt.durationMinutes)
                                                val xOffset = 46.dp + (127.dp + 4.dp) * i
                                                RenderAppointmentCard(
                                                    appt = appt,
                                                    topDp = topDp,
                                                    heightDp = heightDp,
                                                    colWidth = laneW,
                                                    xOffset = xOffset,
                                                    isOverlapping = true,
                                                    openVisitApptIds = openVisitApptIds,
                                                    patients = patients,
                                                    toothRecords = toothRecords,
                                                    balances = balances,
                                                    isDoctor = isDoctor,
                                                    now = now,
                                                    colors = colors,
                                                    appointmentStrings = appointmentStrings,
                                                    generalStrings = generalStrings,
                                                    strings = strings,
                                                    longPressedAppt = longPressedAppt,
                                                    onDismissShortcutMenu = { longPressedAppt = null },
                                                    onNoShowShortcut = {
                                                        longPressedAppt = null
                                                        vm.markAppointmentStatus(appt.id, "NO_SHOW")
                                                    },
                                                    onCancelShortcut = {
                                                        longPressedAppt = null
                                                        cancelSheetAppt = appt
                                                    },
                                                    onRescheduleShortcut = {
                                                        longPressedAppt = null
                                                        val pName = patients.find { it.id == appt.patientId }?.name ?: appt.patientName
                                                        rescheduleDraft = RescheduleDraft(
                                                            appointmentId = appt.id,
                                                            patientId = appt.patientId,
                                                            patientName = pName,
                                                            procedureId = appt.procedureId,
                                                            originalDate = appt.date,
                                                            durationMinutes = appt.durationMinutes
                                                        )
                                                    },
                                                    onClick = { activeApptForSheet = appt },
                                                    onLongClick = {
                                                        if (AppointmentsBoardLogic.isShortcutMenuAllowed(appt.contactStatus)) {
                                                            longPressedAppt = appt
                                                        }
                                                    }
                                                )
                                            }

                                            val overflowAppts = sortedCluster.subList(2, N)
                                            val firstAppt = overflowAppts.first()
                                            val topDp = AppointmentsBoardLogic.topDp(AppointmentsBoardLogic.effectiveStart(firstAppt), selectedDayStart, window)
                                            val maxBottom = sortedCluster.maxOf {
                                                AppointmentsBoardLogic.topDp(AppointmentsBoardLogic.effectiveStart(it), selectedDayStart, window) +
                                                        AppointmentsBoardLogic.heightDp(it.durationMinutes)
                                            }
                                            val heightDp = (maxBottom - topDp).coerceAtLeast(AppointmentsBoardLogic.SLOT_HEIGHT_DP.toFloat() - 4f)
                                            val xOffset = 46.dp + (127.dp + 4.dp) * 2

                                            RenderOverflowTile(
                                                count = overflowAppts.size,
                                                topDp = topDp,
                                                heightDp = heightDp,
                                                colWidth = 40.dp,
                                                xOffset = xOffset,
                                                colors = colors,
                                                appointmentStrings = appointmentStrings,
                                                onClick = { overflowClusterSheetAppts = Pair(sortedCluster, N) }
                                            )
                                        }
                                    }
                                }
                }
            }
        }
    }
}
}

    // Modal Bottom Sheet for Active Appointment
    activeApptForSheet?.let { appt ->
        var isEditing by remember { mutableStateOf(false) }

        // Edit state fields
        val durationOptions = listOf(
            30 to appointmentStrings.duration_30,
            60 to appointmentStrings.duration_60,
            90 to appointmentStrings.duration_90,
            120 to appointmentStrings.duration_120
        )

        var editStartAt by remember { mutableStateOf(appt.date) }
        var editDurationMinutes by remember { mutableStateOf<Int?>(durationOptions.map { it.first }.find { it == appt.durationMinutes }) }
        var durationTouched by remember { mutableStateOf(false) }
        var editClashes by remember { mutableStateOf<List<AppointmentEntity>>(emptyList()) }
        var editClashRequest by remember { mutableIntStateOf(0) }

        val resolvedDuration = AppointmentsBoardLogic.durationToSave(appt.durationMinutes, editDurationMinutes, durationTouched)

        val editEndAt = remember(editStartAt, resolvedDuration) {
            AppointmentSchedule.endAt(editStartAt, resolvedDuration)
        }

        LaunchedEffect(isEditing, editStartAt, resolvedDuration) {
            val token = ++editClashRequest
            if (!isEditing) {
                editClashes = emptyList()
                return@LaunchedEffect
            }
            vm.checkClash(editStartAt, editEndAt, appt.id) { result ->
                if (token == editClashRequest) {
                    editClashes = result
                }
            }
        }

        val status = AppointmentsBoardLogic.statusOf(appt.contactStatus)
        val pName = patients.find { it.id == appt.patientId }?.name ?: appt.patientName
        val startStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(appt.date))
        val endStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(appt.scheduledEnd()))

        val record: ToothRecordEntity? = toothRecords.find { it.id == appt.procedureId }
        val procLabel = if (record != null) getLocalizedProcedureName(record.procedureType, strings) else appt.nextStep

        ModalBottomSheet(
            onDismissRequest = { activeApptForSheet = null; vm.clearErrorMessage() },
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = pName,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.text
                )

                if (!isEditing) {
                    Text(
                        text = "$startStr–$endStr · ${procLabel.ifBlank { appointmentStrings.appointments }}",
                        fontSize = 12.sp,
                        color = colors.textMuted
                    )

                    val tagLabel = when (status) {
                        BoardStatus.BOOKED -> appointmentStrings.stat_booked
                        BoardStatus.ARRIVED -> appointmentStrings.stat_arrived
                        BoardStatus.CHAIR -> appointmentStrings.stat_chair
                        BoardStatus.DONE -> appointmentStrings.stat_done
                        null -> ""
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.primary.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = tagLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    // Role line
                    if (isDoctor) {
                        val toothPart = if (record != null) {
                            if (record.toothNumber > 0) "#${record.toothNumber}" else appointmentStrings.tooth_general
                        } else null
                        val painPart = if (record != null && AppointmentsBoardLogic.hasPain(record)) appointmentStrings.pain_flag else null
                        val apptReasonLine = AppointmentsBoardLogic.blockLine(listOf(procLabel.ifBlank { appt.nextStep }, toothPart, painPart))

                        if (apptReasonLine.isNotBlank()) {
                            Text(
                                text = apptReasonLine,
                                fontSize = 13.sp,
                                color = colors.text,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        val patientRecords = AppointmentsBoardLogic.patientRecords(appt.patientId, toothRecords, visitById, caseById)
                        val currentVisitId = visitById.values.find { it.objectiveId == appt.id }?.id
                        val procResolver: (ProcedureType) -> String = { type -> getLocalizedProcedureName(type, strings) }
                        val sessionLines = AppointmentsBoardLogic.patientSessionLines(patientRecords, currentVisitId, appointmentStrings, procResolver)

                        if (sessionLines.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                sessionLines.forEach { line ->
                                    Text(
                                        text = line,
                                        fontSize = 12.sp,
                                        color = colors.textMuted
                                    )
                                }
                            }
                        }
                    } else {
                        val due = balances[appt.patientId] ?: 0.0
                        val balText = if (due > 0.0) {
                            String.format(Locale.getDefault(), appointmentStrings.balance_due, String.format(Locale.getDefault(), "%.0f %s", due, generalStrings.currency))
                        } else {
                            appointmentStrings.balance_paid
                        }
                        Text(
                            text = balText,
                            fontSize = 13.sp,
                            color = colors.text
                        )
                    }

                    HorizontalDivider(color = colors.outline, thickness = 0.5.dp)

                    // Buttons in wrapping row
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                activeApptForSheet = null
                                onOpenPatientProfile(appt.patientId, appt.id)
                            }
                        ) {
                            Text(appointmentStrings.open_patient_profile, color = colors.primary)
                        }

                        if (isDoctor) {
                            if (status == BoardStatus.ARRIVED) {
                                Button(
                                    onClick = {
                                        vm.markSeated(appt.id)
                                        activeApptForSheet = null
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                                ) {
                                    Text(appointmentStrings.action_seat, color = colors.onPrimary)
                                }
                            }
                            Button(
                                onClick = {
                                    activeApptForSheet = null
                                    onOpenProcedure(appt.patientId, appt.id)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                            ) {
                                Text(appointmentStrings.action_open_procedure, color = colors.onPrimary)
                            }
                            if (status == BoardStatus.BOOKED || status == BoardStatus.ARRIVED) {
                                OutlinedButton(
                                    onClick = {
                                        vm.markAppointmentStatus(appt.id, "NO_SHOW")
                                        activeApptForSheet = null
                                    }
                                ) {
                                    Text(appointmentStrings.action_no_show, color = colors.danger)
                                }
                            }
                        } else {
                            if (status == BoardStatus.BOOKED) {
                                Button(
                                    onClick = {
                                        vm.markArrived(appt.id)
                                        activeApptForSheet = null
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                                ) {
                                    Text(appointmentStrings.action_arrived, color = colors.onPrimary)
                                }
                            }
                            if (status == BoardStatus.BOOKED || status == BoardStatus.ARRIVED) {
                                OutlinedButton(
                                    onClick = {
                                        vm.markAppointmentStatus(appt.id, "NO_SHOW")
                                        activeApptForSheet = null
                                    }
                                ) {
                                    Text(appointmentStrings.action_no_show, color = colors.danger)
                                }
                            }
                        }

                        // Cancel Booking (for BOOKED and ARRIVED only) -> opens Cancel Sheet
                        if (status == BoardStatus.BOOKED || status == BoardStatus.ARRIVED) {
                            OutlinedButton(
                                onClick = {
                                    cancelSheetAppt = appt
                                    activeApptForSheet = null
                                }
                            ) {
                                Text(appointmentStrings.action_cancel_booking, color = colors.warning)
                            }
                        }

                        // Edit appointment
                        OutlinedButton(onClick = { isEditing = true }) {
                            Text(appointmentStrings.edit_appointment, color = colors.text)
                        }

                        // Delete appointment
                        OutlinedButton(
                            onClick = {
                                confirmDeleteDialogAppt = appt
                            }
                        ) {
                            Text(appointmentStrings.delete_appointment, color = colors.danger)
                        }

                        TextButton(onClick = { activeApptForSheet = null }) {
                            Text(generalStrings.close, color = colors.textMuted)
                        }
                    }
                } else {
                    // EDIT STATE
                    val editSlotOptions = (freeSlotStarts + appt.date).distinct().sorted()

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = appointmentStrings.time_label,
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            editSlotOptions.forEach { slotTime ->
                                val isSelected = editStartAt == slotTime
                                val timeLabel = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(slotTime))

                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        editStartAt = slotTime
                                        vm.clearErrorMessage()
                                    },
                                    label = { Text(timeLabel, fontSize = 12.sp) }
                                )
                            }
                        }

                        // Duration choices
                        Text(
                            text = appointmentStrings.duration_label,
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            durationOptions.forEach { (mins, label) ->
                                val isSelected = editDurationMinutes == mins
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        editDurationMinutes = mins
                                        durationTouched = true
                                        vm.clearErrorMessage()
                                    },
                                    label = { Text(label, fontSize = 12.sp) }
                                )
                            }
                        }

                        val endStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(editStartAt + resolvedDuration * 60_000L))
                        Text(
                            text = String.format(Locale.getDefault(), appointmentStrings.end_at_format, endStr),
                            fontSize = 12.sp,
                            color = colors.textMuted
                        )

                        if (editClashes.isNotEmpty()) {
                            val firstClash = editClashes.first()
                            val clashTime = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(firstClash.date))
                            Text(
                                text = String.format(Locale.getDefault(), appointmentStrings.clash_format, firstClash.patientName, clashTime),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.danger
                            )
                        }

                        if (errorMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.danger.copy(alpha = 0.08f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage!!,
                                    fontSize = 12.sp,
                                    color = colors.danger,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    vm.rescheduleAppointment(appt.id, editStartAt, resolvedDuration) { success ->
                                        if (success) {
                                            activeApptForSheet = null
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(48.dp),
                                enabled = true
                            ) {
                                Text(appointmentStrings.save_changes, color = colors.onPrimary, fontWeight = FontWeight.Bold)
                            }

                            TextButton(onClick = {
                                isEditing = false
                                vm.clearErrorMessage()
                            }) {
                                Text(generalStrings.cancel, color = colors.textMuted)
                            }
                        }
                    }
                }
            }
        }
    }

    // Cancel Sheet
    cancelSheetAppt?.let { appt ->
        AppointmentCancelSheet(
            appointment = appt,
            strings = appointmentStrings,
            onDismiss = { cancelSheetAppt = null },
            onConfirm = { reason, note ->
                val prevStatus = appt.contactStatus
                cancelSheetAppt = null
                vm.cancelAppointment(appt.id, reason, note) { outcome ->
                    if (outcome != null) {
                        rescheduleDraft = outcome.draft
                        pendingUndo = Pair(appt.id, prevStatus)
                    }
                }
            }
        )
    }

    // Reschedule Sheet
    rescheduleDraft?.let { draft ->
        val closeRescheduleStep: (Boolean) -> Unit = { offerUndo ->
            rescheduleError = null
            val undoData = if (offerUndo) pendingUndo else null
            rescheduleDraft = null
            if (undoData != null) {
                scope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = appointmentStrings.cancelled_snackbar,
                        actionLabel = appointmentStrings.undo_label,
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        vm.undoCancel(undoData.first, undoData.second)
                    }
                    pendingUndo = null
                }
            } else {
                pendingUndo = null
            }
        }

        AppointmentRescheduleSheet(
            draft = draft,
            strings = appointmentStrings,
            allAppointments = allApps,
            errorMessage = rescheduleError,
            onClearError = { rescheduleError = null },
            onDismiss = {
                // Dismissing the step without booking is the same act as deferring
                closeRescheduleStep(true)
            },
            onDefer = {
                closeRescheduleStep(true)
            },
            onConfirm = { slotStart ->
                val duration = draft.durationMinutes
                vm.checkClash(slotStart, slotStart + duration * 60_000L, draft.appointmentId) { clashes ->
                    if (clashes.isNotEmpty()) {
                        val firstClash = clashes.first()
                        val clashTime = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(firstClash.date))
                        val msg = String.format(Locale.getDefault(), appointmentStrings.clash_format, firstClash.patientName, clashTime)
                        scope.launch {
                            snackbarHostState.showSnackbar(msg)
                        }
                    } else {
                        vm.rescheduleAppointment(draft.appointmentId, slotStart, duration) { success ->
                            if (success) {
                                closeRescheduleStep(false)
                            } else {
                                rescheduleError = appointmentStrings.error_reschedule_failed
                            }
                        }
                    }
                }
            }
        )
    }

    // Delete Confirmation Dialog
    confirmDeleteDialogAppt?.let { apptToDelete ->
        AlertDialog(
            onDismissRequest = { confirmDeleteDialogAppt = null },
            title = { Text(appointmentStrings.delete_appointment, fontWeight = FontWeight.Bold, color = colors.text) },
            text = { Text(appointmentStrings.confirm_delete, color = colors.text) },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deleteAppointment(apptToDelete.id)
                        confirmDeleteDialogAppt = null
                        activeApptForSheet = null
                    }
                ) {
                    Text(generalStrings.delete, color = colors.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteDialogAppt = null }) {
                    Text(generalStrings.cancel, color = colors.textMuted)
                }
            },
            containerColor = colors.surface
        )
    }

    // Booking Sheet
    bookingDraft?.let { draft ->
        AppointmentBookingSheet(
            draft = draft,
            initialDayStart = selectedDayStart,
            patients = patients,
            planItemRecords = planItemRecords,
            visitById = visitById,
            caseById = caseById,
            allAppointments = allApps,
            errorMessage = errorMessage,
            onClearError = vm::clearErrorMessage,
            onDismiss = { bookingDraft = null; vm.clearErrorMessage() },
            onCheckClash = { startAt, endAt, onResult ->
                vm.checkClash(startAt, endAt, "", onResult)
            },
            onConfirm = { patientId, patientName, startAt, duration, procedureId, reason ->
                vm.bookAppointment(patientId, patientName, startAt, duration, procedureId, reason) { success ->
                    if (success) {
                        bookingDraft = null
                    }
                }
            }
        )
    }

    overflowClusterSheetAppts?.let { (overflowList, clusterSize) ->
        ModalBottomSheet(
            onDismissRequest = { overflowClusterSheetAppts = null },
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = String.format(Locale.getDefault(), appointmentStrings.overlapping_cases, clusterSize),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = colors.text
                )
                overflowList.forEach { appt ->
                    val pName = patients.find { it.id == appt.patientId }?.name ?: appt.patientName
                    val timeStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(appt.date))
                    val st = AppointmentsBoardLogic.statusOf(appt.contactStatus)
                    val statLabel = when (st) {
                        BoardStatus.BOOKED -> appointmentStrings.stat_booked
                        BoardStatus.ARRIVED -> appointmentStrings.stat_arrived
                        BoardStatus.CHAIR -> appointmentStrings.stat_chair
                        BoardStatus.DONE -> appointmentStrings.stat_done
                        null -> appt.contactStatus
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                activeApptForSheet = appt
                                overflowClusterSheetAppts = null
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(text = pName, fontWeight = FontWeight.Bold, color = colors.text)
                            Text(text = timeStr, fontSize = 12.sp, color = colors.textMuted)
                        }
                        Text(text = statLabel, fontSize = 12.sp, color = colors.primary)
                    }
                }
            }
        }
    }

    closePrompt?.let { prompt ->
        ClosePreviousVisitBottomSheet(
            olderPatientName = prompt.olderPatientName,
            visitDateStr = prompt.visitDateStr,
            isOlderDay = prompt.isOlderDay,
            appointmentStrings = appointmentStrings,
            onCloseIt = { vm.closePreviousVisitAndSeat(prompt) },
            onLeaveOpen = { vm.leavePreviousVisitOpenAndSeat(prompt) },
            onDismiss = { vm.dismissClosePreviousVisitPrompt() }
        )
    }

    stalePrompt?.let { stale ->
        val locale = if (isArabic) Locale("ar") else Locale.ENGLISH
        val formattedVisitDate = remember(stale.visitDateMillis, isArabic) {
            SimpleDateFormat("dd MMM yyyy · HH:mm", locale).format(Date(stale.visitDateMillis))
        }
        ModalBottomSheet(
            onDismissRequest = { vm.dismissStaleOpenVisitPrompt() },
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
                    text = stringResource(com.aoclinic.R.string.stale_visit_sheet_title),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = colors.text
                )
                Text(
                    text = stale.patientName.ifBlank { appointmentStrings.unknown_patient },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = colors.text
                )
                Text(
                    text = String.format(locale, stringResource(com.aoclinic.R.string.stale_visit_sheet_desc), stale.patientName, formattedVisitDate),
                    fontSize = 14.sp,
                    color = colors.text
                )
                if (stale.openItems.isNotEmpty()) {
                    Text(
                        text = stringResource(com.aoclinic.R.string.stale_visit_open_work_header),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = colors.textMuted
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        stale.openItems.forEach { item ->
                            val procName = getLocalizedProcedureName(item.procedureType, strings)
                            val toothPart = if (item.toothNumber > 0) "#${item.toothNumber}" else appointmentStrings.tooth_general
                            Text(
                                text = "• $toothPart: $procName",
                                fontSize = 13.sp,
                                color = colors.text
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        vm.dismissStaleOpenVisitPrompt()
                        onOpenChart(stale.patientId, stale.visitId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(com.aoclinic.R.string.stale_visit_open_action), fontWeight = FontWeight.Bold, color = colors.onPrimary)
                }
                OutlinedButton(
                    onClick = { vm.dismissStaleOpenVisitPrompt() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.outline)
                ) {
                    Text(stringResource(com.aoclinic.R.string.stale_visit_cancel_action), fontWeight = FontWeight.Bold, color = colors.text)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
}
