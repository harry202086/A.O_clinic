package com.aoclinic.ui.screens.workspace.modules

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.ui.screens.workspace.components.WorkflowAccordionCard

@Composable
fun ReferralWorkspaceModule(
    details: ProcedureDetails.ReferralDetails,
    readOnly: Boolean,
    onDetailsChange: (ProcedureDetails.ReferralDetails) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // STAGE 1: Destination Facility
        WorkflowAccordionCard(
            stageNumber = 1,
            title = "Destination Facility",
            badgeText = details.hospital.ifBlank { "Destination" },
            defaultExpanded = true
        ) {
            OutlinedTextField(
                value = details.hospital,
                onValueChange = { onDetailsChange(details.copy(hospital = it)) },
                enabled = !readOnly,
                label = { Text("Target Hospital / Clinic Center") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = details.department,
                onValueChange = { onDetailsChange(details.copy(department = it)) },
                enabled = !readOnly,
                label = { Text("Department / Specialty (e.g. Maxillofacial, Endodontics)") },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // STAGE 2: Triage & Clinical Reason
        WorkflowAccordionCard(
            stageNumber = 2,
            title = "Triage & Clinical Reason",
            badgeText = details.urgency,
            defaultExpanded = true
        ) {
            Text(text = "Referral Urgency Triage", style = MaterialTheme.typography.labelLarge)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf("Normal", "Urgent", "Emergency").forEach { urg ->
                    FilterChip(
                        selected = details.urgency.equals(urg, ignoreCase = true),
                        enabled = !readOnly,
                        onClick = { onDetailsChange(details.copy(urgency = urg)) },
                        label = { Text(urg) }
                    )
                }
            }

            OutlinedTextField(
                value = details.reason,
                onValueChange = { onDetailsChange(details.copy(reason = it)) },
                enabled = !readOnly,
                label = { Text("Referral Reason & Clinical Summary") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
