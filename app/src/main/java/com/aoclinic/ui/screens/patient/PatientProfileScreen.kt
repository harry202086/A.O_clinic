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
import com.aoclinic.domain.VisitWithCalculatedFinance
import com.aoclinic.system.UserRole
import com.aoclinic.ui.screens.PatientProfileVm
import com.aoclinic.ui.screens.PatientProfileUiEvent
import com.aoclinic.ui.theme.v2.LocalAppColors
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
    onOpenPrescription: () -> Unit,
    onOpenProcedure: (String, Int, String, String?) -> Unit,
    onOpenFiles: (String) -> Unit,
    onEditPatient: (String) -> Unit,
    onTransferPatient: (String) -> Unit,
    onOpenPatient: (String) -> Unit,
    onOpenWalletStatement: (String) -> Unit,
    onOpenLabOrders: ((String) -> Unit)? = null,
    onOpenAppointment: (() -> Unit)? = null,
    onAddFamilyMember: ((String, String) -> Unit)? = null,
    onOpenMedicalHistory: ((String) -> Unit)? = null,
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
        var selectedEncounterForDetails by remember { mutableStateOf<VisitWithCalculatedFinance?>(null) }
        var encounterDetailsSheetOpen by remember { mutableStateOf(false) }
        var showQuickPayment by remember { mutableStateOf(false) }
        var showDiscountDialog by remember { mutableStateOf(false) }
        var showRefundDialog by remember { mutableStateOf(false) }
        var discountAmountText by remember { mutableStateOf("") }
        var discountReasonText by remember { mutableStateOf("") }
        var refundAmountText by remember { mutableStateOf("") }
        var refundNote by remember { mutableStateOf("") }
        var showMenu by remember { mutableStateOf(false) }
        
        var showAppointmentDialog by remember { mutableStateOf(false) }
        var showTransferDialog by remember { mutableStateOf(false) }
        var showDeleteConfirm by remember { mutableStateOf(false) }
        var showReportPeriodDialog by remember { mutableStateOf(false) }
        var selectedReportPeriod by remember { mutableStateOf(ReportPeriod.ALL_TIME) }
        
        var nextApptTime by remember { mutableLongStateOf(System.currentTimeMillis() + 86400000L) }
        var nextApptNote by remember { mutableStateOf("") }
        var allClinicPatients by remember { mutableStateOf<List<PatientEntity>>(emptyList()) }
        var fabExpanded by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            allClinicPatients = vm.getAllClinicPatients()
        }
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
                    containerColor = LocalAppColors.current.background,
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
                                        Icon(Icons.Rounded.MoreVert, null, tint = LocalAppColors.current.text)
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
                                                text = { Text(L.delete, color = LocalAppColors.current.danger) },
                                                onClick = { showMenu = false; showDeleteConfirm = true },
                                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = LocalAppColors.current.danger) }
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
                                    containerColor = LocalAppColors.current.success,
                                    contentColor = LocalAppColors.current.background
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
                                        containerColor = LocalAppColors.current.primary,
                                        contentColor = LocalAppColors.current.onPrimary
                                    ) {
                                        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(L.new_procedure, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    
                                    // Prescription
                                    SmallFloatingActionButton(
                                        onClick = { 
                                            fabExpanded = false
                                            onOpenPrescription() 
                                        },
                                        containerColor = LocalAppColors.current.primary,
                                        contentColor = LocalAppColors.current.onPrimary
                                    ) {
                                        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Description, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(L.prescription, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                
                                // Schedule Visit
                                SmallFloatingActionButton(
                                    onClick = { 
                                        fabExpanded = false
                                        showAppointmentDialog = true 
                                    },
                                    containerColor = LocalAppColors.current.warning,
                                    contentColor = LocalAppColors.current.background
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
                                        containerColor = LocalAppColors.current.primary,
                                        contentColor = LocalAppColors.current.onPrimary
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
                                        containerColor = LocalAppColors.current.danger,
                                        contentColor = LocalAppColors.current.background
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
                                containerColor = if (fabExpanded) LocalAppColors.current.textMuted else LocalAppColors.current.primary,
                                contentColor = LocalAppColors.current.onPrimary,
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
                                onOpenChart = onOpenChart,
                                onScheduleVisit = { showAppointmentDialog = true },
                                onAddPayment = { showQuickPayment = true },
                                onOpenMedicalHistory = { onOpenMedicalHistory?.invoke(p.id) }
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
                                0 -> PatientStatusTab(
                                    uiState = uiState,
                                    isDoctor = isDoctor,
                                    onEditComplaint = { newText ->
                                        uiState.activeEncounter.activeVisitWithFinance?.visit?.let { visit ->
                                            vm.upsertVisit(visit.copy(complaint = newText, updatedAt = System.currentTimeMillis()))
                                        }
                                    },
                                    onOpenChart = onOpenChart,
                                    onOpenProcedure = onOpenProcedure,
                                    onFinalizeVisit = { visitId -> vm.finalizeVisit(visitId) }
                                )
                                1 -> ClinicalTab(
                                    vm = vm,
                                    isDoctor = isDoctor,
                                    onOpenChart = onOpenChart,
                                    onOpenProcedure = onOpenProcedure,
                                    onOpenPrescription = onOpenPrescription,
                                    onAddPayment = { showQuickPayment = true }
                                )
                                2 -> PatientVisitsTab(
                                    visitsWithFinance = uiState.visitsWithFinance,
                                    visitRecords = uiState.visitRecords,
                                    finance = finance,
                                    isDoctor = isDoctor,
                                    patientId = patientId,
                                    onContinueVisit = { visitId ->
                                        val vwf = uiState.visitsWithFinance.find { it.visit.id == visitId }
                                        if (vwf != null) {
                                            selectedEncounterForDetails = vwf
                                            encounterDetailsSheetOpen = true
                                        }
                                    },
                                    clinicDoctors = uiState.clinicDoctors,
                                    onOpenProcedure = onOpenProcedure,
                                    onNewVisit = onOpenChart
                                )
                                3 -> {
                                    if (patient != null) {
                                        FileTab(
                                            patient = patient!!,
                                            familyMembers = uiState.familyMembers,
                                            allClinicPatients = allClinicPatients,
                                            onEditPatient = onEditPatient,
                                            onOpenPatient = onOpenPatient,
                                            onLinkPatient = { targetId, relation -> vm.linkFamilyMember(targetId, relation) },
                                            onUnlinkPatient = { targetId -> vm.unlinkFamilyMember(targetId) },
                                            onAddNewFamilyMember = { phone, address -> onAddFamilyMember?.invoke(phone, address) },
                                            onOpenMedicalHistory = { id -> onOpenMedicalHistory?.invoke(id) }
                                        )
                                    }
                                }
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
                containerColor = LocalAppColors.current.surface,
                title = { Text("Select Report Period", color = LocalAppColors.current.text) },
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
                                Text(period.name.replace("_", " "), color = LocalAppColors.current.text)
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
                        Text("Cancel", color = LocalAppColors.current.textMuted)
                    }
                }
            )
        }

        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                containerColor = LocalAppColors.current.surface,
                title = { Text(L.delete_patient, color = LocalAppColors.current.text) },
                text = { Text(L.delete_profile_confirm, color = LocalAppColors.current.textMuted) },
                confirmButton = {
                    TextButton(onClick = { 
                        showDeleteConfirm = false
                        vm.deletePatient(onBack) 
                    }) {
                        Text(L.delete, color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) {
                        Text(L.cancel, color = LocalAppColors.current.textMuted)
                    }
                }
            )
        }

        if (showDiscountDialog) {
            AlertDialog(
                onDismissRequest = { showDiscountDialog = false },
                containerColor = LocalAppColors.current.surface,
                title = { Text("Apply Discount", color = LocalAppColors.current.text) },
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
                    TextButton(onClick = { showDiscountDialog = false }) { Text("Cancel", color = LocalAppColors.current.textMuted) }
                }
            )
        }

        if (showRefundDialog) {
            AlertDialog(
                onDismissRequest = { showRefundDialog = false },
                containerColor = LocalAppColors.current.surface,
                title = { Text("Refund cash from patient credit", color = LocalAppColors.current.text) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Patient credit balance: ${finance.walletBalance}",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalAppColors.current.textMuted
                        )
                        OutlinedTextField(
                            value = refundAmountText,
                            onValueChange = { if (it.all { c -> c.isDigit() }) refundAmountText = it },
                            label = { Text("Amount") },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = refundNote,
                            onValueChange = { refundNote = it },
                            label = { Text("Optional Note") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    val amt = refundAmountText.toDoubleOrNull() ?: 0.0
                    TextButton(
                        onClick = {
                            if (amt > 0) {
                                vm.onEvent(PatientProfileUiEvent.AddRefund(amt, RefundReason.OTHER_REASON, refundNote, emptyList()))
                            }
                            showRefundDialog = false
                            refundAmountText = ""
                            refundNote = ""
                        },
                        enabled = amt > 0 && amt <= finance.walletBalance + 0.01
                    ) { Text("Confirm Refund", color = LocalAppColors.current.danger) }
                },
                dismissButton = {
                    TextButton(onClick = { showRefundDialog = false }) { Text("Cancel", color = LocalAppColors.current.textMuted) }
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
        containerColor = LocalAppColors.current.surface,
        title = { Text("Transfer Case", color = LocalAppColors.current.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Select a doctor to transfer this patient to:", color = LocalAppColors.current.textMuted, fontSize = 14.sp)
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(doctors) { doctor ->
                        AOClinicCard(
                            containerColor = LocalAppColors.current.surfaceAlt,
                            modifier = Modifier.padding(vertical = 4.dp).clickable { onConfirm(doctor.uid) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Person, null, tint = LocalAppColors.current.primary)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(doctor.name, color = LocalAppColors.current.text, fontWeight = FontWeight.Bold)
                                    Text(doctor.role.name, color = LocalAppColors.current.textMuted, fontSize = 10.sp)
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
                Text("Cancel", color = LocalAppColors.current.textMuted)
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
            .background(LocalAppColors.current.surfaceAlt)
            .border(0.5.dp, LocalAppColors.current.outline, RoundedCornerShape(22.dp))
    ) {
        // Top section with gradient overlay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(LocalAppColors.current.primary.copy(0.05f), Color.Transparent)))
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
                        .background(LocalAppColors.current.surfaceAlt),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = avatarInitials,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = LocalAppColors.current.primary
                    )
                }

                Spacer(Modifier.width(16.dp))

                Column(Modifier.weight(1f)) {
                    Text(
                        text = patient.name,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = LocalAppColors.current.text,
                        letterSpacing = (-0.5).sp
                    )
                    Text(
                        text = "${patient.age}y · ${patient.gender} · ${patient.phone}",
                        fontSize = 11.sp,
                        color = LocalAppColors.current.textMuted
                    )
                    if (patient.address.isNotBlank()) {
                        Text(
                            text = "📍 ${patient.address}",
                            fontSize = 10.sp,
                            color = LocalAppColors.current.textMuted,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }

                if (finance.debt > 0.1) {
                    Column(horizontalAlignment = Alignment.End) {
                        MoneyText(finance.debt, style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.danger))
                        Text(
                            text = "DEBT ${L.currency}",
                            fontSize = 8.sp,
                            fontFamily = SpaceMonoFont,
                            color = LocalAppColors.current.danger.copy(alpha = 0.5f)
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
                    val color = if (isCondition) LocalAppColors.current.danger else LocalAppColors.current.primary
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
                .background(LocalAppColors.current.surfaceAlt)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (familyMembers.isNotEmpty() || patient.familyId != null) {
                IconWithLabel(Icons.Rounded.Group, "${familyMembers.size + 1}", LocalAppColors.current.primary)
            }
            if (patient.hasHeartDisease) IconWithLabel(Icons.Rounded.Favorite, L.heart, LocalAppColors.current.danger)
            if (patient.hasDiabetes) IconWithLabel(Icons.Rounded.Bloodtype, L.diabetes, LocalAppColors.current.warning)
            if (patient.hasAllergy) IconWithLabel(Icons.Rounded.Warning, L.allergy, LocalAppColors.current.warning)
            if (patient.isOnBloodThinners) IconWithLabel(Icons.Rounded.Opacity, L.thinners, LocalAppColors.current.danger)
            if (patient.hasHepatitis) IconWithLabel(Icons.Rounded.Coronavirus, L.hepatitis, LocalAppColors.current.danger)
            if (patient.hasPregnancy) IconWithLabel(Icons.Rounded.ChildFriendly, L.pregnancy, LocalAppColors.current.primary)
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
                    color = LocalAppColors.current.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    familyMembers.filter { it.id != patient.id }.forEach { member ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(LocalAppColors.current.surfaceAlt)
                                .clickable { onMemberClick(member.id) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(text = member.name, color = LocalAppColors.current.text, fontSize = 10.sp)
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
                        color = LocalAppColors.current.textMuted
                    )
                }
                if (patient.medicalHistory.isNotBlank()) {
                    Text(
                        text = "📝 Notes: ${patient.medicalHistory}",
                        fontSize = 10.sp,
                        color = LocalAppColors.current.textMuted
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(LocalAppColors.current.surface)
            .border(0.5.dp, LocalAppColors.current.outline, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val tabs = listOf("Status", "Teeth", "Visits", "File")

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
                                .background(LocalAppColors.current.surface)
                                .border(0.5.dp, LocalAppColors.current.outline, RoundedCornerShape(12.dp))
                                .shadow(elevation = 2.dp, shape = RoundedCornerShape(12.dp), clip = false)
                        } else Modifier
                    )
                    .clickable { onTabSelected(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (isActive) LocalAppColors.current.text else LocalAppColors.current.textMuted,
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
    onOpenProcedure: (visitId: String, toothNumber: Int, procedureType: String, recordId: String?) -> Unit = { _, _, _, _ -> },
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
