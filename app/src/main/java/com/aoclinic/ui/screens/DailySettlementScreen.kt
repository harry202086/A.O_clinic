package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.system.UserRole
import com.aoclinic.domain.MoneyFormat
import com.aoclinic.domain.displayLabel
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun DailySettlementScreen(
    onBack: () -> Unit,
    onOpenPatientProfile: (String) -> Unit,
    drawerState: DrawerState? = null
) {
    val vm: DailySettlementVm = hiltViewModel()
    val userRole by vm.userRole.collectAsState()
    val isEnglish = userRole != UserRole.ASSISTANT
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            MainTopBar(
                date = SimpleDateFormat("EEEE, dd MMMM", Locale.ENGLISH).format(Date()),
                title = if (isEnglish) "Daily Settlement & Reconciliation" else "التسوية المالية اليومية",
                isSynced = true,
                onMenuClick = { scope.launch { drawerState?.open() } }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            DailySettlementContent(onOpenPatientProfile = onOpenPatientProfile)
        }
    }
}

@Composable
fun DailySettlementContent(
    onOpenPatientProfile: (String) -> Unit
) {
    val vm: DailySettlementVm = hiltViewModel()
    val selectedDate by vm.selectedDate.collectAsState()
    val isMonthly by vm.isMonthly.collectAsState()
    val snapshot by vm.snapshot.collectAsState()
    val userRole by vm.userRole.collectAsState()
    val isEnglish = userRole != UserRole.ASSISTANT

    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. DATE SELECTOR ROW
        DateSelectorWithToggle(
            selectedDate = selectedDate,
            isMonthly = isMonthly,
            onDateChange = { 
                vm.setDate(it.get(Calendar.YEAR), it.get(Calendar.MONTH), it.get(Calendar.DAY_OF_MONTH))
            },
            onToggleMonthly = { 
                if (isMonthly) vm.setDate(selectedDate.get(Calendar.YEAR), selectedDate.get(Calendar.MONTH), selectedDate.get(Calendar.DAY_OF_MONTH)) 
                else vm.setMonthlyReport()
            },
            isEnglish = isEnglish
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 2. FINANCIAL RECONCILIATION SNAPSHOT GRID
            item {
                Text(
                    text = if (isEnglish) "FINANCIAL RECONCILIATION SNAPSHOT" else "الملخص المالي للتسوية",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalAppColors.current.textMuted,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SnapshotCard(label = if (isEnglish) "Production" else "الإنتاج", amount = snapshot.totalProduction, color = LocalAppColors.current.primary, modifier = Modifier.weight(1f))
                        SnapshotCard(label = if (isEnglish) "Discounts" else "الخصومات", amount = snapshot.totalDiscounts, color = LocalAppColors.current.warning, modifier = Modifier.weight(1f))
                        SnapshotCard(label = if (isEnglish) "Collections" else "التحصيلات", amount = snapshot.totalCollections, color = LocalAppColors.current.success, modifier = Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SnapshotCard(label = if (isEnglish) "Expenses" else "المصروفات", amount = snapshot.totalExpenses, color = LocalAppColors.current.danger, modifier = Modifier.weight(1f))
                        SnapshotCard(label = if (isEnglish) "Net Income" else "صافي الدخل", amount = snapshot.netIncome, color = LocalAppColors.current.success, modifier = Modifier.weight(1f))
                        SnapshotCard(label = if (isEnglish) "Period Outstanding" else "مستحقات الفترة", amount = snapshot.periodOutstanding, color = LocalAppColors.current.warning, modifier = Modifier.weight(1f))
                    }
                }
            }

            // 3. EXPENSE BREAKDOWN (Laboratory vs Other)
            item {
                AOClinicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (isEnglish) "Expense Breakdown" else "تفصيل المصروفات", fontWeight = FontWeight.Bold, color = LocalAppColors.current.danger, fontSize = 14.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isEnglish) "Laboratory Expenses" else "مصروفات المعامل", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                            MoneyText(snapshot.laboratoryExpenses, style = MaterialTheme.typography.bodyMedium.copy(color = LocalAppColors.current.warning))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isEnglish) "Other Expenses" else "مصروفات أخرى", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                            MoneyText(snapshot.otherExpenses, style = MaterialTheme.typography.bodyMedium.copy(color = LocalAppColors.current.danger))
                        }
                        HorizontalDivider(color = LocalAppColors.current.outline, thickness = 0.5.dp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isEnglish) "Total Expenses" else "إجمالي المصروفات", color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            MoneyText(snapshot.totalExpenses, style = MaterialTheme.typography.bodyLarge.copy(color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }

            // 4. COLLECTION TRANSACTIONS
            item {
                Text(
                    text = if (isEnglish) "COLLECTION TRANSACTIONS (${snapshot.collectionItems.size})" else "معاملات التحصيل (${snapshot.collectionItems.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalAppColors.current.textMuted,
                    fontWeight = FontWeight.Bold
                )
            }

            if (snapshot.collectionItems.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(if (isEnglish) "No collection transactions for this period" else "لا توجد معاملات تحصيل لهذه الفترة", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                    }
                }
            } else {
                items(snapshot.collectionItems) { item ->
                    SettlementCollectionCard(item = item, onClick = { onOpenPatientProfile(item.patientId) })
                }
            }

            // 5. EXPENSE TRANSACTIONS
            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (isEnglish) "EXPENSE TRANSACTIONS (${snapshot.expenseItems.size})" else "معاملات المصروفات (${snapshot.expenseItems.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalAppColors.current.textMuted,
                    fontWeight = FontWeight.Bold
                )
            }

            if (snapshot.expenseItems.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(if (isEnglish) "No expenses recorded for this period" else "لا توجد مصروفات مسجلة لهذه الفترة", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                    }
                }
            } else {
                items(snapshot.expenseItems) { exp ->
                    SettlementExpenseCard(exp = exp)
                }
            }

            // 6. ADJUSTMENTS & RECONCILIATION
            if (snapshot.adjustmentItems.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (isEnglish) "ADJUSTMENTS & RECONCILIATION" else "التسويات والخصومات",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.warning,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(snapshot.adjustmentItems) { adj ->
                    SettlementAdjustmentCard(adj = adj)
                }
            }

            // 7. WALLET ACTIVITY
            if (snapshot.walletItems.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (isEnglish) "WALLET ACTIVITY (EXCLUDED FROM COLLECTIONS)" else "حركة المحفظة (مستبعدة من التحصيلات)",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(snapshot.walletItems) { w ->
                    SettlementWalletCard(w = w)
                }
            }
        }

        // 8. EXPORT button
        Box(Modifier.padding(16.dp)) {
            AOClinicButton(
                text = if (isEnglish) "Export Daily Settlement PDF" else "تصدير تقرير التسوية PDF",
                variant = ButtonVariant.GHOST,
                icon = Icons.Rounded.PictureAsPdf,
                onClick = { 
                    generateDailySettlementPdf(
                        context = context,
                        date = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(selectedDate.time),
                        snapshot = snapshot
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SnapshotCard(label: String, amount: Double, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "${amount.toInt()}",
                style = MonoStyle.copy(fontSize = 14.sp, color = color, fontWeight = FontWeight.Bold)
            )
            Text(
                text = label,
                color = color.copy(alpha = 0.8f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun DateSelectorWithToggle(
    selectedDate: Calendar,
    isMonthly: Boolean,
    onDateChange: (Calendar) -> Unit,
    onToggleMonthly: () -> Unit,
    isEnglish: Boolean
) {
    val df = remember { SimpleDateFormat(if (isMonthly) "MMMM yyyy" else "dd MMM yyyy", Locale.ENGLISH) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { 
                val newDate = selectedDate.clone() as Calendar
                if (isMonthly) newDate.add(Calendar.MONTH, -1) else newDate.add(Calendar.DAY_OF_YEAR, -1)
                onDateChange(newDate)
            }) {
                Icon(Icons.Rounded.ChevronLeft, null, tint = LocalAppColors.current.primary)
            }
            
            Text(
                text = df.format(selectedDate.time),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = LocalAppColors.current.text,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            IconButton(onClick = { 
                val newDate = selectedDate.clone() as Calendar
                if (isMonthly) newDate.add(Calendar.MONTH, 1) else newDate.add(Calendar.DAY_OF_YEAR, 1)
                onDateChange(newDate)
            }) {
                Icon(Icons.Rounded.ChevronRight, null, tint = LocalAppColors.current.primary)
            }
        }

        Surface(
            onClick = onToggleMonthly,
            shape = RoundedCornerShape(12.dp),
            color = LocalAppColors.current.surface,
            border = BorderStroke(1.dp, LocalAppColors.current.outline)
        ) {
            Text(
                text = if (isMonthly) (if (isEnglish) "Monthly" else "شهري") else (if (isEnglish) "Daily" else "يومي"),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                color = LocalAppColors.current.primary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SettlementCollectionCard(item: SettlementCollectionItem, onClick: () -> Unit) {
    AOClinicCard(onClick = onClick) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text = item.patientName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                Text(text = "${item.procedureName} • Source: ${item.source.displayLabel()}", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(text = "${MoneyFormat.formatPounds(item.amount)} EGP", style = MonoStyle.copy(fontSize = 15.sp, color = LocalAppColors.current.success, fontWeight = FontWeight.Bold))
                Text(text = SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(item.date)), style = MonoStyle.copy(fontSize = 9.sp), color = LocalAppColors.current.textMuted)
            }
        }
    }
}

@Composable
fun SettlementExpenseCard(exp: SettlementExpenseItem) {
    AOClinicCard {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = exp.category, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = if (exp.isLaboratory) LocalAppColors.current.warning else LocalAppColors.current.text)
                    if (exp.isLaboratory) {
                        Surface(color = LocalAppColors.current.warning.copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp)) {
                            Text("Lab", fontSize = 9.sp, color = LocalAppColors.current.warning, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                        }
                    }
                }
                Text(text = exp.description, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(text = "${MoneyFormat.formatPounds(exp.amount)} EGP", style = MonoStyle.copy(fontSize = 15.sp, color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold))
                Text(text = SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(exp.date)), style = MonoStyle.copy(fontSize = 9.sp), color = LocalAppColors.current.textMuted)
            }
        }
    }
}

@Composable
fun SettlementAdjustmentCard(adj: SettlementAdjustmentItem) {
    val (label, amountText, color) = when (adj.type) {
        "REFUND" -> Triple("Cash refund", "-${MoneyFormat.formatPounds(adj.amount)} EGP", LocalAppColors.current.danger)
        "REVERSAL" -> Triple("Cancelled charge (no cash)", "${MoneyFormat.formatPounds(adj.amount)} EGP", LocalAppColors.current.textMuted)
        else -> Triple(adj.type, "${MoneyFormat.formatPounds(adj.amount)} EGP", LocalAppColors.current.warning)
    }
    AOClinicCard {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text = "$label: ${adj.patientName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = color)
                if (adj.note.isNotBlank()) {
                    Text(text = adj.note, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                }
            }
            Text(text = amountText, style = MonoStyle.copy(fontSize = 14.sp, color = color, fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
fun SettlementWalletCard(w: SettlementWalletItem) {
    AOClinicCard {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text = "Wallet ${w.type}: ${w.patientName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.primary)
            }
            Text(text = "${MoneyFormat.formatPounds(w.amount)} EGP", style = MonoStyle.copy(fontSize = 14.sp, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold))
        }
    }
}
