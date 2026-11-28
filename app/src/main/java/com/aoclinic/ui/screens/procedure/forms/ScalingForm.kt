package com.aoclinic.ui.screens.procedure.forms

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.data.db.NoteTemplateEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.ProcedureVm
import com.aoclinic.ui.screens.procedure.*
import com.aoclinic.ui.theme.LocalStrings
import kotlinx.coroutines.launch

@Composable
fun ScalingForm(
    vm: ProcedureVm,
    visitId: String,
    templates: List<NoteTemplateEntity>,
    initial: ProcedureDetails.ScalingDetails?,
    initialCost: Double,
    type: ProcedureType,
    selectedUnits: List<Int>,
    toothNumber: Int,
    patient: PatientEntity?,
    onImageClick: (String) -> Unit,
    onStateChange: () -> Unit,
    onSave: (ProcedureDetails.ScalingDetails, Double, RecordStatus) -> Unit
) {
    val L = LocalStrings.current
    val xRays = remember { mutableStateListOf<String>().apply { initial?.xRayImages?.let { addAll(it) } } }
    val images = remember { mutableStateListOf<String>() }
    val sessions = vm.procedureDetails.collectAsState().value.sessions
    val scope = rememberCoroutineScope()
    
    var cost by remember { mutableStateOf(initialCost) }
    
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    val shortcuts = listOf("Supra-gingival", "Sub-gingival", "Polishing", "Root Planing", "Fluoride App")

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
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

        ProcedureFinanceSection(vm, cost, sessions) { c ->
            cost = c
            onStateChange()
        }

        NoteShortcuts(shortcuts, notes) { 
            notes += (if(notes.isEmpty()) "" else ", ") + it
            onStateChange() 
        }

        CollapsibleSection(
            icon = "📝",
            title = L.clinical_notes,
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { 
                    Text(L.clinical_notes, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), color = Color.White)
                    TemplateSelector(templates) { notes += "\n$it"; onStateChange() } 
                }
                
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it; onStateChange() },
                    label = { Text("Scaling & Periodontal Notes") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    minLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                    )
                )
            }
        }

        SaveActions(
            onAction = { status -> 
                onSave(ProcedureDetails.ScalingDetails(notes, selectedUnits, xRays.toList(), sessions.toList()), cost, status)
            }
        )
    }
}
