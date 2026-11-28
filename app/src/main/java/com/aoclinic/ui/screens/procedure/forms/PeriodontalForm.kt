package com.aoclinic.ui.screens.procedure.forms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.NoteTemplateEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.ProcedureVm
import com.aoclinic.ui.screens.procedure.*
import com.aoclinic.ui.theme.LocalStrings
import kotlinx.coroutines.launch

@Composable
fun PeriodontalForm(
    vm: ProcedureVm,
    visitId: String,
    initial: ProcedureDetails.PeriodontalDetails?,
    initialCost: Double,
    toothNumber: Int,
    selectedUnits: List<Int>,
    templates: List<NoteTemplateEntity>,
    patient: PatientEntity?,
    onImageClick: (String) -> Unit,
    onStateChange: () -> Unit,
    onSave: (ProcedureDetails.PeriodontalDetails, Double, RecordStatus) -> Unit
) {
    val L = LocalStrings.current
    val xRays = remember { mutableStateListOf<String>().apply { initial?.xRayImages?.let { addAll(it) } } }
    val sessions = vm.procedureDetails.collectAsState().value.sessions
    val scope = rememberCoroutineScope()
    var cost by remember { mutableStateOf(initialCost) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    // State for pocket depths: 6 sites per tooth (Distal-Buccal, Buccal, Mesial-Buccal, Distal-Lingual, Lingual, Mesial-Lingual)
    val pocketDepths = remember { mutableStateMapOf<String, List<Int>>().apply { initial?.pocketDepths?.let { putAll(it) } } }
    // val bop = remember { mutableStateMapOf<String, List<Boolean>>().apply { initial?.bop?.let { putAll(it) } } }
    val mobility = remember { mutableStateMapOf<String, Int>().apply { initial?.mobility?.let { putAll(it) } } }

    val activeTooth = if (selectedUnits.isNotEmpty()) selectedUnits.first().toString() else toothNumber.toString()
    
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        CollapsibleSection(
            icon = "📏",
            title = "Pocket Depths (mm)",
            badge = "6 sites/tooth",
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Buccal Sites
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("DB", "B", "MB").forEachIndexed { i, siteName ->
                        val currentList = pocketDepths[activeTooth] ?: listOf(0, 0, 0, 0, 0, 0)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(siteName, fontSize = 10.sp, color = Color.Gray)
                            OutlinedTextField(
                                value = if (currentList[i] == 0) "" else currentList[i].toString(),
                                onValueChange = { 
                                    val newVal = it.toIntOrNull() ?: 0
                                    val updated = currentList.toMutableList()
                                    updated[i] = newVal
                                    pocketDepths[activeTooth] = updated
                                    onStateChange() 
                                },
                                modifier = Modifier.width(60.dp),
                                textStyle = MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Center, color = Color.White),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                                )
                            )
                        }
                    }
                }

                // Lingual Sites
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("DL", "L", "ML").forEachIndexed { i, siteName ->
                        val idx = i + 3
                        val currentList = pocketDepths[activeTooth] ?: listOf(0, 0, 0, 0, 0, 0)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(siteName, fontSize = 10.sp, color = Color.Gray)
                            OutlinedTextField(
                                value = if (currentList[idx] == 0) "" else currentList[idx].toString(),
                                onValueChange = { 
                                    val newVal = it.toIntOrNull() ?: 0
                                    val updated = currentList.toMutableList()
                                    updated[idx] = newVal
                                    pocketDepths[activeTooth] = updated
                                    onStateChange() 
                                },
                                modifier = Modifier.width(60.dp),
                                textStyle = MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Center, color = Color.White),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                                )
                            )
                        }
                    }
                }
            }
        }

        CollapsibleSection(
            icon = "🦷",
            title = "Mobility Grade",
            badge = "Grade ${mobility[activeTooth] ?: 0}",
            defaultExpanded = true
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Grade", modifier = Modifier.weight(1f), color = Color.White)
                val currentMobility = mobility[activeTooth] ?: 0
                Row {
                    (0..3).forEach { grade ->
                        FilterChip(
                            selected = currentMobility == grade,
                            onClick = { mobility[activeTooth] = grade; onStateChange() },
                            label = { Text(grade.toString()) },
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                    }
                }
            }
        }

        ImagePickerSection("X-Rays / Periapical", xRays, onImagePicked = { uri -> scope.launch { val path = vm.uploadImage(visitId, uri, true); if (path.isNotEmpty()) { xRays.add(path); onStateChange() } } }, onDelete = { xRays.remove(it); onStateChange() }, onImageClick = { onImageClick(it) }, imageMapper = { vm.photoFile(visitId, it) })
        
        CollapsibleSection(
            icon = "📝",
            title = L.clinical_notes,
            defaultExpanded = false
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Notes,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(L.clinical_notes, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), color = Color.White)
                    TemplateSelector(templates) { notes += "\n$it"; onStateChange() }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it; onStateChange() },
                    label = { Text("Clinical Findings") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    minLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                        focusedContainerColor = Color.White.copy(alpha = 0.02f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.02f)
                    )
                )
            }
        }

        SaveActions(
            onAction = { status ->
                onSave(
                    ProcedureDetails.PeriodontalDetails(
                        pocketDepths = pocketDepths.toMap(),
                        mobility = mobility.toMap(),
                        notes = notes,
                        xRayImages = xRays.toList(),
                        sessions = sessions.toList()
                    ),
                    cost, status
                )
            }
        )
    }
}
