package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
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
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.data.db.PatientFinance
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.components.FormScaffold
import com.aoclinic.ui.components.QuickPaymentSheet
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun PatientFinanceScreen(
    patientId: String,
    onBack: () -> Unit,
    onOpenPayments: (String) -> Unit = {},
    vm: PatientProfileVm = hiltViewModel()
) {
    val L = LocalStrings.current
    LaunchedEffect(patientId) { vm.init(patientId) }

    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val locale = if (configuration.locales.size() > 0) configuration.locales[0] else Locale.getDefault()
    val isArabic = com.aoclinic.ui.theme.v2.resolveIsArabic(com.aoclinic.LocalAppLanguage.current, locale.language)
    val dateLocale = if (isArabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
    val sdf = remember(dateLocale) { SimpleDateFormat("dd MMM yyyy", dateLocale) }

    val patient by vm.patient.collectAsState()
    val finance by vm.finance.collectAsState()
    val visitsList by vm.visitsWithFinance.collectAsState()
    val uiState by vm.uiState.collectAsState()

    var showAddPayment by remember { mutableStateOf(false) }
    var initialFinance by remember { mutableStateOf<PatientFinance?>(null) }

    LaunchedEffect(finance) {
        if (initialFinance != null && finance != initialFinance) {
            showAddPayment = false
            initialFinance = null
        }
    }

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
                errorMessage = uiState.error?.message,
                onClearError = { vm.clearError() },
                onConfirm = { amount, note ->
                    if (amount > 0) {
                        initialFinance = finance
                        vm.onEvent(PatientProfileUiEvent.AddPayment(amount, note.ifBlank { "Quick Payment" }, TransactionSource.CASH))
                    }
                },
                onDismiss = {
                    showAddPayment = false
                    initialFinance = null
                }
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. MAIN BALANCE CARD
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
                }
            }

            // 2. FINANCIAL STATS GRID
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FinancialStatSmallInFinance(L.total_charged, "${finance.totalCharged.toInt()} ${L.currency}", LocalAppColors.current.text, Modifier.weight(1f))
                FinancialStatSmallInFinance(L.total_paid, "${finance.totalPaid.toInt()} ${L.currency}", LocalAppColors.current.success, Modifier.weight(1f))
                FinancialStatSmallInFinance(L.total_discount, "${finance.totalDiscount.toInt()} ${L.currency}", LocalAppColors.current.primary, Modifier.weight(1f))
            }

            // 3. ACTION BUTTONS
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        initialFinance = finance
                        showAddPayment = true
                    },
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
            }

            Text(L.visit_history, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)

            for (item in visitsList.sortedByDescending { it.visit.visitDate }) {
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
