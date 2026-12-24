package com.aoclinic.ui.screens.workspace.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.v2.AppColors

@Composable
fun MissingPriceDialog(
    title: String,
    body: String,
    fieldLabel: String,
    saveAsDefaultLabel: String,
    confirmLabel: String,
    cancelLabel: String,
    invalidLabel: String,
    currency: String,
    canSaveAsDefault: Boolean,
    colors: AppColors,
    onDismiss: () -> Unit,
    onConfirm: (price: Double, saveAsDefault: Boolean) -> Unit
) {
    var priceText by remember { mutableStateOf("") }
    var saveAsDefault by remember { mutableStateOf(false) }

    val priceVal = priceText.toDoubleOrNull() ?: 0.0
    val isValid = priceVal > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold, color = colors.text) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.text)

                OutlinedTextField(
                    value = priceText,
                    onValueChange = { if (it.all { c -> c.isDigit() || c == '.' }) priceText = it },
                    label = { Text(fieldLabel) },
                    suffix = { Text(currency) },
                    isError = priceText.isNotBlank() && !isValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true
                )

                if (priceText.isNotBlank() && !isValid) {
                    Text(invalidLabel, style = MaterialTheme.typography.bodySmall, color = colors.danger)
                }

                if (canSaveAsDefault) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = saveAsDefault,
                            onCheckedChange = { saveAsDefault = it },
                            colors = CheckboxDefaults.colors(checkedColor = colors.primary)
                        )
                        Text(
                            text = saveAsDefaultLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.text,
                            modifier = Modifier.clickable { saveAsDefault = !saveAsDefault }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isValid) {
                        onConfirm(priceVal, saveAsDefault)
                    }
                },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text(confirmLabel, color = colors.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelLabel, color = colors.textMuted)
            }
        },
        containerColor = colors.surface
    )
}
