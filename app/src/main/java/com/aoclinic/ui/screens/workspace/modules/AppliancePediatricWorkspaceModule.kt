package com.aoclinic.ui.screens.workspace.modules

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.ui.screens.workspace.components.WorkflowAccordionCard
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun AppliancePediatricWorkspaceModule(
    details: ProcedureDetails.ApplianceDetails,
    readOnly: Boolean,
    onDetailsChange: (ProcedureDetails.ApplianceDetails) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // STAGE 1: Appliance & Procedure Selection
        WorkflowAccordionCard(
            stageNumber = 1,
            title = "Appliance & Procedure Selection",
            badgeText = details.type.ifBlank { "Unspecified" },
            defaultExpanded = true
        ) {
            OutlinedTextField(
                value = details.type,
                onValueChange = { onDetailsChange(details.copy(type = it)) },
                enabled = !readOnly,
                label = { Text("Appliance Type (e.g. Space Maintainer, Nance Appliance)") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = details.material,
                onValueChange = { onDetailsChange(details.copy(material = it)) },
                enabled = !readOnly,
                label = { Text("Appliance Material (e.g. Band & Loop, Acrylic)") },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // STAGE 2: Maintenance & Activation
        WorkflowAccordionCard(
            stageNumber = 2,
            title = "Maintenance & Activation",
            badgeText = "Follow-up",
            defaultExpanded = false
        ) {
            Text(
                text = "Track activation dates and orthodontic wire adjustments.",
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppColors.current.textMuted
            )
        }

        // STAGE 3: Pediatric & Preventive Notes
        WorkflowAccordionCard(
            stageNumber = 3,
            title = "Pediatric & Preventive Notes",
            badgeText = if (details.notes.isNotBlank()) "Notes Recorded" else "Pending",
            defaultExpanded = true
        ) {
            OutlinedTextField(
                value = details.notes,
                onValueChange = { onDetailsChange(details.copy(notes = it)) },
                enabled = !readOnly,
                label = { Text("Pediatric Management & Patient Behavior Notes") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
