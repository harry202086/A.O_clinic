package com.aoclinic.ui.screens

import com.aoclinic.domain.Piastres
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.aoclinic.data.db.LabOrderEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.TopBar
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun PathologyImagePickerSlot(label: String, fileName: String?, vm: PathologyVm, modifier: Modifier = Modifier, onImagePicked: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { scope.launch { onImagePicked(vm.uploadImage(it)) } }
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        AOClinicText(label, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
        Spacer(Modifier.height(4.dp))
        Surface(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .sizeIn(maxWidth = 72.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clickable { picker.launch("image/*") },
            shape = RoundedCornerShape(16.dp),
            color = LocalAppColors.current.surfaceAlt,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (fileName != null) {
                    AsyncImage(model = vm.photoFile(fileName), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Rounded.AddAPhoto, null, tint = AccentPurple, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PathologyTrackerScreen(patientId: String?, onBack: () -> Unit) {
    val vm: PathologyVm = hiltViewModel()
    val orders by vm.orders.collectAsState()
    val patients by vm.patients.collectAsState()
    val stats by vm.stats.collectAsState()
    
    val userProfile by vm.userProfile.collectAsState()
    val role = userProfile?.role ?: UserRole.OWNER
    val isDoctor = role == UserRole.OWNER || role == UserRole.SPECIALIST
    
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    
    var showAddDialog by remember { mutableStateOf(false) }
    var editingOrder by remember { mutableStateOf<LabOrderEntity?>(null) }
    var showDetailDialog by remember { mutableStateOf<LabOrderEntity?>(null) }

    val filteredOrders = remember(orders, searchQuery, statusFilter) {
        orders.filter { 
            (statusFilter == "ALL" || it.status == statusFilter) &&
            (it.patientName.contains(searchQuery, ignoreCase = true) || it.labName.contains(searchQuery, ignoreCase = true) || it.workType.contains(searchQuery, ignoreCase = true))
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopBar(
                title = if(isDoctor) "Pathology Lab" else "معمل التحاليل",
                subtitle = if(patientId != null) "Biopsy & Samples" else "Pathology tracking",
                onBack = onBack
            )
        },
        floatingActionButton = {
            LargeFloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = AccentPurple,
                contentColor = Color.White,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.padding(bottom = 20.dp)
            ) {
                Icon(Icons.Rounded.Science, null, modifier = Modifier.size(30.dp))
            }
        }
    ) { padding ->
        GlassBackground {
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (patientId == null) {
                    PathologyDashboard(stats, isDoctor)
                }

                AOClinicCard(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Column {
                        TextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { AOClinicText(if(isDoctor) "Search biopsy/patient..." else "بحث في التحاليل...", color = LocalAppColors.current.textMuted, style = MaterialTheme.typography.bodyMedium) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = AccentPurple, modifier = Modifier.size(20.dp)) },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                cursorColor = AccentPurple,
                                focusedTextColor = LocalAppColors.current.text,
                                unfocusedTextColor = LocalAppColors.current.text
                            ),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            val filters = listOf("ALL", "SENT", "RECEIVED", "DELIVERED")
                            items(filters) { f ->
                                val isSelected = statusFilter == f
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { statusFilter = f },
                                    label = { AOClinicText(f, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if(isSelected) LocalAppColors.current.onPrimary else LocalAppColors.current.textMuted) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AccentPurple,
                                        selectedLabelColor = Color.White,
                                        containerColor = LocalAppColors.current.chipNeutral,
                                        labelColor = LocalAppColors.current.textMuted
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(enabled = true, selected = isSelected, borderColor = MaterialTheme.colorScheme.outline, selectedBorderColor = Color.Transparent)
                                )
                            }
                        }
                    }
                }

                if (filteredOrders.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Biotech, null, modifier = Modifier.size(80.dp), tint = LocalAppColors.current.textMuted.copy(alpha = 0.4f))
                            Spacer(Modifier.height(16.dp))
                            AOClinicText(if(isDoctor) "No pathology records" else "لا توجد سجلات تحاليل", color = LocalAppColors.current.textMuted, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    LazyColumn(
                        Modifier.weight(1f).fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(filteredOrders, key = { it.id }) { order ->
                            PathologyOrderCard(order, isDoctor,
                                onClick = { showDetailDialog = order }
                            )
                        }
                        item { Spacer(Modifier.height(100.dp)) }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingOrder != null) {
        AddEditPathologyDialog(
            order = editingOrder,
            patients = patients,
            isDoctor = isDoctor,
            vm = vm,
            onDismiss = { showAddDialog = false; editingOrder = null },
            onConfirm = { order -> 
                vm.saveOrder(order)
                showAddDialog = false
                editingOrder = null
            }
        )
    }

    if (showDetailDialog != null) {
        PathologyDetailDialog(
            order = showDetailDialog!!,
            isDoctor = isDoctor,
            vm = vm,
            onDismiss = { showDetailDialog = null },
            onEdit = { editingOrder = it; showDetailDialog = null },
            onDelete = { vm.deleteOrder(it); showDetailDialog = null },
            onStatusChange = { status ->
                vm.updateStatus(showDetailDialog!!, status)
                showDetailDialog = null
            }
        )
    }
}

@Composable
fun PathologyDashboard(stats: LabStats, isDoctor: Boolean) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { PathStatCard(label = if(isDoctor) "Pending" else "قيد الفحص", value = stats.pendingCount.toString(), color = Warning, icon = Icons.Rounded.HourglassEmpty) }
        item { PathStatCard(label = if(isDoctor) "Returned" else "مرتجع", value = stats.returnedCount.toString(), color = PrimaryBlue, icon = Icons.Rounded.Replay) }
        item { PathStatCard(label = if(isDoctor) "Total Done" else "تم الانتهاء", value = stats.completedCount.toString(), color = Success, icon = Icons.Rounded.TaskAlt) }
    }
}

@Composable
fun PathStatCard(label: String, value: String, color: Color, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    AOClinicRow(
        modifier = Modifier.width(110.dp)
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            AOClinicText(value, fontWeight = FontWeight.Black, style = MaterialTheme.typography.bodyLarge)
            AOClinicText(label, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun PathologyOrderCard(order: LabOrderEntity, isDoctor: Boolean, onClick: () -> Unit) {
    AOClinicCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val statusColor = when(order.status) {
                "SENT" -> Gold
                "RECEIVED" -> PrimaryBlue
                "DELIVERED" -> Green
                else -> Color.Gray
            }
            
            Surface(modifier = Modifier.size(56.dp), shape = RoundedCornerShape(16.dp), color = statusColor.copy(0.12f), border = BorderStroke(1.dp, statusColor.copy(0.1f))) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Science, null, tint = statusColor, modifier = Modifier.size(26.dp))
                }
            }

            Column(Modifier.weight(1f)) {
                AOClinicText(order.patientName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                AOClinicText(order.workType, color = LocalAppColors.current.textMuted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                PathLabStatusBadge(order.status, isDoctor)
            }
            
            Icon(Icons.Rounded.ChevronRight, null, tint = LocalAppColors.current.textMuted)
        }
    }
}

@Composable
fun PathologyDetailDialog(
    order: LabOrderEntity,
    isDoctor: Boolean,
    vm: PathologyVm,
    onDismiss: () -> Unit,
    onEdit: (LabOrderEntity) -> Unit,
    onDelete: (String) -> Unit,
    onStatusChange: (String) -> Unit
) {
    val df = remember { SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH) }
    Dialog(onDismissRequest = onDismiss) {
        AOClinicCard {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    AOClinicText(if(isDoctor) "Biopsy Details" else "تفاصيل العينة", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                    IconButton(onClick = onDismiss, modifier = Modifier.background(LocalAppColors.current.surfaceAlt, CircleShape)) { Icon(Icons.Rounded.Close, null, tint = LocalAppColors.current.textMuted, modifier = Modifier.size(18.dp)) }
                }
                
                Spacer(Modifier.height(20.dp))
                PathDetailRow(if(isDoctor) "Patient" else "المريض", order.patientName, Icons.Rounded.Person)
                PathDetailRow(if(isDoctor) "Test Type" else "نوع التحليل", order.workType, Icons.Rounded.Science)
                PathDetailRow(if(isDoctor) "Lab" else "المعمل", order.labName, Icons.Rounded.LocalHospital)
                PathDetailRow(if(isDoctor) "Date Sent" else "تاريخ الإرسال", if (order.sentDate <= 0L) "Not sent yet" else df.format(Date(order.sentDate)), Icons.Rounded.CalendarToday)
                
                Spacer(Modifier.height(24.dp))
                
                // Images
                val images = listOfNotNull(
                    order.orderImageUrl?.let { it to (if(isDoctor) "Request" else "طلب الفحص") },
                    order.prosthesisImageUrl?.let { it to (if(isDoctor) "Specimen" else "العينة") },
                    order.preInsertionImageUrl?.let { it to (if(isDoctor) "Report" else "التقرير") }
                )
                if (images.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(images) { (url, label) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Surface(modifier = Modifier.size(100.dp), shape = RoundedCornerShape(12.dp), color = LocalAppColors.current.surfaceAlt, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                    AsyncImage(model = vm.photoFile(url), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                                Spacer(Modifier.height(4.dp))
                                AOClinicText(label, color = LocalAppColors.current.textMuted, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AOClinicButton(onClick = { onStatusChange("RECEIVED") }, modifier = Modifier.weight(1f), text = if(isDoctor) "Recvd" else "استلام", variant = ButtonVariant.PRIMARY)
                    AOClinicButton(onClick = { onStatusChange("DELIVERED") }, modifier = Modifier.weight(1f), text = if(isDoctor) "Done" else "تسليم", variant = ButtonVariant.SUCCESS)
                }
                
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    IconButton(onClick = { onEdit(order) }, modifier = Modifier.background(PrimaryBlue.copy(0.1f), CircleShape)) { Icon(Icons.Rounded.Edit, null, tint = PrimaryBlue, modifier = Modifier.size(18.dp)) }
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = { onDelete(order.id) }, modifier = Modifier.background(Error.copy(0.1f), CircleShape)) { Icon(Icons.Rounded.Delete, null, tint = Error, modifier = Modifier.size(18.dp)) }
                }
            }
        }
    }
}

@Composable
fun AddEditPathologyDialog(
    order: LabOrderEntity?,
    patients: List<PatientEntity>,
    isDoctor: Boolean,
    vm: PathologyVm,
    onDismiss: () -> Unit,
    onConfirm: (LabOrderEntity) -> Unit
) {
    val L = LocalStrings.current
    var patientName by remember { mutableStateOf(order?.patientName ?: "") }
    var selectedPatientId by remember { mutableStateOf(order?.patientId ?: "") }
    var testType by remember { mutableStateOf(order?.workType ?: "") }
    var labName by remember { mutableStateOf(order?.labName ?: "") }
    var cost by remember { mutableStateOf(order?.cost?.toString() ?: "") }
    
    var reqImg by remember { mutableStateOf(order?.orderImageUrl) }
    var specImg by remember { mutableStateOf(order?.prosthesisImageUrl) }
    var repImg by remember { mutableStateOf(order?.preInsertionImageUrl) }

    Dialog(onDismissRequest = onDismiss) {
        AOClinicCard {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AOClinicText(if(order == null) "New Pathology Case" else "Edit Case", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                
                AOClinicTextField(value = patientName, onValueChange = { patientName = it }, label = if(isDoctor) "Patient Name" else "اسم المريض", leadingIcon = { Icon(Icons.Rounded.Person, null, tint = AccentPurple) })
                AOClinicTextField(value = testType, onValueChange = { testType = it }, label = if(isDoctor) "Test/Biopsy Type" else "نوع التحليل/العينة", leadingIcon = { Icon(Icons.Rounded.Science, null, tint = AccentPurple) })
                AOClinicTextField(value = labName, onValueChange = { labName = it }, label = if(isDoctor) "Pathology Lab" else "المعمل", leadingIcon = { Icon(Icons.Rounded.LocalHospital, null, tint = AccentPurple) })
                AOClinicTextField(value = cost, onValueChange = { cost = it }, label = if(isDoctor) "Cost" else "التكلفة", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), leadingIcon = { Icon(Icons.Rounded.Payments, null, tint = AccentPurple) })
                
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PathologyImagePickerSlot("Request", reqImg, vm, Modifier.weight(1f)) { reqImg = it }
                    PathologyImagePickerSlot("Specimen", specImg, vm, Modifier.weight(1f)) { specImg = it }
                    PathologyImagePickerSlot("Report", repImg, vm, Modifier.weight(1f)) { repImg = it }
                }
                
                AOClinicButton(
                    onClick = {
                        onConfirm(LabOrderEntity(
                            id = order?.id ?: UUID.randomUUID().toString(),
                            patientId = selectedPatientId,
                            patientName = patientName,
                            labName = labName,
                            workType = testType,
                            category = "PATHOLOGY",
                            cost = cost.toDoubleOrNull(),
                            costPiastres = cost.toDoubleOrNull()?.let { Piastres.fromPounds(it) },
                            orderImageUrl = reqImg,
                            prosthesisImageUrl = specImg,
                            preInsertionImageUrl = repImg,
                            status = order?.status ?: "SENT"
                        ))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    text = L.save,
                    variant = ButtonVariant.PRIMARY
                )
            }
        }
    }
}

@Composable
fun PathLabStatusBadge(status: String, isDoctor: Boolean) {
    val (text, color) = when(status) {
        "SENT" -> (if(isDoctor) "Sent" else "تم الإرسال") to Warning
        "RECEIVED" -> (if(isDoctor) "Received" else "استلام العيادة") to PrimaryBlue
        "DELIVERED" -> (if(isDoctor) "Delivered" else "تم التسليم") to Success
        else -> status to Color.Gray
    }
    Surface(color = color.copy(0.12f), shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, color.copy(0.2f))) {
        AOClinicText(text, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
    }
}

@Composable
fun PathDetailRow(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Icon(icon, null, tint = AccentPurple, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            AOClinicText(label, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
            AOClinicText(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        }
    }
}
