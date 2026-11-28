package com.aoclinic.ui.screens.procedure.forms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.NoteTemplateEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.ProcedureVm
import com.aoclinic.ui.screens.procedure.*
import com.aoclinic.ui.theme.AOClinicText
import com.aoclinic.ui.theme.LocalStrings
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EndoForm(
    vm: ProcedureVm,
    visitId: String,
    templates: List<NoteTemplateEntity>,
    initial: ProcedureDetails?,
    initialCost: Double,
    toothNumber: Int,
    selectedUnits: List<Int>,
    upper: Boolean,
    type: ProcedureType,
    onImageClick: (String) -> Unit,
    onStateChange: () -> Unit,
    onBack: () -> Unit,
    onSave: (ProcedureDetails, Double, RecordStatus) -> Unit
) {
    val L = LocalStrings.current
    val rctInitial = initial as? ProcedureDetails.RctDetails
    
    val xRays = remember { mutableStateListOf<String>().apply { rctInitial?.xRayImages?.let { addAll(it) } } }
    val images = remember { mutableStateListOf<String>() }
    val sessions = vm.procedureDetails.collectAsState().value.sessions
    val scope = rememberCoroutineScope()
    
    var cost by remember { mutableStateOf(initialCost) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // Tooth Type Detection (FDI Standard)
    val detectedType = remember(toothNumber) {
        val posInQuadrant = toothNumber % 10
        when {
            posInQuadrant <= 3 -> "ANTERIOR"
            posInQuadrant <= 5 -> "PREMOLAR"
            else -> "MOLAR"
        }
    }

    // Default Canals
    val defaultCanalsBase = remember(detectedType, upper) {
        when {
            detectedType == "ANTERIOR" -> listOf("Single")
            detectedType == "PREMOLAR" && upper -> listOf("B", "P")
            detectedType == "PREMOLAR" && !upper -> listOf("Single")
            detectedType == "MOLAR" && upper -> listOf("MB", "DB", "P")
            detectedType == "MOLAR" && !upper -> listOf("MB", "ML", "D")
            else -> listOf("Single")
        }
    }

    // Canal State
    var mb2Enabled by remember { mutableStateOf(rctInitial?.canals?.any { it.name == "MB2" } ?: false) }
    var splitDistal by remember { mutableStateOf(rctInitial?.canals?.any { it.name == "DB" } ?: false) }
    var extraCanalEnabled by remember { mutableStateOf(rctInitial?.canals?.any { it.name == "Extra" } ?: false) }

    val currentCanalNames = remember(defaultCanalsBase, mb2Enabled, splitDistal, extraCanalEnabled) {
        val list = defaultCanalsBase.toMutableList()
        if (upper && detectedType == "MOLAR" && mb2Enabled && !list.contains("MB2")) list.add("MB2")
        if (!upper && detectedType == "MOLAR" && splitDistal) {
            list.remove("D")
            if (!list.contains("DB")) list.add("DB")
            if (!list.contains("DL")) list.add("DL")
        }
        if (extraCanalEnabled && !list.contains("Extra")) list.add("Extra")
        list
    }

    val wl = remember { mutableStateMapOf<String, String>().apply { rctInitial?.canals?.forEach { put(it.name, it.workingLengthMm) } } }
    val ref = remember { mutableStateMapOf<String, String>().apply { rctInitial?.canals?.forEach { put(it.name, it.refPoint) } } }
    val maf = remember { mutableStateMapOf<String, String>().apply { rctInitial?.canals?.forEach { put(it.name, it.maf) } } }
    val mc = remember { mutableStateMapOf<String, String>().apply { rctInitial?.canals?.forEach { put(it.name, it.masterCone) } } }
    val coneSize = remember { mutableStateMapOf<String, String>().apply { rctInitial?.canals?.forEach { put(it.name, it.coneSize) } } }
    val obturatedCanals = remember { mutableStateMapOf<String, Boolean>().apply { rctInitial?.canals?.forEach { put(it.name, it.obturated) } } }

    // General Fields
    var rotary by remember { mutableStateOf(rctInitial?.rotarySystem ?: "") }
    var irrigation by remember { mutableStateOf(rctInitial?.irrigation ?: "") }
    var obturationType by remember { mutableStateOf(rctInitial?.obturationType ?: "") }
    var apexLocator by remember { mutableStateOf(rctInitial?.apexLocator ?: "") }
    var notes by remember { mutableStateOf(rctInitial?.notes ?: "") }
    var verticalFracture by remember { mutableStateOf(rctInitial?.verticalFracture ?: false) }

    // Post & Core
    var postCoreEnabled by remember { mutableStateOf(rctInitial?.postAndCore != null) }
    var postType by remember { mutableStateOf(rctInitial?.postAndCore?.postType ?: "") }
    var coreMaterial by remember { mutableStateOf(rctInitial?.postAndCore?.coreMaterial ?: "") }
    var postDone by remember { mutableStateOf(rctInitial?.postAndCore?.done ?: false) }

    // Complications
    var trackerEnabled by remember { mutableStateOf(rctInitial?.brokenFile != null || rctInitial?.ledgeData != null || rctInitial?.perforationData != null || rctInitial?.hypochloriteAccident != null || rctInitial?.verticalFracture == true) }
    var brokenFileEnabled by remember { mutableStateOf(rctInitial?.brokenFile != null) }
    var brokenFileSize by remember { mutableStateOf(rctInitial?.brokenFile?.size ?: "") }
    var brokenFileLoc by remember { mutableStateOf(rctInitial?.brokenFile?.location ?: "Middle") }
    var brokenFileAction by remember { mutableStateOf(rctInitial?.brokenFile?.action ?: "No Action") }

    var ledgeEnabled by remember { mutableStateOf(rctInitial?.ledgeData != null) }
    var ledgeLoc by remember { mutableStateOf(rctInitial?.ledgeData?.location ?: "Middle") }
    var ledgeStatus by remember { mutableStateOf(rctInitial?.ledgeData?.status ?: "Negotiated") }

    var perforEnabled by remember { mutableStateOf(rctInitial?.perforationData != null) }
    var perforLoc by remember { mutableStateOf(rctInitial?.perforationData?.location ?: "Furcation") }
    var perforMaterial by remember { mutableStateOf(rctInitial?.perforationData?.repairMaterial ?: "MTA") }

    var hypoEnabled by remember { mutableStateOf(rctInitial?.hypochloriteAccident != null) }
    var hypoCanal by remember { mutableStateOf(rctInitial?.hypochloriteAccident?.canal ?: "") }
    var hypoManagement by remember { mutableStateOf(rctInitial?.hypochloriteAccident?.management ?: "") }

    // Retreatment Fields
    var prevObturationMaterial by remember { mutableStateOf(rctInitial?.prevObturationMaterial ?: "") }
    var removalStatus by remember { mutableStateOf(rctInitial?.removalStatus ?: "") }
    var retreatmentReason by remember { mutableStateOf(rctInitial?.retreatmentReason ?: "") }

    // Apexification Fields
    var apexStatus by remember { mutableStateOf(rctInitial?.apexStatus ?: "") }
    var apexProtocol by remember { mutableStateOf(rctInitial?.apexProtocol ?: "") }
    var mtaPlacementDone by remember { mutableStateOf(rctInitial?.mtaPlacementDone ?: false) }
    var apicalBarrierConfirmed by remember { mutableStateOf(rctInitial?.apicalBarrierConfirmed ?: false) }

    // VPT Fields
    var vptMaterial by remember { mutableStateOf(rctInitial?.vptMaterial ?: "") }
    var exposureType by remember { mutableStateOf(rctInitial?.exposureType ?: "") }

    // Revascularization Fields
    var revascMedication by remember { mutableStateOf(rctInitial?.revascMedication ?: "") }
    var revascScaffold by remember { mutableStateOf(rctInitial?.revascScaffold ?: "") }
    var revascBarrierMaterial by remember { mutableStateOf(rctInitial?.revascBarrierMaterial ?: "") }
    var bloodClotAchieved by remember { mutableStateOf(rctInitial?.bloodClotAchieved ?: false) }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // --- Smart Sections ---

        if (type == ProcedureType.VITAL_PULP_THERAPY) {
            CollapsibleSection(
                icon = "🩺",
                title = "Vital Pulp Therapy Details",
                defaultExpanded = true
            ) {
                AOClinicText("Material", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                ChoiceToggleGroup(listOf("MTA", "Biodentine", "Dycal"), vptMaterial) { vptMaterial = it; onStateChange() }
                AOClinicText("Exposure Type", style = MaterialTheme.typography.labelSmall, color = Color.Gray, modifier = Modifier.padding(top = 8.dp))
                ChoiceToggleGroup(listOf("Mechanical", "Carious"), exposureType) { exposureType = it; onStateChange() }
            }
        } else if (type == ProcedureType.REVASCULARIZATION) {
            CollapsibleSection(
                icon = "🔴",
                title = "Revascularization Protocol",
                defaultExpanded = true
            ) {
                AOClinicText("Intracanal Medication", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                ChoiceToggleGroup(
                    listOf("Triple Antibiotic", "Double Antibiotic", "Ca(OH)₂"),
                    revascMedication
                ) { revascMedication = it; onStateChange() }

                AOClinicText("Scaffold", style = MaterialTheme.typography.labelSmall, color = Color.Gray, modifier = Modifier.padding(top = 8.dp))
                ChoiceToggleGroup(
                    listOf("Blood Clot", "PRF", "PRP"),
                    revascScaffold
                ) { revascScaffold = it; onStateChange() }

                AOClinicText("Coronal Barrier", style = MaterialTheme.typography.labelSmall, color = Color.Gray, modifier = Modifier.padding(top = 8.dp))
                ChoiceToggleGroup(
                    listOf("MTA", "Biodentine", "GIC"),
                    revascBarrierMaterial
                ) { revascBarrierMaterial = it; onStateChange() }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = bloodClotAchieved,
                        onCheckedChange = { bloodClotAchieved = it; onStateChange() }
                    )
                    Text("Blood Clot / Scaffold Achieved", color = Color.White)
                }
            }
        } else {
            // Canal Configuration
            CollapsibleSection(
                icon = "🔵",
                title = "Canal Configuration",
                badge = "${currentCanalNames.size} canals",
                badgeColor = Color(0xFF38BDF8),
                defaultExpanded = true
            ) {
                if (upper && detectedType == "MOLAR") ExtraCanalToggle("Add MB2 Canal", mb2Enabled) { mb2Enabled = it; onStateChange() }
                if (!upper && detectedType == "MOLAR") ExtraCanalToggle("Split Distal (DB & DL)", splitDistal) { splitDistal = it; onStateChange() }
                ExtraCanalToggle("Add Extra Canal", extraCanalEnabled) { extraCanalEnabled = it; onStateChange() }
                
                Spacer(Modifier.height(8.dp))
                currentCanalNames.forEach { c ->
                    CanalItemCard(
                        name = c,
                        wl = wl[c] ?: "",
                        ref = ref[c] ?: "",
                        maf = maf[c] ?: "",
                        mc = mc[c] ?: "",
                        size = coneSize[c] ?: "",
                        obturated = obturatedCanals[c] ?: false,
                        onWlChange = { wl[c] = it; onStateChange() },
                        onRefChange = { ref[c] = it; onStateChange() },
                        onMafChange = { maf[c] = it; onStateChange() },
                        onMcChange = { mc[c] = it; onStateChange() },
                        onSizeChange = { coneSize[c] = it; onStateChange() },
                        onObturatedChange = { obturatedCanals[c] = it; onStateChange() }
                    )
                }
            }

            // Obturation Section
            CollapsibleSection(
                icon = "🔒",
                title = "Obturation",
                badge = if (obturationType.isNotBlank()) obturationType else if(L.save=="حفظ") "لم يتم" else "Pending",
                badgeColor = if (obturationType.isNotBlank()) Color(0xFF10B981) else Color.Gray,
                defaultExpanded = false
            ) {
                AOClinicText("Obturation Method", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                ChoiceToggleGroup(listOf("Cold Lateral", "Warm Vertical", "Single Cone", "Thermafil"), obturationType) { obturationType = it; onStateChange() }
                
                OutlinedTextField(
                    value = apexLocator,
                    onValueChange = { apexLocator = it; onStateChange() },
                    label = { Text("Apex Locator Used") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                
                OutlinedTextField(
                    value = rotary,
                    onValueChange = { rotary = it; onStateChange() },
                    label = { Text("Rotary System") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                AOClinicText("Irrigation Protocol", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                MultiSelectChips(listOf("NaOCl", "EDTA", "CHX", "Saline"), irrigation) { irrigation = it; onStateChange() }
            }

            // Post & Core Section
            CollapsibleSection(
                icon = "📌",
                title = "Post & Core",
                badge = if (postDone) if(L.save=="حفظ") "تم" else "Done" else if(L.save=="حفظ") "لم يتم" else "Pending",
                badgeColor = if (postDone) Color(0xFF10B981) else Color.Gray,
                defaultExpanded = false
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Required?", color = Color.White)
                    Switch(checked = postCoreEnabled, onCheckedChange = { postCoreEnabled = it; onStateChange() })
                }
                if (postCoreEnabled) {
                    AOClinicText("Post Type", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    ChoiceToggleGroup(listOf("Fiber", "Metal", "Cast"), postType) { postType = it; onStateChange() }
                    
                    AOClinicText("Core Material", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    ChoiceToggleGroup(listOf("Composite", "Amalgam"), coreMaterial) { coreMaterial = it; onStateChange() }
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = postDone, onCheckedChange = { postDone = it; onStateChange() })
                        Text("Done in same visit", color = Color.White)
                    }
                }
            }

            // Complications Tracker
            CollapsibleSection(
                icon = "⚠️",
                title = "Complications",
                badge = if (trackerEnabled) if(L.save=="حفظ") "يوجد" else "Present" else if(L.save=="حفظ") "لا يوجد" else "None",
                badgeColor = if (trackerEnabled) Color(0xFFF43F5E) else Color(0xFF10B981),
                defaultExpanded = trackerEnabled
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Enable Tracker", color = if(trackerEnabled) MaterialTheme.colorScheme.error else Color.Gray)
                    Switch(checked = trackerEnabled, onCheckedChange = { trackerEnabled = it; onStateChange() })
                }
                
                if (trackerEnabled) {
                    ComplicationToggleRow("Broken File", brokenFileEnabled) { brokenFileEnabled = it; onStateChange() }
                    if (brokenFileEnabled) {
                        OutlinedTextField(value = brokenFileSize, onValueChange = { brokenFileSize = it; onStateChange() }, label = { Text("Size") }, modifier = Modifier.fillMaxWidth())
                        ChoiceToggleGroup(listOf("Bypassed", "Retrieved", "No Action"), brokenFileAction) { brokenFileAction = it; onStateChange() }
                    }

                    ComplicationToggleRow("Ledge", ledgeEnabled) { ledgeEnabled = it; onStateChange() }
                    if (ledgeEnabled) {
                        ChoiceToggleGroup(listOf("Middle", "Apical"), ledgeLoc) { ledgeLoc = it; onStateChange() }
                        ChoiceToggleGroup(listOf("Negotiated", "Bypassed", "Persistent"), ledgeStatus) { ledgeStatus = it; onStateChange() }
                    }

                    ComplicationToggleRow("Perforation", perforEnabled) { perforEnabled = it; onStateChange() }
                    if (perforEnabled) {
                        OutlinedTextField(value = perforMaterial, onValueChange = { perforMaterial = it; onStateChange() }, label = { Text("Repair Material (MTA/Biodentine)") }, modifier = Modifier.fillMaxWidth())
                        ChoiceToggleGroup(listOf("Furcation", "Lateral", "Apical"), perforLoc) { perforLoc = it; onStateChange() }
                    }

                    ComplicationToggleRow("Hypochlorite Accident", hypoEnabled) { hypoEnabled = it; onStateChange() }
                    if (hypoEnabled) {
                        OutlinedTextField(value = hypoCanal, onValueChange = { hypoCanal = it; onStateChange() }, label = { Text("Canal") }, modifier = Modifier.fillMaxWidth())
                        ChoiceToggleGroup(listOf("Saline Irrigation", "Steroid Prescription", "Referral"), hypoManagement) { hypoManagement = it; onStateChange() }
                    }

                    ComplicationToggleRow("Suspected VRF", verticalFracture) { verticalFracture = it; onStateChange() }
                    if (verticalFracture) {
                        AOClinicText("Warning: Consider extraction or specialist referral", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (type == ProcedureType.ENDO_REtreatment) {
                CollapsibleSection(
                    icon = "🔄",
                    title = "Retreatment Specifics",
                    defaultExpanded = true
                ) {
                    AOClinicText("Previous Obturation Material", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    ChoiceToggleGroup(listOf("GP", "Paste", "Silver Point", "Other"), prevObturationMaterial) { prevObturationMaterial = it; onStateChange() }
                    
                    AOClinicText("Removal Status", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    ChoiceToggleGroup(listOf("Complete", "Partial", "Failed"), removalStatus) { removalStatus = it; onStateChange() }
                    
                    AOClinicText("Reason for Retreatment", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    MultiSelectChips(listOf("Pain", "Sinus Tract", "Missed Canal", "Inadequate Obturation", "Apical Pathology"), retreatmentReason) { retreatmentReason = it; onStateChange() }
                }
            }

            if (type == ProcedureType.APEXIFICATION) {
                CollapsibleSection(
                    icon = "🏔️",
                    title = "Apexification Details",
                    defaultExpanded = true
                ) {
                    AOClinicText("Apex Status", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    ChoiceToggleGroup(listOf("Open Apex", "Immature"), apexStatus) { apexStatus = it; onStateChange() }
                    
                    AOClinicText("Protocol", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    ChoiceToggleGroup(listOf("One-Visit MTA", "Multi-Visit Ca(OH)2"), apexProtocol) { apexProtocol = it; onStateChange() }
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = mtaPlacementDone, onCheckedChange = { mtaPlacementDone = it; onStateChange() })
                        Text("MTA Placement Done", color = Color.White)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = apicalBarrierConfirmed, onCheckedChange = { apicalBarrierConfirmed = it; onStateChange() })
                        Text("Apical Barrier Confirmed on X-Ray", color = Color.White)
                    }
                }
            }
        }

        // Clinical Notes
        Surface(color = Color.White.copy(alpha = 0.12f), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.Notes, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(L.clinical_notes, fontWeight = FontWeight.Bold, color = Color.White)
                }
                TemplateSelector(templates, "Endodontics", { t, c -> vm.upsertNoteTemplate(t, c, "Endodontics") }, { vm.deleteNoteTemplate(it) }) { notes = if (notes.isEmpty()) it else "$notes\n$it"; onStateChange() }
                OutlinedTextField(value = notes, onValueChange = { notes = it; onStateChange() }, label = { Text("Final Observations") }, modifier = Modifier.fillMaxWidth(), minLines = 3, shape = RoundedCornerShape(16.dp))
            }
        }

        SaveActions(
            onAction = { status ->
                val canalModels = currentCanalNames.map { c ->
                    ProcedureDetails.RctDetails.Canal(
                        name = c,
                        workingLengthMm = wl[c] ?: "",
                        refPoint = ref[c] ?: "",
                        maf = maf[c] ?: "",
                        masterCone = mc[c] ?: "",
                        coneSize = coneSize[c] ?: "",
                        obturated = obturatedCanals[c] ?: false
                    )
                }
                val bf = if (trackerEnabled && brokenFileEnabled) ProcedureDetails.RctDetails.BrokenFileData(brokenFileSize, brokenFileLoc, brokenFileAction) else null
                val ld = if (trackerEnabled && ledgeEnabled) ProcedureDetails.RctDetails.LedgeData(ledgeLoc, ledgeStatus) else null
                val pd = if (trackerEnabled && perforEnabled) ProcedureDetails.RctDetails.PerforData(perforLoc, perforMaterial) else null
                val ha = if (trackerEnabled && hypoEnabled) ProcedureDetails.RctDetails.HypochloriteData(hypoCanal, hypoManagement) else null
                val pc = if (postCoreEnabled) ProcedureDetails.RctDetails.PostCoreData(postType, coreMaterial, postDone) else null
                
                val finalNotes = notes

                onSave(
                    ProcedureDetails.RctDetails(
                        canals = canalModels,
                        rotarySystem = rotary,
                        irrigation = irrigation,
                        obturationType = obturationType,
                        postAndCore = pc,
                        apexLocator = apexLocator,
                        notes = finalNotes,
                        brokenFile = bf,
                        ledgeData = ld,
                        perforationData = pd,
                        hypochloriteAccident = ha,
                        verticalFracture = verticalFracture,
                        linkedTeeth = selectedUnits,
                        xRayImages = xRays.toList(),
                        sessions = sessions.toList(),
                        // New fields:
                        prevObturationMaterial = prevObturationMaterial,
                        removalStatus = removalStatus,
                        retreatmentReason = retreatmentReason,
                        apexStatus = apexStatus,
                        apexProtocol = apexProtocol,
                        mtaPlacementDone = mtaPlacementDone,
                        apicalBarrierConfirmed = apicalBarrierConfirmed,
                        vptMaterial = vptMaterial,
                        exposureType = exposureType,
                        revascMedication = revascMedication,
                        revascScaffold = revascScaffold,
                        revascBarrierMaterial = revascBarrierMaterial,
                        bloodClotAchieved = bloodClotAchieved
                    ),
                    cost, status
                )
            },
            onDelete = if (initial != null) { { showDeleteConfirm = true } } else null
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(L.delete) },
            text = { Text(L.delete_procedure_confirm) },
            confirmButton = { TextButton(onClick = { scope.launch { vm.deleteProcedure(visitId, toothNumber, type, selectedUnits); onBack() } }) { Text(L.delete, color = Color.Red) } },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text(L.cancel) } }
        )
    }
}

@Composable
fun SectionCard(title: String, icon: ImageVector, color: Color = MaterialTheme.colorScheme.primary, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.05f)), border = BorderStroke(1.dp, color.copy(alpha = 0.1f))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, fontWeight = FontWeight.Bold, color = Color.White)
            }
            content()
        }
    }
}

@Composable
fun CanalItemCard(
    name: String,
    wl: String,
    ref: String,
    maf: String,
    mc: String,
    size: String,
    obturated: Boolean,
    onWlChange: (String) -> Unit,
    onRefChange: (String) -> Unit,
    onMafChange: (String) -> Unit,
    onMcChange: (String) -> Unit,
    onSizeChange: (String) -> Unit,
    onObturatedChange: (Boolean) -> Unit
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
        focusedContainerColor = Color.White.copy(alpha = 0.02f),
        unfocusedContainerColor = Color.White.copy(alpha = 0.02f),
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = Color.Gray
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.03f)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(name, fontWeight = FontWeight.ExtraBold, color = Color.White, fontSize = 16.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Obturated", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    Checkbox(
                        checked = obturated,
                        onCheckedChange = onObturatedChange,
                        colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
                    )
                }
            }
            
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = wl, onValueChange = onWlChange,
                    label = { Text("WL (mm)", fontSize = 9.sp) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                    singleLine = true
                )
                OutlinedTextField(
                    value = ref, onValueChange = onRefChange,
                    label = { Text("Ref Point", fontSize = 9.sp) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = fieldColors,
                    singleLine = true
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = maf, onValueChange = onMafChange,
                    label = { Text("MAF", fontSize = 9.sp) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = fieldColors,
                    singleLine = true
                )
                OutlinedTextField(
                    value = mc, onValueChange = onMcChange,
                    label = { Text("MC", fontSize = 9.sp) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = fieldColors,
                    singleLine = true
                )
                OutlinedTextField(
                    value = size, onValueChange = onSizeChange,
                    label = { Text("Size", fontSize = 9.sp) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = fieldColors,
                    singleLine = true
                )
            }
        }
    }
}

@Composable
fun ComplicationToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        color = if (checked) MaterialTheme.colorScheme.error.copy(alpha = 0.1f) else Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        border = if (checked) BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(0.2f)) else BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = if (checked) Color.White else Color.Gray, style = MaterialTheme.typography.bodyMedium, fontWeight = if(checked) FontWeight.Bold else FontWeight.Normal)
            Switch(
                checked = checked, 
                onCheckedChange = onCheckedChange,
                modifier = Modifier.scale(0.8f),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.error,
                    checkedTrackColor = MaterialTheme.colorScheme.error.copy(alpha = 0.3f)
                )
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiSelectChips(items: List<String>, selected: String, onSelectionChange: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            val isSelected = selected.split(", ").contains(item)
            FilterChip(
                selected = isSelected,
                onClick = {
                    val currentList = selected.split(", ").filter { it.isNotBlank() }.toMutableList()
                    if (isSelected) currentList.remove(item) else currentList.add(item)
                    onSelectionChange(currentList.joinToString(", "))
                },
                label = { Text(item) }
            )
        }
    }
}
