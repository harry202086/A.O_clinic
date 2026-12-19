package com.aoclinic.ui.screens.workspace.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.domain.ProcedureType
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceUiState
import com.aoclinic.ui.components.clinical.ToothDiagnosisSection
import com.aoclinic.ui.components.clinical.ToothFindingsSection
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
    onOverrideCost: (Double?) -> Unit,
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
                procedureType = uiState.canonicalContext?.procedureType ?: uiState.currentRecord?.procedureType ?: ProcedureType.FILLING,
                canCreate = uiState.canCreate,
                canEdit = uiState.canEdit,
                canDelete = uiState.canDelete,
                canCancelCompleted = uiState.canCancelCompleted,
                isLoading = uiState.isLoading,
                onSaveActive = onSaveActive,
                onComplete = onComplete,
                onCancel = { onCancel(0.0, "") },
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
                    val dateStr = uiState.historicalVisitDate?.let { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it)) } ?: ""
                    val msg = String.format(Locale.US, strings.recorded_on_closed_visit, dateStr)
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            ToothFindingsSection(
                                findings = uiState.findings,
                                toothStates = uiState.toothStates,
                                toothNumber = uiState.canonicalContext?.toothNumber ?: 0
                            )
                            ToothDiagnosisSection(
                                selectedNames = uiState.diagnosisNames.toSet(),
                                readOnly = true,
                                loadError = uiState.diagnosisLoadError
                            )
                            moduleContent()
                        }
                    }
                    1 -> {
                        // Tab 1: Financials & Lab Card
                        FinancialPostingSummaryCard(
                            procedureDetails = uiState.procedureDetails,
                            resolvedCost = uiState.resolvedCost,
                            catalogPrice = uiState.selectedVariant?.price ?: 0.0,
                            manualCostOverride = uiState.manualCostOverride,
                            onOverrideCost = onOverrideCost,
                            totalLabFee = uiState.procedureDetails.sessions.sumOf { it.labFee }
                        )
                    }
                    2 -> {
                        // Tab 2: Treatment Progress (Treatment Sessions & Clinical Chronology)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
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

                                HorizontalDivider()

                                val sessions = uiState.procedureDetails.sessions
                                if (sessions.isEmpty()) {
                                    Text(
                                        text = "No treatment sessions recorded yet.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LocalAppColors.current.textMuted,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                } else {
                                    sessions.forEachIndexed { index, session ->
                                        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(session.date))
                                        val docDisplayName = session.doctorName.takeIf { it.isNotBlank() && !it.startsWith("doc-") && !it.startsWith("usr-") } ?: "Doctor"
                                        
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Session ${index + 1} · $dateStr",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = docDisplayName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = LocalAppColors.current.primary
                                                )
                                            }
                                            if (session.notes.isNotBlank()) {
                                                Text(
                                                    text = session.notes,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = LocalAppColors.current.text
                                                )
                                            }
                                        }

                                        if (index < sessions.size - 1) {
                                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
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
