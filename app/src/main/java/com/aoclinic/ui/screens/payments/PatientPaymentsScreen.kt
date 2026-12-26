package com.aoclinic.ui.screens.payments

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.domain.MoneyFormat
import com.aoclinic.ui.components.DetailTopBar
import com.aoclinic.ui.theme.GlassBackground
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun PatientPaymentsScreen(
    patientId: String,
    onBack: () -> Unit,
    vm: PatientPaymentsVm = hiltViewModel()
) {
    LaunchedEffect(patientId) {
        vm.init(patientId)
    }

    val L = LocalStrings.current
    val historyL = L.paymentHistoryGroup
    val receptionL = L.receptionHomeGroup
    val colors = LocalAppColors.current

    val patient by vm.patient.collectAsState()
    val finance by vm.finance.collectAsState()
    val rows by vm.rows.collectAsState()
    val summary by vm.summary.collectAsState()

    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy · hh:mm a", Locale.ENGLISH) }

    GlassBackground {
        Scaffold(
            topBar = {
                DetailTopBar(
                    title = historyL.title,
                    onBack = onBack
                )
            },
            containerColor = colors.background
        ) { paddingValues ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header: Patient Name & Phone
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = patient?.name ?: "",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.text
                        )
                        if (!patient?.phone.isNullOrBlank()) {
                            Text(
                                text = patient!!.phone,
                                style = MonoStyle,
                                color = colors.textMuted
                            )
                        }
                    }
                }

                // Strip: Total Due / Total Paid / Remaining Debt
                item {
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
                }

                // Rows or Empty state
                if (rows.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = colors.surfaceAlt
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = historyL.empty,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                } else {
                    items(rows, key = { it.id }) { row ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceAlt
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = MoneyFormat.formatPounds(row.amount),
                                        style = MonoStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                                        color = colors.success
                                    )
                                    Text(
                                        text = dateFormat.format(Date(row.date)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                    if (row.note.isNotBlank()) {
                                        Text(
                                            text = row.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.text
                                        )
                                    }
                                    if (!row.takenBy.isNullOrBlank()) {
                                        Text(
                                            text = String.format(historyL.recorded_by_format, row.takenBy),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Total Paid Row
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceAlt
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = historyL.total_paid_row,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.text
                                )
                                Text(
                                    text = MoneyFormat.formatPounds(summary.total),
                                    style = MonoStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                                    color = colors.success
                                )
                            }
                        }
                    }

                    // Summary Card
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceAlt
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = historyL.summary_title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.text
                                )
                                HorizontalDivider(color = colors.outline.copy(alpha = 0.5f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(text = historyL.summary_count, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                                    Text(text = summary.count.toString(), style = MonoStyle, fontWeight = FontWeight.Bold, color = colors.text)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(text = historyL.summary_largest, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                                    Text(text = MoneyFormat.formatPounds(summary.largest), style = MonoStyle, fontWeight = FontWeight.Bold, color = colors.text)
                                }
                            }
                        }
                    }
                }

                // Footnote
                item {
                    Text(
                        text = historyL.footnote,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
