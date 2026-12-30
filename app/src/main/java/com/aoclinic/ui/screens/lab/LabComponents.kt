package com.aoclinic.ui.screens.lab

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.AuditLogEntity
import com.aoclinic.data.db.LabOrderEntity
import com.aoclinic.data.db.LabOrderHistoryEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.ui.components.BadgeStyle
import com.aoclinic.ui.components.StatusBadge
import com.aoclinic.ui.theme.*
import com.aoclinic.domain.LabPrescriptionSerializer
import com.aoclinic.domain.LabPrescriptionSnapshot
import com.aoclinic.ui.theme.v2.LocalAppColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabOrderCreateSheet(
    patients: List<PatientEntity>,
    initialPatientId: String? = null,
    onGetProceduresForPatient: (String) -> Flow<List<ToothRecordEntity>>,
    onDismiss: () -> Unit,
    onCreate: (
        patientId: String,
        procedureId: String,
        labName: String,
        labPhone: String,
        workType: String,
        units: Int,
        toothNumbers: String,
        shade: String,
        expectedDate: Long
    ) -> Unit
) {
    var selectedPatientId by remember { mutableStateOf(initialPatientId ?: patients.firstOrNull()?.id ?: "") }
    var selectedProcedureId by remember { mutableStateOf("") }
    var labName by remember { mutableStateOf("Default Lab") }
    var labPhone by remember { mutableStateOf("") }
    var workType by remember { mutableStateOf("Crown") }
    var unitsText by remember { mutableStateOf("1") }
    var toothNumbers by remember { mutableStateOf("") }
    var shade by remember { mutableStateOf("A2") }
    var expectedDateMs by remember { mutableStateOf(System.currentTimeMillis() + 7 * 24 * 3600 * 1000L) }

    var patientSearchQuery by remember { mutableStateOf("") }
    var showPatientDropdown by remember { mutableStateOf(false) }

    val proceduresState by remember(selectedPatientId) {
        if (selectedPatientId.isNotBlank()) onGetProceduresForPatient(selectedPatientId)
        else flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    val filteredPatients = remember(patients, patientSearchQuery) {
        if (patientSearchQuery.isBlank()) patients
        else patients.filter { it.name.contains(patientSearchQuery, ignoreCase = true) }
    }

    val selectedPatient = remember(patients, selectedPatientId) {
        patients.find { it.id == selectedPatientId }
    }

    val context = LocalContext.current
    val df = remember { SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = LocalAppColors.current.outline) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "🧪 طلب معمل جديد (New Lab Order)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, null, tint = LocalAppColors.current.textMuted)
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // STEP 1: PATIENT SELECTION
                item {
                    Text("1. اختر المريض (Patient)", style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = selectedPatient?.name ?: patientSearchQuery,
                        onValueChange = {
                            patientSearchQuery = it
                            showPatientDropdown = true
                        },
                        label = { Text("اسم المريض") },
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            IconButton(onClick = { showPatientDropdown = !showPatientDropdown }) {
                                Icon(Icons.Rounded.ArrowDropDown, null, tint = LocalAppColors.current.primary)
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    )

                    if (showPatientDropdown) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 160.dp),
                            color = LocalAppColors.current.surfaceAlt,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, LocalAppColors.current.outline)
                        ) {
                            LazyColumn {
                                items(filteredPatients) { p ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedPatientId = p.id
                                                selectedProcedureId = ""
                                                patientSearchQuery = p.name
                                                showPatientDropdown = false
                                            }
                                            .padding(12.dp)
                                    ) {
                                        Text(p.name, color = LocalAppColors.current.text, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                // STEP 2: PROCEDURE SELECTION
                item {
                    Text("2. اختر الإجراء الطبي المرتبط (Linked Procedure)", style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))

                    if (selectedPatientId.isBlank()) {
                        Text("يرجى اختيار مريض أولاً لرؤية الإجراءات المتاحة.", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                    } else if (proceduresState.isEmpty()) {
                        Surface(
                            color = LocalAppColors.current.danger.copy(0.1f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, LocalAppColors.current.danger.copy(0.3f))
                        ) {
                            Text(
                                "⚠️ لا توجد إجراءات طبية مسجلة لهذا المريض. يلزم إنشاء إجراء طبي من شاشة الإجراءات قبل إنشاء طلب معمل.",
                                color = LocalAppColors.current.danger,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            proceduresState.forEach { proc ->
                                val isSelected = proc.id == selectedProcedureId
                                Surface(
                                    onClick = { selectedProcedureId = proc.id },
                                    color = if (isSelected) LocalAppColors.current.primary.copy(0.15f) else LocalAppColors.current.surfaceAlt,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, if (isSelected) LocalAppColors.current.primary else LocalAppColors.current.outline)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                proc.procedureType.name.replace("_", " "),
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) LocalAppColors.current.primary else LocalAppColors.current.text,
                                                fontSize = 13.sp
                                            )
                                            val L = LocalStrings.current
                                            Text(
                                                "${L.procedureGroup.tooth_number}: ${if (proc.toothNumber == 0) L.procedureGroup.general_badge else "#${proc.toothNumber}"} • ${df.format(Date(proc.updatedAt))}",
                                                color = LocalAppColors.current.textMuted,
                                                fontSize = 11.sp
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(Icons.Rounded.CheckCircle, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // STEP 3: ORDER DETAILS
                item {
                    Text("3. بيانات طلب المعمل (Lab Details)", style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = workType,
                            onValueChange = { workType = it },
                            label = { Text("نوع العمل (Work Type)") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = labName,
                                onValueChange = { labName = it },
                                label = { Text("اسم المعمل (Lab Name)") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = labPhone,
                                onValueChange = { labPhone = it },
                                label = { Text("هاتف المعمل") },
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = toothNumbers,
                                onValueChange = { toothNumbers = it },
                                label = { Text("أرقام الأسنان (Teeth)") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = shade,
                                onValueChange = { shade = it },
                                label = { Text("اللون (Shade)") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = unitsText,
                                onValueChange = { unitsText = it },
                                label = { Text("العدد") },
                                modifier = Modifier.width(80.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        // EXPECTED DATE PICKER
                        Surface(
                            onClick = {
                                val cal = Calendar.getInstance().apply { timeInMillis = expectedDateMs }
                                DatePickerDialog(
                                    context,
                                    { _, year, month, dayOfMonth ->
                                        val selectedCal = Calendar.getInstance().apply {
                                            set(year, month, dayOfMonth)
                                        }
                                        expectedDateMs = selectedCal.timeInMillis
                                    },
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH),
                                    cal.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            },
                            color = LocalAppColors.current.surfaceAlt,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, LocalAppColors.current.outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("تاريخ الاستلام المتوقع:", color = LocalAppColors.current.textMuted, fontSize = 13.sp)
                                Text(df.format(Date(expectedDateMs)), color = LocalAppColors.current.warning, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val units = unitsText.toIntOrNull() ?: 1
                    onCreate(
                        selectedPatientId,
                        selectedProcedureId,
                        labName,
                        labPhone,
                        workType,
                        units,
                        toothNumbers,
                        shade,
                        expectedDateMs
                    )
                },
                enabled = selectedPatientId.isNotBlank() && selectedProcedureId.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color.Black)
            ) {
                Icon(Icons.Rounded.Save, null)
                Spacer(Modifier.width(8.dp))
                Text("حفظ طلب المعمل (Save Lab Order)", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabOrderDetailsSheet(
    order: LabOrderEntity,
    history: List<LabOrderHistoryEntity>,
    isDoctor: Boolean,
    canEditOrder: Boolean,
    canSeeCost: Boolean,
    onMarkReceived: () -> Unit,
    onMarkDelivered: () -> Unit,
    onDoctorAccept: () -> Unit,
    onDoctorReject: (reason: String) -> Unit,
    onResendRemake: (expectedDate: Long) -> Unit,
    onUpdateLabFee: (newFee: Double?) -> Unit,
    onUpdateOrderFields: (labName: String, labPhone: String, workType: String, units: Int, toothNumbers: String, shade: String, expectedDate: Long) -> Unit,
    onDismiss: () -> Unit,
    onSendToLab: () -> Unit,
    onReturnToLab: (reason: String) -> Unit,
    onNavigateToPatient: ((String) -> Unit)? = null,
    onNavigateToProcedure: ((String) -> Unit)? = null
) {
    var showRejectDialog by remember { mutableStateOf(false) }
    var selectedReasonCategory by remember { mutableStateOf("Wrong Shade") }
    var customReasonInput by remember { mutableStateOf("") }

    var showReturnDialog by remember { mutableStateOf(false) }
    var returnReasonInput by remember { mutableStateOf("") }

    var showFeeEditDialog by remember { mutableStateOf(false) }
    var feeInput by remember { mutableStateOf("") }

    var showEditFieldsDialog by remember { mutableStateOf(false) }

    val df = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH) }
    val dfShort = remember { SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH) }
    val L = LocalStrings.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = LocalAppColors.current.outline) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.95f)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // HEADER
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = order.workType,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = LocalAppColors.current.text
                        )
                        if (order.remakeCount > 0) {
                            Surface(color = LocalAppColors.current.danger.copy(0.2f), shape = RoundedCornerShape(4.dp)) {
                                Text("Remake #${order.remakeCount}", modifier = Modifier.padding(4.dp), color = LocalAppColors.current.danger, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text("Lab Order ID: #${order.id.take(8)}", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                }

                StatusBadge(
                    style = when (order.status) {
                        "SENT" -> BadgeStyle.UPCOMING
                        "RECEIVED" -> BadgeStyle.IN_PROGRESS
                        "DELIVERED" -> BadgeStyle.DONE
                        "RETURNED_TO_LAB" -> BadgeStyle.WARNING
                        else -> BadgeStyle.PLANNED
                    },
                    label = when (order.status) {
                        "DRAFT" -> L.status_draft
                        "SENT" -> L.status_sent
                        "RECEIVED" -> L.status_received
                        "DELIVERED" -> L.status_delivered
                        "RETURNED_TO_LAB" -> L.status_returned
                        else -> order.status
                    }
                )
            }

            HorizontalDivider(color = LocalAppColors.current.outline)

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // PATIENT & PROCEDURE CARD
                item {
                    Surface(
                        color = LocalAppColors.current.surfaceAlt,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, LocalAppColors.current.outline)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateToPatient?.invoke(order.patientId) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Person, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("المريض (Patient)", fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                                    Text(order.patientName, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                                }
                                Icon(Icons.Rounded.ChevronRight, null, tint = LocalAppColors.current.textMuted)
                            }

                            if (!order.procedureId.isNullOrBlank()) {
                                HorizontalDivider(color = LocalAppColors.current.outline)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onNavigateToProcedure?.invoke(order.procedureId!!) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.MedicalServices, null, tint = LocalAppColors.current.warning, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("الإجراء الطبي (Procedure)", fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                                        Text("ID: ${order.procedureId}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.warning)
                                    }
                                    Icon(Icons.Rounded.ChevronRight, null, tint = LocalAppColors.current.textMuted)
                                }
                            }
                        }
                    }
                }

                // ORDER METADATA
                item {
                    val prescriptionSnapshot = remember(order.prescriptionSnapshotJson) {
                        LabPrescriptionSerializer.parse(order.prescriptionSnapshotJson)
                    }
                    Surface(
                        color = LocalAppColors.current.surfaceAlt,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, LocalAppColors.current.outline)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("المعمل:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                Text("${order.labName} (${order.labPhone.ifBlank { "بلا هاتف" }})", color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }

                            when (val snap = prescriptionSnapshot) {
                                is LabPrescriptionSnapshot.Bridge -> {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("نطاق الجسر (Span):", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text(if (snap.toothNumbers == "0" || snap.toothNumbers.isBlank()) L.procedureGroup.general_badge else snap.toothNumbers, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("المادة (Material):", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text(snap.material.label, color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("الوحدات والأدوار:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text(snap.units.joinToString(" • ") { "${if (it.toothNumber == 0) L.procedureGroup.general_badge else it.toothNumber} (${it.role.label})" }, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                    if (snap.ponticDesign.isNotBlank()) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("تصميم الجسر المعلق:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                            Text(snap.ponticDesign, color = LocalAppColors.current.text, fontSize = 12.sp)
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("اللون / العدد:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text("Shade: ${snap.shade} • ${snap.unitsCount} Units", color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                                is LabPrescriptionSnapshot.Crown -> {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("السن (Tooth):", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text(if (snap.toothNumbers == "0" || snap.toothNumbers.isBlank()) L.procedureGroup.general_badge else snap.toothNumbers, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("المادة (Material):", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text(snap.material.label, color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("اللون / الوحدات:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text("Shade: ${snap.shade} • ${snap.unitsCount} Unit", color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                                is LabPrescriptionSnapshot.Veneer -> {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("الأسنان (Teeth):", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text(if (snap.toothNumbers == "0" || snap.toothNumbers.isBlank()) L.procedureGroup.general_badge else snap.toothNumbers, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("المادة (Material):", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text(snap.material.label, color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("اللون / الوحدات:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text("Shade: ${snap.shade} • ${snap.unitsCount} Units", color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                                is LabPrescriptionSnapshot.CompleteDenture -> {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("نطاق القوس (Arch):", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text(snap.arch, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("المادة:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text(snap.material.label, color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("اللون:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text("Shade: ${snap.shade}", color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                                is LabPrescriptionSnapshot.Rpd -> {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("الأسنان المفقودة:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text(snap.missingTeeth.joinToString(","), color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("خامة الهيكل:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text(snap.frameworkMaterial, color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    if (snap.kennedyClass.isNotBlank()) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("تصنيف كينيدي:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                            Text(snap.kennedyClass, color = LocalAppColors.current.text, fontSize = 12.sp)
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("لون الأسنان / الوحدات:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text("Shade: ${snap.shade} • ${snap.unitsCount} Units", color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                                null -> {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("الأسنان (Teeth):", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text(order.toothNumbers.ifBlank { "-" }, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("اللون / الوحدات:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                        Text("Shade: ${order.shade} • ${order.units} Units", color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(L.sent_date_label, color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                Text(if (order.sentDate <= 0L) L.not_sent_yet else dfShort.format(Date(order.sentDate)), color = LocalAppColors.current.text, fontSize = 13.sp)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(L.review_status_label, color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                Text(
                                    when (order.doctorReviewStatus) {
                                        "ACCEPTED" -> L.review_accepted
                                        "REJECTED" -> L.review_rejected
                                        else -> L.review_unset
                                    },
                                    color = when (order.doctorReviewStatus) {
                                        "ACCEPTED" -> LocalAppColors.current.success
                                        "REJECTED" -> LocalAppColors.current.danger
                                        else -> LocalAppColors.current.textMuted
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }

                            if (canSeeCost) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("التكلفة الفعلية (Actual Cost):", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                    Text(
                                        when (val c = order.cost) {
                                            null -> "Actual cost not entered"
                                            0.0 -> "Actual cost: 0"
                                            else -> "Actual cost: $c"
                                        },
                                        color = LocalAppColors.current.warning,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("تاريخ الاستلام المتوقع:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                Text(dfShort.format(Date(order.expectedDate)), color = LocalAppColors.current.warning, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            order.receivedDate?.let { recMs ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("تاريخ الوصول للعيادة:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                    Text(dfShort.format(Date(recMs)), color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                            if (!order.rejectionReason.isNullOrBlank()) {
                                Surface(color = LocalAppColors.current.danger.copy(0.15f), shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, LocalAppColors.current.danger.copy(0.3f))) {
                                    Text("Rejection Reason: ${order.rejectionReason}", modifier = Modifier.padding(8.dp), color = LocalAppColors.current.danger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // LAB FEE SECTION (DOCTOR ONLY)
                if (isDoctor && canSeeCost) {
                    item {
                        Surface(
                            color = LocalAppColors.current.success.copy(alpha = 0.07f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, LocalAppColors.current.success.copy(alpha = 0.18f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("💰 تكلفة المعمل (Lab Fee)", fontSize = 12.sp, color = LocalAppColors.current.textMuted)
                                    Text("Recorded via Expenses", fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                                }

                                IconButton(
                                    onClick = { showFeeEditDialog = true },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(LocalAppColors.current.primary.copy(0.2f))
                                ) {
                                    Icon(Icons.Rounded.Edit, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                // REMAKE / REVISION HISTORY TIMELINE
                item {
                    Text("📜 سجل الدورات والتعديلات (Lab Lifecycle History)", style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))

                    if (history.isEmpty()) {
                        Text("لا يوجد سجل أحداث سابق لهذا الطلب.", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            history.forEach { log ->
                                val (icon, color) = when (log.eventType) {
                                    "DOCTOR_REJECTED", "REMAKE_REQUIRED" -> Pair(Icons.Rounded.Cancel, LocalAppColors.current.danger)
                                    "DOCTOR_ACCEPTED", "ACCEPTED" -> Pair(Icons.Rounded.CheckCircle, LocalAppColors.current.success)
                                    "RECEIVED" -> Pair(Icons.Rounded.DownloadDone, LocalAppColors.current.primary)
                                    "REMADE_AND_SENT" -> Pair(Icons.Rounded.Send, LocalAppColors.current.warning)
                                    else -> Pair(Icons.Rounded.Info, LocalAppColors.current.textMuted)
                                }

                                Surface(
                                    color = LocalAppColors.current.surfaceAlt,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.5.dp, LocalAppColors.current.outline)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(log.eventType.replace("_", " "), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = color)
                                            log.notes?.let { Text(it, fontSize = 11.sp, color = LocalAppColors.current.text) }
                                            Text("${df.format(Date(log.timestamp))} • ${log.actorName}", fontSize = 10.sp, color = LocalAppColors.current.textMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ACTIONS BAR
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (order.status) {
                    "DRAFT" -> {
                        Button(
                            onClick = onSendToLab,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.warning, contentColor = LocalAppColors.current.background)
                        ) {
                            Icon(Icons.Rounded.Send, null)
                            Spacer(Modifier.width(6.dp))
                            Text(L.action_send, fontWeight = FontWeight.Bold)
                        }
                    }
                    "SENT" -> {
                        Button(
                            onClick = onMarkReceived,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color.Black)
                        ) {
                            Icon(Icons.Rounded.DownloadDone, null)
                            Spacer(Modifier.width(6.dp))
                            Text(L.action_receive, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { showReturnDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, LocalAppColors.current.danger)
                        ) {
                            Icon(Icons.Rounded.Refresh, null, tint = LocalAppColors.current.danger)
                            Spacer(Modifier.width(8.dp))
                            Text(L.action_return, color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold)
                        }
                    }
                    "RECEIVED" -> {
                        Button(
                            onClick = onMarkDelivered,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.success, contentColor = LocalAppColors.current.background)
                        ) {
                            Icon(Icons.Rounded.DoneAll, null)
                            Spacer(Modifier.width(6.dp))
                            Text(L.action_deliver, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { showReturnDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, LocalAppColors.current.danger)
                        ) {
                            Icon(Icons.Rounded.Refresh, null, tint = LocalAppColors.current.danger)
                            Spacer(Modifier.width(8.dp))
                            Text(L.action_return, color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold)
                        }

                        if (isDoctor) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onDoctorAccept,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.success, contentColor = LocalAppColors.current.background)
                                ) {
                                    Icon(Icons.Rounded.Check, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(L.accept_review)
                                }

                                Button(
                                    onClick = { showRejectDialog = true },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.danger, contentColor = LocalAppColors.current.background)
                                ) {
                                    Icon(Icons.Rounded.Close, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(L.reject_review)
                                }
                            }
                        }
                    }
                    "RETURNED_TO_LAB" -> {
                        Button(
                            onClick = { onResendRemake(System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000L) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.warning, contentColor = LocalAppColors.current.background)
                        ) {
                            Icon(Icons.Rounded.Send, null)
                            Spacer(Modifier.width(6.dp))
                            Text(L.action_send, fontWeight = FontWeight.Bold)
                        }
                    }
                    "DELIVERED" -> {
                        // Shows nothing
                    }
                }

                if (canEditOrder && order.status == "SENT") {
                    OutlinedButton(
                        onClick = { showEditFieldsDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, LocalAppColors.current.primary)
                    ) {
                        Icon(Icons.Rounded.Edit, null, tint = LocalAppColors.current.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("تعديل بيانات الطلب (Post-Send Revision)", color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // DOCTOR REJECT DIALOG
    if (showRejectDialog) {
        val standardReasons = listOf("Wrong Shade", "Poor Fit", "Wrong Design", "Damaged", "Incorrect Material", "Other")
        AlertDialog(
            onDismissRequest = { showRejectDialog = false },
            containerColor = LocalAppColors.current.surface,
            title = { Text("رفض الطبيب وإعادة الشغل (Doctor Rejection)", color = LocalAppColors.current.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("اختر سبب الرفض:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                    standardReasons.forEach { reason ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedReasonCategory = reason }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedReasonCategory == reason,
                                onClick = { selectedReasonCategory = reason }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(reason, color = LocalAppColors.current.text, fontSize = 13.sp)
                        }
                    }
                    if (selectedReasonCategory == "Other") {
                        OutlinedTextField(
                            value = customReasonInput,
                            onValueChange = { customReasonInput = it },
                            label = { Text("توضيح سبب الرفض") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val finalReason = if (selectedReasonCategory == "Other") customReasonInput.ifBlank { "Other" } else selectedReasonCategory
                        showRejectDialog = false
                        onDoctorReject(finalReason)
                    }
                ) {
                    Text("تأكيد الرفض (Reject)", color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRejectDialog = false }) { Text("إلغاء", color = LocalAppColors.current.textMuted) }
            }
        )
    }

    // RETURN TO LAB DIALOG
    if (showReturnDialog) {
        AlertDialog(
            onDismissRequest = { showReturnDialog = false },
            containerColor = LocalAppColors.current.surface,
            title = { Text("إرجاع الشغل للمعمل (Return to Lab)", color = LocalAppColors.current.text) },
            text = {
                OutlinedTextField(
                    value = returnReasonInput,
                    onValueChange = { returnReasonInput = it },
                    label = { Text("سبب الإرجاع (Return Reason)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val reason = returnReasonInput.ifBlank { "Adjustment requested" }
                        showReturnDialog = false
                        onReturnToLab(reason)
                    }
                ) {
                    Text("تأكيد الإرجاع", color = LocalAppColors.current.warning, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReturnDialog = false }) { Text("إلغاء", color = LocalAppColors.current.textMuted) }
            }
        )
    }

    // EDIT LAB FEE DIALOG
    if (showFeeEditDialog) {
        AlertDialog(
            onDismissRequest = { showFeeEditDialog = false },
            containerColor = LocalAppColors.current.surface,
            title = { Text("تعديل رسوم المعمل (Lab Fee)", color = LocalAppColors.current.text) },
            text = {
                OutlinedTextField(
                    value = feeInput,
                    onValueChange = { feeInput = it },
                    label = { Text("مبلغ رسوم المعمل (EGP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val fee = if (feeInput.isBlank()) null else feeInput.toDoubleOrNull()
                        showFeeEditDialog = false
                        onUpdateLabFee(fee)
                    }
                ) {
                    Text("حفظ المالي", color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFeeEditDialog = false }) { Text("إلغاء", color = LocalAppColors.current.textMuted) }
            }
        )
    }

    // EDIT FIELDS DIALOG
    if (showEditFieldsDialog) {
        var editLabName by remember { mutableStateOf(order.labName) }
        var editLabPhone by remember { mutableStateOf(order.labPhone) }
        var editWorkType by remember { mutableStateOf(order.workType) }
        var editUnits by remember { mutableStateOf(order.units.toString()) }
        var editTeeth by remember { mutableStateOf(order.toothNumbers) }
        var editShade by remember { mutableStateOf(order.shade) }

        AlertDialog(
            onDismissRequest = { showEditFieldsDialog = false },
            containerColor = LocalAppColors.current.surface,
            title = { Text("تعديل بيانات طلب المعمل", color = LocalAppColors.current.text) },
            text = {
                val isProcedureLinked = !order.procedureId.isNullOrBlank()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isProcedureLinked) {
                        Text(
                            "ملاحظة: تفاصيل الوصفة الطبية مرتبطة بعيادة التركيبات ولا يمكن تعديلها من هنا.",
                            color = LocalAppColors.current.warning,
                            fontSize = 11.sp
                        )
                    }
                    OutlinedTextField(value = editWorkType, onValueChange = { editWorkType = it }, label = { Text("Work Type") }, enabled = !isProcedureLinked)
                    OutlinedTextField(value = editLabName, onValueChange = { editLabName = it }, label = { Text("Lab Name") })
                    OutlinedTextField(value = editLabPhone, onValueChange = { editLabPhone = it }, label = { Text("Lab Phone") })
                    OutlinedTextField(value = editTeeth, onValueChange = { editTeeth = it }, label = { Text("Tooth Numbers") }, enabled = !isProcedureLinked)
                    OutlinedTextField(value = editShade, onValueChange = { editShade = it }, label = { Text("Shade") }, enabled = !isProcedureLinked)
                    OutlinedTextField(value = editUnits, onValueChange = { editUnits = it }, label = { Text("Units") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), enabled = !isProcedureLinked)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEditFieldsDialog = false
                        onUpdateOrderFields(
                            editLabName,
                            editLabPhone,
                            editWorkType,
                            editUnits.toIntOrNull() ?: 1,
                            editTeeth,
                            editShade,
                            order.expectedDate
                        )
                    }
                ) {
                    Text("حفظ التعديلات", color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditFieldsDialog = false }) { Text("إلغاء", color = LocalAppColors.current.textMuted) }
            }
        )
    }
}
