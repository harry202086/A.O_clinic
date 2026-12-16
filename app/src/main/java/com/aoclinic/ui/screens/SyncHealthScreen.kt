package com.aoclinic.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.ui.components.v2.AoCard
import com.aoclinic.ui.components.v2.AoScreenContainer
import com.aoclinic.ui.theme.v2.AoTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SyncHealthScreen(
    viewModel: SyncHealthViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }

    AoScreenContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sync Health & Diagnostics",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = AoTheme.colors.ink
                )
                IconButton(onClick = { viewModel.refreshHealth() }) {
                    Icon(Icons.Rounded.CloudSync, contentDescription = "Refresh")
                }
            }

            // Database State Card
            AoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Database State", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = AoTheme.colors.primary)
                    Text("Schema Version: ${state.dbVersion}", fontSize = 14.sp, color = AoTheme.colors.ink)
                    if (state.corruptedFile != null) {
                        val timeStr = state.corruptedFileTimestamp?.let { dateFormat.format(Date(it)) } ?: "Unknown"
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = AoTheme.colors.danger)
                            Text("Found corrupted DB: ${state.corruptedFile?.name} ($timeStr)", fontSize = 13.sp, color = AoTheme.colors.danger, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = { viewModel.recoverCorruptedDatabase() },
                            colors = ButtonDefaults.buttonColors(containerColor = AoTheme.colors.danger),
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        ) {
                            Text("Recover from previous database")
                        }
                    } else {
                        Text("Corrupted Database: None detected", fontSize = 14.sp, color = AoTheme.colors.muted)
                    }
                    Text("Recovery Import Run: ${if (state.isImported) "Yes" else "No"}", fontSize = 14.sp, color = AoTheme.colors.ink)
                }
            }

            if (state.recoverySummary != null) {
                AoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Recovery Summary (${state.recoverySummary?.corruptedFileName})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AoTheme.colors.success)
                        state.recoverySummary?.results?.forEach { res ->
                            Text("• ${res.tableName}: Restored ${res.restoredCount}, Skipped ${res.skippedCount} (parent missing)", fontSize = 12.sp, color = AoTheme.colors.ink)
                        }
                    }
                }
            }

            // Table Metrics List
            Text("Tables Status", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = AoTheme.colors.ink)

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.tableMetrics) { metric ->
                    AoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(metric.friendlyName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AoTheme.colors.ink)
                                Text("Local: ${metric.localRowCount}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = AoTheme.colors.primary)
                            }
                            Text("Table: ${metric.tableName} • Outbox waiting: ${metric.outboxWaitingCount}", fontSize = 12.sp, color = AoTheme.colors.muted)
                        }
                    }
                }
            }
        }
    }
}
