package com.aoclinic.ui.screens.workspace.modules

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.ui.screens.workspace.components.WorkflowAccordionCard
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun TmdWorkspaceModule(
    details: ProcedureDetails.TmdDetails,
    readOnly: Boolean,
    onDetailsChange: (ProcedureDetails.TmdDetails) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // STAGE 1: Diagnostic Evaluation
        WorkflowAccordionCard(
            stageNumber = 1,
            title = "Diagnostic Evaluation",
            badgeText = details.diagnosis.ifBlank { "Evaluation" },
            defaultExpanded = true
        ) {
            OutlinedTextField(
                value = details.symptoms,
                onValueChange = { onDetailsChange(details.copy(symptoms = it)) },
                enabled = !readOnly,
                label = { Text("TMD Symptoms & Joint Pain Observations") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = details.diagnosis,
                onValueChange = { onDetailsChange(details.copy(diagnosis = it)) },
                enabled = !readOnly,
                label = { Text("TMD Clinical Diagnosis") },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // STAGE 2: Occlusal & Splint Therapy
        WorkflowAccordionCard(
            stageNumber = 2,
            title = "Occlusal & Splint Therapy",
            badgeText = details.splintType.ifBlank { "No Splint" },
            defaultExpanded = true
        ) {
            OutlinedTextField(
                value = details.splintType,
                onValueChange = { onDetailsChange(details.copy(splintType = it)) },
                enabled = !readOnly,
                label = { Text("Occlusal Splint Type (e.g. Michigan Splint, NTI Guard)") },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // STAGE 3: Functional Rehabilitation
        WorkflowAccordionCard(
            stageNumber = 3,
            title = "Functional Rehabilitation",
            badgeText = if (details.exerciseAssigned) "Exercises Assigned" else "None",
            defaultExpanded = true
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text("Home Exercises Assigned", style = MaterialTheme.typography.bodyMedium)
                    Text("Jaw stretching & physical therapy protocol", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                }
                Switch(
                    checked = details.exerciseAssigned,
                    enabled = !readOnly,
                    onCheckedChange = { onDetailsChange(details.copy(exerciseAssigned = it)) }
                )
            }
        }
    }
}
