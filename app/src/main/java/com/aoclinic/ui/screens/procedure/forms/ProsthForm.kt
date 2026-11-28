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
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.components.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProsthForm(
    vm: ProcedureVm,
    visitId: String,
    templates: List<NoteTemplateEntity>,
    initial: ProcedureDetails.ProsthodonticDetails?,
    initialCost: Double,
    type: ProcedureType,
    selectedUnits: List<Int>,
    toothNumber: Int,
    patient: PatientEntity?,
    onImageClick: (String) -> Unit,
    onStateChange: () -> Unit,
    onSave: (ProcedureDetails.ProsthodonticDetails, Double, RecordStatus) -> Unit
) {
    val L = LocalStrings.current
    val xRays = remember { mutableStateListOf<String>().apply { initial?.xRayImages?.let { addAll(it) } } }
    val images = remember { mutableStateListOf<String>() }
    val sessions = vm.procedureDetails.collectAsState().value.sessions
    val scope = rememberCoroutineScope()
    
    var cost by remember { mutableStateOf(initialCost) }
    
    var material by remember { mutableStateOf(initial?.material ?: ProsthoMaterial.ZIRCONIA) }
    var shade by remember { mutableStateOf(initial?.shade ?: "") }
    var units by remember { 
        mutableStateOf(
            initial?.units?.takeIf { it.isNotEmpty() } 
            ?: selectedUnits.map { 
                ProsthoUnit(it, if (it == toothNumber || it == selectedUnits.last()) UnitRole.ABUTMENT else UnitRole.PONTIC)
            }
        ) 
    }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    val shortcuts = listOf("Zirconia", "EMAX", "PFM", "Acrylic", "Valplast", "Peek")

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

        // Units Map — يعرض الـ span بشكل واضح
        if (units.isNotEmpty()) {
            CollapsibleSection(
                icon = "🌉",
                title = if(L.save=="حفظ") "وحدات الجسر" else "Bridge Units",
                badge = "${units.size} units",
                defaultExpanded = true
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(units.sortedBy { it.toothNumber }) { unit ->
                            val col = when(unit.role) {
                                UnitRole.ABUTMENT -> Cyan
                                UnitRole.PONTIC -> Gold
                                UnitRole.CANTILEVER -> Purple
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier
                                        .size(40.dp)
                                        .background(col.copy(.15f), RoundedCornerShape(12.dp))
                                        .border(1.dp, col.copy(.4f), RoundedCornerShape(12.dp))
                                        .clickable {
                                            val newRole = if (unit.role == UnitRole.ABUTMENT) UnitRole.PONTIC else UnitRole.ABUTMENT
                                            units = units.map {
                                                if (it.toothNumber == unit.toothNumber) it.copy(role = newRole) else it
                                            }
                                            onStateChange()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        unit.toothNumber.toString(),
                                        color = col,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp
                                    )
                                }
                                Text(
                                    if(L.save=="حفظ") unit.role.labelAr else unit.role.label,
                                    color = col.copy(.8f),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 3.dp)
                                )
                            }
                        }
                    }

                    val abutmentCount = units.count { it.role == UnitRole.ABUTMENT }
                    val ponticCount = units.count { it.role == UnitRole.PONTIC }
                    Text(
                        "$abutmentCount ${if(L.save=="حفظ") "ركائز" else "abutments"} + $ponticCount ${if(L.save=="حفظ") "جسور" else "pontics"}",
                        color = Color.Gray,
                        fontSize = 10.sp
                    )
                }
            }
        }

        CollapsibleSection(
            icon = "🦷",
            title = if(L.save == "حفظ") "بيانات التركيبة" else "Prosthetic Details",
            badge = material.label,
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if(L.save=="حفظ") "المادة" else "Material", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProsthoMaterial.entries.forEach { mat ->
                        val sel = material == mat
                        FilterChip(
                            selected = sel,
                            onClick = { material = mat; onStateChange() },
                            label = { Text(mat.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = shade,
                    onValueChange = { shade = it; onStateChange() },
                    label = { Text("Shade") },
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

        val patientLabOrders by vm.patientLabOrders.collectAsState()
        val selectedLabOrderId by vm.selectedLabOrderId.collectAsState()
        val totalLabFee = sessions.sumOf { it.labFee }

        CollapsibleSection(
            icon = "🧪",
            title = "طلب المعمل المرتبط (Lab Order)",
            badge = if (selectedLabOrderId != null) "Linked" else "Required if Lab Fee > 0",
            defaultExpanded = true
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (totalLabFee > 0.01 && selectedLabOrderId.isNullOrBlank()) {
                    Surface(
                        color = Red.copy(0.15f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Red.copy(0.5f))
                    ) {
                        Text(
                            "⚠️ يلزم اختيار أو إنشاء طلب معمل (Lab Order) لتسجيل رسوم المعمل.",
                            color = Red,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (patientLabOrders.isEmpty()) {
                    Text("لا توجد طلبات معمل مسجلة لهذا المريض حالياً.", color = Color.Gray, fontSize = 12.sp)
                } else {
                    Text("اختر طلب المعمل المرتبط بهذا الإجراء:", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(patientLabOrders) { order ->
                            val isSelected = order.id == selectedLabOrderId
                            Surface(
                                onClick = { vm.setSelectedLabOrderId(order.id) },
                                color = if (isSelected) Cyan.copy(0.2f) else SurfaceDark,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (isSelected) Cyan else Edge)
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(order.workType, fontWeight = FontWeight.Bold, color = if (isSelected) Cyan else Color.White, fontSize = 13.sp)
                                    Text("المعمل: ${order.labName}", fontSize = 11.sp, color = TextSecondary)
                                    Text("الأسنان: ${order.toothNumbers}", fontSize = 11.sp, color = TextSecondary)
                                    if (isSelected) {
                                        Spacer(Modifier.height(4.dp))
                                        Text("✓ مختار", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        scope.launch {
                            val workType = if (units.isNotEmpty()) "Bridge (${material.label})" else "Crown (${material.label})"
                            val toothNums = if (selectedUnits.size > 1) selectedUnits.joinToString(",") else toothNumber.toString()
                            vm.createAndSelectLabOrder(
                                workType = workType,
                                toothNumbers = toothNums,
                                cost = totalLabFee
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) {
                    Icon(Icons.Rounded.Science, null)
                    Spacer(Modifier.width(8.dp))
                    Text("إنشاء طلب معمل جديد وربطه (Create & Link Lab Order)")
                }
            }
        }

        SaveActions(
            onAction = { status -> 
                onSave(ProcedureDetails.ProsthodonticDetails(material, shade, units, "", "", notes, selectedUnits, xRays.toList(), sessions.toList()), cost, status)
            }
        )
    }
}
