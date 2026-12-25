package com.aoclinic.ui.screens.appointments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.LocalAppLanguage
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.AppointmentSchedule
import com.aoclinic.ui.components.AOClinicButton
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.theme.v2.resolveIsArabic
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppointmentBookingSheet(
    draft: BookingDraft,
    dayStart: Long,
    window: DayWindow,
    freeSlotStarts: List<Long>,
    patients: List<PatientEntity>,
    planItemRecords: List<ToothRecordEntity>,
    visitById: Map<String, VisitEntity>,
    onDismiss: () -> Unit,
    onCheckClash: (startAt: Long, endAt: Long, onResult: (List<AppointmentEntity>) -> Unit) -> Unit,
    onConfirm: (patientId: String, patientName: String, startAt: Long, durationMinutes: Int, procedureId: String?) -> Unit
) {
    val colors = LocalAppColors.current
    val strings = LocalStrings.current
    val appointmentStrings = strings.appointmentGroup
    val generalStrings = strings.general

    val isArabic = resolveIsArabic(LocalAppLanguage.current, LocalConfiguration.current.locales[0].language)
    val locale = if (isArabic) Locale("ar", "EG") else Locale.ENGLISH

    // Patient state
    val initialPatientInfo = remember(draft.planItem) {
        if (draft.planItem != null) {
            AppointmentsBoardLogic.planItemPatient(draft.planItem, visitById, patients)
        } else {
            Pair("", "")
        }
    }

    var selectedPatientId by remember { mutableStateOf(initialPatientInfo.first) }
    var selectedPatientName by remember { mutableStateOf(initialPatientInfo.second) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchFocused by remember { mutableStateOf(false) }

    // Plan item / Procedure state
    var selectedProcedureId by remember { mutableStateOf(draft.planItem?.id) }

    // Time state
    var selectedStartAt by remember { mutableStateOf<Long?>(draft.startAt) }

    // Duration state
    var durationText by remember { mutableStateOf("30") }
    val durationMinutes = durationText.toIntOrNull()?.let { if (it > 0) it else 30 } ?: 30

    // Clash state
    var clashes by remember { mutableStateOf<List<AppointmentEntity>>(emptyList()) }

    val effectiveStartAt = selectedStartAt
    val effectiveEndAt = remember(effectiveStartAt, durationMinutes) {
        effectiveStartAt?.let { AppointmentSchedule.endAt(it, durationMinutes) }
    }

    LaunchedEffect(effectiveStartAt, durationMinutes) {
        if (effectiveStartAt != null && effectiveEndAt != null) {
            onCheckClash(effectiveStartAt, effectiveEndAt) { result ->
                clashes = result
            }
        } else {
            clashes = emptyList()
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
    val patientPlanItems = remember(selectedPatientId, planItemRecords) {
        if (selectedPatientId.isBlank()) emptyList()
        else planItemRecords.filter { record ->
            AppointmentsBoardLogic.planItemPatient(record, visitById, patients).first == selectedPatientId
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            val dayStr = SimpleDateFormat("EEE d MMM yyyy", locale).format(Date(dayStart))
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
                                                searchQuery = ""
                                                isSearchFocused = false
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
            if (selectedPatientId.isNotBlank() && patientPlanItems.isNotEmpty()) {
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
                        val isNoPlanSelected = selectedProcedureId == null
                        FilterChip(
                            selected = isNoPlanSelected,
                            onClick = { selectedProcedureId = null },
                            label = { Text(appointmentStrings.no_plan_item, fontSize = 12.sp) }
                        )

                        patientPlanItems.forEach { item ->
                            val isSelected = selectedProcedureId == item.id
                            val procLabel = getLocalizedProcedureName(item.procedureType, strings)
                            val toothInfo = if (item.toothNumber > 0) "#${item.toothNumber}" else appointmentStrings.tooth_general
                            val sessText = String.format(Locale.getDefault(), appointmentStrings.session_format, AppointmentsBoardLogic.sessionCount(item))

                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedProcedureId = item.id },
                                label = { Text("$procLabel · $toothInfo · $sessText", fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }

            // Time Selection (if draft carried no fixed startAt)
            if (draft.startAt == null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = appointmentStrings.time_label,
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )

                    if (freeSlotStarts.isEmpty()) {
                        Text(
                            text = appointmentStrings.no_free_slots,
                            fontSize = 12.sp,
                            color = colors.warning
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
                                    onClick = { selectedStartAt = slotTime },
                                    label = { Text(timeLabel, fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }
            }

            // Duration Input
            OutlinedTextField(
                value = durationText,
                onValueChange = { durationText = it.filter { char -> char.isDigit() } },
                label = { Text(appointmentStrings.duration_label) },
                suffix = { Text(appointmentStrings.minutes_format) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(10.dp)
            )

            // End Time Display
            if (effectiveStartAt != null) {
                val endStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(effectiveStartAt + durationMinutes * 60_000L))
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

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val canConfirm = selectedPatientId.isNotBlank() && selectedStartAt != null && clashes.isEmpty()

                AOClinicButton(
                    text = appointmentStrings.confirm_booking,
                    onClick = {
                        val start = selectedStartAt ?: return@AOClinicButton
                        onConfirm(selectedPatientId, selectedPatientName, start, durationMinutes, selectedProcedureId)
                    },
                    enabled = canConfirm,
                    modifier = Modifier.weight(1f)
                )

                TextButton(onClick = onDismiss) {
                    Text(generalStrings.close, color = colors.textMuted)
                }
            }
        }
    }
}
