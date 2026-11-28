package com.aoclinic.ui.screens.procedure.forms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.ProcedureVm
import com.aoclinic.ui.screens.procedure.*

@Composable
fun PrescriptionForm(
    vm: ProcedureVm,
    visitId: String,
    initial: ProcedureDetails.PrescriptionDetails?,
    initialCost: Double,
    patient: PatientEntity?,
    onStateChange: () -> Unit,
    onSave: (ProcedureDetails.PrescriptionDetails, Double, RecordStatus) -> Unit
) {
    val drugs = remember { mutableStateListOf<ProcedureDetails.PrescriptionDetails.DrugEntry>().apply { initial?.drugs?.let { addAll(it) } } }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var cost by remember { mutableStateOf(initialCost) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CollapsibleSection(
            icon = "💊",
            title = "Drug Prescription",
            badge = "${drugs.size} items",
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                drugs.forEachIndexed { index, drug ->
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White.copy(0.05f))) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(drug.name, fontWeight = FontWeight.Bold, color = Color.White)
                                Text("${drug.dose} - ${drug.frequency} for ${drug.duration}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            }
                            IconButton(onClick = { drugs.removeAt(index); onStateChange() }) { Icon(Icons.Default.Delete, null, tint = Color.Red.copy(0.7f)) }
                        }
                    }
                }

                var newName by remember { mutableStateOf("") }
                var newDose by remember { mutableStateOf("") }
                var newFreq by remember { mutableStateOf("") }
                var newDur by remember { mutableStateOf("") }
                
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, Color.White.copy(0.1f)),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            label = { Text("Drug Name") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                            )
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newDose,
                                onValueChange = { newDose = it },
                                label = { Text("Dose") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                                )
                            )
                            OutlinedTextField(
                                value = newFreq,
                                onValueChange = { newFreq = it },
                                label = { Text("Freq") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                                )
                            )
                        }
                        OutlinedTextField(
                            value = newDur,
                            onValueChange = { newDur = it },
                            label = { Text("Duration") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                            )
                        )
                        Button(
                            onClick = { 
                                if(newName.isNotBlank()){ 
                                    drugs.add(ProcedureDetails.PrescriptionDetails.DrugEntry(newName, newDose, newFreq, newDur))
                                    newName=""
                                    newDose=""
                                    newFreq=""
                                    newDur=""
                                    onStateChange() 
                                } 
                            }, 
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) { 
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Add Drug") 
                        }
                    }
                }
            }
        }
        
        ProcedureFinanceSection(vm, cost, emptyList()) { c ->
            cost = c; onStateChange() 
        }
        
        CollapsibleSection(
            icon = "📝",
            title = "Pharmacy Instructions",
            defaultExpanded = true
        ) {
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it; onStateChange() },
                label = { Text("Instructions") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                )
            )
        }

        SaveActions(
            onAction = { status -> onSave(ProcedureDetails.PrescriptionDetails(drugs.toList(), notes), cost, status) }
        )
    }
}
