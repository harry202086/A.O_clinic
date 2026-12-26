package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.components.FormScaffold
import com.aoclinic.ui.components.QuickPaymentSheet
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientFinanceScreen(
    patientId: String,
    onBack: () -> Unit,
    onOpenWallet: (String) -> Unit,
    onOpenPayments: (String) -> Unit = {},
    drawerState: DrawerState,
    onMenu: () -> Unit,
    vm: PatientProfileVm = hiltViewModel()
) {
    val L = LocalStrings.current
    LaunchedEffect(patientId) { vm.init(patientId) }

    val patient by vm.patient.collectAsState()
    val finance by vm.finance.collectAsState()
    val visitsWithFinance by vm.visitsWithFinance.collectAsState()

    var showAddPayment by remember { mutableStateOf(false) }

    FormScaffold(
        title = L.finance,
        subtitle = patient?.name,
        onBack = onBack,
        hasUnsavedChanges = false
    ) {
        // QUICK PAYMENT SHEET
        if (showAddPayment) {
            QuickPaymentSheet(
                patientName = patient?.name ?: "",
                patientPhone = patient?.phone ?: "",
                finance = finance,
                errorMessage = null,
                onClearError = {},
                onConfirm = { amount, note ->
                    if (amount > 0) {
                        vm.onEvent(PatientProfileUiEvent.AddPayment(amount, note.ifBlank { "Quick Payment" }, TransactionSource.CASH))
                    }
                    showAddPayment = false
                },
                onDismiss = { showAddPayment = false }
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // 1. MAIN BALANCE CARD
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = LocalAppColors.current.surfaceAlt,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, LocalAppColors.current.outline)
                ) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(L.total_debt, style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                        Spacer(Modifier.height(8.dp))
                        Text("${finance.debt.toInt()} ${L.currency}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = if(finance.debt > 0) LocalAppColors.current.danger else LocalAppColors.current.success)
                        
                        if (finance.walletBalance > 0) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                color = LocalAppColors.current.success.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.clickable { onOpenWallet(patientId) }
                            ) {
                                Text("💳 ${L.wallet_balance}: ${finance.walletBalance.toInt()} ${L.currency}", modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = LocalAppColors.current.success, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // 2. FINANCIAL STATS GRID
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FinancialStatSmallInFinance(L.total_charged, "${finance.totalCharged.toInt()} ${L.currency}", LocalAppColors.current.text, Modifier.weight(1f))
                    FinancialStatSmallInFinance(L.total_paid, "${finance.totalPaid.toInt()} ${L.currency}", LocalAppColors.current.success, Modifier.weight(1f))
                    FinancialStatSmallInFinance(L.total_discount, "${finance.totalDiscount.toInt()} ${L.currency}", LocalAppColors.current.primary, Modifier.weight(1f))
                }
            }

            // 3. ACTION BUTTONS
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showAddPayment = true },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.success)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(L.add_payment, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = { onOpenPayments(patientId) },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.outline)
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = LocalAppColors.current.primary)
                        Spacer(Modifier.width(4.dp))
                        Text(L.paymentHistoryGroup.title, color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = { onOpenWallet(patientId) },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.outline)
                    ) {
                        Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = LocalAppColors.current.text)
                        Spacer(Modifier.width(4.dp))
                        Text(L.wallet, color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            item { Text(L.visit_history, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text) }

            items(visitsWithFinance.sortedByDescending { it.visit.visitDate }) { item ->
                val sdf = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    color = LocalAppColors.current.surfaceAlt,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        Modifier.padding(16.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(sdf.format(Date(item.visit.visitDate)), fontWeight = FontWeight.Medium, color = LocalAppColors.current.text)
                            Text(item.visit.complaint.ifEmpty { L.general_visit }, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${item.calculatedCost.toInt()} ${L.currency}", fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                            if (item.calculatedPaid > 0) {
                                Text("${L.paid}: ${item.calculatedPaid.toInt()} ${L.currency}", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.success)
                            } else {
                                Text(L.general_visit, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FinancialStatSmallInFinance(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = LocalAppColors.current.surfaceAlt,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.outline)
    ) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
        }
    }
}
