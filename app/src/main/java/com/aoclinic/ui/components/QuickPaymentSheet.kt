package com.aoclinic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.data.db.PatientFinance
import com.aoclinic.domain.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickPaymentSheet(
    patientName: String,
    patientPhone: String,
    finance: PatientFinance,
    errorMessage: String?,
    onClearError: () -> Unit,
    onConfirm: (amount: Double, source: TransactionSource, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val L = LocalStrings.current
    val colors = LocalAppColors.current
    val receptionL = L.receptionHomeGroup

    var amountText by remember { mutableStateOf(if (finance.debt > 0.0) finance.debt.toString() else "") }
    var selectedSource by remember { mutableStateOf(TransactionSource.CASH) }
    var noteText by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = {
            onClearError()
            onDismiss()
        },
        containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = 12.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceAlt)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .padding(bottom = 32.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = receptionL.sheet_title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.text
            )

            // Header: Name & Phone
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = patientName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary
                )
                if (patientPhone.isNotBlank()) {
                    Text(
                        text = patientPhone,
                        style = MonoStyle,
                        color = colors.textMuted
                    )
                }
            }

            // Due / Paid / Left strip
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceAlt
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = receptionL.sheet_total_charged, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                        Text(text = MoneyFormat.formatPounds(finance.totalCharged), style = MonoStyle, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = receptionL.sheet_total_paid, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                        Text(text = MoneyFormat.formatPounds(finance.totalPaid), style = MonoStyle, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = receptionL.sheet_debt, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                        Text(
                            text = MoneyFormat.formatPounds(finance.debt),
                            style = MonoStyle,
                            fontWeight = FontWeight.Bold,
                            color = if (finance.debt > 0.0) colors.primary else colors.text
                        )
                    }
                }
            }

            // Amount Input
            OutlinedTextField(
                value = amountText,
                onValueChange = { s -> if (s.all { c -> c.isDigit() || c == '.' } && s.count { it == '.' } <= 1 && s.substringAfter('.', "").length <= 2) amountText = s },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(receptionL.sheet_amount) },
                textStyle = MonoStyle.copy(fontSize = 24.sp, textAlign = TextAlign.End, color = colors.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true
            )

            // Method Chips: Cash and Card
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val methods = listOf(
                    TransactionSource.CASH to receptionL.source_cash,
                    TransactionSource.VISA to receptionL.source_visa
                )
                methods.forEach { (src, label) ->
                    val isSelected = selectedSource == src
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) colors.primary.copy(alpha = 0.12f) else colors.surfaceAlt)
                            .border(1.dp, if (isSelected) colors.primary else colors.outline, RoundedCornerShape(8.dp))
                            .clickable { selectedSource = src },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) colors.primary else colors.textMuted,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            // Optional Note Line
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(receptionL.sheet_note) },
                singleLine = true
            )

            // Error Message
            if (errorMessage != null) {
                Text(
                    text = errorMessage,
                    color = colors.danger,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            val amt = amountText.toDoubleOrNull() ?: 0.0
            val isValid = amt > 0.0

            AOClinicButton(
                text = receptionL.sheet_confirm,
                onClick = {
                    onConfirm(amt, selectedSource, noteText)
                },
                variant = ButtonVariant.SUCCESS,
                enabled = isValid,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
