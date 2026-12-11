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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.PatientFinance
import com.aoclinic.domain.VisitWithCalculatedFinance
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun PatientFinancialTab(
    finance: PatientFinance,
    ledgerEntries: List<com.aoclinic.data.db.LedgerEntry>,
    onAddPayment: () -> Unit,
    onOpenWalletStatement: () -> Unit
) {
    val L = LocalStrings.current
    
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            // A. FINANCE GRID (2×2)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FinanceGridCell(
                            label = L.debt_remaining,
                            amount = finance.debt,
                            color = LocalAppColors.current.danger,
                            modifier = Modifier.weight(1f)
                        )
                        FinanceGridCell(
                            label = L.total_paid,
                            amount = finance.totalPaid,
                            color = LocalAppColors.current.success,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FinanceGridCell(
                            label = L.wallet_balance,
                            amount = finance.walletBalance,
                            color = LocalAppColors.current.primary,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenWalletStatement
                        )
                        FinanceGridCell(
                            label = L.total_charged,
                            amount = finance.totalCharged,
                            color = LocalAppColors.current.textMuted,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // B. TRANSACTIONS LIST
            item {
                Text(
                    text = L.transactions,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            if (ledgerEntries.isEmpty()) {
                item {
                    EmptyState(emoji = "💳", title = L.no_transactions)
                }
            } else {
                items(ledgerEntries.sortedByDescending { it.date }) { entry ->
                    TransactionRowGlass(entry)
                }
            }
        }
    }
}

@Composable
fun FinanceGridCell(
    label: String,
    amount: Double,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(LocalAppColors.current.surfaceAlt)
            .border(0.5.dp, LocalAppColors.current.outline, RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .height(90.dp)
    ) {
        // Radial gradient glow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        0.0f to color.copy(alpha = 0.07f),
                        1.0f to Color.Transparent,
                        center = Offset(100f, 100f),
                        radius = 200f
                    )
                )
        )
        
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            MoneyText(
                amount = amount,
                style = androidx.compose.ui.text.TextStyle(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = LocalAppColors.current.textMuted,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun TransactionRowGlass(entry: com.aoclinic.data.db.LedgerEntry) {
    val color = when (entry.type) {
        com.aoclinic.data.db.LedgerEntryType.PAYMENT -> LocalAppColors.current.success
        com.aoclinic.data.db.LedgerEntryType.CHARGE -> LocalAppColors.current.primary
        com.aoclinic.data.db.LedgerEntryType.DISCOUNT -> LocalAppColors.current.warning
        com.aoclinic.data.db.LedgerEntryType.REFUND -> LocalAppColors.current.danger
        com.aoclinic.data.db.LedgerEntryType.WALLET_IN -> LocalAppColors.current.success
        com.aoclinic.data.db.LedgerEntryType.WALLET_OUT -> LocalAppColors.current.danger
    }

    val icon = when (entry.type) {
        com.aoclinic.data.db.LedgerEntryType.PAYMENT -> if (entry.source == com.aoclinic.data.db.TransactionSource.WALLET) "🔄" else "💵"
        com.aoclinic.data.db.LedgerEntryType.CHARGE -> "🧾"
        com.aoclinic.data.db.LedgerEntryType.DISCOUNT -> "🏷️"
        com.aoclinic.data.db.LedgerEntryType.REFUND -> "🔙"
        com.aoclinic.data.db.LedgerEntryType.WALLET_IN -> "📥"
        com.aoclinic.data.db.LedgerEntryType.WALLET_OUT -> "📤"
    }

    AOClinicRow(
        containerColor = LocalAppColors.current.surface
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(color.copy(0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = icon, fontSize = 18.sp)
            }
            
            Spacer(Modifier.width(16.dp))
            
            Column(Modifier.weight(1f)) {
                Text(
                    text = entry.note.ifBlank { entry.type.name },
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = LocalAppColors.current.text,
                    maxLines = 1
                )
                Text(
                    text = java.text.SimpleDateFormat("dd MMM, yyyy • HH:mm", java.util.Locale.getDefault()).format(java.util.Date(entry.date)),
                    fontSize = 10.sp,
                    color = LocalAppColors.current.textMuted
                )
            }
            
            MoneyText(
                amount = entry.amount,
                style = androidx.compose.ui.text.TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, color = color)
            )
        }
    }
}

