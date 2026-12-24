package com.aoclinic.ui.screens.workspace.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.ui.screens.workspace.restorative.materialLabelFor
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinancialPostingSummaryCard(
    procedureDetails: ProcedureDetails,
    resolvedCost: Double,
    catalogPrice: Double,
    manualCostOverride: Double?,
    onOverrideCost: (Double?) -> Unit,
    totalLabFee: Double
) {
    val strings = LocalStrings.current
    val clinicalMaterialName = when (procedureDetails) {
        is ProcedureDetails.FillingDetails -> materialLabelFor(procedureDetails.material, null, strings.restorative)
        is ProcedureDetails.ProsthodonticDetails -> procedureDetails.material.label
        is ProcedureDetails.VitalPulpDetails -> procedureDetails.material.ifBlank { "N/A" }
        is ProcedureDetails.PulpectomyDetails -> procedureDetails.material.ifBlank { "N/A" }
        is ProcedureDetails.PulpotomyDetails -> procedureDetails.material.ifBlank { "N/A" }
        is ProcedureDetails.PedoDetails -> procedureDetails.material.ifBlank { "N/A" }
        else -> "N/A"
    }

    var textValue by remember {
        mutableStateOf(
            when {
                manualCostOverride != null -> manualCostOverride.toString()
                resolvedCost > 0.0 -> resolvedCost.toString()
                else -> ""
            }
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surfaceAlt)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Payments, contentDescription = null, tint = LocalAppColors.current.primary)
                    Text(
                        text = "Financial Posting & Summary",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    color = LocalAppColors.current.primary.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "CHARGE POSTING",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LocalAppColors.current.primary
                    )
                }
            }

            HorizontalDivider()

            // READ-ONLY Clinical Material Display
            OutlinedTextField(
                value = clinicalMaterialName,
                onValueChange = {},
                readOnly = true,
                enabled = false,
                label = { Text("Clinical Material (from Clinical Details)") },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    disabledTextColor = LocalAppColors.current.text,
                    disabledBorderColor = LocalAppColors.current.outline,
                    disabledLabelColor = LocalAppColors.current.textMuted
                )
            )

            // Editable Price Field
            OutlinedTextField(
                value = textValue,
                onValueChange = { newVal ->
                    textValue = newVal
                    val parsed = newVal.toDoubleOrNull()
                    if (newVal.isEmpty() || parsed == null) {
                        onOverrideCost(null)
                    } else if (parsed >= 0.0) {
                        onOverrideCost(parsed)
                    }
                },
                label = { Text("Procedure Price (EGP)") },
                placeholder = { Text(if (catalogPrice > 0.0) catalogPrice.toString() else "0.00") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                supportingText = {
                    val parsed = textValue.toDoubleOrNull()
                    when {
                        textValue.isEmpty() || parsed == null || parsed <= 0.0 -> {
                            Text(strings.unpriced, color = LocalAppColors.current.textMuted, fontWeight = FontWeight.SemiBold)
                        }
                        manualCostOverride != null && Math.abs(manualCostOverride - catalogPrice) > 0.01 -> {
                            Text(
                                text = "Custom price (Catalog reference: $${String.format(Locale.US, "%.2f", catalogPrice)})",
                                color = LocalAppColors.current.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        else -> {
                            Text("Catalog price: $${String.format(Locale.US, "%.2f", catalogPrice)}")
                        }
                    }
                },
                trailingIcon = {
                    if (manualCostOverride != null || textValue.isNotEmpty()) {
                        TextButton(onClick = {
                            textValue = if (catalogPrice > 0.0) catalogPrice.toString() else ""
                            onOverrideCost(null)
                        }) {
                            Text("Reset")
                        }
                    }
                }
            )

            // Net Resolved Charge Display
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Net Charge Amount:",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                val parsed = textValue.toDoubleOrNull()
                Text(
                    text = if (parsed != null && parsed > 0.0) "$${String.format(Locale.US, "%.2f", parsed)}" else strings.unpriced,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.primary
                )
            }

            // Lab Fee Summary if present
            if (totalLabFee > 0.01) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Laboratory Fee (Expense):",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.textMuted
                    )
                    Text(
                        text = "$${String.format(Locale.US, "%.2f", totalLabFee)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = LocalAppColors.current.primary
                    )
                }
            }

            Text(
                text = "Saving as ACTIVE or COMPLETED will post this charge directly to the Patient Ledger.",
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppColors.current.textMuted
            )
        }
    }
}
