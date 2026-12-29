package com.aoclinic.ui.screens.workspace.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.screens.workspace.ProcedureEncounterConflictState
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun WorkspaceContextBar(
    canEdit: Boolean,
    encounterConflict: ProcedureEncounterConflictState?,
    validationError: String?,
    showNextAppointmentPrompt: Boolean,
    onSelectAppointment: (String) -> Unit,
    onDismissNextAppointment: () -> Unit,
    onClearError: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Validation Error Banner
        if (!validationError.isNullOrBlank()) {
            Surface(
                color = LocalAppColors.current.danger.copy(alpha = 0.08f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = LocalAppColors.current.danger)
                        Text(
                            text = validationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalAppColors.current.danger
                        )
                    }
                    TextButton(onClick = onClearError) {
                        Text(LocalStrings.current.general.cancel, color = LocalAppColors.current.danger)
                    }
                }
            }
        }

        // P2-02 Encounter Conflict Resolution Banner
        if (encounterConflict != null) {
            Surface(
                color = LocalAppColors.current.primary.copy(alpha = 0.08f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Event, contentDescription = null, tint = LocalAppColors.current.primary)
                        Text(
                            text = "Multiple ARRIVED appointments exist for this patient. Please select the appointment for this procedure:",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = LocalAppColors.current.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    encounterConflict.candidateAppointments.forEach { appt ->
                        Button(
                            onClick = { onSelectAppointment(appt.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                        ) {
                            Text("Appointment ID: #${appt.id.takeLast(6)} (${appt.contactStatus})")
                        }
                    }
                }
            }
        }

        // Read-Only Capability Warning Banner
        if (!canEdit) {
            Surface(
                color = LocalAppColors.current.surfaceAlt,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = LocalAppColors.current.textMuted)
                    Text(
                        text = "Read-Only View: User lacks Capability.PROCEDURE_EDIT.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.textMuted
                    )
                }
            }
        }

        // Next Appointment Prompt
        if (showNextAppointmentPrompt) {
            Surface(
                color = LocalAppColors.current.primary.copy(alpha = 0.08f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = LocalAppColors.current.primary)
                        Text(
                            text = "Procedure Completed! Would you like to schedule a follow-up appointment?",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalAppColors.current.primary
                        )
                    }
                    TextButton(onClick = onDismissNextAppointment) {
                        Text(LocalStrings.current.general.close)
                    }
                }
            }
        }
    }
}
