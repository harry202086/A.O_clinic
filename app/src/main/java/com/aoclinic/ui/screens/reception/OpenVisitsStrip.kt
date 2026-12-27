package com.aoclinic.ui.screens.reception

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.theme.LocalStrings
import java.util.Locale

@Composable
fun OpenVisitsStrip(
    count: Int,
    oldestVisit: VisitEntity?,
    patientName: String?,
    onClick: () -> Unit
) {
    if (count <= 0) return
    val colors = LocalAppColors.current
    val L = LocalStrings.current.receptionHomeGroup
    val text = String.format(Locale.getDefault(), L.open_visits_strip, count)

    val todayStart = remember { AppointmentsBoardLogic.dayStartOf(System.currentTimeMillis()) }
    val now = System.currentTimeMillis()
    val locale = Locale.getDefault()

    val oldestPatientName = patientName ?: oldestVisit?.patientName ?: ""
    val openedLabel = oldestVisit?.let { AppointmentsBoardLogic.visitOpenedLabel(it.visitDate, todayStart, locale) } ?: ""
    val ageText = oldestVisit?.let {
        AppointmentsBoardLogic.openDurationText(
            it.visitDate,
            now,
            L.open_age_less_than_hour,
            L.open_age_hours_minutes,
            L.open_age_days_hours
        )
    } ?: ""

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.warning.copy(alpha = 0.10f))
            .border(1.dp, colors.warning.copy(alpha = 0.40f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = colors.warning
            )
            if (oldestVisit != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "$oldestPatientName • $openedLabel • $ageText",
                    fontSize = 11.sp,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenVisitsSheet(
    visits: List<VisitEntity>,
    patients: List<PatientEntity>,
    canCloseVisits: Boolean,
    errorMessage: String?,
    onCloseVisit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val L = LocalStrings.current
    val receptionL = L.receptionHomeGroup
    val generalL = L

    var visitToClose by remember { mutableStateOf<String?>(null) }
    val todayStart = remember { AppointmentsBoardLogic.dayStartOf(System.currentTimeMillis()) }
    val locale = Locale.getDefault()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = receptionL.open_visits_title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.text
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    fontSize = 12.sp,
                    color = colors.danger,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(visits, key = { it.id }) { visit ->
                    val patientName = patients.find { it.id == visit.patientId }?.name?.takeIf { it.isNotBlank() }
                        ?: visit.patientName.takeIf { it.isNotBlank() }
                        ?: ""
                    val openedLabel = AppointmentsBoardLogic.visitOpenedLabel(visit.visitDate, todayStart, locale)
                    val openedText = String.format(locale, receptionL.visit_opened_at_format, openedLabel)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceAlt)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = patientName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = openedText,
                                fontSize = 11.sp,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (canCloseVisits) {
                            TextButton(
                                onClick = { visitToClose = visit.id },
                                modifier = Modifier.height(32.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = receptionL.close_visit_action,
                                    fontSize = 12.sp,
                                    color = colors.danger,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    visitToClose?.let { id ->
        AlertDialog(
            onDismissRequest = { visitToClose = null },
            title = {
                Text(
                    text = receptionL.close_visit_action,
                    fontWeight = FontWeight.Bold,
                    color = colors.text
                )
            },
            text = {
                Text(
                    text = receptionL.close_visit_confirm,
                    color = colors.text
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        visitToClose = null
                        onCloseVisit(id)
                    }
                ) {
                    Text(
                        text = receptionL.close_visit_action,
                        color = colors.danger,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { visitToClose = null }
                ) {
                    Text(
                        text = generalL.back,
                        color = colors.textMuted
                    )
                }
            },
            containerColor = colors.surface
        )
    }
}
