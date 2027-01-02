package com.aoclinic.ui.screens.appointments

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.LocalAppLanguage
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.TreatmentCaseEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.ProcedureType
import com.aoclinic.ui.screens.getLocalizedProcedureName
import com.aoclinic.ui.theme.AppointmentStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.theme.v2.resolveIsArabic
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max

@Composable
fun ChairCard(
    appt: AppointmentEntity,
    patients: List<PatientEntity>,
    toothRecords: List<ToothRecordEntity>,
    visitById: Map<String, VisitEntity>,
    caseById: Map<String, TreatmentCaseEntity>,
    appointmentStrings: AppointmentStrings,
    strings: com.aoclinic.ui.theme.AppStrings,
    now: Long,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val isArabic = resolveIsArabic(LocalAppLanguage.current, LocalConfiguration.current.locales[0].language)
    val locale = if (isArabic) Locale("ar", "EG") else Locale.ENGLISH

    val pName = patients.find { it.id == appt.patientId }?.name ?: appt.patientName

    // Metadata line
    val record: ToothRecordEntity? = toothRecords.find { it.id == appt.procedureId }
    val procLabel = if (record != null) getLocalizedProcedureName(record.procedureType, strings) else appt.nextStep
    val seatTimeStr = appt.seatedAt?.let { SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(it)) }
    val toothPart = if (record != null && record.toothNumber > 0) "#${record.toothNumber}" else null
    val painPart = if (record != null && AppointmentsBoardLogic.hasPain(record)) appointmentStrings.pain_flag else null

    val patientRecords = AppointmentsBoardLogic.patientRecords(appt.patientId, toothRecords, visitById, caseById)
    val currentVisitId = visitById.values.find { it.objectiveId == appt.id }?.id
    val procResolver: (ProcedureType) -> String = { type -> getLocalizedProcedureName(type, strings) }
    val sessionLines = AppointmentsBoardLogic.patientSessionLines(patientRecords, currentVisitId, appointmentStrings, procResolver)
    val sessionLineStr = sessionLines.firstOrNull() ?: ""

    val metadataParts = listOfNotNull(seatTimeStr, sessionLineStr.ifBlank { null }, procLabel.ifBlank { null }, toothPart, painPart)
    val metadataLine = metadataParts.joinToString(" · ")

    // Calculations
    val seatedAt = appt.seatedAt
    val bookedMinutes = appt.durationMinutes
    val elapsedMs = seatedAt?.let { (now - it).coerceAtLeast(0L) }
    val elapsedMinutes = elapsedMs?.let { (it / 60_000L).toInt() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceAlt
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, start = 14.dp, end = 14.dp, bottom = 14.dp)
        ) {
            // Header block (Small label + Name + Metadata + Chevron)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    Text(
                        text = appointmentStrings.now_on_chair_label,
                        fontSize = 9.5.sp,
                        lineHeight = 16.1.sp,
                        fontWeight = FontWeight.W700,
                        letterSpacing = 0.6.sp,
                        color = colors.primary
                    )
                    Text(
                        text = pName,
                        fontSize = 18.sp,
                        lineHeight = 24.3.sp,
                        fontWeight = FontWeight.W700,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (metadataLine.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = metadataLine,
                            fontSize = 12.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.W500,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Counter & Tag Row (if seatedAt != null)
            if (seatedAt != null && elapsedMs != null && elapsedMinutes != null) {
                Spacer(modifier = Modifier.height(9.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(31.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    // Start Side: Tag (Remaining or Overdue) - only if bookedMinutes > 0
                    if (bookedMinutes > 0) {
                        if (elapsedMinutes > bookedMinutes) {
                            val overdueMins = elapsedMinutes - bookedMinutes
                            val overdueText = String.format(locale, appointmentStrings.chair_overdue_format, overdueMins)
                            Text(
                                text = overdueText,
                                fontSize = 11.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.W600,
                                letterSpacing = 0.2.sp,
                                color = colors.warning
                            )
                        } else {
                            val remainingMins = max(0, bookedMinutes - elapsedMinutes)
                            val remainingText = String.format(locale, appointmentStrings.chair_remaining_format, remainingMins)
                            Text(
                                text = remainingText,
                                fontSize = 11.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.W600,
                                letterSpacing = 0.2.sp,
                                color = colors.primary
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    // End Side: Counter group
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        if (elapsedMs < 60_000L) {
                            Text(
                                text = appointmentStrings.now_label,
                                fontSize = 27.sp,
                                fontWeight = FontWeight.W700,
                                letterSpacing = (-0.5).sp,
                                color = colors.text
                            )
                        } else {
                            Text(
                                text = elapsedMinutes.toString(),
                                fontSize = 27.sp,
                                fontWeight = FontWeight.W700,
                                letterSpacing = (-0.5).sp,
                                color = colors.text
                            )
                            Text(
                                text = appointmentStrings.short_minute_unit,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.W600,
                                color = colors.text
                            )
                            if (bookedMinutes > 0) {
                                Spacer(modifier = Modifier.width(4.dp))
                                val ofTargetText = String.format(locale, appointmentStrings.chair_of_duration_format, bookedMinutes)
                                Text(
                                    text = ofTargetText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.W600,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                }

                // Progress Bar (only if bookedMinutes > 0)
                if (bookedMinutes > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val progressFraction = if (elapsedMs < 60_000L) {
                        0f
                    } else if (elapsedMinutes > bookedMinutes) {
                        1f
                    } else {
                        (elapsedMinutes.toFloat() / bookedMinutes.toFloat()).coerceIn(0f, 1f)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.surface)
                    ) {
                        if (progressFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction = progressFraction)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(colors.primary)
                            )
                        }
                    }
                }
            }
        }
    }
}
