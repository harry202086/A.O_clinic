package com.aoclinic.ui.screens.procedure.forms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.NoteTemplateEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.ProcedureVm
import com.aoclinic.ui.screens.procedure.*
import com.aoclinic.ui.theme.LocalStrings
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RpdForm(
    vm: ProcedureVm,
    visitId: String,
    templates: List<NoteTemplateEntity>,
    initial: ProcedureDetails.RpdDetails?,
    initialCost: Double,
    selectedUnits: List<Int>,
    patient: PatientEntity?,
    onImageClick: (String) -> Unit,
    onStateChange: () -> Unit,
    onSave: (ProcedureDetails.RpdDetails, Double, RecordStatus) -> Unit
) {
    val L = LocalStrings.current
    val xRays = remember { mutableStateListOf<String>().apply { initial?.xRayImages?.let { addAll(it) } } }
    val images = remember { mutableStateListOf<String>() }
    val sessions = vm.procedureDetails.collectAsState().value.sessions
    val scope = rememberCoroutineScope()
    
    var cost by remember { mutableStateOf(initialCost) }
    
    var design by remember { mutableStateOf(initial?.design ?: "") }
    var kennedyClass by remember { mutableStateOf(initial?.kennedyClass ?: "") }
    var material by remember { mutableStateOf(initial?.frameworkMaterial ?: "CrCo") }
    var shade by remember { mutableStateOf(initial?.teethShade ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    val missingTeeth = remember { mutableStateListOf<Int>().apply { initial?.missingTeeth?.let { addAll(it) } ?: addAll(selectedUnits) } }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        CollapsibleSection(
            icon = "📸",
            title = "Procedure Media",
            badge = "${images.size + xRays.size} files",
            defaultExpanded = false
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(1f)) {
                    ImagePickerSection(
                        label = "Clinical Images",
                        images = images,
                        onImagePicked = { uri -> scope.launch { images.add(vm.uploadImage(visitId, uri, false)); onStateChange() } },
                        onDelete = { images.remove(it); vm.deleteMediaByFileName(visitId, it); onStateChange() },
                        onImageClick = onImageClick,
                        imageMapper = { vm.photoFile(visitId, it) }
                    )
                }
                Box(Modifier.weight(1f)) {
                    ImagePickerSection(
                        label = "X-Rays",
                        images = xRays,
                        onImagePicked = { uri -> scope.launch { val path = vm.uploadImage(visitId, uri, true); if (path.isNotEmpty()) { xRays.add(path); onStateChange() } } },
                        onDelete = { xRays.remove(it); onStateChange() },
                        onImageClick = onImageClick,
                        imageMapper = { vm.photoFile(visitId, it) }
                    )
                }
            }
        }

        CollapsibleSection(
            icon = "🦷",
            title = "RPD Design",
            badge = kennedyClass.ifBlank { "Class not set" },
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Kennedy Classification", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RpdDesign.entries.forEach { k ->
                        val sel = kennedyClass == k.label
                        FilterChip(
                            selected = sel,
                            onClick = { kennedyClass = k.label; onStateChange() },
                            label = { Text(k.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = design,
                    onValueChange = { design = it; onStateChange() },
                    label = { Text("Framework Design Description") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                    )
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = material,
                        onValueChange = { material = it; onStateChange() },
                        label = { Text("Material") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                        )
                    )
                    OutlinedTextField(
                        value = shade,
                        onValueChange = { shade = it; onStateChange() },
                        label = { Text("Teeth Shade") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                        )
                    )
                }
            }
        }

        CollapsibleSection(
            icon = "📝",
            title = L.clinical_notes,
            defaultExpanded = false
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { 
                    Icon(Icons.AutoMirrored.Rounded.Notes, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(L.clinical_notes, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), color = Color.White)
                    TemplateSelector(templates) { notes += "\n$it"; onStateChange() } 
                }
                
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it; onStateChange() },
                    label = { Text("Clinical Notes") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    minLines = 2,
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
                        toothNumbers = missingTeeth.joinToString(","),
                        workType = "RPD: $kennedyClass ($material)"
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
                onSave(
                    ProcedureDetails.RpdDetails(
                        design = design,
                        kennedyClass = kennedyClass,
                        missingTeeth = missingTeeth.toList(),
                        frameworkMaterial = material,
                        teethShade = shade,
                        notes = notes,
                        linkedTeeth = selectedUnits,
                        xRayImages = xRays.toList(),
                        sessions = sessions.toList()
                    ), 
                    cost, status
                )
            }
        )
    }
}
