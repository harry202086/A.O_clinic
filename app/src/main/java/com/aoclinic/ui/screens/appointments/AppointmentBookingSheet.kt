package com.aoclinic.ui.screens.appointments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.LocalAppLanguage
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.TreatmentCaseEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.AppointmentSchedule
import com.aoclinic.domain.ProcedureType
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.theme.v2.resolveIsArabic
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppointmentBookingSheet(
    draft: BookingDraft,
    initialDayStart: Long,
    patients: List<PatientEntity>,
    planItemRecords: List<ToothRecordEntity>,
    visitById: Map<String, VisitEntity>,
    caseById: Map<String, TreatmentCaseEntity>,
    allAppointments: List<AppointmentEntity>,
    errorMessage: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onCheckClash: (startAt: Long, endAt: Long, onResult: (List<AppointmentEntity>) -> Unit) -> Unit,
    onConfirm: (patientId: String, patientName: String, startAt: Long, durationMinutes: Int, procedureId: String?, reason: String) -> Unit
) {
    val colors = LocalAppColors.current
    val strings = LocalStrings.current
    val appointmentStrings = strings.appointmentGroup
    val generalStrings = strings.general

    val isArabic = resolveIsArabic(LocalAppLanguage.current, LocalConfiguration.current.locales[0].language)
    val locale = if (isArabic) Locale("ar", "EG") else Locale.ENGLISH

    val now = System.currentTimeMillis()
    val todayStart = AppointmentsBoardLogic.dayStartOf(now)
    val days = remember(todayStart) { AppointmentsBoardLogic.dayStarts(todayStart) }
    var selectedDayStart by remember {
        mutableLongStateOf(
            AppointmentsBoardLogic.initialBookingDay(initialDayStart, days, allAppointments, todayStart, now) ?: initialDayStart
        )
    }

    val dayApps = remember(allAppointments, selectedDayStart) {
        AppointmentsBoardLogic.dayAppointments(allAppointments, selectedDayStart)
    }

    val window = remember(dayApps) {
        AppointmentsBoardLogic.windowFor(dayApps)
    }

    val freeIndexes = AppointmentsBoardLogic.freeSlotIndexes(dayApps, window)
    val bookableIndexes = AppointmentsBoardLogic.bookableIndexes(freeIndexes, selectedDayStart, window, now, selectedDayStart == todayStart)
    val freeSlotStarts = bookableIndexes.map { AppointmentsBoardLogic.slotStartMillis(selectedDayStart, it, window) }
    val dayState = AppointmentsBoardLogic.dayState(dayApps, selectedDayStart, todayStart, now)

    // Patient state
    var selectedPatientId by remember { mutableStateOf("") }
    var selectedPatientName by remember { mutableStateOf("") }
    var patientPickedManually by remember { mutableStateOf(false) }

    LaunchedEffect(draft.planItem, draft.patientId, visitById, caseById, patients, allAppointments) {
        if (!draft.patientId.isNullOrBlank()) {
            selectedPatientId = draft.patientId
            selectedPatientName = patients.find { it.id == draft.patientId }?.name ?: ""
            return@LaunchedEffect
        }
        val item = draft.planItem ?: return@LaunchedEffect
        if (patientPickedManually) return@LaunchedEffect
        val (id, name) = AppointmentsBoardLogic.planItemPatient(item, visitById, caseById, patients, allAppointments, appointmentStrings.unknown_patient)
        if (name.isNotBlank() && name != appointmentStrings.unknown_patient) {
            selectedPatientId = id
            selectedPatientName = name
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var isSearchFocused by remember { mutableStateOf(false) }

    // Plan item / Procedure state
    var selectedProcedureId by remember { mutableStateOf(draft.planItem?.id) }

    // Reason state (when no plan item is chosen)
    var reasonText by remember { mutableStateOf("") }

    // Time state
    var selectedStartAt by remember { mutableStateOf<Long?>(draft.startAt) }

    // Duration state (four choices: 30, 60, 90, 120 minutes)
    var selectedDurationMinutes by remember { mutableIntStateOf(30) }

    // Clash state
    var clashes by remember { mutableStateOf<List<AppointmentEntity>>(emptyList()) }
    var clashRequest by remember { mutableIntStateOf(0) }

    val effectiveStartAt = selectedStartAt
    val effectiveEndAt = remember(effectiveStartAt, selectedDurationMinutes) {
        effectiveStartAt?.let { AppointmentSchedule.endAt(it, selectedDurationMinutes) }
    }

    LaunchedEffect(effectiveStartAt, selectedDurationMinutes) {
        val token = ++clashRequest
        if (effectiveStartAt == null || effectiveEndAt == null) {
            clashes = emptyList()
            return@LaunchedEffect
        }
        onCheckClash(effectiveStartAt, effectiveEndAt) { result ->
            if (token == clashRequest) {
                clashes = result
            }
        }
    }

    // Patient filtering
    val filteredPatients = remember(searchQuery, patients) {
        if (searchQuery.length < 2) emptyList()
        else patients.filter {
            it.name.contains(searchQuery, ignoreCase = true) || it.phone.contains(searchQuery)
        }.take(5)
    }

    // Patient's plan items
    val patientPlanItems = remember(selectedPatientId, planItemRecords, allAppointments, visitById, caseById) {
        if (selectedPatientId.isBlank()) emptyList()
        else AppointmentsBoardLogic.planItems(planItemRecords, allAppointments, now, visitById, caseById).filter { record ->
            AppointmentsBoardLogic.planItemPatient(record, visitById, caseById, patients, allAppointments, appointmentStrings.unknown_patient).first == selectedPatientId
        }
    }

    LaunchedEffect(selectedPatientId, patientPlanItems) {
        if (selectedPatientId.isNotBlank() && draft.planItem == null) {
            if (patientPlanItems.size == 1) {
                selectedProcedureId = patientPlanItems.first().id
            } else if (patientPlanItems.isEmpty()) {
                selectedProcedureId = null
            }
        }
    }

    val canConfirm = selectedPatientId.isNotBlank() && selectedStartAt != null && clashes.isEmpty()

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Title
            val dayStr = SimpleDateFormat("EEE d MMM yyyy", locale).format(Date(selectedDayStart))
            val timeStr = selectedStartAt?.let { SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(it)) } ?: ""
            val titleText = if (timeStr.isNotBlank()) {
                "${appointmentStrings.booking_title} · $dayStr $timeStr"
            } else {
                "${appointmentStrings.booking_title} · $dayStr"
            }

            Text(
                text = titleText,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = colors.text
            )

            // Scrollable Content Column
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Patient Selection
                if (selectedPatientId.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = selectedPatientName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.text
                            )
                        }

                        TextButton(
                            onClick = {
                                selectedPatientId = ""
                                selectedPatientName = ""
                                selectedProcedureId = null
                                onClearError()
                            }
                        ) {
                            Text(generalStrings.edit, fontSize = 12.sp, color = colors.primary)
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                isSearchFocused = true
                                onClearError()
                            },
                            label = { Text(appointmentStrings.search_patient) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )

                        if (filteredPatients.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.surfaceAlt,
                                border = BorderStroke(0.5.dp, colors.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    filteredPatients.forEach { patient ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    selectedPatientId = patient.id
                                                    selectedPatientName = patient.name
                                                    patientPickedManually = true
                                                    searchQuery = ""
                                                    isSearchFocused = false
                                                    onClearError()
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(patient.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.text)
                                            Text(patient.phone, fontSize = 12.sp, color = colors.textMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Plan Items Row (if patient selected)
                if (selectedPatientId.isNotBlank()) {
                    if (patientPlanItems.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = appointmentStrings.plan_item,
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                patientPlanItems.forEach { item ->
                                    val isSelected = selectedProcedureId == item.id
                                    val procName = getLocalizedProcedureName(item.procedureType, strings)
                                    val lineText = AppointmentsBoardLogic.formatSessionLine(item, null, procName, appointmentStrings)

                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            selectedProcedureId = item.id
                                            onClearError()
                                        },
                                        label = { Text(lineText, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val isNoPlanSelected = selectedProcedureId == null
                            FilterChip(
                                selected = isNoPlanSelected,
                                onClick = {
                                    selectedProcedureId = null
                                    onClearError()
                                },
                                label = { Text(appointmentStrings.no_plan_item, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                // Reason Field (only when no plan item is chosen and patient has no plan items)
                if (selectedProcedureId == null && patientPlanItems.isEmpty()) {
                    OutlinedTextField(
                        value = reasonText,
                        onValueChange = {
                            reasonText = it
                            onClearError()
                        },
                        label = { Text(appointmentStrings.reason_label) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                // Time & Day Selection
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Day Row (7 chips) - drawn unconditionally
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        days.forEach { dayStart ->
                            val isSelected = dayStart == selectedDayStart
                            val isToday = dayStart == todayStart

                            AppointmentDayChip(
                                dayStart = dayStart,
                                isSelected = isSelected,
                                isToday = isToday,
                                todayLabel = appointmentStrings.today,
                                locale = locale,
                                onClick = {
                                    selectedDayStart = dayStart
                                    selectedStartAt = null
                                    onClearError()
                                }
                            )
                        }
                    }

                    Text(
                        text = appointmentStrings.time_label,
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )

                    if (freeSlotStarts.isEmpty()) {
                        val emptyMsg = when (dayState) {
                            AppointmentsBoardLogic.BookingDayState.OVER -> appointmentStrings.booking_day_over
                            AppointmentsBoardLogic.BookingDayState.FULL -> appointmentStrings.booking_day_full
                            AppointmentsBoardLogic.BookingDayState.OPEN -> appointmentStrings.no_free_slots
                        }
                        val emptyColor = when (dayState) {
                            AppointmentsBoardLogic.BookingDayState.OVER -> colors.textMuted
                            AppointmentsBoardLogic.BookingDayState.FULL -> colors.warning
                            AppointmentsBoardLogic.BookingDayState.OPEN -> colors.textMuted
                        }
                        Text(
                            text = emptyMsg,
                            fontSize = 12.sp,
                            color = emptyColor
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            freeSlotStarts.forEach { slotTime ->
                                val isSelected = selectedStartAt == slotTime
                                val timeLabel = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(slotTime))

                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedStartAt = slotTime
                                        onClearError()
                                    },
                                    label = { Text(timeLabel, fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }

                // Duration Choices (four options: 30, 60, 90, 120 minutes)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = appointmentStrings.duration_label,
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )

                    val durationOptions = listOf(
                        30 to appointmentStrings.duration_30,
                        60 to appointmentStrings.duration_60,
                        90 to appointmentStrings.duration_90,
                        120 to appointmentStrings.duration_120
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        durationOptions.forEach { (mins, label) ->
                            val isSelected = selectedDurationMinutes == mins
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedDurationMinutes = mins
                                    onClearError()
                                },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                // End Time Display
                if (effectiveStartAt != null) {
                    val endStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(effectiveStartAt + selectedDurationMinutes * 60_000L))
                    Text(
                        text = String.format(Locale.getDefault(), appointmentStrings.end_at_format, endStr),
                        fontSize = 12.sp,
                        color = colors.textMuted
                    )
                }

                // Clash Warning
                if (clashes.isNotEmpty()) {
                    val firstClash = clashes.first()
                    val clashTime = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(firstClash.date))
                    Text(
                        text = String.format(Locale.getDefault(), appointmentStrings.clash_format, firstClash.patientName, clashTime),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.danger
                    )
                }

                // Silent Disabled Confirm Hint
                if (!canConfirm && clashes.isEmpty()) {
                    val missingMsg = if (selectedPatientId.isBlank()) {
                        appointmentStrings.need_patient
                    } else if (selectedStartAt == null) {
                        appointmentStrings.need_time
                    } else ""
                    if (missingMsg.isNotBlank()) {
                        Text(
                            text = missingMsg,
                            fontSize = 12.sp,
                            color = colors.textMuted
                        )
                    }
                }

                if (errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.danger.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            fontSize = 12.sp,
                            color = colors.danger,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Actions Pinned at Bottom
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val start = selectedStartAt ?: return@Button
                        val finalReason = if (selectedProcedureId != null) {
                            val rec = patientPlanItems.find { it.id == selectedProcedureId }
                            if (rec != null) getLocalizedProcedureName(rec.procedureType, strings) else ""
                        } else {
                            reasonText.trim()
                        }
                        onConfirm(selectedPatientId, selectedPatientName, start, selectedDurationMinutes, selectedProcedureId, finalReason)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(48.dp),
                    enabled = canConfirm
                ) {
                    Text(appointmentStrings.confirm_booking, color = colors.onPrimary, fontWeight = FontWeight.Bold)
                }

                TextButton(onClick = onDismiss) {
                    Text(generalStrings.close, color = colors.textMuted)
                }
            }
        }
    }
}
