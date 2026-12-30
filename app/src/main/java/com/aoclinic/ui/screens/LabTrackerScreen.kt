package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.LabOrderEntity
import com.aoclinic.domain.AppResult
import com.aoclinic.ui.components.*
import com.aoclinic.ui.screens.lab.LabOrderCreateSheet
import com.aoclinic.ui.screens.lab.LabOrderDetailsSheet
import com.aoclinic.ui.screens.lab.ExistingLabOrderDialog
import com.aoclinic.data.repo.LAB_ORDER_CONFIRMATION_REQUIRED
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.aoclinic.system.ReportExportManagerEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch

private data class PendingLabOrderCreation(
    val patientId: String,
    val procedureId: String,
    val labName: String,
    val labPhone: String,
    val workType: String,
    val units: Int,
    val toothNumbers: String,
    val shade: String,
    val expectedDate: Long,
    val existingOrders: List<LabOrderEntity>
)

@Composable
fun LabTrackerScreen(
    patientId: String?,
    initialLabOrderId: String? = null,
    onBack: () -> Unit,
    onNavigateToPatient: ((String) -> Unit)? = null,
    onNavigateToProcedure: ((String) -> Unit)? = null,
    vm: LabVm = hiltViewModel()
) {
    val L = LocalStrings.current
    val scope = rememberCoroutineScope()

    val orders by vm.orders.collectAsState()
    val patients by vm.patients.collectAsState()
    val stats by vm.stats.collectAsState()
    val isDoctor by vm.isDoctor.collectAsState()
    val canSeeCost by vm.canSeeCost.collectAsState()
    val canCreateOrder by vm.canCreateOrder.collectAsState()
    val canEditOrder by vm.canEditOrder.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }

    var selectedOrderForDetails by remember { mutableStateOf<LabOrderEntity?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var duplicateCreateRequest by remember { mutableStateOf<PendingLabOrderCreation?>(null) }

    fun submitLabOrderCreation(
        patient: String,
        procedure: String,
        lab: String,
        phone: String,
        work: String,
        units: Int,
        teeth: String,
        shade: String,
        dueDate: Long,
        confirmedIds: Set<String>? = null
    ) {
        vm.createLabOrder(patient, procedure, lab, phone, work, units, teeth, shade, dueDate, confirmedIds) { result ->
            when (result) {
                is AppResult.Success -> {
                    showCreateSheet = false
                    duplicateCreateRequest = null
                }
                is AppResult.Error -> if (result.error.message == LAB_ORDER_CONFIRMATION_REQUIRED) {
                    scope.launch {
                        val existing = vm.labOrdersForProcedureOnce(procedure)
                        if (existing.isNotEmpty()) {
                            duplicateCreateRequest = PendingLabOrderCreation(
                                patient, procedure, lab, phone, work, units, teeth, shade, dueDate, existing
                            )
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(initialLabOrderId, orders) {
        val requestedOrder = orders.firstOrNull { it.id == initialLabOrderId }
        if (requestedOrder != null) selectedOrderForDetails = requestedOrder
    }

    val filteredOrders = remember(orders, searchQuery, statusFilter) {
        orders.filter { order ->
            val matchesStatus = when (statusFilter) {
                "ALL" -> true
                "SENT" -> order.status == "SENT"
                "RECEIVED" -> order.status == "RECEIVED"
                "DELIVERED" -> order.status == "DELIVERED"
                "RETURNED_TO_LAB" -> order.status == "RETURNED_TO_LAB"
                else -> true
            }
            matchesStatus && (
                order.patientName.contains(searchQuery, ignoreCase = true) ||
                order.labName.contains(searchQuery, ignoreCase = true) ||
                order.workType.contains(searchQuery, ignoreCase = true) ||
                order.toothNumbers.contains(searchQuery, ignoreCase = true)
            )
        }
    }

    val patientName = if (patientId != null && orders.isNotEmpty()) orders.first().patientName else null

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val reportExportManager = remember {
                EntryPointAccessors.fromApplication(context.applicationContext, ReportExportManagerEntryPoint::class.java).reportExportManager()
            }
            DetailTopBar(
                title = L.lab,
                onBack = onBack,
                badge = if (patientName != null) {
                    {
                        Surface(
                            color = LocalAppColors.current.primary.copy(0.1f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, LocalAppColors.current.primary.copy(0.2f))
                        ) {
                            Text(
                                text = patientName,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalAppColors.current.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else null,
                actions = {
                    if (isDoctor) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val now = System.currentTimeMillis()
                                    val start = now - 90L * 24 * 60 * 60 * 1000L
                                    val cid = vm.session.value.activeClinicId
                                    val file = reportExportManager.exportLabPdf(cid, start, now)
                                    if (file != null) {
                                        reportExportManager.shareFile(context, file, "application/pdf")
                                    } else {
                                        Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Export Lab Report PDF", tint = LocalAppColors.current.text)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (canCreateOrder) {
                FloatingActionButton(
                    onClick = { showCreateSheet = true },
                    containerColor = Cyan,
                    contentColor = Color.Black,
                    shape = CircleShape
                ) {
                    Icon(Icons.Rounded.Add, null)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            if (patientId == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatBox(label = L.tab_sent, value = stats.sentCount.toString(), color = LocalAppColors.current.warning, modifier = Modifier.weight(1f))
                    StatBox(label = L.tab_received, value = stats.receivedCount.toString(), color = LocalAppColors.current.primary, modifier = Modifier.weight(1f))
                    StatBox(label = L.tab_delivered, value = stats.deliveredCount.toString(), color = LocalAppColors.current.success, modifier = Modifier.weight(1f))
                    StatBox(label = L.tab_returned, value = stats.returnedCount.toString(), color = LocalAppColors.current.danger, modifier = Modifier.weight(1f))
                }
            }

            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    SmartTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = L.search,
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = LocalAppColors.current.primary) }
                    )
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filters = listOf("ALL", "SENT", "RECEIVED", "DELIVERED", "RETURNED_TO_LAB")
                    items(filters) { f ->
                        val isSelected = statusFilter == f
                        Surface(
                            onClick = { statusFilter = f },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) Cyan else LocalAppColors.current.surface,
                            border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.outline)
                        ) {
                            Text(
                                text = when (f) {
                                    "ALL" -> L.tab_all
                                    "SENT" -> L.tab_sent
                                    "RECEIVED" -> L.tab_received
                                    "DELIVERED" -> L.tab_delivered
                                    "RETURNED_TO_LAB" -> L.tab_returned
                                    else -> f
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) Color.Black else LocalAppColors.current.text,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            if (filteredOrders.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(emoji = "🧪", title = "No lab orders found")
                }
            } else {
                val now = System.currentTimeMillis()
                val overdueOrders = filteredOrders.filter { it.status == "SENT" && it.expectedDate > 0 && it.expectedDate < now }
                val regularOrders = filteredOrders.filter { !overdueOrders.contains(it) }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (overdueOrders.isNotEmpty()) {
                        item {
                            Surface(
                                color = LocalAppColors.current.danger.copy(0.1f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, LocalAppColors.current.danger.copy(0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "⚠️ ${L.overdue_header} (${overdueOrders.size})",
                                    modifier = Modifier.padding(12.dp),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = LocalAppColors.current.danger,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        items(overdueOrders) { order ->
                            val daysLate = ((now - order.expectedDate) / (24 * 60 * 60 * 1000L)).coerceAtLeast(1L)
                            LabOrderRow(
                                order = order,
                                showPatientName = patientId == null,
                                canSeeCost = canSeeCost,
                                overdueDays = daysLate,
                                onClick = { selectedOrderForDetails = order }
                            )
                        }
                    }

                    items(regularOrders) { order ->
                        LabOrderRow(
                            order = order,
                            showPatientName = patientId == null,
                            canSeeCost = canSeeCost,
                            overdueDays = null,
                            onClick = { selectedOrderForDetails = order }
                        )
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        LabOrderCreateSheet(
            patients = patients,
            initialPatientId = patientId,
            onGetProceduresForPatient = { pid -> vm.proceduresForPatient(pid) },
            onDismiss = { showCreateSheet = false },
            onCreate = { pid, procId, labName, labPhone, workType, units, toothNums, shade, expectedDate ->
                submitLabOrderCreation(pid, procId, labName, labPhone, workType, units, toothNums, shade, expectedDate)
            }
        )
    }

    duplicateCreateRequest?.let { pending ->
        ExistingLabOrderDialog(
            orders = pending.existingOrders,
            onOpenExisting = { order ->
                duplicateCreateRequest = null
                showCreateSheet = false
                selectedOrderForDetails = order
            },
            onCreateNew = { ids ->
                duplicateCreateRequest = null
                submitLabOrderCreation(
                    pending.patientId,
                    pending.procedureId,
                    pending.labName,
                    pending.labPhone,
                    pending.workType,
                    pending.units,
                    pending.toothNumbers,
                    pending.shade,
                    pending.expectedDate,
                    ids
                )
            },
            onDismiss = { duplicateCreateRequest = null }
        )
    }

    selectedOrderForDetails?.let { order ->
        val history by vm.historyForOrder(order.id).collectAsState(initial = emptyList())

        LabOrderDetailsSheet(
            order = order,
            history = history,
            isDoctor = isDoctor,
            canEditOrder = canEditOrder,
            canSeeCost = canSeeCost,
            onMarkReceived = {
                vm.markReceivedAtClinic(order.id) { res ->
                    if (res is AppResult.Success) selectedOrderForDetails = res.data
                }
            },
            onMarkDelivered = {
                vm.updateStatus(order.id, "DELIVERED") { res ->
                    if (res is AppResult.Success) selectedOrderForDetails = res.data
                }
            },
            onDoctorAccept = {
                vm.acceptLabOrder(order.id) { res ->
                    if (res is AppResult.Success) selectedOrderForDetails = res.data
                }
            },
            onDoctorReject = { reason ->
                vm.rejectLabOrder(order.id, reason) { res ->
                    if (res is AppResult.Success) selectedOrderForDetails = res.data
                }
            },
            onResendRemake = { expDate ->
                vm.resendRemake(order.id, expDate, order.version) { res ->
                    if (res is AppResult.Success) selectedOrderForDetails = res.data
                }
            },
            onUpdateLabFee = { newFee ->
                vm.updateLabFee(order.id, newFee) { _ -> }
            },
            onUpdateOrderFields = { lName, lPhone, wType, units, tNums, shade, expDate ->
                vm.updateLabOrderFields(order.id, lName, lPhone, wType, units, tNums, shade, expDate) { res ->
                    if (res is AppResult.Success) {
                        selectedOrderForDetails = res.data
                    }
                }
            },
            onDismiss = { selectedOrderForDetails = null },
            onSendToLab = {
                vm.sendLabOrder(order.id) { res ->
                    if (res is AppResult.Success) selectedOrderForDetails = res.data
                }
            },
            onReturnToLab = { reason ->
                vm.returnToLab(order.id, reason) { res ->
                    if (res is AppResult.Success) selectedOrderForDetails = res.data
                }
            },
            onNavigateToPatient = onNavigateToPatient,
            onNavigateToProcedure = onNavigateToProcedure
        )
    }
}

@Composable
fun StatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = LocalAppColors.current.surface,
        border = androidx.compose.foundation.BorderStroke(0.5.dp, LocalAppColors.current.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = color,
                fontWeight = FontWeight.Black
            )
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = LocalAppColors.current.textMuted,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
fun LabOrderRow(order: LabOrderEntity, showPatientName: Boolean, canSeeCost: Boolean, overdueDays: Long?, onClick: () -> Unit) {
    val L = LocalStrings.current
    val statusColor = when (order.status) {
        "DRAFT" -> LocalAppColors.current.primary
        "SENT" -> LocalAppColors.current.warning
        "RECEIVED" -> LocalAppColors.current.primary
        "DELIVERED" -> LocalAppColors.current.success
        "RETURNED_TO_LAB" -> LocalAppColors.current.danger
        else -> LocalAppColors.current.primary
    }

    val df = remember { SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH) }

    AOClinicCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(statusColor.copy(0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Science, null, tint = statusColor)
            }

            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    text = order.workType,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )
                Text(
                    text = "${order.labName} • Teeth: ${order.toothNumbers.ifBlank { "-" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalAppColors.current.textMuted
                )
                if (showPatientName) {
                    Text(
                        text = order.patientName,
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalAppColors.current.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (overdueDays != null) {
                    Text(
                        text = String.format(L.days_late_format, overdueDays),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.danger,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (order.status == "RECEIVED") {
                    val reviewText = when (order.doctorReviewStatus?.uppercase()) {
                        "ACCEPTED" -> L.review_accepted
                        "REJECTED" -> L.review_rejected
                        else -> L.review_unset
                    }
                    Text(
                        text = reviewText,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (order.doctorReviewStatus?.uppercase()) {
                            "ACCEPTED" -> LocalAppColors.current.success
                            "REJECTED" -> LocalAppColors.current.danger
                            else -> LocalAppColors.current.textMuted
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                StatusBadge(
                    style = when (order.status) {
                        "SENT" -> BadgeStyle.UPCOMING
                        "DELIVERED" -> BadgeStyle.DONE
                        "RETURNED_TO_LAB" -> BadgeStyle.IN_PROGRESS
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
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${L.due_date}: ${df.format(Date(order.expectedDate))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (overdueDays != null) LocalAppColors.current.danger else LocalAppColors.current.warning,
                    fontSize = 11.sp
                )
            }
        }
    }
}
