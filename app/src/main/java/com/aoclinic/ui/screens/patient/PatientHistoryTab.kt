package com.aoclinic.ui.screens.patient

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.LedgerEntryType
import com.aoclinic.domain.TimelineEntry
import com.aoclinic.domain.*
import com.aoclinic.system.AOFormatter
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun PatientHistoryTabShared(
    timelineList: List<TimelineEntry>,
    onOpenProcedure: (visitId: String, toothNumber: Int, procedureType: String, recordId: String?) -> Unit = { _, _, _, _ -> },
    onOpenLab: (patientId: String) -> Unit = {},
    onOpenFinance: (patientId: String) -> Unit = {},
    onOpenAppointment: () -> Unit = {}
) {
    val L = LocalStrings.current
    val (background, surface, surfaceAlt, primary, onPrimary, text, textMuted, success, warning, danger, outline) = LocalAppColors.current

    Box(modifier = Modifier.fillMaxSize()) {
        if (timelineList.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.History, null, modifier = Modifier.size(64.dp), tint = textMuted.copy(alpha = 0.3f))
                    Spacer(Modifier.height(16.dp))
                    Text(text = L.no_visits, color = textMuted)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(timelineList) { entry ->
                    HistoryTabTimelineRow(
                        entry = entry,
                        onOpenProcedure = onOpenProcedure,
                        onOpenLab = onOpenLab,
                        onOpenFinance = onOpenFinance,
                        onOpenAppointment = onOpenAppointment
                    )
                }
            }
        }
    }
}

@Composable
fun HistoryTabTimelineRow(
    entry: TimelineEntry,
    onOpenProcedure: (visitId: String, toothNumber: Int, procedureType: String, recordId: String?) -> Unit = { _, _, _, _ -> },
    onOpenLab: (patientId: String) -> Unit = {},
    onOpenFinance: (patientId: String) -> Unit = {},
    onOpenAppointment: () -> Unit = {}
) {
    val (background, surface, surfaceAlt, primary, onPrimary, text, textMuted, success, warning, danger, outline) = LocalAppColors.current
    val L = LocalStrings.current

    val (color, title, subtitle, clickAction) = when (entry) {
        is TimelineEntry.ProcedureEntry -> {
            val rec = entry.record
            val isRx = rec.procedureType == ProcedureType.DRUG_PRESCRIPTION
            val toothStr = if (isRx) "${L.procedureGroup.rx_marker} ${L.procedureGroup.prescription_label}" else if (rec.toothNumber == 0) L.procedureGroup.general_badge else "${L.procedureGroup.tooth_prefix}${rec.toothNumber}"
            val title = if (isRx) "${L.procedureGroup.prescription_prefix} ${L.procedureGroup.prescription_label}" else "${L.procedureGroup.procedure_prefix} ${rec.procedureType.name.replace("_", " ")}"
            Tuple4(
                rec.procedureType.toChartCategory().resolvedColor(),
                title,
                "$toothStr • Visit #${rec.visitId.take(4)} • ${rec.status}",
                { onOpenProcedure(rec.visitId, rec.toothNumber, rec.procedureType.name, rec.id) }
            )
        }
        is TimelineEntry.FindingEntry -> {
            val rec = entry.record
            val toothStr = if (rec.toothNumber == 0) L.procedureGroup.general_badge else "Tooth #${rec.toothNumber}"
            Tuple4(
                warning,
                "FINDING: ${rec.procedureType.name.replace("_", " ")}",
                "$toothStr • Clinical Observation",
                {}
            )
        }
        is TimelineEntry.ConditionEntry -> {
            val rec = entry.record
            val toothStr = if (rec.toothNumber == 0) L.procedureGroup.general_badge else "Tooth #${rec.toothNumber}"
            Tuple4(
                success,
                "CONDITION: ${rec.procedureType.name.replace("_", " ")}",
                "$toothStr • Clinical State",
                {}
            )
        }
        is TimelineEntry.FactEntry -> {
            val fact = entry.fact
            val isFinding = fact.factType == "CLINICAL_FINDING"
            val color = if (isFinding) warning else success
            val typeName = try {
                if (isFinding) {
                    val match = Regex(""""findingType"\s*:\s*"([^"]+)"""").find(fact.payloadJson)
                    match?.groupValues?.get(1)?.replace("_", " ") ?: "CLINICAL OBSERVATION"
                } else {
                    val match = Regex(""""status"\s*:\s*"([^"]+)"""").find(fact.payloadJson)
                    match?.groupValues?.get(1)?.replace("_", " ") ?: "CLINICAL STATE"
                }
            } catch (_: Exception) {
                if (isFinding) "CLINICAL OBSERVATION" else "CLINICAL STATE"
            }
            val title = if (isFinding) "FINDING: $typeName" else "CONDITION: $typeName"
            val subtitle = "Fact #${fact.id.take(12)} • Source #${fact.sourceRecordId.take(8)}${if (fact.actorId.isNotBlank()) " • Doctor: ${fact.actorId}" else ""}"
            Tuple4(color, title, subtitle, {})
        }
        is TimelineEntry.ExaminationEntry -> {
            val rec = entry.record
            val toothStr = if (rec.toothNumber == 0) L.procedureGroup.general_badge else "Tooth #${rec.toothNumber}"
            Tuple4(
                primary,
                "EXAM: ${rec.procedureType.name.replace("_", " ")}",
                "$toothStr • Assessment",
                {}
            )
        }
        is TimelineEntry.DiagnosticEntry -> {
            val rec = entry.record
            val toothStr = if (rec.toothNumber == 0) L.procedureGroup.general_badge else "Tooth #${rec.toothNumber}"
            Tuple4(
                primary,
                "DIAGNOSTIC: ${rec.procedureType.name.replace("_", " ")}",
                "$toothStr • Diagnostic Procedure",
                {}
            )
        }
        is TimelineEntry.ArtifactEntry -> {
            val rec = entry.record
            Tuple4(
                success,
                "ARTIFACT: ${rec.procedureType.name.replace("_", " ")}",
                "Clinical Record",
                {}
            )
        }
        is TimelineEntry.AppointmentEntry -> {
            val appt = entry.appointment
            Tuple4(
                warning,
                "APPOINTMENT: ${appt.contactStatus}",
                appt.nextStep.ifBlank { "Scheduled Appointment (${AOFormatter.formatDate(appt.date)})" },
                { onOpenAppointment() }
            )
        }
        is TimelineEntry.LabEntry -> {
            val order = entry.order
            Tuple4(
                primary,
                "LAB ORDER: ${order.workType}",
                "Lab: ${order.labName} • Status: ${order.status}",
                { onOpenLab(order.patientId) }
            )
        }
        is TimelineEntry.LedgerEntry -> {
            val leg = entry.entry
            val c = when (leg.type) {
                LedgerEntryType.PAYMENT -> success
                LedgerEntryType.CHARGE -> textMuted
                LedgerEntryType.DISCOUNT -> warning
                LedgerEntryType.REFUND -> danger
                LedgerEntryType.WALLET_IN -> primary
                LedgerEntryType.WALLET_OUT -> danger
            }
            Tuple4(
                c,
                "FINANCE: ${leg.type.name}",
                "${leg.amount.toInt()} EGP • ${leg.note.ifBlank { "Transaction" }}",
                { onOpenFinance(leg.patientId) }
            )
        }
        is TimelineEntry.VisitEntry -> {
            val vis = entry.visit.visit
            Tuple4(
                primary,
                "VISIT: Encounter #${vis.id.take(4)}",
                "Date: ${AOFormatter.formatDate(vis.visitDate)}",
                { onOpenProcedure(vis.id, 0, "GENERAL", null) }
            )
        }
        else -> Tuple4(textMuted, "EVENT", "", {})
    }

    AOClinicRow(
        onClick = clickAction,
        containerColor = surface
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(20.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                Box(Modifier.width(2.dp).height(32.dp).background(color.copy(alpha = 0.2f)))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = title, fontWeight = FontWeight.Bold, color = text, fontSize = 13.sp)
                    Text(
                        text = AOFormatter.formatDate(entry.timestamp),
                        style = MonoStyle.copy(fontSize = 9.sp, color = textMuted)
                    )
                }
                if (subtitle.isNotBlank()) {
                    Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = textMuted)
                }
            }
        }
    }
}

private data class Tuple4<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
