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
import com.aoclinic.ui.theme.*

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
        containerColor = Layer1,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = 12.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Layer3)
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
                color = TextPrimary
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = patientName,
                    modifier = Modifier
                        .clip(ShapeChip)
                        .background(CyanDim)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = Cyan,
                    style = MaterialTheme.typography.labelLarge
                )

                Text(
                    text = "${L.debt_remaining}: ",
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelMedium
                )
                Text(
                    text = "$debtRemaining",
                    color = Red,
                    style = MonoStyle.copy(fontSize = 14.sp)
                )
            }

            // Amount Input
            OutlinedTextField(
                value = amountText,
                onValueChange = { if (it.all { c -> c.isDigit() }) amountText = it },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MonoStyle.copy(fontSize = 32.sp, textAlign = TextAlign.End, color = Cyan),
                placeholder = { Text("0", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End, color = Layer3, style = MonoStyle.copy(fontSize = 32.sp)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Cyan,
                    unfocusedIndicatorColor = Edge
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
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val sources = listOf(
                        TransactionSource.CASH to "💵 كاش",
                        TransactionSource.BANK_TRANSFER to "📲 InstaPay/فودافون",
                        TransactionSource.VISA to "💳 فيزا",
                        TransactionSource.WALLET to "💼 أمانات"
                    )

                    sources.forEach { (src, label) ->
                        val isSelected = selectedSource == src
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(ShapeButton)
                                .background(if (isSelected) CyanDim else Layer2)
                                .border(1.dp, if (isSelected) Cyan else Edge, ShapeButton)
                                .clickable { selectedSource = src },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) Cyan else TextSecondary,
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
