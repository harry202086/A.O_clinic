package com.aoclinic.ui.screens.workspace.components

import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors

enum class WorkspaceActionBarLayoutVariant {
    DEFAULT,
    INLINE_ENDO
}

data class WorkspaceActionBarConfig(
    val isPrescription: Boolean,
    val showSaveButton: Boolean,
    val saveLabel: String,
    val showCompleteButton: Boolean,
    val isCompleteEnabled: Boolean,
    val showCancelButton: Boolean,
    val showReactivateButton: Boolean
)

fun cancelConfirmEnabled(recordStatus: RecordStatus?, noteText: String): Boolean {
    return recordStatus != RecordStatus.COMPLETED || noteText.isNotBlank()
}

fun cancelEnabled(canDelete: Boolean): Boolean {
    return canDelete
}

fun resolveWorkspaceActionBarConfig(
    procedureType: ProcedureType,
    recordStatus: RecordStatus?,
    canCancelCompleted: Boolean,
    saveActiveLabel: String,
    savePrescriptionLabel: String
): WorkspaceActionBarConfig {
    val isPrescription = procedureType == ProcedureType.DRUG_PRESCRIPTION
    val isCancelled = recordStatus == RecordStatus.CANCELLED
    val isCompleted = recordStatus == RecordStatus.COMPLETED

    val showReactivate = !isPrescription && (isCancelled || (isCompleted && !canCancelCompleted))
    val showSave = true
    val saveLabelText = if (isPrescription) savePrescriptionLabel else saveActiveLabel

    val showComplete = !isPrescription && !isCancelled
    val isCompleteEnabled = recordStatus != RecordStatus.COMPLETED

    val showCancel = !isPrescription && !isCancelled && recordStatus != null && (recordStatus != RecordStatus.COMPLETED || canCancelCompleted)

    return WorkspaceActionBarConfig(
        isPrescription = isPrescription,
        showSaveButton = showSave,
        saveLabel = saveLabelText,
        showCompleteButton = showComplete,
        isCompleteEnabled = isCompleteEnabled,
        showCancelButton = showCancel,
        showReactivateButton = showReactivate
    )
}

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
    onReactivate: () -> Unit,
    layoutVariant: WorkspaceActionBarLayoutVariant = WorkspaceActionBarLayoutVariant.DEFAULT,
    canFinish: Boolean = canEdit && recordStatus != RecordStatus.COMPLETED,
    finishLabel: String? = null,
    saveLabel: String? = null,
    keepOpenLabel: String? = null,
    cancelLabel: String? = null
) {
    val strings = LocalStrings.current
    val config = remember(procedureType, recordStatus, canCancelCompleted, strings) {
        resolveWorkspaceActionBarConfig(
            procedureType = procedureType,
            recordStatus = recordStatus,
            canCancelCompleted = canCancelCompleted,
            saveActiveLabel = strings.procedureGroup.save_active,
            savePrescriptionLabel = strings.save_prescription
        )
    }

    var showCancelDialog by remember { mutableStateOf(false) }
    var retainedText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    if (layoutVariant == WorkspaceActionBarLayoutVariant.INLINE_ENDO) {
        val canOfferCancel = recordStatus != null &&
            recordStatus != RecordStatus.CANCELLED &&
            (recordStatus != RecordStatus.COMPLETED || canCancelCompleted)

        Surface(
            tonalElevation = 8.dp,
            shadowElevation = 8.dp,
            color = LocalAppColors.current.surface,
            modifier = Modifier.border(BorderStroke(0.5.dp, LocalAppColors.current.outline))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!config.isPrescription && recordStatus == RecordStatus.COMPLETED && !canCancelCompleted) {
                    Surface(
                        color = LocalAppColors.current.surfaceAlt,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = strings.procedureGroup.completed_cancel_info,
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
                    // Cancel button
                    if (canOfferCancel) {
                        OutlinedButton(
                            onClick = {
                                if (isLoading) return@OutlinedButton
                                showCancelDialog = true
                            },
                            enabled = cancelEnabled(canDelete),
                            modifier = Modifier
                                .widthIn(min = 72.dp)
                                .heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, LocalAppColors.current.danger.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = cancelLabel ?: strings.general.cancel,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = LocalAppColors.current.danger,
                                maxLines = 1
                            )
                        }
                    }

                    if (config.showReactivateButton) {
                        Button(
                            onClick = onReactivate,
                            enabled = !isLoading && canCreate,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                        ) {
                            Text(
                                text = strings.procedureGroup.reactivate,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = LocalAppColors.current.onPrimary
                            )
                        }
                    } else {
                        // Finish treatment button
                        OutlinedButton(
                            onClick = onComplete,
                            enabled = !isLoading && canFinish && canEdit,
                            modifier = Modifier
                                .widthIn(min = 132.dp)
                                .heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, LocalAppColors.current.outline)
                        ) {
                            Text(
                                text = finishLabel ?: strings.endoGroup.finish_treatment,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = if (canFinish && canEdit) LocalAppColors.current.text else LocalAppColors.current.textMuted,
                                maxLines = 1
                            )
                        }

                        // Save primary button
                        Button(
                            onClick = onSaveActive,
                            enabled = !isLoading && (canCreate || canEdit) && canEdit,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = saveLabel ?: strings.save,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    color = LocalAppColors.current.onPrimary
                                )
                                Text(
                                    text = keepOpenLabel ?: strings.restorativeGroup.keep_open,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                    color = LocalAppColors.current.onPrimary.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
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
                if (!config.isPrescription && recordStatus == RecordStatus.COMPLETED && !canCancelCompleted) {
                    Surface(
                        color = LocalAppColors.current.surfaceAlt,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = strings.procedureGroup.completed_cancel_info,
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
                    if (config.showReactivateButton) {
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
                            Text(strings.procedureGroup.reactivate, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                        }
                    } else {
                        // Primary Save Active / Save Prescription Button
                        if (config.showSaveButton) {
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
                                        text = config.saveLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        if (config.showCompleteButton) {
                            // Complete Procedure Button
                            Button(
                                onClick = {
                                    Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] WORKSPACE_SAVE_BUTTON_COMPLETE")
                                    onComplete()
                                },
                                enabled = !isLoading && canEdit && config.isCompleteEnabled,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.success)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(strings.procedureGroup.complete, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                // Full-width Cancel procedure OutlinedButton after the Row closes
                if (config.showCancelButton) {
                    OutlinedButton(
                        onClick = {
                            if (isLoading) return@OutlinedButton
                            showCancelDialog = true
                        },
                        enabled = cancelEnabled(canDelete),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalAppColors.current.danger)
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.procedureGroup.cancel_procedure)
                    }
                }
            }
        }
    }

    // Cancel Active Confirmation Dialog
    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text(strings.procedureGroup.cancel_procedure_title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.procedureGroup.cancel_procedure_desc)
                    OutlinedTextField(
                        value = retainedText,
                        onValueChange = { if (it.all { c -> c.isDigit() }) retainedText = it },
                        label = { Text(strings.procedureGroup.retained_amount_hint) },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text(if (recordStatus == RecordStatus.COMPLETED) strings.procedureGroup.reason_required else strings.procedureGroup.reason) },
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
                    enabled = cancelConfirmEnabled(recordStatus, noteText),
                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.danger)
                ) {
                    Text(strings.procedureGroup.confirm_cancellation)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) {
                    Text(strings.procedureGroup.keep_procedure)
                }
            }
        )
    }
}
