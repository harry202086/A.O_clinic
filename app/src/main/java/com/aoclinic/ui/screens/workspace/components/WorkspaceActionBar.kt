package com.aoclinic.ui.screens.workspace.components

import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.BorderStroke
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

data class WorkspaceActionBarConfig(
    val showSaveButton: Boolean,
    val saveLabel: String,
    val showCompleteButton: Boolean,
    val isCompleteEnabled: Boolean,
    val showCancelButton: Boolean,
    val showReactivateButton: Boolean
)

fun resolveWorkspaceActionBarConfig(
    procedureType: ProcedureType,
    recordStatus: RecordStatus?,
    canCancelCompleted: Boolean,
    saveActiveLabel: String,
    savePrescriptionLabel: String
): WorkspaceActionBarConfig {
    val isCancelled = recordStatus == RecordStatus.CANCELLED
    val isPrescription = procedureType == ProcedureType.DRUG_PRESCRIPTION

    val showReactivate = isCancelled && !isPrescription
    val showSave = true
    val saveLabelText = saveActiveLabel

    val showComplete = !isPrescription && !isCancelled
    val isCompleteEnabled = recordStatus != RecordStatus.COMPLETED

    val showCancel = !isPrescription && !isCancelled && recordStatus != null && (recordStatus != RecordStatus.COMPLETED || canCancelCompleted)

    return WorkspaceActionBarConfig(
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
    canCancelCompleted: Boolean,
    isLoading: Boolean,
    isDirty: Boolean = false,
    canCreate: Boolean = true,
    canEdit: Boolean = true,
    canDelete: Boolean = true,
    saveActiveLabel: String = LocalStrings.current.procedureGroup.save_active,
    savePrescriptionLabel: String = LocalStrings.current.procedureGroup.save_prescription,
    procedureType: ProcedureType,
    onSaveActive: () -> Unit,
    onComplete: () -> Unit,
    onCancel: () -> Unit,
    onReactivate: () -> Unit
) {
    val strings = LocalStrings.current
    val config = resolveWorkspaceActionBarConfig(procedureType, recordStatus, canCancelCompleted, saveActiveLabel, savePrescriptionLabel)

    Surface(
        color = LocalAppColors.current.surfaceAlt,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, LocalAppColors.current.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (config.showSaveButton) {
                Button(
                    onClick = {
                        val clickElapsed = SystemClock.uptimeMillis()
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=$clickElapsed, thread=${Thread.currentThread().name}] SAVE_BUTTON_CLICK")
                        onSaveActive()
                    },
                    enabled = !isLoading,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                ) {
                    Icon(Icons.Rounded.Save, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(config.saveLabel)
                }
            }

            if (config.showCompleteButton) {
                Button(
                    onClick = onComplete,
                    enabled = !isLoading && config.isCompleteEnabled,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.success)
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.completed)
                }
            }

            if (config.showCancelButton) {
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !isLoading,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalAppColors.current.danger),
                    border = BorderStroke(1.dp, LocalAppColors.current.danger)
                ) {
                    Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.cancel)
                }
            }

            if (config.showReactivateButton) {
                Button(
                    onClick = onReactivate,
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                ) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.medicalHistoryGroup.reactivate)
                }
            }
        }
    }
}
