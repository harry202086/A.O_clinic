package com.aoclinic.ui.screens.patient

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import java.util.Calendar
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.PatientFinance
import com.aoclinic.domain.RefundReason
import com.aoclinic.domain.RecordStatus
import com.aoclinic.system.UserRole
import com.aoclinic.ui.screens.PatientProfileVm
import com.aoclinic.ui.screens.PatientProfileUiEvent
import com.aoclinic.ui.screens.procedure.ScheduleNextAppointmentDialog
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.system.ReportExportManagerEntryPoint
import com.aoclinic.system.ReportConfig
import com.aoclinic.system.ReportPeriod
import dagger.hilt.android.EntryPointAccessors
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.domain.TimelineEntry
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientProfileScreen(
    patientId: String,
    appointmentId: String? = null,
    onBack: () -> Unit,
    onOpenChart: () -> Unit,
    onOpenProcedure: (String, Int, String) -> Unit,
    onOpenFiles: (String) -> Unit,
    onEditPatient: (String) -> Unit,
    onTransferPatient: (String) -> Unit,
    onOpenPatient: (String) -> Unit,
    onOpenWalletStatement: (String) -> Unit,
    onOpenLabOrders: ((String) -> Unit)? = null,
    onOpenAppointment: (() -> Unit)? = null,
    vm: PatientProfileVm = hiltViewModel(),
) {
    val uiState by vm.uiState.collectAsState()
    val patient by vm.patient.collectAsState()
    val finance by vm.finance.collectAsState()
    val session by vm.session.collectAsState()

    // Role-based Language
    val isDoctor = session.role == UserRole.OWNER || session.role == UserRole.SPECIALIST
    val strings = if (isDoctor) EnglishStrings else ArabicStrings

    CompositionLocalProvider(LocalStrings provides strings) {
        val L = LocalStrings.current
        var selectedTab by remember { mutableIntStateOf(0) }
        var showQuickPayment by remember { mutableStateOf(false) }
        var showDiscountDialog by remember { mutableStateOf(false) }
        var showRefundDialog by remember { mutableStateOf(false) }
        var discountAmountText by remember { mutableStateOf("") }
        var discountReasonText by remember { mutableStateOf("") }
        var refundAmountText by remember { mutableStateOf("") }
        var refundAsCredit by remember { mutableStateOf(true) }
        var retainedAmountText by remember { mutableStateOf("") }
        var refundReason by remember { mutableStateOf(RefundReason.TREATMENT_CANCELLED) }
        var refundNote by remember { mutableStateOf("") }
        val selectedProcedureIds = remember { mutableStateListOf<String>() }
        var showMenu by remember { mutableStateOf(false) }
        
        var showAppointmentDialog by remember { mutableStateOf(false) }
        var showTransferDialog by remember { mutableStateOf(false) }
        var showDeleteConfirm by remember { mutableStateOf(false) }
        var showReportPeriodDialog by remember { mutableStateOf(false) }
        var selectedReportPeriod by remember { mutableStateOf(ReportPeriod.ALL_TIME) }
        
        var nextApptTime by remember { mutableLongStateOf(System.currentTimeMillis() + 86400000L) }
        var nextApptNote by remember { mutableStateOf("") }
        var fabExpanded by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(patientId, appointmentId) {
            vm.init(patientId, appointmentId)
            vm.loadClinicDoctors()
        }

        LaunchedEffect(uiState.error) {
            uiState.error?.let { err ->
                snackbarHostState.showSnackbar(err.message)
                vm.dismissError()
            }
        }

        GlassBackground {
            if (uiState.isLoading && patient == null) {
                LoadingScreen()
            } else if (uiState.error != null && patient == null) {
                ErrorState(message = uiState.error?.message ?: L.retry, onRetry = { vm.dismissError() })
            } else {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    containerColor = Color.Transparent,
                    topBar = {
                        DetailTopBar(
                            title = L.patient_profile,
                            onBack = onBack,
                            badge = {
                                if (finance.debt > 0.1) {
                                    StatusBadge(BadgeStyle.DEBT, "%.0f".format(finance.debt))
                                }
                            },
                            actions = {
                                Box {
                                    IconButton(onClick = { showMenu = true }) {
                                        Icon(Icons.Rounded.MoreVert, null, tint = Color.White)
                                    }
                                    DropdownMenu(
                                        expanded = showMenu,
                                        onDismissRequest = { showMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(L.files) },
                                            onClick = { showMenu = false; patient?.let { onOpenFiles(it.id) } },
                                            leadingIcon = { Icon(Icons.Rounded.Folder, null) }
                                        )
                                        if (isDoctor) {
                                            DropdownMenuItem(
                                                text = { Text("Export Patient Report PDF") },
                                                onClick = { showMenu = false; showReportPeriodDialog = true },
                                                leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, null) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Transfer Case") },
                                                onClick = { showMenu = false; showTransferDialog = true },
                                                leadingIcon = { Icon(Icons.Rounded.SyncAlt, null) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text(L.edit) },
                                                onClick = { showMenu = false; patient?.let { onEditPatient(it.id) } },
                                                leadingIcon = { Icon(Icons.Rounded.Edit, null) }
                                            )
                                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                            DropdownMenuItem(
                                                text = { Text(L.delete, color = AOColors.Error) },
                                                onClick = { showMenu = false; showDeleteConfirm = true },
                                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = AOColors.Error) }
                                            )
                                        }
                                    }
                                }
                            }
                        )
                    },
                    floatingActionButton = {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (fabExpanded) {
                                // New Payment
                                SmallFloatingActionButton(
                                    onClick = { 
                                        fabExpanded = false
                                        showQuickPayment = true 
                                    },
                                    containerColor = AOColors.MoneyPositive,
                                    contentColor = Color.Black
                                ) {
                                    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.AddCard, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(L.new_payment, fontWeight = FontWeight.Bold)
                                    }
                                }
                                
                                // New Procedure
                                if (isDoctor) {
                                    SmallFloatingActionButton(
                                        onClick = { 
                                            fabExpanded = false
                                            onOpenChart() 
                                        },
                                        containerColor = AOColors.AccentBlue,
                                        contentColor = Color.White
                                    ) {
                                        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(L.new_procedure, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                
                                // Schedule Visit
                                SmallFloatingActionButton(
                                    onClick = { 
                                        fabExpanded = false
                                        showAppointmentDialog = true 
                                    },
                                    containerColor = AOColors.Gold,
                                    contentColor = Color.Black
                                ) {
                                    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Event, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(if (isDoctor) "Schedule Visit" else "جدولة ميعاد", fontWeight = FontWeight.Bold)
                                    }
                                }

                                // Discount
                                if (isDoctor) {
                                    SmallFloatingActionButton(
                                        onClick = {
                                            fabExpanded = false
                                            showDiscountDialog = true
                                        },
                                        containerColor = AOColors.AccentPurple,
                                        contentColor = Color.White
                                    ) {
                                        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Percent, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Discount", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                // Refund
                                if (isDoctor) {
                                    SmallFloatingActionButton(
                                        onClick = {
                                            fabExpanded = false
                                            showRefundDialog = true
                                        },
                                        containerColor = AOColors.Error,
                                        contentColor = Color.White
                                    ) {
                                        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.MoneyOff, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Refund", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                            
                            FloatingActionButton(
                                onClick = { fabExpanded = !fabExpanded },
                                containerColor = if (fabExpanded) Color.Gray else AOColors.AccentBlue,
                                contentColor = Color.White,
                                shape = CircleShape
                            ) {
                                Icon(
                                    if (fabExpanded) Icons.Rounded.Close else Icons.Rounded.Add,
                                    contentDescription = null
                                )
                            }
                        }
                    }
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(horizontal = 16.dp)
                    ) {
                        // HEADER - Patient Command Center Header
                        patient?.let { p ->
                            PatientCommandCenterHeader(
                                patient = p,
                                uiState = uiState,
                                finance = finance,
                                isDoctor = isDoctor,
                                onOpenChart = onOpenChart,
                                onOpenProcedure = onOpenProcedure,
                                onScheduleVisit = { showAppointmentDialog = true },
                                onAddPayment = { showQuickPayment = true },
                                onOpenFiles = { onOpenFiles(p.id) }
                            )
                        }

                        Spacer(Modifier.height(16.dp))

                        // TABS
                        PatientProfileTabs(
                            selectedTab = selectedTab,
                            onTabSelected = { selectedTab = it }
                        )

                        Spacer(Modifier.height(12.dp))

                        // CONTENT based on TAB
                        Box(Modifier.weight(1f)) {
                            when (selectedTab) {
                                0 -> ClinicalTab(
                                    vm = vm,
                                    isDoctor = isDoctor,
                                    onOpenChart = onOpenChart,
                                    onOpenProcedure = onOpenProcedure,
                                    onAddPayment = { showQuickPayment = true }
                                )
                                1 -> PatientHistoryTab(
                                    timeline = uiState.timeline,
                                    onOpenProcedure = onOpenProcedure,
                                    onOpenWalletStatement = { id -> onOpenWalletStatement(id) },
                                    onOpenLabOrders = { id -> onOpenLabOrders?.invoke(id) },
                                    onOpenAppointment = { onOpenAppointment?.invoke() }
                                )
                                2 -> PatientFinancialTab(
                                    finance = finance,
                                    ledgerEntries = uiState.timeline.filterIsInstance<com.aoclinic.domain.TimelineEntry.LedgerEntry>().map { it.entry },
                                    onAddPayment = { showQuickPayment = true },
                                    onOpenWalletStatement = { onOpenWalletStatement(patientId) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showQuickPayment) {
            QuickPaymentSheet(
                patientName = patient?.name ?: "",
                debtRemaining = finance.debt,
                onDismiss = { showQuickPayment = false },
                onConfirm = { amount, source ->
                    if (amount > 0) {
                        vm.onEvent(PatientProfileUiEvent.AddPayment(amount, "Quick Payment", source))
                    }
                    showQuickPayment = false
                }
            )
        }

        if (showAppointmentDialog) {
            ScheduleNextAppointmentDialog(
                nextAppointmentTime = nextApptTime,
                onTimeChange = { nextApptTime = it },
                nextAppointmentNote = nextApptNote,
                onNoteChange = { nextApptNote = it },
                busySlots = uiState.appointments.filter { 
                    val cal = Calendar.getInstance().apply { timeInMillis = it.date }
                    val target = Calendar.getInstance().apply { timeInMillis = nextApptTime }
                    cal.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                    cal.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
                },
                onDismiss = { showAppointmentDialog = false },
                onBack = { showAppointmentDialog = false },
                onConfirm = {
                    vm.onEvent(PatientProfileUiEvent.ScheduleAppointment(nextApptTime, nextApptNote))
                    showAppointmentDialog = false
                    nextApptNote = ""
                }
            )
        }

        if (showTransferDialog) {
            PatientTransferDialog(
                doctors = uiState.clinicDoctors,
                onDismiss = { showTransferDialog = false },
                onConfirm = { doctorUid ->
                    vm.transferCaseTo(doctorUid)
                    showTransferDialog = false
                }
            )
        }

        if (showReportPeriodDialog) {
            val context = LocalContext.current
            val reportExportManager = remember {
                EntryPointAccessors.fromApplication(context.applicationContext, ReportExportManagerEntryPoint::class.java).reportExportManager()
            }
            AlertDialog(
                onDismissRequest = { showReportPeriodDialog = false },
                containerColor = Layer1,
                title = { Text("Select Report Period", color = TextPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReportPeriod.entries.forEach { period ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedReportPeriod = period }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedReportPeriod == period,
                                    onClick = { selectedReportPeriod = period }
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(period.name.replace("_", " "), color = TextPrimary)
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showReportPeriodDialog = false
                            patient?.let { p ->
                                scope.launch {
                                    val file = reportExportManager.exportPatientReportPdf(p.id, ReportConfig(period = selectedReportPeriod))
                                    if (file != null) {
                                        reportExportManager.shareFile(context, file, "application/pdf")
                                    } else {
                                        Toast.makeText(context, "Export failed or unauthorized", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color.Black)
                    ) {
                        Text("Export")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showReportPeriodDialog = false }) {
                        Text("Cancel", color = TextSecondary)
                    }
                }
            )
        }

        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                containerColor = Layer1,
                title = { Text(L.delete_patient, color = TextPrimary) },
                text = { Text(L.delete_profile_confirm, color = TextSecondary) },
                confirmButton = {
                    TextButton(onClick = { 
                        showDeleteConfirm = false
                        vm.deletePatient(onBack) 
                    }) {
                        Text(L.delete, color = AOColors.Error, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) {
                        Text(L.cancel, color = TextSecondary)
                    }
                }
            )
        }

        if (showDiscountDialog) {
            AlertDialog(
                onDismissRequest = { showDiscountDialog = false },
                title = { Text("Apply Discount") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = discountAmountText,
                            onValueChange = { if (it.all { c -> c.isDigit() }) discountAmountText = it },
                            label = { Text("Amount") },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = discountReasonText,
                            onValueChange = { discountReasonText = it },
                            label = { Text("Reason") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val amt = discountAmountText.toDoubleOrNull() ?: 0.0
                            if (amt > 0) {
                                vm.applyGlobalDiscount(amt, discountReasonText.ifBlank { "Discount" })
                            }
                            showDiscountDialog = false
                            discountAmountText = ""
                            discountReasonText = ""
                        },
                        enabled = discountAmountText.toDoubleOrNull() != null && (discountAmountText.toDoubleOrNull() ?: 0.0) > 0
                    ) { Text("Apply") }
                },
                dismissButton = {
                    TextButton(onClick = { showDiscountDialog = false }) { Text("Cancel") }
                }
            )
        }

        if (showRefundDialog) {
            val activeProcedures = uiState.records.filter { it.status == RecordStatus.ACTIVE }
            val creditMode = refundReason == RefundReason.TREATMENT_CANCELLED && refundAsCredit
            AlertDialog(
                onDismissRequest = { showRefundDialog = false },
                title = { Text("Issue Refund") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Current wallet balance: ${finance.walletBalance}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        if (!creditMode) {
                            OutlinedTextField(
                                value = refundAmountText,
                                onValueChange = { if (it.all { c -> c.isDigit() }) refundAmountText = it },
                                label = { Text("Amount") },
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Text("Reason", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                RefundReason.TREATMENT_CANCELLED to "Treatment Cancelled",
                                RefundReason.OTHER_REASON to "Other Reason"
                            ).forEach { (reason, label) ->
                                FilterChip(
                                    selected = refundReason == reason,
                                    onClick = { refundReason = reason },
                                    label = { Text(label) }
                                )
                            }
                        }
                        if (refundReason == RefundReason.TREATMENT_CANCELLED) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = refundAsCredit,
                                    onClick = { refundAsCredit = true },
                                    label = { Text("Keep as credit") }
                                )
                                FilterChip(
                                    selected = !refundAsCredit,
                                    onClick = { refundAsCredit = false },
                                    label = { Text("Refund cash") }
                                )
                            }
                        }
                        if (refundReason == RefundReason.TREATMENT_CANCELLED && activeProcedures.isNotEmpty()) {
                            Text("Procedures cancelled", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            activeProcedures.forEach { proc ->
                                val isSelected = selectedProcedureIds.contains(proc.id)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (isSelected) selectedProcedureIds.remove(proc.id)
                                            else selectedProcedureIds.add(proc.id)
                                        }
                                        .padding(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            if (checked) selectedProcedureIds.add(proc.id)
                                            else selectedProcedureIds.remove(proc.id)
                                        }
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Tooth #${proc.toothNumber} · ${proc.procedureType.name}", color = Color.White, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        if (refundReason == RefundReason.TREATMENT_CANCELLED) {
                            OutlinedTextField(
                                value = retainedAmountText,
                                onValueChange = { if (it.all { c -> c.isDigit() }) retainedAmountText = it },
                                label = { Text("Retained amount (materials / lab cost)") },
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "The retained amount stays as clinic income. The rest of the paid money becomes patient credit or is refunded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        OutlinedTextField(
                            value = refundNote,
                            onValueChange = { refundNote = it },
                            label = { Text("Optional Note") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val amt = if (creditMode) 0.0 else (refundAmountText.toDoubleOrNull() ?: 0.0)
                            val retained = if (refundReason == RefundReason.TREATMENT_CANCELLED) (retainedAmountText.toDoubleOrNull() ?: 0.0) else 0.0
                            if (creditMode || amt > 0) {
                                vm.onEvent(PatientProfileUiEvent.AddRefund(amt, refundReason, refundNote, selectedProcedureIds.toList(), retained))
                            }
                            showRefundDialog = false
                            refundAmountText = ""
                            refundNote = ""
                            selectedProcedureIds.clear()
                            retainedAmountText = ""
                            refundAsCredit = true
                        },
                        enabled = (creditMode || (refundAmountText.toDoubleOrNull() ?: 0.0) > 0)
                                && (refundReason != RefundReason.TREATMENT_CANCELLED || selectedProcedureIds.isNotEmpty())
                    ) { Text(if (creditMode) "Confirm Cancel" else "Confirm Refund", color = AOColors.Error) }
                },
                dismissButton = {
                    TextButton(onClick = { showRefundDialog = false }) { Text("Cancel") }
                }
            )
        }
    }
}

@Composable
fun PatientTransferDialog(
    doctors: List<com.aoclinic.system.UserProfile>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Layer1,
        title = { Text("Transfer Case", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Select a doctor to transfer this patient to:", color = TextSecondary, fontSize = 14.sp)
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(doctors) { doctor ->
                        AOClinicCard(
                            containerColor = Layer2,
                            modifier = Modifier.padding(vertical = 4.dp).clickable { onConfirm(doctor.uid) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Person, null, tint = Cyan)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(doctor.name, color = TextPrimary, fontWeight = FontWeight.Bold)
                                    Text(doctor.role.name, color = TextSecondary, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PatientHeroCard(
    patient: PatientEntity,
    finance: PatientFinance,
    familyMembers: List<PatientEntity>,
    onMemberClick: (String) -> Unit
) {
    val L = LocalStrings.current
    val avatarInitials = patient.name.split(" ").filter { it.isNotBlank() }.take(2).map { it.first() }.joinToString("").uppercase()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(GlassDesign.SurfaceColor)
            .border(0.5.dp, Color.White.copy(0.05f), RoundedCornerShape(22.dp))
    ) {
        // Top section with gradient overlay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(AOColors.AccentBlue.copy(0.05f), Color.Transparent)))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Avatar
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(ShapeAvatar)
                        .background(Brush.linearGradient(listOf(AOColors.AccentBlue, AOColors.AccentPurple)))
                        .padding(2.dp)
                        .clip(ShapeAvatar)
                        .background(GlassDesign.BackgroundColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = avatarInitials,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = AOColors.AccentBlue
                    )
                }

                Spacer(Modifier.width(16.dp))

                Column(Modifier.weight(1f)) {
                    Text(
                        text = patient.name,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        letterSpacing = (-0.5).sp
                    )
                    Text(
                        text = "${patient.age}y · ${patient.gender} · ${patient.phone}",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                    if (patient.address.isNotBlank()) {
                        Text(
                            text = "📍 ${patient.address}",
                            fontSize = 10.sp,
                            color = TextSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }

                if (finance.debt > 0.1) {
                    Column(horizontalAlignment = Alignment.End) {
                        MoneyText(finance.debt, style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = AOColors.MoneyNegative))
                        Text(
                            text = "DEBT ${L.currency}",
                            fontSize = 8.sp,
                            fontFamily = SpaceMonoFont,
                            color = AOColors.MoneyNegative.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }

        // Tags Row
        val medicalAlerts = remember(patient.medicalHistory, patient.forbiddenDrugs) {
            val history = patient.medicalHistory.split(",").filter { it.isNotBlank() }.map { it.trim() to true }
            val drugs = patient.forbiddenDrugs.split(",").filter { it.isNotBlank() }.map { it.trim() to false }
            history + drugs
        }

        if (medicalAlerts.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                medicalAlerts.forEach { (alert, isCondition) ->
                    val color = if (isCondition) AOColors.Error else AOColors.AccentBlue
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(color.copy(0.1f))
                            .border(0.5.dp, color.copy(0.2f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(text = alert, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Status & Family Icons Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White.copy(0.02f))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (familyMembers.isNotEmpty() || patient.familyId != null) {
                IconWithLabel(Icons.Rounded.Group, "${familyMembers.size + 1}", AOColors.AccentBlue)
            }
            if (patient.hasHeartDisease) IconWithLabel(Icons.Rounded.Favorite, L.heart, AOColors.Error)
            if (patient.hasDiabetes) IconWithLabel(Icons.Rounded.Bloodtype, L.diabetes, AOColors.Gold)
            if (patient.hasAllergy) IconWithLabel(Icons.Rounded.Warning, L.allergy, AOColors.Gold)
            if (patient.isOnBloodThinners) IconWithLabel(Icons.Rounded.Opacity, L.thinners, AOColors.Error)
            if (patient.hasHepatitis) IconWithLabel(Icons.Rounded.Coronavirus, L.hepatitis, AOColors.Error)
            if (patient.hasPregnancy) IconWithLabel(Icons.Rounded.ChildFriendly, L.pregnancy, AOColors.AccentPurple)
        }

        // Family Members List
        if (familyMembers.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = L.family_members,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = AOColors.AccentBlue
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    familyMembers.filter { it.id != patient.id }.forEach { member ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(0.05f))
                                .clickable { onMemberClick(member.id) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(text = member.name, color = TextPrimary, fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        // Additional Medical Notes
        if (patient.chronicMeds.isNotBlank() || patient.medicalHistory.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (patient.chronicMeds.isNotBlank()) {
                    Text(
                        text = "💊 Medications: ${patient.chronicMeds}",
                        fontSize = 10.sp,
                        color = TextSecondary
                    )
                }
                if (patient.medicalHistory.isNotBlank()) {
                    Text(
                        text = "📝 Notes: ${patient.medicalHistory}",
                        fontSize = 10.sp,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun IconWithLabel(icon: ImageVector, label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
        Text(label, color = color.copy(alpha = 0.8f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}


@Composable
fun PatientProfileTabs(selectedTab: Int, onTabSelected: (Int) -> Unit) {
    val L = LocalStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(GlassDesign.SurfaceColor)
            .border(0.5.dp, Color.White.copy(0.05f), RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val tabs = listOf(
            "🦷 ${L.clinical_record}",
            "📋 ${L.history}",
            "💰 ${L.finance}"
        )

        tabs.forEachIndexed { index, label ->
            val isActive = selectedTab == index
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (isActive) {
                            Modifier
                                .background(GlassDesign.SurfaceColor)
                                .border(0.5.dp, Color.White.copy(0.1f), RoundedCornerShape(12.dp))
                                .shadow(elevation = 2.dp, shape = RoundedCornerShape(12.dp), clip = false)
                        } else Modifier
                    )
                    .clickable { onTabSelected(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (isActive) Color.White else TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
fun PatientHistoryTab(
    timeline: List<TimelineEntry>,
    onOpenProcedure: (visitId: String, toothNumber: Int, procedureType: String) -> Unit = { _, _, _ -> },
    onOpenWalletStatement: (String) -> Unit = {},
    onOpenLabOrders: (String) -> Unit = {},
    onOpenAppointment: () -> Unit = {}
) {
    PatientHistoryTabShared(
        timelineList = timeline,
        onOpenProcedure = onOpenProcedure,
        onOpenLab = { pid -> onOpenLabOrders(pid) },
        onOpenFinance = { pid -> onOpenWalletStatement(pid) },
        onOpenAppointment = onOpenAppointment
    )
}
