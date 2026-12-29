package com.aoclinic.ui.screens.workspace

import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.LabOrderEntity
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.pricing.PriceVariantCatalog
import com.aoclinic.domain.workspace.LabOrderGate
import com.aoclinic.ui.screens.lab.ExistingLabOrderDialog
import com.aoclinic.ui.screens.workspace.components.ProcedureWorkspaceShell
import com.aoclinic.ui.screens.workspace.endo.EndodonticWorkspaceScreen
import com.aoclinic.ui.screens.workspace.preventive.FluorideWorkspaceScreen
import com.aoclinic.ui.screens.workspace.preventive.SealantWorkspaceScreen
import com.aoclinic.ui.screens.workspace.preventive.PedoWorkspaceScreen
import com.aoclinic.ui.screens.workspace.restorative.RestorativeWorkspaceScreen
import com.aoclinic.ui.screens.workspace.restorative.materialLabelFor
import com.aoclinic.ui.screens.workspace.surgical.SurgicalWorkspaceScreen
import com.aoclinic.ui.screens.workspace.modules.*
import com.aoclinic.usecase.clinical.SeatFailureReason
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.AppointmentStrings

@Composable
fun ProcedureWorkspaceScreen(
    patientId: String,
    visitId: String = "current",
    toothNumber: Int = 0,
    procedureTypeName: String,
    units: String = "none",
    existingRecordId: String? = null,
    appointmentId: String? = null,
    contextId: String? = null,
    vm: ProcedureWorkspaceVm = hiltViewModel(),
    onOpenLabOrder: (LabOrderEntity) -> Unit = {},
    onOpenPrescription: (String) -> Unit,
    onBack: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        ProcedureWorkspaceBody(
            patientId = patientId,
            visitId = visitId,
            toothNumber = toothNumber,
            procedureTypeName = procedureTypeName,
            units = units,
            existingRecordId = existingRecordId,
            appointmentId = appointmentId,
            contextId = contextId,
            vm = vm,
            onOpenLabOrder = onOpenLabOrder,
            onOpenPrescription = onOpenPrescription,
            onBack = onBack
        )

        val closePrompt by vm.closePreviousVisitPrompt.collectAsState()
        closePrompt?.let { prompt ->
            com.aoclinic.ui.screens.appointments.ClosePreviousVisitBottomSheet(
                olderPatientName = prompt.olderPatientName,
                visitDateStr = prompt.visitDateStr,
                isOlderDay = prompt.isOlderDay,
                appointmentStrings = LocalStrings.current.appointmentGroup,
                onCloseIt = { vm.closePreviousVisitAndSeat(prompt) },
                onLeaveOpen = { vm.leavePreviousVisitOpenAndSeat(prompt) },
                onDismiss = { vm.dismissClosePreviousVisitPrompt() }
            )
        }
    }
}

@Composable
fun ProcedureWorkspaceBody(
    patientId: String,
    visitId: String = "current",
    toothNumber: Int = 0,
    procedureTypeName: String,
    units: String = "none",
    existingRecordId: String? = null,
    appointmentId: String? = null,
    contextId: String? = null,
    vm: ProcedureWorkspaceVm,
    onOpenLabOrder: (LabOrderEntity) -> Unit = {},
    onOpenPrescription: (String) -> Unit,
    onBack: () -> Unit
) {
    val rawUiState by vm.uiState.collectAsState()
    val appointmentStrings = LocalStrings.current.appointmentGroup
    val seatErrorText = rawUiState.seatFailureReason?.let { reason ->
        resolveSeatErrorMessage(reason, appointmentStrings)
    }
    val uiState = remember(rawUiState, seatErrorText) {
        if (seatErrorText != null) {
            rawUiState.copy(validationError = seatErrorText)
        } else {
            rawUiState
        }
    }
    val procedureType = remember(procedureTypeName) {
        try { ProcedureType.valueOf(procedureTypeName) } catch (_: Exception) { ProcedureType.FILLING }
    }

    LaunchedEffect(patientId, visitId, toothNumber, procedureType, existingRecordId, appointmentId, contextId) {
        vm.initWorkspace(
            patientId = patientId,
            explicitVisitId = visitId,
            explicitAppointmentId = appointmentId,
            toothNumber = toothNumber,
            procedureType = procedureType,
            existingRecordId = existingRecordId,
            unitsArg = units,
            contextId = contextId
        )
    }

    val endoTypes = setOf(ProcedureType.RCT, ProcedureType.ENDO_REtreatment, ProcedureType.APEXIFICATION, ProcedureType.REVASCULARIZATION)
    if (procedureType in endoTypes || uiState.procedureDetails is ProcedureDetails.RctDetails) {
        EndodonticWorkspaceScreen(
            uiState = uiState,
            onBack = onBack,
            onSaveActive = { vm.saveActiveProcedure(onSuccess = onBack) },
            onComplete = { vm.completeProcedure(onSuccess = onBack) },
            onCancel = { retained, note -> vm.cancelProcedure(retained, note, onSuccess = onBack) },
            onOverrideCost = { vm.overrideCost(it) },
            onUpdateDetails = { vm.updateProcedureDetails(it) },
            onClearError = { vm.clearValidationError() },
            onSelectAppointment = { apptId -> vm.selectArrivedAppointment(apptId) },
            onDismissNextAppointment = { vm.dismissNextAppointmentPrompt() },
            onReactivate = { vm.reactivateProcedure(onSuccess = onBack) },
            onOpenPrescription = if (procedureType != ProcedureType.DRUG_PRESCRIPTION && uiState.canonicalContext?.visitId != null) {
                { onOpenPrescription(uiState.canonicalContext!!.visitId) }
            } else {
                null
            }
        )
        return
    }

    if (procedureType == ProcedureType.FILLING || uiState.procedureDetails is ProcedureDetails.FillingDetails) {
        val restorativeStrings = LocalStrings.current.restorative
        RestorativeWorkspaceScreen(
            uiState = uiState,
            onBack = onBack,
            onSaveActive = { vm.saveActiveProcedure(onSuccess = onBack) },
            onComplete = { vm.completeProcedure(onSuccess = onBack) },
            onCompleteWithPrice = { price, saveAsDefault ->
                val filling = uiState.procedureDetails as? ProcedureDetails.FillingDetails
                val m = filling?.material.orEmpty()
                val matchedVariant = uiState.availableVariants.find { it.variant.equals(m, true) }
                val label = materialLabelFor(m, matchedVariant?.label, restorativeStrings)
                vm.completeWithMissingPrice(price, saveAsDefault, label, onSuccess = onBack)
            },
            onClearPriceListFailure = { vm.clearPriceListWriteFailure() },
            onCancel = { retained, note -> vm.cancelProcedure(retained, note, onSuccess = onBack) },
            onOverrideCost = { vm.overrideCost(it) },
            onUpdateDetails = { vm.updateProcedureDetails(it) },
            onClearError = { vm.clearValidationError() },
            onSelectAppointment = { apptId -> vm.selectArrivedAppointment(apptId) },
            onDismissNextAppointment = { vm.dismissNextAppointmentPrompt() },
            onReactivate = { vm.reactivateProcedure(onSuccess = onBack) },
            onOpenPrescription = if (procedureType != ProcedureType.DRUG_PRESCRIPTION && uiState.canonicalContext?.visitId != null) {
                { onOpenPrescription(uiState.canonicalContext!!.visitId) }
            } else {
                null
            }
        )
        return
    }

    if (procedureType == ProcedureType.EXTRACTION || uiState.procedureDetails is ProcedureDetails.ExtractionDetails) {
        val surgicalStrings = LocalStrings.current.surgical
        SurgicalWorkspaceScreen(
            uiState = uiState,
            onBack = onBack,
            onSaveActive = { vm.saveActiveProcedure(onSuccess = onBack) },
            onComplete = { vm.completeProcedure(onSuccess = onBack) },
            onCompleteWithPrice = { price, saveAsDefault ->
                val resolvedTypeLabel = when {
                    (uiState.procedureDetails as? ProcedureDetails.ExtractionDetails)?.extractionType?.equals("SURGICAL", true) == true -> surgicalStrings.type_surgical
                    else -> surgicalStrings.type_simple
                }
                vm.completeWithMissingPrice(price, saveAsDefault, resolvedTypeLabel, onSuccess = onBack)
            },
            onClearPriceListFailure = { vm.clearPriceListWriteFailure() },
            onCancel = { retained, note -> vm.cancelProcedure(retained, note, onSuccess = onBack) },
            onOverrideCost = { vm.overrideCost(it) },
            onUpdateDetails = { vm.updateProcedureDetails(it) },
            onClearError = { vm.clearValidationError() },
            onSelectAppointment = { apptId -> vm.selectArrivedAppointment(apptId) },
            onDismissNextAppointment = { vm.dismissNextAppointmentPrompt() },
            onReactivate = { vm.reactivateProcedure(onSuccess = onBack) },
            onOpenPrescription = if (procedureType != ProcedureType.DRUG_PRESCRIPTION && uiState.canonicalContext?.visitId != null) {
                { onOpenPrescription(uiState.canonicalContext!!.visitId) }
            } else {
                null
            }
        )
        return
    }

    if (procedureType == ProcedureType.FLUORIDE || uiState.procedureDetails is ProcedureDetails.FluorideDetails) {
        val preventiveStrings = LocalStrings.current.preventive
        FluorideWorkspaceScreen(
            uiState = uiState,
            onBack = onBack,
            onSaveActive = { vm.saveActiveProcedure(onSuccess = onBack) },
            onComplete = { vm.completeProcedure(onSuccess = onBack) },
            onCompleteWithPrice = { price, saveAsDefault ->
                val label = preventiveStrings.procedureName(ProcedureType.FLUORIDE)
                vm.completeWithMissingPrice(price, saveAsDefault, label, onSuccess = onBack)
            },
            onClearPriceListFailure = { vm.clearPriceListWriteFailure() },
            onCancel = { retained, note -> vm.cancelProcedure(retained, note, onSuccess = onBack) },
            onOverrideCost = { vm.overrideCost(it) },
            onUpdateDetails = { vm.updateProcedureDetails(it) },
            onClearError = { vm.clearValidationError() },
            onSelectAppointment = { apptId -> vm.selectArrivedAppointment(apptId) },
            onDismissNextAppointment = { vm.dismissNextAppointmentPrompt() },
            onReactivate = { vm.reactivateProcedure(onSuccess = onBack) },
            onOpenPrescription = if (procedureType != ProcedureType.DRUG_PRESCRIPTION && uiState.canonicalContext?.visitId != null) {
                { onOpenPrescription(uiState.canonicalContext!!.visitId) }
            } else {
                null
            }
        )
        return
    }

    if (procedureType == ProcedureType.SEALANT || uiState.procedureDetails is ProcedureDetails.SealantDetails) {
        val preventiveStrings = LocalStrings.current.preventive
        SealantWorkspaceScreen(
            uiState = uiState,
            onBack = onBack,
            onSaveActive = { vm.saveActiveProcedure(onSuccess = onBack) },
            onComplete = { vm.completeProcedure(onSuccess = onBack) },
            onCompleteWithPrice = { price, saveAsDefault ->
                val label = preventiveStrings.procedureName(ProcedureType.SEALANT)
                vm.completeWithMissingPrice(price, saveAsDefault, label, onSuccess = onBack)
            },
            onClearPriceListFailure = { vm.clearPriceListWriteFailure() },
            onCancel = { retained, note -> vm.cancelProcedure(retained, note, onSuccess = onBack) },
            onOverrideCost = { vm.overrideCost(it) },
            onUpdateDetails = { vm.updateProcedureDetails(it) },
            onClearError = { vm.clearValidationError() },
            onSelectAppointment = { apptId -> vm.selectArrivedAppointment(apptId) },
            onDismissNextAppointment = { vm.dismissNextAppointmentPrompt() },
            onReactivate = { vm.reactivateProcedure(onSuccess = onBack) },
            onOpenPrescription = if (procedureType != ProcedureType.DRUG_PRESCRIPTION && uiState.canonicalContext?.visitId != null) {
                { onOpenPrescription(uiState.canonicalContext!!.visitId) }
            } else {
                null
            }
        )
        return
    }

    if (procedureType == ProcedureType.PEDO_GEN || uiState.procedureDetails is ProcedureDetails.PedoVisitDetails) {
        val preventiveStrings = LocalStrings.current.preventive
        PedoWorkspaceScreen(
            uiState = uiState,
            onBack = onBack,
            onSaveActive = { vm.saveActiveProcedure(onSuccess = onBack) },
            onComplete = { vm.completeProcedure(onSuccess = onBack) },
            onCompleteWithPrice = { price, saveAsDefault ->
                val label = preventiveStrings.procedureName(ProcedureType.PEDO_GEN)
                vm.completeWithMissingPrice(price, saveAsDefault, label, onSuccess = onBack)
            },
            onClearPriceListFailure = { vm.clearPriceListWriteFailure() },
            onCancel = { retained, note -> vm.cancelProcedure(retained, note, onSuccess = onBack) },
            onOverrideCost = { vm.overrideCost(it) },
            onUpdateDetails = { vm.updateProcedureDetails(it) },
            onClearError = { vm.clearValidationError() },
            onSelectAppointment = { apptId -> vm.selectArrivedAppointment(apptId) },
            onDismissNextAppointment = { vm.dismissNextAppointmentPrompt() },
            onReactivate = { vm.reactivateProcedure(onSuccess = onBack) },
            onOpenPrescription = if (procedureType != ProcedureType.DRUG_PRESCRIPTION && uiState.canonicalContext?.visitId != null) {
                { onOpenPrescription(uiState.canonicalContext!!.visitId) }
            } else {
                null
            }
        )
        return
    }

    ProcedureWorkspaceShell(
        uiState = uiState,
        onBack = onBack,
        onSelectAppointment = { apptId -> vm.selectArrivedAppointment(apptId) },
        onDismissNextAppointment = { vm.dismissNextAppointmentPrompt() },
        onClearError = { vm.clearValidationError() },
        onSaveActive = { vm.saveActiveProcedure(onSuccess = onBack) },
        onComplete = { vm.completeProcedure(onSuccess = onBack) },
        onCancel = { retained, note -> vm.cancelProcedure(retained, note, onSuccess = onBack) },
        onReactivate = { vm.reactivateProcedure(onSuccess = onBack) },
        onOverrideCost = { vm.overrideCost(it) },
        onOpenPrescription = if (procedureType != ProcedureType.DRUG_PRESCRIPTION && uiState.canonicalContext?.visitId != null) {
            { onOpenPrescription(uiState.canonicalContext!!.visitId) }
        } else {
            null
        }
    ) {
        val readOnly = !uiState.canEdit
        when (val details = uiState.procedureDetails) {
            is ProcedureDetails.ProsthodonticDetails, is ProcedureDetails.RpdDetails, is ProcedureDetails.RestorativeIndirectDetails -> {
                if (procedureType in setOf(ProcedureType.FILLING, ProcedureType.CARIES, ProcedureType.EXISTING_RESTO, ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY, ProcedureType.ENDOCROWN)) {
                    RestorativeWorkspaceModule(
                        details = details,
                        procedureType = procedureType,
                        toothNumber = uiState.canonicalContext?.toothNumber ?: 0,
                        patientLabOrders = uiState.patientLabOrders,
                        selectedLabOrderId = uiState.selectedLabOrderId,
                        readOnly = readOnly,
                        labOrderCreationEnabled = LabOrderGate.creationEnabled(uiState.isLoading, LabOrderGate.confirmationPending(uiState.labOrderCreateConfirmation)),
                        onDetailsChange = { vm.updateProcedureDetails(it) },
                        onMaterialChange = { vm.updateRestorativeMaterial(it) },
                        onSelectLabOrder = { vm.selectLabOrder(it) },
                        onCreateLabOrder = { vm.createLabOrderFromWorkspace() },
                        onUpdateLabCost = { id, cost -> vm.updateLabOrderCost(id, cost) },
                        onResendRemake = { id, version -> vm.requestLabOrderRemake(id, version) }
                    )
                } else {
                    ProsthodonticWorkspaceModule(
                        details = details,
                        procedureType = procedureType,
                        patientLabOrders = uiState.patientLabOrders,
                        selectedLabOrderId = uiState.selectedLabOrderId,
                        readOnly = readOnly,
                        labOrderCreationEnabled = LabOrderGate.creationEnabled(uiState.isLoading, LabOrderGate.confirmationPending(uiState.labOrderCreateConfirmation)),
                        onDetailsChange = { vm.updateProcedureDetails(it) },
                        onSelectLabOrder = { vm.selectLabOrder(it) },
                        onCreateLabOrder = { vm.createLabOrderFromWorkspace() },
                        onUpdateLabCost = { id, cost -> vm.updateLabOrderCost(id, cost) },
                        onResendRemake = { id, version -> vm.requestLabOrderRemake(id, version) }
                    )
                }
            }
            is ProcedureDetails.PulpotomyDetails, is ProcedureDetails.PulpectomyDetails, is ProcedureDetails.VitalPulpDetails -> EndodonticWorkspaceModule(
                details = details,
                procedureType = procedureType,
                readOnly = readOnly,
                onDetailsChange = { vm.updateProcedureDetails(it) }
            )
            is ProcedureDetails.ImpactedSurgeryDetails,
            is ProcedureDetails.AbscessDrainageDetails,
            is ProcedureDetails.BoneGraftDetails,
            is ProcedureDetails.SinusLiftDetails,
            is ProcedureDetails.ImplantPlacementDetails,
            is ProcedureDetails.ImplantRestorationDetails,
            is ProcedureDetails.JawFractureFixDetails -> SurgicalWorkspaceModule(
                details = details,
                procedureType = procedureType,
                readOnly = readOnly,
                onDetailsChange = { vm.updateProcedureDetails(it) }
            )
            is ProcedureDetails.PeriodontalDetails,
            is ProcedureDetails.ScalingDetails,
            is ProcedureDetails.DeepScalingDetails,
            is ProcedureDetails.GingivectomyDetails,
            is ProcedureDetails.GumGraftDetails -> PeriodontalWorkspaceModule(
                details = details,
                procedureType = procedureType,
                readOnly = readOnly,
                onDetailsChange = { vm.updateProcedureDetails(it) }
            )
            is ProcedureDetails.ApplianceDetails -> AppliancePediatricWorkspaceModule(
                details = details,
                readOnly = readOnly,
                onDetailsChange = { vm.updateProcedureDetails(it) }
            )
            is ProcedureDetails.TmdDetails -> TmdWorkspaceModule(
                details = details,
                readOnly = readOnly,
                onDetailsChange = { vm.updateProcedureDetails(it) }
            )
            is ProcedureDetails.BiopsyDetails -> GenericDiagnosticWorkspaceModule(
                details = details,
                readOnly = readOnly,
                onDetailsChange = { vm.updateProcedureDetails(it) }
            )
            is ProcedureDetails.PrescriptionDetails -> Box(Modifier.fillMaxSize())
            is ProcedureDetails.ReferralDetails -> ReferralWorkspaceModule(
                details = details,
                readOnly = readOnly,
                onDetailsChange = { vm.updateProcedureDetails(it) }
            )
            else -> GenericDiagnosticWorkspaceModule(
                details = details,
                readOnly = readOnly,
                onDetailsChange = { vm.updateProcedureDetails(it) }
            )
        }
    }

    if (LabOrderGate.confirmationPending(uiState.labOrderCreateConfirmation)) {
        val orders: List<LabOrderEntity>? = uiState.labOrderCreateConfirmation
        if (!orders.isNullOrEmpty()) {
            ExistingLabOrderDialog(
                orders = orders,
                onOpenExisting = { order -> vm.dismissLabOrderCreateConfirmation(); onOpenLabOrder(order) },
                onCreateNew = vm::confirmCreateNewLabOrder,
                onDismiss = vm::dismissLabOrderCreateConfirmation
            )
        }
    }
}

fun resolveSeatErrorMessage(reason: SeatFailureReason, strings: AppointmentStrings): String {
    return when (reason) {
        is SeatFailureReason.SeatFailed -> strings.error_seat_failed
        is SeatFailureReason.MultipleOpenVisits -> strings.error_multiple_open_visits
        is SeatFailureReason.AmbiguousArrivedAppointments -> strings.error_ambiguous_arrived
        is SeatFailureReason.PermissionDenied -> strings.error_permission_denied_visit
        is SeatFailureReason.StaleOpenVisit -> {
            if (reason.dateMillis > 0L) {
                val formatted = com.aoclinic.system.AOFormatter.formatDate(reason.dateMillis)
                String.format(strings.error_stale_open_visit, formatted)
            } else {
                strings.error_older_visit_open
            }
        }
        is SeatFailureReason.Other -> strings.error_seat_failed
    }
}
