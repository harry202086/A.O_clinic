package com.aoclinic.ui.screens.patient

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.PatientFinance
import com.aoclinic.domain.RecordStatus
import com.aoclinic.system.AOFormatter
import com.aoclinic.ui.components.*
import com.aoclinic.ui.screens.PatientProfileUiState
import com.aoclinic.ui.theme.*

@Composable
fun PatientCommandCenterHeader(
    patient: PatientEntity,
    uiState: PatientProfileUiState,
    finance: PatientFinance,
    isDoctor: Boolean,
    onOpenChart: () -> Unit,
    onOpenProcedure: (visitId: String, toothNumber: Int, procedureType: String) -> Unit,
    onScheduleVisit: () -> Unit,
    onAddPayment: () -> Unit,
    onOpenFiles: () -> Unit
) {
    val L = LocalStrings.current
    val activeEncounter = uiState.activeEncounter
    val activeCases = uiState.treatmentCases.filter { !it.isDeleted && it.status.name == "IN_PROGRESS" }
    val upcomingAppts = uiState.appointments.filter { !it.isCompleted && !it.isDeleted }
    
    // Deterministic Active Procedure Selection
    val activeRecords = uiState.records.filter { !it.isDeleted && it.status == RecordStatus.ACTIVE }
    val deterministicActiveRecord = if (activeRecords.size == 1) activeRecords.first() else null

    AOClinicCard(containerColor = Layer1) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. COMPACT PATIENT IDENTITY & STATUS BAR
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(CyanDim, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = Cyan, modifier = Modifier.size(20.dp))
                    }
                    Column {
                        Text(
                            text = patient.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (patient.phone.isNotBlank()) {
                                Text(text = patient.phone, style = MonoStyle.copy(fontSize = 10.sp, color = TextSecondary))
                            }
                            if (patient.gender.isNotBlank()) {
                                Text(text = "· ${patient.gender}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            if (patient.age > 0) {
                                Text(text = "· ${patient.age}y", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                    }
                }

                if (finance.debt > 0.1) {
                    StatusBadge(BadgeStyle.DEBT, "Due: %.0f".format(finance.debt))
                } else {
                    StatusBadge(BadgeStyle.DONE, "Settled")
                }
            }

            // 2. DYNAMIC OPEN CONTEXT & ATTENTION BANNER
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Layer2)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(if (deterministicActiveRecord != null || activeCases.isNotEmpty()) Green else TextTertiary, CircleShape))
                    Text(
                        text = when {
                            deterministicActiveRecord != null -> "In-Progress: Tooth #${deterministicActiveRecord.toothNumber}"
                            activeEncounter.activeVisitWithFinance != null -> "Active Encounter Open"
                            activeCases.isNotEmpty() -> "Active Case in Progress"
                            upcomingAppts.isNotEmpty() -> "Appt: ${AOFormatter.formatDate(upcomingAppts.first().date)}"
                            else -> "No Active Encounter"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (deterministicActiveRecord != null || activeEncounter.activeVisitWithFinance != null) Green else TextSecondary
                    )
                }

                if (deterministicActiveRecord != null) {
                    StatusBadge(BadgeStyle.IN_PROGRESS, "ACTIVE WORK")
                } else if (upcomingAppts.isNotEmpty()) {
                    StatusBadge(BadgeStyle.UPCOMING, upcomingAppts.first().contactStatus)
                }
            }

            // 3. RAPID NEXT ACTIONS (CONTEXT-AWARE, 48DP MIN HIT TARGET)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isDoctor) {
                    if (deterministicActiveRecord != null) {
                        AOClinicButton(
                            onClick = {
                                onOpenProcedure(
                                    deterministicActiveRecord.visitId,
                                    deterministicActiveRecord.toothNumber,
                                    deterministicActiveRecord.procedureType.name
                                )
                            },
                            text = "Resume Treatment",
                            modifier = Modifier.weight(1.2f).height(48.dp)
                        )
                    } else {
                        AOClinicButton(
                            onClick = onOpenChart,
                            text = L.open_chart,
                            modifier = Modifier.weight(1f).height(48.dp)
                        )
                    }
                }
                AOClinicButton(
                    onClick = onScheduleVisit,
                    text = if (isDoctor) "Schedule" else "ميعاد",
                    modifier = Modifier.weight(1f).height(48.dp)
                )
                AOClinicButton(
                    onClick = onAddPayment,
                    text = L.new_payment,
                    modifier = Modifier.weight(1f).height(48.dp)
                )
            }
        }
    }
}
