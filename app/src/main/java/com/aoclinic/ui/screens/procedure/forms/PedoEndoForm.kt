package com.aoclinic.ui.screens.procedure.forms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.aoclinic.ui.theme.AOClinicText
import androidx.compose.ui.unit.dp
import com.aoclinic.data.db.NoteTemplateEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.ProcedureVm
import com.aoclinic.ui.screens.procedure.*
import com.aoclinic.ui.theme.LocalStrings
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PedoEndoForm(
    title: String,
    vm: ProcedureVm,
    visitId: String,
    templates: List<NoteTemplateEntity>,
    initial: ProcedureDetails?,
    initialCost: Double,
    selectedUnits: List<Int>,
    materials: List<String>,
    onImageClick: (String) -> Unit,
    onStateChange: () -> Unit,
    onSave: (ProcedureDetails, Double, RecordStatus) -> Unit
) {
    val L = LocalStrings.current
    val xRays = remember { mutableStateListOf<String>().apply { initial?.xRayImages?.let { addAll(it) } } }
    val images = remember { mutableStateListOf<String>() }
    val sessions = vm.procedureDetails.collectAsState().value.sessions
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var cost by remember { mutableStateOf(initialCost) }
    
    var material by remember { mutableStateOf(when(initial) { 
        is ProcedureDetails.PulpotomyDetails -> initial.material
        is ProcedureDetails.PulpectomyDetails -> initial.material
        is ProcedureDetails.VitalPulpDetails -> initial.material
        else -> "" 
    }) }
    
    var notes by remember { mutableStateOf(when(initial) { 
        is ProcedureDetails.PulpotomyDetails -> initial.notes
        is ProcedureDetails.PulpectomyDetails -> initial.notes
        is ProcedureDetails.VitalPulpDetails -> initial.notes
        else -> "" 
    }) }
    
    val shortcuts = listOf("Vital", "Necrotic", "Abscess", "Pulpitis", "Symptomatic")

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        CollapsibleSection(
            icon = "📸",
            title = "Procedure Media",
            badge = "${images.size + xRays.size} files",
            defaultExpanded = false
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(1f)) {
                    ImagePickerSection("Procedure Images", images, { uri -> scope.launch { images.add(vm.uploadImage(visitId, uri, false)); onStateChange() } }, { images.remove(it); vm.deleteMediaByFileName(visitId, it); onStateChange() }, onImageClick) { vm.photoFile(visitId, it) }
                }
                Box(Modifier.weight(1f)) {
                    ImagePickerSection("Procedure X-Rays", xRays, onImagePicked = { uri -> scope.launch { val path = vm.uploadImage(visitId, uri, true); if (path.isNotEmpty()) { xRays.add(path); onStateChange() } } }, onDelete = { xRays.remove(it); onStateChange() }, onImageClick = { onImageClick(it) }, imageMapper = { vm.photoFile(visitId, it) })
                }
            }
        }
        
        val pedoType = if (title.contains("Pulpotomy")) ProcedureType.PULPOTOMY else if (title.contains("Pulpectomy")) ProcedureType.PULPECTOMY else ProcedureType.PEDO_GEN
        
        NoteShortcuts(shortcuts, notes) { 
            notes = if(notes.isEmpty()) it else "$notes, $it"
            onStateChange()
        }

        CollapsibleSection(
            icon = "📝",
            title = L.clinical_notes,
            badge = material.ifBlank { if(L.save=="حفظ") "لم يحدد" else "None" },
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                    label = { Text("Clinical Notes") },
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

                Text("Materials Used", fontWeight = FontWeight.Bold, color = Color.White)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { 
                    materials.forEach { m -> 
                        val isSelected = material.contains(m)
                        FilterChip(
                            selected = isSelected, 
                            onClick = { 
                                material = if (isSelected) material.split(", ").filter { it != m }.joinToString(", ") 
                                           else if (material.isEmpty()) m 
                                           else "$material, $m"
                                onStateChange() 
                            }, 
                            label = { Text(m) }
                        ) 
                    } 
                }

                OutlinedTextField(
                    value = material,
                    onValueChange = { material = it; onStateChange() },
                    label = { Text(L.other_materials) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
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
                val details = if (title == "Pulpotomy") ProcedureDetails.PulpotomyDetails(material, notes, selectedUnits, xRays.toList(), sessions.toList()) 
                              else if (title == "VPT") ProcedureDetails.VitalPulpDetails(material, notes, selectedUnits, xRays.toList(), sessions.toList()) 
                              else ProcedureDetails.PulpectomyDetails(material, notes, selectedUnits, xRays.toList(), sessions.toList())
                onSave(details, cost, status)
            }
        )
    }
}
