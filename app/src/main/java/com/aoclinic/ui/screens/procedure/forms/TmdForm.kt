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
fun TmdForm(
    vm: ProcedureVm,
    visitId: String,
    initial: ProcedureDetails.TmdDetails?,
    initialCost: Double,
    patient: PatientEntity?,
    onStateChange: () -> Unit,
    onSave: (ProcedureDetails.TmdDetails, Double, RecordStatus) -> Unit
) {
    var symptoms by remember { mutableStateOf(initial?.symptoms ?: "") }
    var diagnosis by remember { mutableStateOf(initial?.diagnosis ?: "") }
    var splintType by remember { mutableStateOf(initial?.splintType ?: "") }
    var exercise by remember { mutableStateOf(initial?.exerciseAssigned ?: false) }
    var cost by remember { mutableStateOf(initialCost) }
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        CollapsibleSection(
            icon = "🤕",
            title = "Symptoms & Diagnosis",
            badge = diagnosis.ifBlank { "Pending Dx" },
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = symptoms,
                    onValueChange = { symptoms = it; onStateChange() },
                    label = { Text("Symptoms (Clicking, Pain, Deviation)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    minLines = 2,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                    )
                )
                
                OutlinedTextField(
                    value = diagnosis,
                    onValueChange = { diagnosis = it; onStateChange() },
                    label = { Text("Diagnosis") },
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
            icon = "🦷",
            title = "Appliance & Therapy",
            badge = splintType.ifBlank { "No Splint" },
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = splintType,
                    onValueChange = { splintType = it; onStateChange() },
                    label = { Text("Splint Type (Hard, Soft, NTI)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                    )
                )
                
                ExtraCanalToggle("Jaw Exercises Assigned", exercise) { exercise = it; onStateChange() }
            }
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
                        toothNumbers = "TMJ",
                        workType = "Splint: $splintType"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.Science, null)
            Spacer(Modifier.width(8.dp))
            Text("Create Lab Order")
        }
        
        SaveActions(
            onAction = { status -> 
                onSave(ProcedureDetails.TmdDetails(symptoms, diagnosis, splintType, exercise), cost, status)
            }
        )
    }
}
