package com.aoclinic.ui.screens.workspace.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.ui.screens.appointments.ClosePreviousVisitBottomSheet
import com.aoclinic.ui.screens.workspace.ProcedureEncounterConflictState
import com.aoclinic.ui.theme.LocalStrings

data class WorkspaceClosePrompt(
    val openVisitId: String,
    val olderPatientName: String,
    val appointmentId: String,
    val isOlderDay: Boolean = false,
    val visitDateStr: String? = null
)

@Composable
fun WorkspaceFrame(
    patientName: String,
    visitDateStr: String,
    toothLabel: String = "",
    procedureLabel: String = "",
    procedureType: ProcedureType = ProcedureType.FILLING,
    toothNumber: Int = 0,
    units: List<Int> = emptyList(),
    caseId: String? = null,
    recordStatus: RecordStatus? = null,
    syncStatus: String = "SYNCED",
    errorText: String? = null,
    onDismissError: () -> Unit = {},
    canEdit: Boolean = true,
    canCreate: Boolean = true,
    canDelete: Boolean = true,
    canCancelCompleted: Boolean = false,
    canFinish: Boolean = canEdit,
    finishLabel: String = LocalStrings.current.endoGroup.finish_treatment,
    saveLabel: String? = null,
    keepOpenLabel: String? = null,
    cancelLabel: String? = null,
    isLoading: Boolean = false,
    encounterConflict: ProcedureEncounterConflictState? = null,
    showNextAppointmentPrompt: Boolean = false,
    onSelectAppointment: (String) -> Unit = {},
    onDismissNextAppointment: () -> Unit = {},
    onBack: () -> Unit = {},
    onCancel: (Double, String) -> Unit = { _, _ -> },
    onFinish: () -> Unit = {},
    onSave: () -> Unit = {},
    onReactivate: () -> Unit = {},
    closePrompt: WorkspaceClosePrompt? = null,
    onCloseIt: () -> Unit = {},
    onLeaveOpen: () -> Unit = {},
    onDismissPrompt: () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                Column {
                    WorkspaceHeaderBar(
                        patientName = patientName,
                        toothNumber = toothNumber,
                        units = units,
                        visitDateStr = visitDateStr,
                        caseId = caseId,
                        procedureType = procedureType,
                        recordStatus = recordStatus,
                        syncStatus = syncStatus,
                        onBack = onBack
                    )

                    WorkspaceContextBar(
                        canEdit = canEdit,
                        encounterConflict = encounterConflict,
                        validationError = errorText,
                        showNextAppointmentPrompt = showNextAppointmentPrompt,
                        onSelectAppointment = onSelectAppointment,
                        onDismissNextAppointment = onDismissNextAppointment,
                        onClearError = onDismissError
                    )
                }
            },
            bottomBar = {
                WorkspaceActionBar(
                    recordStatus = recordStatus,
                    procedureType = procedureType,
                    canCreate = canCreate,
                    canEdit = canEdit,
                    canDelete = canDelete,
                    canCancelCompleted = canCancelCompleted,
                    isLoading = isLoading,
                    onSaveActive = onSave,
                    onComplete = onFinish,
                    onCancel = onCancel,
                    onReactivate = onReactivate,
                    layoutVariant = WorkspaceActionBarLayoutVariant.INLINE_ENDO,
                    canFinish = canFinish,
                    finishLabel = finishLabel,
                    saveLabel = saveLabel,
                    keepOpenLabel = keepOpenLabel,
                    cancelLabel = cancelLabel
                )
            }
        ) { innerPadding ->
            content(innerPadding)
        }

        closePrompt?.let { prompt ->
            ClosePreviousVisitBottomSheet(
                olderPatientName = prompt.olderPatientName,
                visitDateStr = prompt.visitDateStr,
                isOlderDay = prompt.isOlderDay,
                appointmentStrings = LocalStrings.current.appointmentGroup,
                onCloseIt = onCloseIt,
                onLeaveOpen = onLeaveOpen,
                onDismiss = onDismissPrompt
            )
        }
    }
}
