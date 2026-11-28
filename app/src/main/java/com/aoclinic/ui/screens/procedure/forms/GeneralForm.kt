package com.aoclinic.ui.screens.procedure.forms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
fun GeneralForm(
    vm: ProcedureVm,
    visitId: String,
    initial: ProcedureDetails.GeneralProcedureDetails?,
    initialCost: Double,
    type: ProcedureType,
    selectedUnits: List<Int>,
    toothNumber: Int,
    templates: List<NoteTemplateEntity>,
    patient: PatientEntity?,
    onImageClick: (String) -> Unit,
    onStateChange: () -> Unit,
    onSave: (ProcedureDetails.GeneralProcedureDetails, Double, RecordStatus) -> Unit
) {
    val L = LocalStrings.current
    val xRays = remember { mutableStateListOf<String>().apply { initial?.xRayImages?.let { addAll(it) } } }
    val images = remember { mutableStateListOf<String>() }
    val sessions = vm.procedureDetails.collectAsState().value.sessions
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var cost by remember { mutableStateOf(initialCost) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var deductLabFromWallet by remember { mutableStateOf(false) }
    
    val shortcuts = listOf("Follow-up", "Check-up", "Emergency", "Normal Healing", "Needs Crown")
    val toothDisplay = if (selectedUnits.isNotEmpty()) selectedUnits.joinToString(",") else toothNumber.toString()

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
        
        if (patient != null) {
            val labFeeSum = sessions.sumOf { it.labFee }
            
            if (labFeeSum > 0) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AccountBalanceWallet, null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Deduct Lab Fee from Wallet", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.7f))
                    }
                    Switch(
                        checked = deductLabFromWallet,
                        onCheckedChange = { 
                            deductLabFromWallet = it
                            onStateChange()
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF10B981))
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            vm.quickLabOrder(
                                patientId = patient.id,
                                patientName = patient.name,
                                toothNumbers = toothDisplay,
                                workType = "${type.name}",
                                cost = labFeeSum,
                                deductFromWallet = deductLabFromWallet
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.Science, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Lab Order")
                }
            }
        }

        NoteShortcuts(shortcuts, notes) { 
            notes = if(notes.isEmpty()) it else "$notes, $it"
            onStateChange() 
        }
        
        CollapsibleSection(
            icon = "📝",
            title = L.clinical_notes,
            badge = type.name,
            defaultExpanded = true
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.Notes, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(L.clinical_notes, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), color = Color.White)
                }

                TemplateSelector(
                    templates = templates,
                    category = "General",
                    onAddTemplate = { title, content -> vm.upsertNoteTemplate(title, content, "General") },
                    onDeleteTemplate = { id -> vm.deleteNoteTemplate(id) },
                    onSelect = { notes = if (notes.isEmpty()) it else "$notes\n$it"; onStateChange() }
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it; onStateChange() },
                    label = { Text("Clinical Notes") },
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
                onSave(ProcedureDetails.GeneralProcedureDetails(type.name, notes, selectedUnits, xRays.toList(), sessions.toList()), cost, status)
            }
        )
    }
}
