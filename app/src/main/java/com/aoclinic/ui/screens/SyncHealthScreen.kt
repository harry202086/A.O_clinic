package com.aoclinic.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import com.aoclinic.ui.theme.LocalStrings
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
    val strings = LocalStrings.current.syncHealthGroup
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = strings.title,
                            tint = AoTheme.colors.ink
                        )
                    }
                    Text(
                        text = strings.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = AoTheme.colors.ink
                    )
                }
                IconButton(onClick = { viewModel.refreshHealth() }) {
                    Icon(
                        Icons.Rounded.CloudSync,
                        contentDescription = strings.refresh,
                        tint = AoTheme.colors.primary
                    )
                }
            }

            // Database State Card
            AoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.database_state, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = AoTheme.colors.primary)
                    Text("${strings.schema_version}: ${state.dbVersion}", fontSize = 14.sp, color = AoTheme.colors.ink)
                    if (state.corruptedFile != null) {
                        val timeStr = state.corruptedFileTimestamp?.let { dateFormat.format(Date(it)) } ?: "Unknown"
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = AoTheme.colors.danger)
                            Text("${strings.found_corrupted_db}: ${state.corruptedFile?.name} ($timeStr)", fontSize = 13.sp, color = AoTheme.colors.danger, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = { viewModel.recoverCorruptedDatabase() },
                            colors = ButtonDefaults.buttonColors(containerColor = AoTheme.colors.danger),
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        ) {
                            Text(strings.recover_db)
                        }
                        if (state.error != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                            ) {
                                Text(
                                    text = state.error!!,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    } else {
                        Text(strings.no_corrupted_db, fontSize = 14.sp, color = AoTheme.colors.muted)
                    }
                    Text("${strings.recovery_import_run}: ${if (state.isImported) strings.yes else strings.no}", fontSize = 14.sp, color = AoTheme.colors.ink)
                }
            }

            if (state.recoverySummary != null) {
                AoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${strings.recovery_summary} (${state.recoverySummary?.corruptedFileName})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AoTheme.colors.success)
                        state.recoverySummary?.results?.forEach { res ->
                            val line = try {
                                String.format(strings.restored_skipped, res.restoredCount, res.skippedCount)
                            } catch (_: Exception) {
                                "Restored ${res.restoredCount}, Skipped ${res.skippedCount}"
                            }
                            val errText = if (res.errorType != null) " [Error: ${res.errorType}]" else ""
                            Text("• ${res.tableName}: $line$errText", fontSize = 12.sp, color = if (res.errorType != null) AoTheme.colors.danger else AoTheme.colors.ink)
                        }
                    }
                }
            }

            // Table Metrics List
            Text(strings.tables_status, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = AoTheme.colors.ink)

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.tableMetrics) { metric ->
                    AoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(metric.friendlyName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AoTheme.colors.ink)
                                val localCountText = if (metric.localRowCount < 0) strings.table_missing else "${metric.localRowCount}"
                                Text("${strings.local_count}: $localCountText", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = AoTheme.colors.primary)
                            }
                            Text(
                                "Table: ${metric.tableName} • ${strings.outbox_waiting}: ${metric.outboxWaitingCount} • ${strings.local_only}: ${metric.localOnlyCount}",
                                fontSize = 12.sp,
                                color = AoTheme.colors.muted
                            )
                            val lastPushText = metric.lastPushTimestamp?.let { dateFormat.format(Date(it)) } ?: strings.never_pushed
                            Text(
                                "${strings.last_push}: $lastPushText",
                                fontSize = 11.sp,
                                color = AoTheme.colors.muted
                            )
                        }
                    }
                }
            }
        }
    }
}
