package com.aoclinic.ui.screens.procedure.forms

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.ProcedureVm
import com.aoclinic.ui.screens.procedure.*
import kotlinx.coroutines.launch

@Composable
fun ApplianceForm(
    vm: ProcedureVm,
    visitId: String,
    initial: ProcedureDetails.ApplianceDetails?,
    initialCost: Double,
    toothNumber: Int,
    patient: PatientEntity?,
    onStateChange: () -> Unit,
    onSave: (ProcedureDetails.ApplianceDetails, Double, RecordStatus) -> Unit
) {
    var type by remember { mutableStateOf(initial?.type ?: "Space Maintainer") }
    var material by remember { mutableStateOf(initial?.material ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var cost by remember { mutableStateOf(initialCost) }
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        CollapsibleSection(
            icon = "🦷",
            title = "Appliance Details",
            badge = type,
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = type,
                    onValueChange = { type = it; onStateChange() },
                    label = { Text("Appliance Type") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                    )
                )
                
                OutlinedTextField(
                    value = material,
                    onValueChange = { material = it; onStateChange() },
                    label = { Text("Material / Design") },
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
            title = "Notes & Adjustments",
            defaultExpanded = true
        ) {
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it; onStateChange() },
                label = { Text("Notes (Activation, Adjustment)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                minLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                )
            )
        }
        
        ProcedureFinanceSection(vm, cost, emptyList()) { c ->
            cost = c; onStateChange() 
        }

        Button(
            onClick = {
                scope.launch {
                    vm.quickLabOrder(
                        patientId = patient?.id ?: "",
                        patientName = patient?.name ?: "Patient",
                        toothNumber.toString(),
                        workType = "$type ($material)"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
        ) {
            Icon(Icons.Rounded.Science, null)
            Spacer(Modifier.width(8.dp))
            Text("Create Lab Order")
        }
        
        SaveActions(
            onAction = { status -> 
                onSave(ProcedureDetails.ApplianceDetails(type, material, System.currentTimeMillis(), notes, emptyList()), cost, status)
            }
        )
    }
}
