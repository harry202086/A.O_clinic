package com.aoclinic.ui.screens.lab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.data.db.LabOrderEntity
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.DateFormat
import java.util.Date

@Composable
fun ExistingLabOrderDialog(
    orders: List<LabOrderEntity>,
    onOpenExisting: (LabOrderEntity) -> Unit,
    onCreateNew: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface,
        title = { Text(strings.existing_lab_order_title, color = LocalAppColors.current.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.existing_lab_order_message, color = LocalAppColors.current.textMuted)
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    orders.forEach { order ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("${strings.lab}: ${order.labName}", color = LocalAppColors.current.text, fontWeight = FontWeight.SemiBold)
                                Text("${strings.lab_order_id}: ${order.id}", color = LocalAppColors.current.textMuted)
                                Text("${strings.lab_order_status}: ${order.status}", color = LocalAppColors.current.textMuted)
                                Text("${strings.due_date}: ${order.expectedDate.takeIf { it > 0L }?.let { DateFormat.getDateInstance().format(Date(it)) } ?: "—"}", color = LocalAppColors.current.textMuted)
                                Text("${strings.lab_material}: ${order.workType}", color = LocalAppColors.current.textMuted)
                                Text("${strings.shade}: ${order.shade.ifBlank { "—" }}", color = LocalAppColors.current.textMuted)
                                Text("${strings.remake_cycle}: ${order.remakeCount}", color = LocalAppColors.current.textMuted)
                                Spacer(Modifier.height(2.dp))
                                OutlinedButton(
                                    onClick = { onOpenExisting(order) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(strings.open_existing_lab_order)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreateNew(orders.map { it.id }.toSet()) }) {
                Text(strings.create_independent_lab_order)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
