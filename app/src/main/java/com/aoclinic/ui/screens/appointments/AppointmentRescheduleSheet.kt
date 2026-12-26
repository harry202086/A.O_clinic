package com.aoclinic.ui.screens.appointments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import com.aoclinic.ui.theme.AppointmentStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.theme.v2.resolveIsArabic
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppointmentRescheduleSheet(
    draft: RescheduleDraft,
    strings: AppointmentStrings,
    allAppointments: List<AppointmentEntity>,
    errorMessage: String? = null,
    onClearError: () -> Unit = {},
    onDismiss: () -> Unit,
    onDefer: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val colors = LocalAppColors.current

    val isArabic = resolveIsArabic(LocalAppLanguage.current, LocalConfiguration.current.locales[0].language)
    val locale = if (isArabic) Locale("ar", "EG") else Locale.ENGLISH

    val now = System.currentTimeMillis()
    val todayStart = AppointmentsBoardLogic.dayStartOf(now)
    var selectedDayStart by remember { mutableLongStateOf(todayStart) }

    val days = remember(todayStart) {
        AppointmentsBoardLogic.dayStarts(todayStart)
    }

    var selectedStartAt by remember { mutableStateOf<Long?>(null) }

    // Recompute slots for selected day, filtering out draft's cancelled appointment
    val dayApps = remember(allAppointments, selectedDayStart, draft.appointmentId) {
        val filtered = allAppointments.filter { it.id != draft.appointmentId }
        AppointmentsBoardLogic.dayAppointments(filtered, selectedDayStart)
    }

    val window = remember(dayApps) {
        AppointmentsBoardLogic.windowFor(dayApps)
    }

    val freeIndexes = AppointmentsBoardLogic.freeSlotIndexes(dayApps, window)
    val bookableIndexes = AppointmentsBoardLogic.bookableIndexes(freeIndexes, selectedDayStart, window, now, selectedDayStart == todayStart)
    val slotStarts = bookableIndexes.map { AppointmentsBoardLogic.slotStartMillis(selectedDayStart, it, window) }

    val originalTimeStr = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(draft.originalDate))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Title & Patient Info
            Text(
                text = strings.reschedule_title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.text
            )

            Text(
                text = "${draft.patientName} · $originalTimeStr",
                fontSize = 12.sp,
                color = colors.textMuted
            )

            // Red Strip
            val stripText = if (draft.cancelReasonCode == "DOCTOR") {
                strings.reschedule_strip_doctor
            } else {
                strings.reschedule_strip_patient
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.danger.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stripText,
                    fontSize = 12.sp,
                    color = colors.danger,
                    modifier = Modifier.padding(12.dp)
                )
            }

            // Day Row (7 chips)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                days.forEach { dayStart ->
                    val isSelected = dayStart == selectedDayStart
                    val isToday = dayStart == todayStart

                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 58.dp)
                            .clickable {
                                selectedDayStart = dayStart
                                selectedStartAt = null
                                onClearError()
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) colors.primary else colors.surface,
                        border = BorderStroke(1.dp, if (isSelected) colors.primary else colors.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            val topText = if (isToday) strings.today else SimpleDateFormat("EEE d", locale).format(Date(dayStart))
                            Text(
                                text = topText,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) colors.onPrimary else colors.text
                            )
                        }
                    }
                }
            }

            // Free slots FlowRow
            if (slotStarts.isEmpty()) {
                Text(
                    text = strings.no_free_slots,
                    fontSize = 12.sp,
                    color = colors.textMuted
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    slotStarts.forEach { slotTime ->
                        val isSelected = selectedStartAt == slotTime
                        val timeLabel = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(slotTime))

                        Surface(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 76.dp)
                                .height(40.dp)
                                .clickable {
                                    selectedStartAt = slotTime
                                    onClearError()
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) colors.primary else colors.surface,
                            border = BorderStroke(1.dp, if (isSelected) colors.primary else colors.outline)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text(
                                    text = timeLabel,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) colors.onPrimary else colors.text
                                )
                            }
                        }
                    }
                }
            }

            // Error Message (when present)
            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.danger.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        fontSize = 12.sp,
                        color = colors.danger,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            // Confirm Button
            Button(
                onClick = {
                    selectedStartAt?.let { slotStart ->
                        onConfirm(slotStart)
                    }
                },
                enabled = selectedStartAt != null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    disabledContainerColor = colors.primary.copy(alpha = 0.3f)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = strings.confirm_new_appointment,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onPrimary
                )
            }

            // Defer Button
            TextButton(
                onClick = onDefer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
            ) {
                Text(
                    text = strings.defer_to_needs_booking,
                    fontSize = 12.sp,
                    color = colors.textMuted
                )
            }
        }
    }
}
