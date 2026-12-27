package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.domain.MoneyFormat
import com.aoclinic.system.UserRole
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.components.*
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic
import com.aoclinic.ui.screens.appointments.BoardStatus
import com.aoclinic.ui.screens.appointments.AppointmentBookingSheet
import com.aoclinic.ui.screens.appointments.BookingDraft
import com.aoclinic.ui.screens.reception.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AssistantDashboardScreen(
    onOpenPatientProfile: (String) -> Unit,
    onAddNewPatient: () -> Unit,
    onBookAppointment: () -> Unit,
    onViewDailySummary: () -> Unit,
    onViewAllAppointments: () -> Unit,
    onMenuClick: () -> Unit,
    vm: AppointmentsBoardVm = hiltViewModel(),
) {
    val L = LocalStrings.current
    val receptionL = L.receptionHomeGroup
    val appointmentStrings = L.appointmentGroup

    val userProfile by vm.userProfile.collectAsState()
    val isSynced by vm.isSynced.collectAsState()
    val allAppointments by vm.allAppointments.collectAsState()
    val todayCollected by vm.todayCollected.collectAsState()
    val balances by vm.balances.collectAsState()
    val patients by vm.patients.collectAsState()
    val planItemRecords by vm.planItemRecords.collectAsState()
    val visitById by vm.visitById.collectAsState()
    val caseById by vm.caseById.collectAsState()
    val searchQuery by vm.searchQuery.collectAsState()
    val searchResults by vm.searchResults.collectAsState()

    val selectedPatientFinance by vm.selectedPatientFinance.collectAsState()
    val selectedPatient by vm.selectedPatient.collectAsState()
    val errorMessage by vm.errorMessage.collectAsState()

    var showWalkinDialog by remember { mutableStateOf(false) }
    var bookingDraft by remember { mutableStateOf<BookingDraft?>(null) }

    val now = remember { System.currentTimeMillis() }
    val dayStart = remember(now) { AppointmentsBoardLogic.dayStartOf(now) }
    val day = remember(allAppointments, dayStart) { AppointmentsBoardLogic.dayAppointments(allAppointments, dayStart) }
    val counters = remember(day) { AppointmentsBoardLogic.counters(day) }
    val totalDebt = remember(balances) { balances.values.sum() }

    val waitingList = remember(day) { AppointmentsBoardLogic.waitingOrder(day) }
    val nextUpList = remember(day) { day.filter { AppointmentsBoardLogic.statusOf(it.contactStatus) == BoardStatus.BOOKED }.sortedBy { it.date } }
    val planItems = remember(planItemRecords, allAppointments, now) { AppointmentsBoardLogic.planItems(planItemRecords, allAppointments, now) }

    val window = remember(day) { AppointmentsBoardLogic.windowFor(day) }
    val freeIndexes = AppointmentsBoardLogic.freeSlotIndexes(day, window)
    val bookableIndexes = AppointmentsBoardLogic.bookableIndexes(freeIndexes, dayStart, window, now, true)
    val freeSlotStarts = bookableIndexes.map { AppointmentsBoardLogic.slotStartMillis(dayStart, it, window) }

    val dateStr = remember { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date()) }
    val clinicTitle = userProfile?.clinicName?.takeIf { it.isNotBlank() } ?: L.reception

    val openVisitsList = remember(visitById) { AppointmentsBoardLogic.openVisits(visitById.values) }
    val openVisitsCount = openVisitsList.size
    val canCloseVisits = userProfile?.role == UserRole.OWNER || userProfile?.role == UserRole.SPECIALIST

    var showOpenVisitsSheet by remember { mutableStateOf(false) }
    var openVisitsErrorMessage by remember { mutableStateOf<String?>(null) }

    GlassBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                MainTopBar(
                    date = dateStr,
                    title = clinicTitle,
                    isSynced = isSynced,
                    onMenuClick = onMenuClick
                )
            }

            if (openVisitsCount > 0) {
                item {
                    val oldestOpenVisit = openVisitsList.firstOrNull()
                    val oldestPatientName: String? = if (oldestOpenVisit != null) {
                        patients.find { it.id == oldestOpenVisit.patientId }?.name?.takeIf { it.isNotBlank() } ?: oldestOpenVisit.patientName.takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                    OpenVisitsStrip(
                        count = openVisitsCount,
                        oldestVisit = oldestOpenVisit,
                        patientName = oldestPatientName,
                        onClick = {
                            openVisitsErrorMessage = null
                            showOpenVisitsSheet = true
                        }
                    )
                }
            }

            // SEARCH BAR
            stickyHeader {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(LocalAppColors.current.background.copy(alpha = 0.95f))
                        .padding(vertical = 8.dp)
                ) {
                    SmartTextField(
                        value = searchQuery,
                        onValueChange = vm::setSearchQuery,
                        label = L.search_patient,
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = LocalAppColors.current.primary) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (searchQuery.isNotEmpty()) {
                items(searchResults, key = { it.id }) { patient ->
                    PatientSearchResultRow(patient, onClick = { onOpenPatientProfile(patient.id) })
                }
            } else {
                // TODAY'S CARD: FOUR COUNTS & TWO MONEY LINES
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = LocalAppColors.current.surfaceAlt,
                        border = BorderStroke(1.dp, LocalAppColors.current.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Four counts row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                CountBadge(label = receptionL.waiting_count_label, count = counters.arrived, color = LocalAppColors.current.primary)
                                CountBadge(label = receptionL.expected_count_label, count = counters.booked, color = LocalAppColors.current.textMuted)
                                CountBadge(label = receptionL.chair_count_label, count = counters.chair, color = LocalAppColors.current.warning)
                                CountBadge(label = receptionL.done_count_label, count = counters.done, color = LocalAppColors.current.success)
                            }

                            HorizontalDivider(color = LocalAppColors.current.outline.copy(alpha = 0.5f))

                            // Two money lines
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(receptionL.collected_today, style = MaterialTheme.typography.bodyMedium, color = LocalAppColors.current.textMuted)
                                Text(MoneyFormat.formatPounds(todayCollected.toDouble()), style = MonoStyle.copy(fontWeight = FontWeight.Bold, color = LocalAppColors.current.success))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(receptionL.debtors_total, style = MaterialTheme.typography.bodyMedium, color = LocalAppColors.current.textMuted)
                                Text(MoneyFormat.formatPounds(totalDebt), style = MonoStyle.copy(fontWeight = FontWeight.Bold, color = LocalAppColors.current.danger))
                            }
                        }
                    }
                }

                // 1. WAITING LIST
                item {
                    ReceptionSectionCard(title = receptionL.heading_waiting) {
                        if (waitingList.isEmpty()) {
                            Text(text = receptionL.empty_waiting, style = MaterialTheme.typography.bodyMedium, color = LocalAppColors.current.textMuted, modifier = Modifier.padding(vertical = 8.dp))
                        } else {
                            waitingList.forEach { appt ->
                                val patient = patients.find { it.id == appt.patientId }
                                val pName = patient?.name ?: appointmentStrings.unknown_patient
                                val debt = balances[appt.patientId] ?: 0.0
                                val arrivalTimeStr = appt.arrivedAt?.let { SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(it)) } ?: ""
                                val waitedMins = AppointmentsBoardLogic.minutesWaited(appt.arrivedAt, now)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = pName, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (arrivalTimeStr.isNotBlank()) {
                                                Text(text = "Arrival: $arrivalTimeStr", fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                                            }
                                            Text(text = "Wait: ${waitedMins}m", fontSize = 11.sp, color = LocalAppColors.current.warning)
                                            if (debt > 0.0) {
                                                Text(text = MoneyFormat.formatPounds(debt), fontSize = 11.sp, color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    AOClinicButton(
                                        text = receptionL.action_payment,
                                        onClick = { vm.openPayment(appt.patientId) },
                                        variant = ButtonVariant.SUCCESS,
                                        fillWidth = false
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. NEXT UP LIST
                item {
                    ReceptionSectionCard(title = receptionL.heading_next_up) {
                        if (nextUpList.isEmpty()) {
                            Text(text = receptionL.empty_next_up, style = MaterialTheme.typography.bodyMedium, color = LocalAppColors.current.textMuted, modifier = Modifier.padding(vertical = 8.dp))
                        } else {
                            nextUpList.forEach { appt ->
                                val patient = patients.find { it.id == appt.patientId }
                                val pName = patient?.name ?: appointmentStrings.unknown_patient
                                val timeStr = SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(appt.date))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = pName, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(text = "$timeStr (${appt.durationMinutes}m)", fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                                    }
                                    AOClinicButton(
                                        text = receptionL.action_arrived,
                                        onClick = { vm.markArrived(appt.id) },
                                        variant = ButtonVariant.PRIMARY,
                                        fillWidth = false
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. NEEDS BOOKING LIST
                item {
                    ReceptionSectionCard(title = receptionL.heading_needs_booking) {
                        if (planItems.isEmpty()) {
                            Text(text = receptionL.empty_needs_booking, style = MaterialTheme.typography.bodyMedium, color = LocalAppColors.current.textMuted, modifier = Modifier.padding(vertical = 8.dp))
                        } else {
                            planItems.forEach { record ->
                                val (_, pName) = AppointmentsBoardLogic.planItemPatient(record, visitById, caseById, patients, allAppointments, appointmentStrings.unknown_patient)
                                val procLabel = getLocalizedProcedureName(record.procedureType, L)
                                val toothPart = if (record.toothNumber > 0) "#${record.toothNumber}" else appointmentStrings.tooth_general
                                val sessCount = AppointmentsBoardLogic.sessionCount(record)
                                val sessPart = String.format(Locale.getDefault(), appointmentStrings.session_format, sessCount)
                                val painPart = if (AppointmentsBoardLogic.hasPain(record)) appointmentStrings.pain_flag else null
                                val blockText = AppointmentsBoardLogic.blockLine(listOf(procLabel, toothPart, sessPart, painPart))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = pName, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (blockText.isNotBlank()) {
                                            Text(text = blockText, fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                                        }
                                    }
                                    AOClinicButton(
                                        text = receptionL.action_book,
                                        onClick = { bookingDraft = BookingDraft(null, record) },
                                        variant = ButtonVariant.SUCCESS,
                                        fillWidth = false
                                    )
                                }
                            }
                        }
                    }
                }

                // QUICK ACTIONS & WALKIN
                item {
                    QuickActionsSection(
                        onAddPatient = onAddNewPatient,
                        onAddAppt = onBookAppointment,
                        onDaySummary = onViewDailySummary,
                        onAllAppts = onViewAllAppointments,
                        onWalkin = { showWalkinDialog = true }
                    )
                }
            }
        }
    }

    // Payment Sheet integration
    if (selectedPatientFinance != null) {
        QuickPaymentSheet(
            patientName = selectedPatient?.name ?: "",
            patientPhone = selectedPatient?.phone ?: "",
            finance = selectedPatientFinance!!,
            errorMessage = errorMessage,
            onClearError = vm::clearErrorMessage,
            onConfirm = { amount, note ->
                vm.recordQuickPayment(selectedPatient!!.id, amount, note) {
                    vm.clearPayment()
                }
            },
            onDismiss = vm::clearPayment
        )
    }

    // Booking Sheet
    bookingDraft?.let { draft ->
        AppointmentBookingSheet(
            draft = draft,
            initialDayStart = dayStart,
            patients = patients,
            planItemRecords = planItemRecords,
            visitById = visitById,
            caseById = caseById,
            allAppointments = allAppointments,
            errorMessage = errorMessage,
            onClearError = vm::clearErrorMessage,
            onDismiss = { bookingDraft = null; vm.clearErrorMessage() },
            onCheckClash = { startAt, endAt, onResult ->
                vm.checkClash(startAt, endAt, "", onResult)
            },
            onConfirm = { patientId, patientName, startAt, duration, procedureId, reason ->
                vm.bookAppointment(patientId, patientName, startAt, duration, procedureId, reason) { success ->
                    if (success) {
                        bookingDraft = null
                    }
                }
            }
        )
    }

    if (showWalkinDialog) {
        WalkinArrivalDialog(
            vm = vm,
            onAddNewPatient = {
                showWalkinDialog = false
                onAddNewPatient()
            },
            onDismiss = { showWalkinDialog = false },
            onSuccess = {
                showWalkinDialog = false
            }
        )
    }

    if (showOpenVisitsSheet) {
        OpenVisitsSheet(
            visits = openVisitsList,
            patients = patients,
            canCloseVisits = canCloseVisits,
            errorMessage = openVisitsErrorMessage,
            onCloseVisit = { id ->
                vm.closeVisit(id) { success ->
                    if (success) {
                        openVisitsErrorMessage = null
                        if (openVisitsList.size <= 1) {
                            showOpenVisitsSheet = false
                        }
                    } else {
                        openVisitsErrorMessage = receptionL.close_visit_failed
                    }
                }
            },
            onDismiss = {
                showOpenVisitsSheet = false
                openVisitsErrorMessage = null
            }
        )
    }
}

@Composable
fun CountBadge(label: String, count: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = count.toString(), style = MonoStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
    }
}

@Composable
fun ReceptionSectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = LocalAppColors.current.surfaceAlt,
        border = BorderStroke(1.dp, LocalAppColors.current.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
            HorizontalDivider(color = LocalAppColors.current.outline.copy(alpha = 0.5f))
            content()
        }
    }
}

@Composable
fun PatientSearchResultRow(patient: PatientEntity, onClick: () -> Unit) {
    AOClinicRow(onClick = onClick) {
        Column {
            Text(patient.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
            Text(patient.phone, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
        }
    }
}

@Composable
fun QuickActionsSection(
    onAddPatient: () -> Unit,
    onAddAppt: () -> Unit,
    onDaySummary: () -> Unit,
    onAllAppts: () -> Unit,
    onWalkin: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AssistantQuickActionCard(Modifier.weight(1f), "مريض جديد", "👤", onAddPatient)
            AssistantQuickActionCard(Modifier.weight(1f), "حجز موعد", "⏰", onAddAppt)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AssistantQuickActionCard(Modifier.weight(1f), "وصول مفاجئ (Walk-in)", "⚡", onWalkin)
            AssistantQuickActionCard(Modifier.weight(1f), "ملخص اليوم", "📊", onDaySummary)
        }
    }
}

@Composable
fun AssistantQuickActionCard(modifier: Modifier, title: String, emoji: String, onClick: () -> Unit) {
    Surface(
        modifier = modifier.height(84.dp),
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = LocalAppColors.current.surfaceAlt,
        border = BorderStroke(1.dp, LocalAppColors.current.outline)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Text(emoji, fontSize = 24.sp)
            Spacer(Modifier.height(4.dp))
            Text(text = title, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun WalkinArrivalDialog(
    vm: AppointmentsBoardVm,
    onAddNewPatient: () -> Unit,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit
) {
    val searchQuery by vm.searchQuery.collectAsState()
    val searchResults by vm.searchResults.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface,
        title = { Text("تسجيل وصول مفاجئ (Walk-in)", color = LocalAppColors.current.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().height(350.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SmartTextField(
                    value = searchQuery,
                    onValueChange = vm::setSearchQuery,
                    label = "ابحث عن المريض للوصول المفاجئ",
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = LocalAppColors.current.primary) },
                    modifier = Modifier.fillMaxWidth()
                )

                if (searchQuery.isNotEmpty() && searchResults.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("لم يتم العثور على مريض بهذا الاسم", color = LocalAppColors.current.textMuted)
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    onDismiss()
                                    onAddNewPatient()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Cyan)
                            ) {
                                Text("تسجيل مريض جديد", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else if (searchResults.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text("اكتب حرفين على الأقل للبحث عن المريض", color = LocalAppColors.current.textMuted)
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(searchResults) { patient ->
                            Surface(
                                onClick = {
                                    vm.createWalkinAppointment(patient.id, patient.name)
                                    vm.setSearchQuery("")
                                    onSuccess()
                                    onDismiss()
                                },
                                color = LocalAppColors.current.surfaceAlt,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, LocalAppColors.current.outline)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(patient.name, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                                        Text(patient.phone, fontSize = 12.sp, color = LocalAppColors.current.textMuted)
                                    }
                                    Button(
                                        onClick = {
                                            vm.createWalkinAppointment(patient.id, patient.name)
                                            vm.setSearchQuery("")
                                            onSuccess()
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.success.copy(0.2f)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text("وصول ARRIVED", color = LocalAppColors.current.success, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = LocalAppColors.current.textMuted)
            }
        }
    )
}
