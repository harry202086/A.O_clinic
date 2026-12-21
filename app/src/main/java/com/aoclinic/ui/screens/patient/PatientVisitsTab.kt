package com.aoclinic.ui.screens.patient

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.PatientFinance
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.VisitWithCalculatedFinance
import com.aoclinic.system.UserProfile
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientVisitsTab(
    visitsWithFinance: List<VisitWithCalculatedFinance>,
    visitRecords: Map<String, List<ToothRecordEntity>> = emptyMap(),
    finance: PatientFinance = PatientFinance(),
    isDoctor: Boolean = true,
    @Suppress("UNUSED_PARAMETER") patientId: String,
    onContinueVisit: (String) -> Unit = {},
    clinicDoctors: List<UserProfile> = emptyList(),
    onOpenProcedure: (String, Int, String, String?) -> Unit = { _, _, _, _ -> },
    onNewVisit: () -> Unit = {}
) {
    val c = LocalAppColors.current
    val L = LocalStrings.current

    var selectedEncounterForDetails by remember { mutableStateOf<VisitWithCalculatedFinance?>(null) }
    var encounterDetailsSheetOpen by remember { mutableStateOf(false) }

    val sortedVisits = remember(visitsWithFinance) {
        visitsWithFinance.sortedByDescending { it.visit.visitDate }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (sortedVisits.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(L.patientGroup.no_visits_yet, color = c.textMuted, fontSize = 14.sp)
                    Button(
                        onClick = onNewVisit,
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(L.patientGroup.new_visit, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 100.dp, top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        text = String.format(Locale.ENGLISH, L.patientGroup.visits_newest_first_format, sortedVisits.size),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textMuted,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                items(sortedVisits) { vwf ->
                    val visit = vwf.visit
                    val records = visitRecords[visit.id] ?: emptyList()
                    val isClosed = visit.isClosed
                    val calculatedDue = vwf.calculatedDue
                    val isCompact = isClosed && calculatedDue <= 0.01

                    val dateFormat = remember { SimpleDateFormat("dd", Locale.ENGLISH) }
                    val monthFormat = remember { SimpleDateFormat("MMM", Locale.ENGLISH) }
                    val timeDateformat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ENGLISH) }

                    val dayNum = dateFormat.format(Date(visit.visitDate))
                    val monthStr = monthFormat.format(Date(visit.visitDate)).uppercase(Locale.ENGLISH)
                    val timeDateStr = timeDateformat.format(Date(visit.visitDate))

                    val providerName = clinicDoctors.find { it.uid == visit.attendingProviderId }?.name

                    if (isCompact) {
                        // Compact line card
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = c.surface,
                            border = BorderStroke(0.5.dp, c.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = c.surfaceAlt,
                                    border = BorderStroke(0.5.dp, c.outline)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(dayNum, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.text)
                                        Text(monthStr, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = c.textMuted)
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${L.patientGroup.visit_number_prefix}${visit.id.take(4)}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = c.text
                                    )
                                    Text(
                                        text = String.format(Locale.ENGLISH, L.patientGroup.procedures_count_format, records.size),
                                        fontSize = 11.sp,
                                        color = c.textMuted
                                    )
                                }

                                Text(
                                    text = "${L.patientGroup.paid_label}: ${vwf.calculatedPaid.toInt()} ${L.general.currency}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = c.success,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    } else {
                        // Full card
                        val borderModifier = if (!isClosed) {
                            Modifier.border(1.5.dp, c.primary, RoundedCornerShape(16.dp))
                        } else {
                            Modifier.border(0.5.dp, c.outline, RoundedCornerShape(16.dp))
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = c.surface,
                            modifier = Modifier.fillMaxWidth().then(borderModifier)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = c.surfaceAlt,
                                        border = BorderStroke(0.5.dp, c.outline)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(dayNum, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                                            Text(monthStr, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textMuted)
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${L.patientGroup.visit_number_prefix}${visit.id.take(4)}",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = c.text
                                            )
                                            val chipColor = if (!isClosed) c.primary else c.textMuted
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = chipColor.copy(0.12f),
                                                border = BorderStroke(0.5.dp, chipColor.copy(0.3f))
                                            ) {
                                                Text(
                                                    text = if (!isClosed) L.patientGroup.open_status else L.patientGroup.closed_status,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = chipColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        Spacer(Modifier.height(2.dp))
                                        val sublineText = if (providerName != null) "$timeDateStr • ${L.patientGroup.doctor_prefix}$providerName" else timeDateStr
                                        Text(
                                            text = sublineText,
                                            fontSize = 11.sp,
                                            color = c.textMuted
                                        )
                                    }
                                }

                                if (visit.complaint.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = c.surfaceAlt,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "\"${visit.complaint}\"",
                                            fontSize = 12.sp,
                                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                            color = c.text,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                }

                                if (records.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        records.forEach { record ->
                                            Surface(
                                                onClick = { onOpenProcedure(visit.id, record.toothNumber, record.procedureType.name, record.id) },
                                                shape = RoundedCornerShape(8.dp),
                                                color = c.surfaceAlt,
                                                border = BorderStroke(0.5.dp, c.outline),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = c.primary.copy(0.12f),
                                                        border = BorderStroke(0.5.dp, c.primary.copy(0.3f))
                                                    ) {
                                                        val toothText = if (record.toothNumber != 0) record.toothNumber.toString() else L.patientGroup.all_badge
                                                        Text(
                                                            text = toothText,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = c.primary,
                                                            fontFamily = FontFamily.Monospace,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }

                                                    Text(
                                                        text = record.procedureType.name.replace("_", " ").lowercase(Locale.ENGLISH),
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = c.text,
                                                        modifier = Modifier.weight(1f)
                                                    )

                                                    if (record.cost > 0.0) {
                                                        Text(
                                                            text = "${record.cost.toInt()} ${L.general.currency}",
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = c.text,
                                                            fontFamily = FontFamily.Monospace
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text("${L.patientGroup.charged_label}: ${vwf.calculatedCost.toInt()}", fontSize = 11.sp, color = c.textMuted)
                                        Text("${L.patientGroup.paid_label}: ${vwf.calculatedPaid.toInt()}", fontSize = 11.sp, color = c.success)
                                    }
                                    val dueColor = if (vwf.calculatedDue > 0.0) c.danger else c.textMuted
                                    Text(
                                        text = "${L.patientGroup.due_label}: ${vwf.calculatedDue.toInt()}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = dueColor
                                    )
                                }

                                if (!isClosed) {
                                    Button(
                                        onClick = {
                                            selectedEncounterForDetails = vwf
                                            encounterDetailsSheetOpen = true
                                            onContinueVisit(visit.id)
                                        },
                                        modifier = Modifier.fillMaxWidth().height(36.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)
                                    ) {
                                        Text(L.patientGroup.continue_btn, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (encounterDetailsSheetOpen && selectedEncounterForDetails != null) {
        EncounterDetailsBottomSheet(
            encounterWithFinance = selectedEncounterForDetails!!,
            patientFinance = finance,
            matchedAppointment = null,
            isDoctor = isDoctor,
            onDismiss = { encounterDetailsSheetOpen = false },
            onSave = {} // read-only in this tab, no database write
        )
    }
}
