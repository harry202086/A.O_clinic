package com.aoclinic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.LedgerEntry
import com.aoclinic.data.db.LedgerEntryType
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.PatientFinance
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun WalletStatementScreen(
    patientId: String,
    onBack: () -> Unit,
    vm: WalletVm = hiltViewModel()
) {
    val L = LocalStrings.current
    val transactions by vm.patientLedgerFlow(patientId).collectAsState(initial = emptyList())
    val patient by vm.patientFlow(patientId).collectAsState(initial = null)
    val finance by vm.patientFinanceFlow(patientId).collectAsState(initial = null)
    
    var showAddFunds by remember { mutableStateOf(false) }

    val walletTransactions = remember(transactions) {
        transactions.filter { !it.isDeleted }
            .filter { 
                it.source == TransactionSource.WALLET || 
                it.type == LedgerEntryType.WALLET_IN ||
                it.type == LedgerEntryType.WALLET_OUT ||
                (it.type == LedgerEntryType.PAYMENT && it.amount > 0 && it.source != TransactionSource.WALLET)
            }.sortedByDescending { it.date }
    }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            DetailTopBar(title = L.wallet, onBack = onBack)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            // 2. BALANCE CARD
            patient?.let { p ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = LocalAppColors.current.success.copy(alpha = 0.12f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.success.copy(alpha = 0.2f))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${finance?.walletBalance?.toInt() ?: 0} EGP",
                            style = MonoStyle.copy(
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Black,
                                color = LocalAppColors.current.success
                            )
                        )
                        Text(
                            text = "WALLET BALANCE · EGP",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = LocalAppColors.current.success.copy(alpha = 0.7f),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            // 3. TRANSACTIONS LIST
            if (walletTransactions.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    EmptyState(emoji = "👛", title = "No wallet transactions")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(walletTransactions) { tx ->
                        WalletTxRow(tx)
                    }
                }
            }

            // 4. ADD FUNDS button
            Box(Modifier.padding(16.dp)) {
                AOClinicButton(
                    text = "+ Add Funds",
                    variant = ButtonVariant.SUCCESS,
                    onClick = { showAddFunds = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showAddFunds) {
        QuickPaymentSheet(
            patientName = patient?.name ?: "Patient",
            patientPhone = patient?.phone ?: "",
            finance = finance ?: PatientFinance(),
            errorMessage = null,
            onClearError = {},
            onConfirm = { _, _, _ ->
                showAddFunds = false
            },
            onDismiss = { showAddFunds = false }
        )
    }
}

@Composable
fun WalletTxRow(tx: LedgerEntry) {
    val df = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH) }
    val isDeposit = tx.type == LedgerEntryType.WALLET_IN || (tx.type == LedgerEntryType.PAYMENT && tx.source != TransactionSource.WALLET)

    AOClinicCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = df.format(Date(tx.date)),
                    style = MonoStyle.copy(fontSize = 10.sp, color = LocalAppColors.current.textMuted)
                )
                Text(
                    text = tx.note.ifBlank { if (isDeposit) "Wallet Deposit" else "Payment from Wallet" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )
            }

            MoneyText(
                amount = tx.amount,
                colorBySign = true,
                showSign = true,
                style = MonoStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)
            )
        }
    }
}
