package com.aoclinic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.domain.*
import com.aoclinic.domain.MoneyFormat
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickPaymentSheet(
    patientName: String,
    debtRemaining: Double,
    onConfirm: (amount: Double, source: TransactionSource) -> Unit,
    onDismiss: () -> Unit
) {
    val L = LocalStrings.current
    var amountText by remember { mutableStateOf("") }
    var selectedSource by remember { mutableStateOf(TransactionSource.CASH) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = 12.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(LocalAppColors.current.surfaceAlt)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .padding(bottom = 32.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                "💰 ${L.new_payment}",
                style = MaterialTheme.typography.headlineMedium,
                color = LocalAppColors.current.text
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = patientName,
                    modifier = Modifier
                        .clip(ShapeChip)
                        .background(LocalAppColors.current.primary.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = LocalAppColors.current.primary,
                    style = MaterialTheme.typography.labelLarge
                )

                Text(
                    text = "${L.debt_remaining}: ",
                    color = LocalAppColors.current.textMuted,
                    style = MaterialTheme.typography.labelMedium
                )
                Text(
                    text = MoneyFormat.formatPounds(debtRemaining),
                    color = LocalAppColors.current.danger,
                    style = MonoStyle.copy(fontSize = 14.sp)
                )
            }

            // Amount Input
            OutlinedTextField(
                value = amountText,
                onValueChange = { s -> if (s.all { c -> c.isDigit() || c == '.' } && s.count { it == '.' } <= 1 && s.substringAfter('.', "").length <= 2) amountText = s },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MonoStyle.copy(fontSize = 32.sp, textAlign = TextAlign.End, color = LocalAppColors.current.primary),
                placeholder = { Text("0", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End, color = LocalAppColors.current.surfaceAlt, style = MonoStyle.copy(fontSize = 32.sp)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = LocalAppColors.current.primary,
                    unfocusedIndicatorColor = LocalAppColors.current.outline
                )
            )

            // Method Row (Egyptian Payment Gateways)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "طريقة الدفع (Payment Method)",
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalAppColors.current.textMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val sources = PAYMENT_PICKER_SOURCES

                    sources.forEach { src ->
                        val isSelected = selectedSource == src
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(ShapeButton)
                                .background(if (isSelected) LocalAppColors.current.primary.copy(alpha = 0.08f) else LocalAppColors.current.surfaceAlt)
                                .border(1.dp, if (isSelected) LocalAppColors.current.primary else LocalAppColors.current.outline, ShapeButton)
                                .clickable { selectedSource = src },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = src.displayLabel(),
                                color = if (isSelected) LocalAppColors.current.primary else LocalAppColors.current.textMuted,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }

            AOClinicButton(
                text = L.confirm,
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    onConfirm(amt, selectedSource)
                },
                variant = ButtonVariant.SUCCESS,
                enabled = amountText.isNotEmpty()
            )
        }
    }
}
