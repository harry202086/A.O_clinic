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
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun WorkspaceActionBar(
    recordStatus: RecordStatus?,
    procedureType: ProcedureType = ProcedureType.FILLING,
    canCreate: Boolean,
    canEdit: Boolean,
    canDelete: Boolean,
    canCancelCompleted: Boolean,
    isLoading: Boolean,
    onSaveActive: () -> Unit,
    onComplete: () -> Unit,
    onCancel: (Double, String) -> Unit,
    onReactivate: () -> Unit
) {
    val strings = LocalStrings.current
    val isPrescription = procedureType == ProcedureType.DRUG_PRESCRIPTION

    var showCancelDialog by remember { mutableStateOf(false) }
    var retainedText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    Surface(
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        color = LocalAppColors.current.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // COMPLETED Cancellation Block Info Message (only when COMPLETED and !canCancelCompleted)
            if (!isPrescription && recordStatus == RecordStatus.COMPLETED && !canCancelCompleted) {
                Surface(
                    color = LocalAppColors.current.surfaceAlt,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "Completed clinical procedures cannot be cancelled directly. To make financial adjustments, use the Patient Financial Ledger.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.textMuted
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isPrescription && recordStatus == RecordStatus.CANCELLED) {
                    // Reactivate Button
                    Button(
                        onClick = onReactivate,
                        enabled = !isLoading && canCreate,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reactivate", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    }
                } else {
                    // Primary Save Active / Save Prescription Button
                    Button(
                        onClick = {
                            Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] WORKSPACE_SAVE_BUTTON_ACTIVE")
                            onSaveActive()
                        },
                        enabled = !isLoading && (canCreate || canEdit),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = LocalAppColors.current.onPrimary)
                        } else {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = if (isPrescription) strings.save_prescription else strings.procedureGroup.save_active,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (!isPrescription) {
                        // Complete Procedure Button
                        Button(
                            onClick = {
                                Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] WORKSPACE_SAVE_BUTTON_COMPLETE")
                                onComplete()
                            },
                            enabled = !isLoading && canEdit && recordStatus != RecordStatus.COMPLETED,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.success)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("Complete", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            // Full-width Cancel procedure OutlinedButton after the Row closes
            if (!isPrescription && recordStatus != RecordStatus.CANCELLED && recordStatus != null && (recordStatus != RecordStatus.COMPLETED || canCancelCompleted)) {
                OutlinedButton(
                    onClick = { showCancelDialog = true },
                    enabled = !isLoading && canDelete,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalAppColors.current.danger)
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cancel procedure")
                }
            }
        }
    }

    // Cancel Active Confirmation Dialog
    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Cancel Procedure", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("The paid amount becomes patient credit. The retained amount stays as clinic income.")
                    OutlinedTextField(
                        value = retainedText,
                        onValueChange = { if (it.all { c -> c.isDigit() }) retainedText = it },
                        label = { Text("Retained amount (materials / lab cost)") },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text(if (recordStatus == RecordStatus.COMPLETED) "Reason (required)" else "Reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val retained = retainedText.toDoubleOrNull() ?: 0.0
                        val note = noteText
                        showCancelDialog = false
                        onCancel(retained, note)
                        retainedText = ""
                        noteText = ""
                    },
                    enabled = recordStatus != RecordStatus.COMPLETED || noteText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.danger)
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
