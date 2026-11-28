package com.aoclinic.ui.screens.procedure.forms

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aoclinic.data.db.NoteTemplateEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.ProcedureVm
import com.aoclinic.ui.screens.procedure.*
import com.aoclinic.ui.theme.LocalStrings
import kotlinx.coroutines.launch

@Composable
fun BiopsyForm(
    vm: ProcedureVm,
    visitId: String,
    templates: List<NoteTemplateEntity>,
    initial: ProcedureDetails.BiopsyDetails?,
    initialCost: Double,
    toothNumber: Int,
    selectedUnits: List<Int>,
    patient: PatientEntity?,
    onImageClick: (String) -> Unit,
    onStateChange: () -> Unit,
    onSave: (ProcedureDetails.BiopsyDetails, Double, RecordStatus) -> Unit
) {
    val L = LocalStrings.current
    val xRays = remember { mutableStateListOf<String>().apply { initial?.xRayImages?.let { addAll(it) } } }
    val images = remember { mutableStateListOf<String>() }
    val sessions = vm.procedureDetails.collectAsState().value.sessions
    val scope = rememberCoroutineScope()
    var site by remember { mutableStateOf(initial?.site ?: "Tooth #$toothNumber area") }
    var biopsyType by remember { mutableStateOf(initial?.type ?: "Incisional") }
    var labName by remember { mutableStateOf(initial?.labName ?: "") }
    var result by remember { mutableStateOf(initial?.result ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var cost by remember { mutableStateOf(initialCost) }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        CollapsibleSection(
            icon = "📸",
            title = "Procedure Media",
            badge = "${images.size + xRays.size} files",
            defaultExpanded = false
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(1f)) { 
                    ImagePickerSection("Pathology Images", images, { uri -> scope.launch { val path = vm.uploadImage(visitId, uri, false); if (path.isNotEmpty()) { images.add(path); onStateChange() } } }, { images.remove(it); onStateChange() }, onImageClick) { vm.photoFile(visitId, it) } 
                }
                Box(Modifier.weight(1f)) { 
                    ImagePickerSection("X-Rays", xRays, { uri -> scope.launch { val path = vm.uploadImage(visitId, uri, true); if (path.isNotEmpty()) { xRays.add(path); onStateChange() } } }, { xRays.remove(it); onStateChange() }, onImageClick) { vm.photoFile(visitId, it) } 
                }
            }
        }
        
        CollapsibleSection(
            icon = "🔬",
            title = "Procedure Details",
            badge = biopsyType,
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = site,
                    onValueChange = { site = it; onStateChange() },
                    label = { Text("Biopsy Site") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                    )
                )
                
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Incisional", "Excisional", "Punch", "FNAC").forEach { t -> 
                        FilterChip(selected = biopsyType == t, onClick = { biopsyType = t; onStateChange() }, label = { Text(t) }) 
                    }
                }
            }
        }

        CollapsibleSection(
            icon = "📋",
            title = "Lab & Clinical Findings",
            badge = if (result.isNotBlank()) "Result Ready" else "Pending Lab",
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = labName,
                    onValueChange = { labName = it; onStateChange() },
                    label = { Text("Pathology Lab Name") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                    )
                )
                OutlinedTextField(
                    value = result,
                    onValueChange = { result = it; onStateChange() },
                    label = { Text("Lab Result / Diagnosis") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                    )
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it; onStateChange() },
                    label = { Text("Clinical Notes") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                    )
                )
            }
        }

        Button(
            onClick = {
                scope.launch {
                    vm.quickLabOrder(
                        patientId = patient?.id ?: "",
                        patientName = patient?.name ?: "Patient",
                        toothNumbers = if (selectedUnits.size > 1) selectedUnits.joinToString(",") else toothNumber.toString(),
                        workType = "Biopsy ($biopsyType) - $site"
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
                onSave(ProcedureDetails.BiopsyDetails(site, biopsyType, labName, result, notes, selectedUnits, xRays.toList(), sessions.toList()), cost, status)
            }
        )
    }
}
