package com.aoclinic.ui.screens.procedure.forms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import com.aoclinic.data.db.NoteTemplateEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.ProcedureVm
import com.aoclinic.ui.screens.procedure.*
import com.aoclinic.ui.theme.LocalStrings
import kotlinx.coroutines.launch

@Composable
fun ExtractionForm(
    vm: ProcedureVm,
    visitId: String,
    templates: List<NoteTemplateEntity>,
    initial: ProcedureDetails.ExtractionDetails?,
    initialCost: Double,
    type: ProcedureType,
    selectedUnits: List<Int>,
    toothNumber: Int,
    patient: PatientEntity?,
    onImageClick: (String) -> Unit,
    onStateChange: () -> Unit,
    onSave: (ProcedureDetails.ExtractionDetails, Double, RecordStatus) -> Unit
) {
    val L = LocalStrings.current
    val xRays = remember { mutableStateListOf<String>().apply { initial?.xRayImages?.let { addAll(it) } } }
    val images = remember { mutableStateListOf<String>() }
    val sessions = vm.procedureDetails.collectAsState().value.sessions
    val scope = rememberCoroutineScope()
    
    var cost by remember { mutableStateOf(initialCost) }
    
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    val shortcuts = listOf("Simple Ext", "Surgical Ext", "Impacted", "Fractured Root", "Deciduous")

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

        ProcedureFinanceSection(
            vm,
            cost,
            sessions = sessions
        ) { c ->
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
            Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Notes,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(L.clinical_notes, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), color = Color.White)
                }

                TemplateSelector(
                    templates = templates,
                    category = "Surgery",
                    onAddTemplate = { title, content -> vm.upsertNoteTemplate(title, content, "Surgery") },
                    onDeleteTemplate = { id -> vm.deleteNoteTemplate(id) },
                    onSelect = { notes = if (notes.isEmpty()) it else "$notes\n$it"; onStateChange() }
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it; onStateChange() },
                    label = { Text("Extraction Details & Notes") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    minLines = 4,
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
                onSave(ProcedureDetails.ExtractionDetails(notes, selectedUnits, xRays.toList(), sessions.toList()), cost, status)
            }
        )
    }
}
