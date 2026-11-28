package com.aoclinic.ui.screens.procedure.forms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.scale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
fun FillingForm(
    vm: ProcedureVm,
    visitId: String,
    templates: List<NoteTemplateEntity>,
    initial: ProcedureDetails.FillingDetails?,
    initialCost: Double,
    toothNumber: Int,
    selectedUnits: List<Int>,
    onImageClick: (String) -> Unit,
    onStateChange: () -> Unit,
    onBack: () -> Unit,
    onSave: (ProcedureDetails.FillingDetails, Double, RecordStatus) -> Unit
) {
    val L = LocalStrings.current
    val xRays = remember { mutableStateListOf<String>().apply { initial?.xRayImages?.let { addAll(it) } } }
    val images = remember { mutableStateListOf<String>() }
    val sessions = vm.procedureDetails.collectAsState().value.sessions
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    
    var cost by remember { mutableStateOf(initialCost) }
    
    var material by remember { mutableStateOf(initial?.material ?: FillingMaterial.COMPOSITE) }
    var cariesDepth by remember { mutableStateOf(initial?.cariesDepth ?: CariesDepth.ENAMEL) }
    var shade by remember { mutableStateOf(initial?.shade ?: "") }
    var baseUsed by remember { mutableStateOf(initial?.baseUsed ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var isDme by remember { mutableStateOf(initial?.dme ?: false) }
    val surfaces = remember { mutableStateListOf<String>().apply { initial?.surfaces?.let { addAll(it) } } }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    
    val isAnterior = toothNumber in 11..13 || toothNumber in 21..23 || toothNumber in 31..33 || toothNumber in 41..43 ||
                     toothNumber in 51..53 || toothNumber in 61..63 || toothNumber in 71..73 || toothNumber in 81..83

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
                        label = "Procedure Images",
                        images = images,
                        onImagePicked = { uri -> scope.launch { images.add(vm.uploadImage(visitId, uri, false)); onStateChange() } },
                        onDelete = { images.remove(it); vm.deleteMediaByFileName(visitId, it); onStateChange() },
                        onImageClick = onImageClick,
                        imageMapper = { vm.photoFile(visitId, it) }
                    )
                }
                Box(Modifier.weight(1f)) {
                    ImagePickerSection(
                        label = "Procedure X-Rays",
                        images = xRays,
                        onImagePicked = { uri -> scope.launch { val path = vm.uploadImage(visitId, uri, true); if (path.isNotEmpty()) { xRays.add(path); onStateChange() } } },
                        onDelete = { xRays.remove(it); onStateChange() },
                        onImageClick = onImageClick,
                        imageMapper = { vm.photoFile(visitId, it) }
                    )
                }
            }
        }

        // Material Selector
        CollapsibleSection(
            icon = "🎨",
            title = if(L.save=="حفظ") "المادة المستخدمة" else "Material",
            badge = material.label,
            badgeColor = when(material) {
                FillingMaterial.COMPOSITE -> Color(0xFF38BDF8)
                FillingMaterial.AMALGAM -> Color(0xFF94A3B8)
                FillingMaterial.GIC -> Color(0xFF10B981)
                FillingMaterial.RESIN_CEMENT -> Color(0xFFA78BFA)
                FillingMaterial.IRM -> Color(0xFFF59E0B)
            },
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FillingMaterial.entries.forEach { mat ->
                    val sel = material == mat
                    val variant = vm.availableVariants.collectAsState().value.find { it.variant == mat.variant }
                    val matColor = when(mat) {
                        FillingMaterial.COMPOSITE -> Color(0xFF38BDF8)
                        FillingMaterial.AMALGAM -> Color(0xFF94A3B8)
                        FillingMaterial.GIC -> Color(0xFF10B981)
                        FillingMaterial.RESIN_CEMENT -> Color(0xFFA78BFA)
                        FillingMaterial.IRM -> Color(0xFFF59E0B)
                    }
                    Surface(
                        onClick = {
                            material = mat
                            onStateChange()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = if (sel) matColor.copy(.08f) else Color.White.copy(.03f),
                        border = BorderStroke(1.dp, if (sel) matColor.copy(.35f) else Color.White.copy(.07f))
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(Modifier.size(10.dp).background(matColor, CircleShape))
                            Text(
                                mat.label,
                                color = if (sel) Color.White else Color.Gray,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (variant != null && variant.price > 0) {
                                Text(
                                    "${variant.price.toInt()} ${if(L.save=="حفظ") "ج" else "EGP"}",
                                    color = if (sel) matColor else Color(0xFF3A5070),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (sel) Text("✓", color = matColor, fontWeight = FontWeight.Black, fontSize = 14.sp)
                        }
                    }
                }

                // Caries Depth
                Spacer(Modifier.height(12.dp))
                Text(
                    if(L.save=="حفظ") "عمق التسوس" else "Caries Depth",
                    color = Color(0xFF3A5070), fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CariesDepth.entries.forEach { depth ->
                        val sel = cariesDepth == depth
                        val col = when(depth) {
                            CariesDepth.ENAMEL -> Color(0xFF10B981)
                            CariesDepth.DENTIN -> Color(0xFFF59E0B)
                            CariesDepth.NEAR_PULP -> Color(0xFFEF4444)
                            CariesDepth.PULP_EXPOSURE -> Color(0xFF7F1D1D)
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .background(if (sel) col.copy(.15f) else Color.White.copy(.04f), RoundedCornerShape(10.dp))
                                .border(1.dp, if (sel) col.copy(.4f) else Color.White.copy(.07f), RoundedCornerShape(10.dp))
                                .clickable { 
                                    cariesDepth = depth
                                    onStateChange() 
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(depth.label, color = if (sel) col else Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                    }
                }

                if (cariesDepth == CariesDepth.NEAR_PULP || cariesDepth == CariesDepth.PULP_EXPOSURE) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFEF4444).copy(.08f), RoundedCornerShape(10.dp))
                            .border(1.dp, Color(0xFFEF4444).copy(.2f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("⚠️", fontSize = 13.sp)
                        Text(
                            if(L.save=="حفظ")
                                "التسوس قريب من اللب — قد يحتاج RCT أو Vital Pulp Therapy"
                            else
                                "Deep caries — RCT or Vital Pulp Therapy may be required",
                            color = Color(0xFFFCA5A5),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Surfaces & Class
        CollapsibleSection(
            icon = "🦷",
            title = if(L.save=="حفظ") "بيانات الحشوة" else "Details & Surfaces",
            badge = "${surfaces.size} surfaces",
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Select Surfaces", color = Color.White.copy(0.7f), style = MaterialTheme.typography.labelMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val allSurfaces = listOf("M", "O", "D", "B", "L")
                    allSurfaces.forEach { surface ->
                        val isSelected = surfaces.contains(surface)
                        Surface(
                            onClick = { 
                                if (isSelected) surfaces.remove(surface) else surfaces.add(surface)
                                onStateChange()
                            },
                            shape = CircleShape,
                            color = if(isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(0.05f),
                            border = BorderStroke(1.dp, if(isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(0.1f)),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(surface, color = if(isSelected) Color.White else Color.Gray, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = shade,
                        onValueChange = { shade = it; onStateChange() },
                        label = { Text("Shade") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                        )
                    )
                    OutlinedTextField(
                        value = baseUsed,
                        onValueChange = { baseUsed = it; onStateChange() },
                        label = { Text("Base Used") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                        )
                    )
                }

                if (!isAnterior) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Deep Margin Elevation (DME)", color = if(isDme) MaterialTheme.colorScheme.primary else Color.Gray, style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = isDme,
                            onCheckedChange = { isDme = it; onStateChange() },
                            colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
        }

        CollapsibleSection(
            icon = "📝",
            title = L.clinical_notes,
            defaultExpanded = false
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TemplateSelector(
                    templates = templates,
                    category = "Filling",
                    onAddTemplate = { title, content -> vm.upsertNoteTemplate(title, content, "Filling") },
                    onDeleteTemplate = { id -> vm.deleteNoteTemplate(id) },
                    onSelect = { notes = if (notes.isEmpty()) it else "$notes\n$it"; onStateChange() }
                )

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
            }
        }

        SaveActions(
            onAction = { status -> 
                onSave(ProcedureDetails.FillingDetails(material, shade, surfaces.toList(), cariesDepth, baseUsed, isDme, notes, selectedUnits, xRays.toList(), sessions.toList()), cost, status)
            },
            onDelete = if (initial != null) { { showDeleteConfirm = true } } else null
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = Color(0xFF1E293B),
            title = { Text(L.delete, color = Color.White) },
            text = { Text(L.delete_procedure_confirm, color = Color.White.copy(0.7f)) },
            confirmButton = {
                TextButton(onClick = { 
                    scope.launch {
                        vm.deleteProcedure(visitId, toothNumber, ProcedureType.FILLING, selectedUnits)
                        onBack()
                    }
                    showDeleteConfirm = false 
                }) { Text(L.delete, color = Color.Red) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(L.cancel, color = Color.White.copy(0.6f)) }
            }
        )
    }
}
