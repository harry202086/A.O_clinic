package com.aoclinic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.aoclinic.system.ReportExportManagerEntryPoint
import com.aoclinic.system.SessionState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.EntryPointAccessors
import androidx.compose.material.icons.rounded.PictureAsPdf

@Composable
fun DebtDetailsScreen(
    onBack: () -> Unit,
    onOpenPatient: (String) -> Unit
) {
    val vm: DebtDetailsVm = hiltViewModel()
    val debtors by vm.debtors.collectAsState()
    val canViewDebts by vm.canViewDebts.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()

    if (session.sessionState == SessionState.RESOLVING_SESSION || session.sessionState == SessionState.AUTHENTICATING) {
        GlobalLoadingState(message = "Verifying debt session...")
        return
    }

    if (!canViewDebts) {
        Box(Modifier.fillMaxSize().background(LocalAppColors.current.background), contentAlignment = Alignment.Center) {
            Text("Access Denied: Financial Ledger capability required.", color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold)
        }
        return
    }
    
    var showQuickPayByPatient by remember { mutableStateOf<DebtorEntry?>(null) }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val reportExportManager = remember {
                EntryPointAccessors.fromApplication(context.applicationContext, ReportExportManagerEntryPoint::class.java).reportExportManager()
            }
            DetailTopBar(
                title = "Outstanding Debts",
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = {
                            scope.launch {
                                val cid = vm.getActiveClinicId()
                                val file = reportExportManager.exportDebtorsPdf(cid)
                                if (file != null) {
                                    reportExportManager.shareFile(context, file, "application/pdf")
                                } else {
                                    Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Export Debtors PDF", tint = LocalAppColors.current.text)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 2. HERO TOTAL
            item {
                val totalDebt = debtors.sumOf { it.debt }
                AOClinicCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${totalDebt.toInt()}",
                            style = MonoStyle.copy(
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = LocalAppColors.current.danger
                            )
                        )
                        Text(
                            text = "TOTAL OUTSTANDING · EGP",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = LocalAppColors.current.textMuted,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Text(
                            text = "${debtors.size} patients with balance",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalAppColors.current.textMuted,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }

            // 3. DEBTORS LIST
            if (debtors.isEmpty()) {
                item {
                    EmptyState(emoji = "✅", title = "No outstanding debts!")
                }
            } else {
                items(debtors, key = { it.patientId }) { debtor ->
                    DebtorRow(
                        debtor = debtor,
                        onClick = { onOpenPatient(debtor.patientId) },
                        onPayClick = { showQuickPayByPatient = debtor }
                    )
                }
            }
        }
    }

    showQuickPayByPatient?.let { debtor ->
        val debtorFinance by vm.patientFinanceFlow(debtor.patientId).collectAsState(initial = com.aoclinic.data.db.PatientFinance(totalCharged = debtor.debt, debt = debtor.debt))
        val errorMessage by vm.errorMessage.collectAsState()

        QuickPaymentSheet(
            patientName = debtor.patientName,
            patientPhone = "",
            finance = debtorFinance,
            errorMessage = errorMessage,
            onClearError = vm::clearErrorMessage,
            onConfirm = { amount, note ->
                vm.recordQuickPayment(debtor.patientId, amount, note) {
                    showQuickPayByPatient = null
                }
            },
            onDismiss = {
                showQuickPayByPatient = null
                vm.clearErrorMessage()
            }
        )
    }
}

@Composable
fun DebtorRow(
    debtor: DebtorEntry,
    onClick: () -> Unit,
    onPayClick: () -> Unit
) {
    AOClinicCard(
        onClick = onClick,
        accentColor = LocalAppColors.current.danger
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(ShapeAvatar)
                    .background(LocalAppColors.current.danger.copy(0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = debtor.patientName.take(1).uppercase(),
                    color = LocalAppColors.current.danger,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    text = debtor.patientName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = LocalAppColors.current.text
                )
                if (debtor.wallet > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AccountBalanceWallet, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${debtor.wallet.toInt()} EGP in wallet",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalAppColors.current.primary
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                MoneyText(
                    amount = debtor.debt,
                    colorBySign = false,
                    style = MonoStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Black, color = LocalAppColors.current.danger)
                )
                
                Spacer(Modifier.height(8.dp))
                
                Surface(
                    onClick = onPayClick,
                    shape = CircleShape,
                    color = LocalAppColors.current.danger.copy(0.1f),
                    modifier = Modifier.height(28.dp)
                ) {
                    Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text("PAY", color = LocalAppColors.current.danger, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}
