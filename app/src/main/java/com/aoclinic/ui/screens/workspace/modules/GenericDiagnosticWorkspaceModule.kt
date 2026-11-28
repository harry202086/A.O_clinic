package com.aoclinic.ui.screens.workspace.modules

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.ui.screens.workspace.components.WorkflowAccordionCard

@Composable
fun GenericDiagnosticWorkspaceModule(
    details: ProcedureDetails,
    readOnly: Boolean,
    onDetailsChange: (ProcedureDetails) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (details) {
            is ProcedureDetails.BiopsyDetails -> {
                // STAGE 1: Lesion & Site Identification
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Lesion & Site Identification",
                    badgeText = details.type,
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.site,
                        onValueChange = { onDetailsChange(details.copy(site = it)) },
                        enabled = !readOnly,
                        label = { Text("Biopsy Site (e.g. Lateral Tongue, Buccal Mucosa)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = details.type,
                        onValueChange = { onDetailsChange(details.copy(type = it)) },
                        enabled = !readOnly,
                        label = { Text("Biopsy Type (Incisional / Excisional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // STAGE 2: Pathology Lab Submission
                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Pathology Lab Submission",
                    badgeText = details.labName.ifBlank { "Pending Lab" },
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.labName,
                        onValueChange = { onDetailsChange(details.copy(labName = it)) },
                        enabled = !readOnly,
                        label = { Text("Histopathology Lab Name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // STAGE 3: Pathology Results & Notes
                WorkflowAccordionCard(
                    stageNumber = 3,
                    title = "Pathology Results & Notes",
                    badgeText = if (details.result.isNotBlank()) "Results In" else "Pending Results",
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.result,
                        onValueChange = { onDetailsChange(details.copy(result = it)) },
                        enabled = !readOnly,
                        label = { Text("Pathology Results Summary") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.GeneralProcedureDetails -> {
                // STAGE 1: Procedure Summary
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Procedure Summary",
                    badgeText = details.workType.ifBlank { "General" },
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.workType,
                        onValueChange = { onDetailsChange(details.copy(workType = it)) },
                        enabled = !readOnly,
                        label = { Text("Work Type / Summary") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // STAGE 2: Diagnostic Observations & Follow-Up Plan
                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Diagnostic Observations & Follow-Up Plan",
                    badgeText = if (details.notes.isNotBlank()) "Notes Recorded" else "Pending",
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.notes,
                        onValueChange = { onDetailsChange(details.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Clinical Observations & Follow-up Plan") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            else -> {
                Text("Generic clinical procedure entry.")
            }
        }
    }
}
