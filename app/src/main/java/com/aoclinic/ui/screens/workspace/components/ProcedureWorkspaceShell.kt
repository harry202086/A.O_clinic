package com.aoclinic.ui.screens.workspace.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.domain.ProcedureType
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceUiState
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProcedureWorkspaceShell(
    uiState: ProcedureWorkspaceUiState,
    onBack: () -> Unit,
    onSelectAppointment: (String) -> Unit,
    onDismissNextAppointment: () -> Unit,
    onClearError: () -> Unit,
    onSaveActive: () -> Unit,
    onComplete: () -> Unit,
    onCancel: (Double, String) -> Unit,
    onReactivate: () -> Unit,
    onOpenPrescription: (() -> Unit)? = null,
    moduleContent: @Composable () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = {
            Column {
                WorkspaceHeaderBar(
                    patientName = uiState.patient?.name ?: "",
                    toothNumber = uiState.canonicalContext?.toothNumber ?: 0,
                    units = uiState.canonicalContext?.units ?: emptyList(),
                    visitDateStr = uiState.visit?.visitDate?.let { 
                        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it))
                    } ?: "Today",
                    caseId = uiState.canonicalContext?.treatmentCaseId,
                    procedureType = uiState.canonicalContext?.procedureType ?: ProcedureType.FILLING,
                    recordStatus = uiState.currentRecord?.status,
                    syncStatus = uiState.syncStatus,
                    onBack = onBack
                )

                WorkspaceContextBar(
                    isCostLocked = uiState.isCostLocked,
                    resolvedCost = uiState.resolvedCost,
                    canEdit = uiState.canEdit,
                    encounterConflict = uiState.encounterConflict,
                    validationError = uiState.validationError,
                    showNextAppointmentPrompt = uiState.showNextAppointmentPrompt,
                    onSelectAppointment = onSelectAppointment,
                    onDismissNextAppointment = onDismissNextAppointment,
                    onClearError = onClearError
                )

                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Clinical Details") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Financials & Lab") }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Treatment Progress") }
                    )
                }
            }
        },
        bottomBar = {
            WorkspaceActionBar(
                recordStatus = uiState.currentRecord?.status,
                canCreate = uiState.canCreate,
                canEdit = uiState.canEdit,
                canDelete = uiState.canDelete,
                canCancelCompleted = uiState.canCancelCompleted,
                isLoading = uiState.isLoading,
                onSaveActive = onSaveActive,
                onComplete = onComplete,
                onCancel = onCancel,
                onReactivate = onReactivate
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (uiState.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
            ) {
                if (uiState.isFromHistoricalLookup) {
                    val strings = LocalStrings.current
                    val isArabic = (strings == ArabicStrings) || (strings.save == "حفظ")
                    val dateStr = uiState.historicalVisitDate?.let { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it)) } ?: ""
                    val msg = if (isArabic) "مسجل بتاريخ $dateStr · الزيارة دي مقفولة" else "Recorded on $dateStr · this visit is closed"
                    Surface(
                        color = LocalAppColors.current.surfaceAlt,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalAppColors.current.textMuted,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                val L = com.aoclinic.ui.theme.LocalStrings.current
                if (onOpenPrescription != null) {
                    OutlinedButton(
                        onClick = onOpenPrescription,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Description, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(L.prescription, fontWeight = FontWeight.Bold)
                    }
                }

                when (selectedTab) {
                    0 -> {
                        // Tab 0: Active Clinical Module Form
                        Box(modifier = Modifier.padding(16.dp)) {
                            moduleContent()
                        }
                    }
                    1 -> {
                        // Tab 1: Financials & Lab Card (Read-Only Financial Projection)
                        FinancialPostingSummaryCard(
                            procedureDetails = uiState.procedureDetails,
                            resolvedCost = uiState.resolvedCost,
                            isCostLocked = uiState.isCostLocked,
                            totalLabFee = uiState.procedureDetails.sessions.sumOf { it.labFee }
                        )
                    }
                    2 -> {
                        // Tab 2: Treatment Progress (Treatment Sessions & Clinical Chronology)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Treatment Progress",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Treatment Sessions & Clinical Chronology",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalAppColors.current.textMuted
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Clinical event created: ${
                                        uiState.currentRecord?.creationTimestamp?.let {
                                            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(it))
                                        } ?: "New"
                                    }",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalAppColors.current.textMuted
                                )
                                Text(
                                    text = "Database updated: ${
                                        uiState.currentRecord?.updatedAt?.let {
                                            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(it))
                                        } ?: "Not saved"
                                    }",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalAppColors.current.textMuted
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Encounter-Scoped Sessions Recorded: ${uiState.procedureDetails.sessions.size}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                if (uiState.procedureDetails.sessions.isEmpty()) {
                                    Text(
                                        text = "No treatment progress recorded yet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocalAppColors.current.textMuted
                                    )
                                } else {
                                    val groupedSessions = uiState.procedureDetails.sessions.sortedBy { it.date }.groupBy { it.visitId }
                                    groupedSessions.forEach { (visitId, sessions) ->
                                        Card(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "Encounter / Visit ID: ${visitId.ifBlank { "Current Visit" }}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = LocalAppColors.current.primary
                                                )
                                                sessions.forEachIndexed { idx, session ->
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = "Session #${idx + 1} — Doctor: ${session.doctorName.ifBlank { session.doctorId.ifBlank { "Attending Doctor" } }}",
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            text = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(session.date)),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = LocalAppColors.current.textMuted
                                                        )
                                                    }
                                                    if (session.notes.isNotBlank()) {
                                                        Text(
                                                            text = "Clinical Notes: ${session.notes}",
                                                            style = MaterialTheme.typography.bodyMedium
                                                        )
                                                    }
                                                    if (!session.clinicalSnapshotJson.isNullOrBlank()) {
                                                        Text(
                                                            text = "Clinical Snapshot: ${session.clinicalSnapshotJson}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = LocalAppColors.current.textMuted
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
                }
            }
        }
    }
}
