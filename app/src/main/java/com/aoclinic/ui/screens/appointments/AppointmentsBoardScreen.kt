package com.aoclinic.ui.screens.appointments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.LocalAppLanguage
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.AppointmentSchedule
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.scheduledEnd
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.DetailTopBar
import com.aoclinic.ui.screens.AssistantAppointmentsVm
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.theme.v2.resolveIsArabic
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppointmentsBoardScreen(
    onBack: () -> Unit,
    onOpenProcedure: (patientId: String, appointmentId: String?) -> Unit,
    onBookSlot: () -> Unit,
    vm: AssistantAppointmentsVm = hiltViewModel()
) {
    val colors = LocalAppColors.current
    val strings = LocalStrings.current
    val appointmentStrings = strings.appointmentGroup
    val generalStrings = strings.general

    val isArabic = resolveIsArabic(LocalAppLanguage.current, LocalConfiguration.current.locales[0].language)

    val userProfile by vm.userProfile.collectAsState()
    val isDoctor = userProfile?.role == UserRole.OWNER || userProfile?.role == UserRole.SPECIALIST

    val allApps by vm.allAppointmentsFlow().collectAsState(initial = emptyList())
    val planItemRecords by vm.planItemRecords.collectAsState()
    val patients by vm.patients.collectAsState()
    val balances by vm.balances.collectAsState()

    val now = remember { System.currentTimeMillis() }
    val todayStart = remember(now) { AppointmentsBoardLogic.dayStartOf(now) }
    var selectedDayStart by remember { mutableLongStateOf(todayStart) }

    val days = remember(todayStart) {
        (0 until 7).map { todayStart + it * 24 * 60 * 60 * 1000L }
    }

    val selectedDayApps = remember(allApps, selectedDayStart) {
        AppointmentsBoardLogic.dayAppointments(allApps, selectedDayStart)
    }

    val counters = remember(selectedDayApps) {
        AppointmentsBoardLogic.counters(selectedDayApps)
    }

    val waitingApps = remember(selectedDayApps, selectedDayStart, todayStart) {
        if (selectedDayStart == todayStart) {
            selectedDayApps.filter { it.contactStatus == "ARRIVED" }
        } else {
            emptyList()
        }
    }

    val planItems = remember(planItemRecords, allApps, now) {
        AppointmentsBoardLogic.planItems(planItemRecords, allApps, now)
    }

    var activeApptForSheet by remember { mutableStateOf<AppointmentEntity?>(null) }

    Scaffold(
        containerColor = colors.background,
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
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
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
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

            // 3. Four counters in one row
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

            // 4. Waiting room card (Only when selected day is today)
            if (selectedDayStart == todayStart) {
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
                        Text(
                            text = appointmentStrings.waiting_room,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textMuted
                        )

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
                            waitingApps.forEachIndexed { index, appt ->
                                val patientName = patients.find { it.id == appt.patientId }?.name ?: appt.patientName
                                val procedureLabel = appt.nextStep.ifBlank {
                                    val type = runCatching { ProcedureType.valueOf(appt.procedureId ?: "") }.getOrNull()
                                    if (type != null) getLocalizedProcedureName(type, strings) else ""
                                }
                                val waitedMin = AppointmentsBoardLogic.minutesWaited(appt.arrivedAt, now)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = patientName,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.text
                                        )
                                        if (procedureLabel.isNotBlank()) {
                                            Text(
                                                text = procedureLabel,
                                                fontSize = 12.sp,
                                                color = colors.textMuted
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = String.format(Locale.getDefault(), appointmentStrings.minutes_format, waitedMin),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.warning
                                        )
                                        Button(
                                            onClick = { vm.markSeated(appt.id) },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text(appointmentStrings.start_now, fontSize = 12.sp, color = colors.onPrimary)
                                        }
                                    }
                                }

                                if (index < waitingApps.size - 1) {
                                    HorizontalDivider(color = colors.outline.copy(alpha = 0.5f), thickness = 0.5.dp)
                                }
                            }
                        }
                    }
                }
            }

            // 5. Needs-booking card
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

                    if (planItems.isNotEmpty()) {
                        planItems.forEachIndexed { index, record ->
                            val patientName = patients.find { it.id == record.visitId }?.name
                                ?: allApps.find { it.patientId == record.visitId || it.id == record.visitId }?.patientName
                                ?: ""
                            val procName = getLocalizedProcedureName(record.procedureType, strings)
                            val toothInfo = if (record.toothNumber > 0) "#${record.toothNumber}" else appointmentStrings.tooth_general
                            val sessCount = AppointmentsBoardLogic.sessionCount(record)
                            val sessionText = String.format(Locale.getDefault(), appointmentStrings.session_format, sessCount)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    if (patientName.isNotBlank()) {
                                        Text(
                                            text = patientName,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.text
                                        )
                                    }
                                    Text(
                                        text = "$procName · $toothInfo · $sessionText",
                                        fontSize = 12.sp,
                                        color = colors.textMuted
                                    )
                                }

                                Button(
                                    onClick = onBookSlot,
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text(appointmentStrings.book, fontSize = 12.sp, color = colors.onPrimary)
                                }
                            }

                            if (index < planItems.size - 1) {
                                HorizontalDivider(color = colors.outline.copy(alpha = 0.5f), thickness = 0.5.dp)
                            }
                        }
                    }
                }
            }

            // 6. Colour legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val legendItems = listOf(
                    colors.primary to appointmentStrings.stat_booked,
                    colors.warning to appointmentStrings.stat_arrived,
                    colors.primary to appointmentStrings.stat_chair,
                    colors.textMuted to appointmentStrings.stat_done
                )
                legendItems.forEach { (dotColor, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    }
                }
            }

            // 7 & 8. Timeline card (Grid & Blocks)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(0.5.dp, colors.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(832.dp)
                ) {
                    // Grid lines & times
                    (0 until AppointmentsBoardLogic.SLOT_COUNT).forEach { idx ->
                        val topOffset = (idx * AppointmentsBoardLogic.SLOT_HEIGHT_DP).dp
                        val slotStart = AppointmentsBoardLogic.slotStartMillis(selectedDayStart, idx)
                        val timeStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(slotStart))

                        // Gutter time
                        Text(
                            text = timeStr,
                            fontSize = 11.sp,
                            color = colors.textMuted,
                            modifier = Modifier.offset(x = 4.dp, y = topOffset + 2.dp)
                        )

                        // Boundary line
                        HorizontalDivider(
                            modifier = Modifier.offset(y = topOffset),
                            color = colors.outline.copy(alpha = 0.6f),
                            thickness = 1.dp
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

                    // Appointment Blocks
                    selectedDayApps.forEach { appt ->
                        val status = AppointmentsBoardLogic.statusOf(appt.contactStatus) ?: return@forEach
                        val topDp = AppointmentsBoardLogic.topDp(appt.date, selectedDayStart)
                        val heightDp = AppointmentsBoardLogic.heightDp(appt.durationMinutes)

                        val bgColor = when (status) {
                            BoardStatus.BOOKED -> colors.surfaceAlt
                            BoardStatus.ARRIVED -> colors.warning.copy(alpha = 0.12f)
                            BoardStatus.CHAIR -> colors.primary
                            BoardStatus.DONE -> colors.surface
                        }
                        val borderColor = when (status) {
                            BoardStatus.ARRIVED -> colors.warning
                            BoardStatus.CHAIR -> colors.primary
                            else -> colors.outline
                        }
                        val startBorderColor = when (status) {
                            BoardStatus.ARRIVED -> colors.warning
                            BoardStatus.DONE -> colors.textMuted
                            else -> colors.primary
                        }
                        val textColor = when (status) {
                            BoardStatus.CHAIR -> colors.onPrimary
                            BoardStatus.DONE -> colors.textMuted
                            else -> colors.text
                        }
                        val blockAlpha = if (status == BoardStatus.DONE) 0.55f else 1f

                        Surface(
                            modifier = Modifier
                                .offset(x = 46.dp, y = topDp.dp)
                                .fillMaxWidth()
                                .padding(end = 12.dp)
                                .height(heightDp.dp)
                                .alpha(blockAlpha)
                                .clickable { activeApptForSheet = appt },
                            shape = RoundedCornerShape(10.dp),
                            color = bgColor,
                            border = BorderStroke(0.5.dp, borderColor)
                        ) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                // 4dp Start Border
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
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val pName = patients.find { it.id == appt.patientId }?.name ?: appt.patientName
                                        Text(
                                            text = pName,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = textColor
                                        )
                                        val tagLabel = when (status) {
                                            BoardStatus.BOOKED -> appointmentStrings.stat_booked
                                            BoardStatus.ARRIVED -> appointmentStrings.stat_arrived
                                            BoardStatus.CHAIR -> appointmentStrings.stat_chair
                                            BoardStatus.DONE -> appointmentStrings.stat_done
                                        }
                                        Text(
                                            text = tagLabel,
                                            fontSize = 11.sp,
                                            color = textColor
                                        )
                                    }

                                    // Line 2: Time
                                    val startStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(appt.date))
                                    val endStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(appt.scheduledEnd()))
                                    Text(
                                        text = "$startStr–$endStr",
                                        fontSize = 12.sp,
                                        color = if (status == BoardStatus.CHAIR) textColor else colors.textMuted
                                    )

                                    // Line 3: Role Split
                                    if (isDoctor) {
                                        val procType = runCatching { ProcedureType.valueOf(appt.procedureId ?: "") }.getOrNull()
                                        val procLabel = if (procType != null) getLocalizedProcedureName(procType, strings) else appt.nextStep
                                        Text(
                                            text = procLabel,
                                            fontSize = 12.sp,
                                            color = if (status == BoardStatus.CHAIR) textColor else colors.textMuted
                                        )
                                    } else {
                                        val due = balances[appt.patientId] ?: 0.0
                                        val balText = if (due > 0.0) {
                                            String.format(Locale.getDefault(), appointmentStrings.balance_due, String.format(Locale.getDefault(), "%.0f %s", due, generalStrings.currency))
                                        } else {
                                            appointmentStrings.balance_paid
                                        }
                                        Text(
                                            text = balText,
                                            fontSize = 12.sp,
                                            color = if (status == BoardStatus.CHAIR) textColor else colors.textMuted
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

    // Modal Bottom Sheet
    activeApptForSheet?.let { appt ->
        val status = AppointmentsBoardLogic.statusOf(appt.contactStatus)
        val pName = patients.find { it.id == appt.patientId }?.name ?: appt.patientName
        val startStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(appt.date))
        val endStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(appt.scheduledEnd()))
        val procType = runCatching { ProcedureType.valueOf(appt.procedureId ?: "") }.getOrNull()
        val procLabel = if (procType != null) getLocalizedProcedureName(procType, strings) else appt.nextStep

        ModalBottomSheet(
            onDismissRequest = { activeApptForSheet = null },
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = pName,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.text
                )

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
                    if (procLabel.isNotBlank()) {
                        Text(
                            text = procLabel,
                            fontSize = 13.sp,
                            color = colors.text
                        )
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

                    TextButton(onClick = { activeApptForSheet = null }) {
                        Text(generalStrings.close, color = colors.textMuted)
                    }
                }
            }
        }
    }
}
