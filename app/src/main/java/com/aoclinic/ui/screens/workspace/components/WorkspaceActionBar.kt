package com.aoclinic.ui.screens.workspace.components

import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.domain.RecordStatus

@Composable
fun WorkspaceActionBar(
    recordStatus: RecordStatus?,
    canCreate: Boolean,
    canEdit: Boolean,
    canDelete: Boolean,
    isLoading: Boolean,
    onSaveActive: () -> Unit,
    onComplete: () -> Unit,
    onCancel: () -> Unit,
    onReactivate: () -> Unit
) {
    var showCancelDialog by remember { mutableStateOf(false) }

    Surface(
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // COMPLETED Cancellation Block Info Message
            if (recordStatus == RecordStatus.COMPLETED) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "Completed clinical procedures cannot be cancelled directly. To make financial adjustments, use the Patient Financial Ledger.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (recordStatus == RecordStatus.CANCELLED) {
                    // Reactivate Button
                    Button(
                        onClick = onReactivate,
                        enabled = !isLoading && canCreate,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reactivate", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    }
                } else {
                    // Primary Save Active Button
                    Button(
                        onClick = {
                            Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] WORKSPACE_SAVE_BUTTON_ACTIVE")
                            onSaveActive()
                        },
                        enabled = !isLoading && (canCreate || canEdit),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("Save Active", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                    }

                    // Complete Procedure Button
                    Button(
                        onClick = {
                            Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] WORKSPACE_SAVE_BUTTON_COMPLETE")
                            onComplete()
                        },
                        enabled = !isLoading && canEdit && recordStatus != RecordStatus.COMPLETED,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("Complete", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                    }

                    // Cancel Active Procedure Button (Disabled/Hidden if COMPLETED)
                    if (recordStatus != RecordStatus.COMPLETED) {
                        OutlinedButton(
                            onClick = { showCancelDialog = true },
                            enabled = !isLoading && canDelete && recordStatus != null,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    // Cancel Active Confirmation Dialog
    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Cancel Procedure", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to cancel this procedure? This will mark the record as CANCELLED and reverse the charge in the Patient Ledger.") },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelDialog = false
                        onCancel()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Confirm Cancellation")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) {
                    Text("Keep Procedure")
                }
            }
        )
    }
}
