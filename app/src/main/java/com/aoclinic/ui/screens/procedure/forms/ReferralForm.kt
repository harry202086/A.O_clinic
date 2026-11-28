package com.aoclinic.ui.screens.procedure.forms

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.ProcedureVm
import com.aoclinic.ui.screens.procedure.*

@Composable
fun ReferralForm(
    vm: ProcedureVm,
    visitId: String,
    initial: ProcedureDetails.ReferralDetails?,
    initialCost: Double,
    onStateChange: () -> Unit,
    onSave: (ProcedureDetails.ReferralDetails, Double, RecordStatus) -> Unit
) {
    var hospital by remember { mutableStateOf(initial?.hospital ?: "") }
    var dept by remember { mutableStateOf(initial?.department ?: "") }
    var reason by remember { mutableStateOf(initial?.reason ?: "") }
    var urgency by remember { mutableStateOf(initial?.urgency ?: "Normal") }
    var cost by remember { mutableStateOf(initialCost) }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        CollapsibleSection(
            icon = "🏥",
            title = "Destination Details",
            badge = hospital.ifBlank { "Unspecified" },
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = hospital,
                    onValueChange = { hospital = it; onStateChange() },
                    label = { Text("Target Hospital/Center") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                    )
                )
                OutlinedTextField(
                    value = dept,
                    onValueChange = { dept = it; onStateChange() },
                    label = { Text("Department (e.g. Maxillofacial)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                    )
                )
            }
        }

        CollapsibleSection(
            icon = "📝",
            title = "Clinical Reason",
            defaultExpanded = true
        ) {
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it; onStateChange() },
                label = { Text("Reason for Referral") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                )
            )
        }

        CollapsibleSection(
            icon = "🚨",
            title = "Urgency Level",
            badge = urgency,
            badgeColor = when(urgency) {
                "Urgent" -> Color(0xFFF59E0B)
                "Emergency" -> Color(0xFFEF4444)
                else -> Color.Gray
            },
            defaultExpanded = true
        ) {
            Row(modifier = Modifier.fillMaxWidth()) { 
                listOf("Normal", "Urgent", "Emergency").forEach { u -> 
                    FilterChip(
                        selected = urgency == u, 
                        onClick = { urgency = u; onStateChange() }, 
                        label = { Text(u) }, 
                        modifier = Modifier.padding(end = 8.dp)
                    ) 
                } 
            }
        }
        
        ProcedureFinanceSection(vm, cost, emptyList()) { c ->
            cost = c; onStateChange() 
        }
        
        SaveActions(
            onAction = { status -> 
                onSave(ProcedureDetails.ReferralDetails(hospital, dept, reason, urgency), cost, status)
            }
        )
    }
}
