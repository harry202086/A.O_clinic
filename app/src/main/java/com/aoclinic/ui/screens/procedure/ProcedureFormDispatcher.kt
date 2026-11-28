package com.aoclinic.ui.screens.procedure

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.ProcedureVm
import com.aoclinic.ui.screens.procedure.forms.*

@Composable
fun ProcedureFormDispatcher(
    type: ProcedureType,
    vm: ProcedureVm,
    visitId: String,
    currentTooth: Int,
    selectedUnits: List<Int>,
    patient: PatientEntity?,
    templates: List<NoteTemplateEntity>,
    initialDetails: ProcedureDetails?,
    initialCost: Double,
    currentDetails: ProcedureDetails,
    resolvedCost: Double,
    haptic: HapticFeedback,
    onBack: () -> Unit,
    onSaveSuccess: () -> Unit,
    onSetPendingBulkAction: (() -> Unit) -> Unit,
    onShowBulkConfirm: () -> Unit,
    onShowNextAppointmentPrompt: () -> Unit,
    onSetFullscreenImage: (String?) -> Unit,
    onSetHasUnsavedChanges: (Boolean) -> Unit
) {
    val upper = currentTooth in 11..28 || currentTooth in 51..65

    when (type) {
        ProcedureType.FILLING -> {
            FillingForm(
                vm, visitId, templates, initialDetails as? ProcedureDetails.FillingDetails, initialCost, currentTooth, selectedUnits, 
                onImageClick = { onSetFullscreenImage(it) }, 
                onStateChange = { onSetHasUnsavedChanges(true) },
                onBack = onBack
            ) { details, _, status ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSetHasUnsavedChanges(false)
                val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
                val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)
                
                vm.requestSave(
                    status = status,
                    details = detailsWithSessions,
                    cost = finalCost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                    procedureType = type,
                    onSuccess = {
                        onSaveSuccess()
                        onShowNextAppointmentPrompt()
                    }
                )
            }
        }
        ProcedureType.RCT, 
        ProcedureType.ENDO_REtreatment, 
        ProcedureType.APEXIFICATION,
        ProcedureType.VITAL_PULP_THERAPY,
        ProcedureType.REVASCULARIZATION,
        ProcedureType.PULPOTOMY,
        ProcedureType.PULPECTOMY -> {
            val isPrimary = currentTooth > 50
            if (isPrimary) {
                val title = when(type) {
                    ProcedureType.PULPOTOMY -> "Pulpotomy"
                    ProcedureType.PULPECTOMY -> "Pulpectomy"
                    ProcedureType.VITAL_PULP_THERAPY -> "VPT"
                    else -> "Endo"
                }
                PedoEndoForm(
                    title = title,
                    vm = vm, visitId = visitId, templates = templates, 
                    initial = initialDetails, initialCost = initialCost,
                    selectedUnits = selectedUnits, 
                    materials = if (type == ProcedureType.VITAL_PULP_THERAPY) listOf("MTA", "Biodentine", "TheraCal", "GIC") else listOf("Metapex", "Vitapex", "Formocresol", "MTA"),
                    onImageClick = { onSetFullscreenImage(it) }, 
                    onStateChange = { onSetHasUnsavedChanges(true) }
                ) { details, _, status ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSetHasUnsavedChanges(false)
                    val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
                    val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)
                    
                    vm.requestSave(
                        status = status,
                        details = detailsWithSessions,
                        cost = finalCost,
                        toothNumber = currentTooth,
                        selectedUnits = selectedUnits,
                        snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                        procedureType = type,
                        onSuccess = {
                            onSaveSuccess()
                            onShowNextAppointmentPrompt()
                        }
                    )
                }
            } else {
                EndoForm(
                    vm = vm,
                    visitId = visitId,
                    templates = templates,
                    initial = initialDetails,
                    initialCost = initialCost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    upper = upper,
                    type = type,
                    onImageClick = { onSetFullscreenImage(it) },
                    onStateChange = { onSetHasUnsavedChanges(true) },
                    onBack = onBack
                ) { details, _, status ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSetHasUnsavedChanges(false)
                    val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
                    val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)
                    
                    vm.requestSave(
                        status = status,
                        details = detailsWithSessions,
                        cost = finalCost,
                        toothNumber = currentTooth,
                        selectedUnits = selectedUnits,
                        snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                        procedureType = type,
                        onSuccess = {
                            onSaveSuccess()
                            onShowNextAppointmentPrompt()
                        }
                    )
                }
            }
        }
        ProcedureType.EXTRACTION, ProcedureType.IMPACTED_SURGERY, ProcedureType.ABSESS_DRAINAGE, ProcedureType.GINGIVECTOMY -> {
            ExtractionForm(
                vm, visitId, templates, initialDetails as? ProcedureDetails.ExtractionDetails, initialCost, type, selectedUnits, currentTooth, patient, 
                onImageClick = { onSetFullscreenImage(it) }, 
                onStateChange = { onSetHasUnsavedChanges(true) }
            ) { details, _, status ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSetHasUnsavedChanges(false)
                val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
                val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)
                
                vm.requestSave(
                    status = status,
                    details = detailsWithSessions,
                    cost = finalCost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                    procedureType = type,
                    onSuccess = {
                        onSaveSuccess()
                        onShowNextAppointmentPrompt()
                    }
                )
            }
        }

        ProcedureType.RPD -> {
            RpdForm(
                vm = vm,
                visitId = visitId,
                templates = templates,
                initial = initialDetails as? ProcedureDetails.RpdDetails,
                initialCost = initialCost,
                selectedUnits = selectedUnits,
                patient = patient,
                onImageClick = { onSetFullscreenImage(it) },
                onStateChange = { onSetHasUnsavedChanges(true) }
            ) { details, cost, status ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSetHasUnsavedChanges(false)
                val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)
                
                vm.requestSave(
                    status = status,
                    details = detailsWithSessions,
                    cost = cost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                    procedureType = type,
                    onSuccess = {
                        onSaveSuccess()
                        onShowNextAppointmentPrompt()
                    }
                )
            }
        }

        ProcedureType.CROWN, ProcedureType.BRIDGE, ProcedureType.COMPLETE_DENTURE,
        ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY, ProcedureType.ENDOCROWN, ProcedureType.VENEER, ProcedureType.BITE_RAISING -> {
            ProsthForm(
                vm, visitId, templates, initialDetails as? ProcedureDetails.ProsthodonticDetails, initialCost, type, selectedUnits, currentTooth, patient, 
                onImageClick = { onSetFullscreenImage(it) }, 
                onStateChange = { onSetHasUnsavedChanges(true) }
            ) { details, _, status ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSetHasUnsavedChanges(false)
                val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
                val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)
                if (selectedUnits.size > 1) {
                    onSetPendingBulkAction {
                        vm.requestSave(
                            status = status,
                            details = detailsWithSessions,
                            cost = finalCost,
                            toothNumber = currentTooth,
                            selectedUnits = selectedUnits,
                            snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                            procedureType = type,
                            onSuccess = {
                                onSaveSuccess()
                                onShowNextAppointmentPrompt()
                            }
                        )
                    }
                    onShowBulkConfirm()
                } else {
                    vm.requestSave(
                        status = status,
                        details = detailsWithSessions,
                        cost = finalCost,
                        toothNumber = currentTooth,
                        selectedUnits = selectedUnits,
                        snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                        procedureType = type,
                        onSuccess = {
                            onSaveSuccess()
                            onShowNextAppointmentPrompt()
                        }
                    )
                }
            }
        }
        ProcedureType.BIOPSY, ProcedureType.ORAL_LESION_DX -> {
            BiopsyForm(
                vm, visitId, templates, initialDetails as? ProcedureDetails.BiopsyDetails, initialCost, currentTooth, selectedUnits, patient, 
                onImageClick = { onSetFullscreenImage(it) }, 
                onStateChange = { onSetHasUnsavedChanges(true) }
            ) { details, _, status ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSetHasUnsavedChanges(false)
                val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
                val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)

                vm.requestSave(
                    status = status,
                    details = detailsWithSessions,
                    cost = finalCost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                    procedureType = type,
                    onSuccess = {
                        onSaveSuccess()
                        onShowNextAppointmentPrompt()
                    }
                )
            }
        }
        ProcedureType.DRUG_PRESCRIPTION -> {
            PrescriptionForm(
                vm, visitId, initialDetails as? ProcedureDetails.PrescriptionDetails, initialCost, patient, 
                onStateChange = { onSetHasUnsavedChanges(true) }
            ) { details, _, status ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSetHasUnsavedChanges(false)
                val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
                val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)

                vm.requestSave(
                    status = status,
                    details = detailsWithSessions,
                    cost = finalCost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                    procedureType = type,
                    onSuccess = {
                        onSaveSuccess()
                        onShowNextAppointmentPrompt()
                    }
                )
            }
        }
        ProcedureType.HOSPITAL_REFERRAL -> {
            ReferralForm(
                vm, visitId, initialDetails as? ProcedureDetails.ReferralDetails, initialCost, 
                onStateChange = { onSetHasUnsavedChanges(true) }
            ) { details, _, status ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSetHasUnsavedChanges(false)
                val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
                val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)

                vm.requestSave(
                    status = status,
                    details = detailsWithSessions,
                    cost = finalCost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                    procedureType = type,
                    onSuccess = {
                        onSaveSuccess()
                        onShowNextAppointmentPrompt()
                    }
                )
            }
        }
        ProcedureType.TMJ_THERAPY, ProcedureType.OCCLUSAL_SPLINT -> {
            TmdForm(
                vm, visitId, initialDetails as? ProcedureDetails.TmdDetails, initialCost, patient,
                onStateChange = { onSetHasUnsavedChanges(true) }
            ) { details, _, status ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSetHasUnsavedChanges(false)
                val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
                val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)

                vm.requestSave(
                    status = status,
                    details = detailsWithSessions,
                    cost = finalCost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                    procedureType = type,
                    onSuccess = {
                        onSaveSuccess()
                        onShowNextAppointmentPrompt()
                    }
                )
            }
        }
        ProcedureType.SPACE_MAINTAINER -> {
            ApplianceForm(
                vm, visitId, initialDetails as? ProcedureDetails.ApplianceDetails, initialCost, currentTooth, patient,
                onStateChange = { onSetHasUnsavedChanges(true) }
            ) { details, _, status ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSetHasUnsavedChanges(false)
                val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
                val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)

                vm.requestSave(
                    status = status,
                    details = detailsWithSessions,
                    cost = finalCost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                    procedureType = type,
                    onSuccess = {
                        onSaveSuccess()
                        onShowNextAppointmentPrompt()
                    }
                )
            }
        }
        ProcedureType.SCALING, ProcedureType.DEEP_SCALING -> {
            ScalingForm(
                vm, visitId, templates, initialDetails as? ProcedureDetails.ScalingDetails, initialCost, type, selectedUnits, currentTooth, patient, 
                onImageClick = { onSetFullscreenImage(it) },
                onStateChange = { onSetHasUnsavedChanges(true) }
            ) { details, _, status ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSetHasUnsavedChanges(false)
                val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
                val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)
                
                vm.requestSave(
                    status = status,
                    details = detailsWithSessions,
                    cost = finalCost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                    procedureType = type,
                    onSuccess = {
                        onSaveSuccess()
                        onShowNextAppointmentPrompt()
                    }
                )
            }
        }
        ProcedureType.PERIODONTAL_CHART, ProcedureType.GUM_GRAFT -> PeriodontalForm(
            vm, visitId, initialDetails as? ProcedureDetails.PeriodontalDetails, initialCost, currentTooth, selectedUnits, templates, patient, 
            onImageClick = { onSetFullscreenImage(it) }, 
            onStateChange = { onSetHasUnsavedChanges(true) }
        ) { details, _, status ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSetHasUnsavedChanges(false)
            val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
            val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)
            if (selectedUnits.size > 1) {
                onSetPendingBulkAction {
                    vm.requestSave(
                        status = status,
                        details = detailsWithSessions,
                        cost = finalCost,
                        toothNumber = currentTooth,
                        selectedUnits = selectedUnits,
                        snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                        procedureType = type,
                        onSuccess = {
                            onSaveSuccess()
                            onShowNextAppointmentPrompt()
                        }
                    )
                }
                onShowBulkConfirm()
            } else {
                vm.requestSave(
                    status = status,
                    details = detailsWithSessions,
                    cost = finalCost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                    procedureType = type,
                    onSuccess = {
                        onSaveSuccess()
                        onShowNextAppointmentPrompt()
                    }
                )
            }
        }
        ProcedureType.JAW_FRACTURE_FIX, ProcedureType.BONE_GRAFT -> ExtractionForm(
            vm, visitId, templates, initialDetails as? ProcedureDetails.ExtractionDetails, initialCost, type, selectedUnits, currentTooth, patient, 
            onImageClick = { onSetFullscreenImage(it) }, 
            onStateChange = { onSetHasUnsavedChanges(true) }
        ) { details, _, status ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSetHasUnsavedChanges(false)
            val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
            val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)
            if (selectedUnits.size > 1) {
                onSetPendingBulkAction {
                    vm.requestSave(
                        status = status,
                        details = detailsWithSessions,
                        cost = finalCost,
                        toothNumber = currentTooth,
                        selectedUnits = selectedUnits,
                        snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                        procedureType = type,
                        onSuccess = {
                            onSaveSuccess()
                            onShowNextAppointmentPrompt()
                        }
                    )
                }
                onShowBulkConfirm()
            } else {
                vm.requestSave(
                    status = status,
                    details = detailsWithSessions,
                    cost = finalCost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                    procedureType = type,
                    onSuccess = {
                        onSaveSuccess()
                        onShowNextAppointmentPrompt()
                    }
                )
            }
        }

        ProcedureType.PEDO_GEN -> PedoEndoForm(
            title = "Pediatric Procedure",
            vm = vm, visitId = visitId, templates = templates, 
            initial = initialDetails, initialCost = initialCost,
            selectedUnits = selectedUnits,
            materials = listOf("GIC", "Compomer", "Fluoride", "SDF"),
            onImageClick = { onSetFullscreenImage(it) }, 
            onStateChange = { onSetHasUnsavedChanges(true) }
        ) { details, _, status ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSetHasUnsavedChanges(false)
            val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
            val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)
            if (selectedUnits.size > 1) {
                onSetPendingBulkAction {
                    vm.requestSave(
                        status = status,
                        details = detailsWithSessions,
                        cost = finalCost,
                        toothNumber = currentTooth,
                        selectedUnits = selectedUnits,
                        snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                        procedureType = type,
                        onSuccess = {
                            onSaveSuccess()
                            onShowNextAppointmentPrompt()
                        }
                    )
                }
                onShowBulkConfirm()
            } else {
                vm.requestSave(
                    status = status,
                    details = detailsWithSessions,
                    cost = finalCost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                    procedureType = type,
                    onSuccess = {
                        onSaveSuccess()
                        onShowNextAppointmentPrompt()
                    }
                )
            }
        }
        else -> GeneralForm(
            vm, visitId, initialDetails as? ProcedureDetails.GeneralProcedureDetails, initialCost, type, selectedUnits, currentTooth, templates, patient, 
            onImageClick = { onSetFullscreenImage(it) }, 
            onStateChange = { onSetHasUnsavedChanges(true) }
        ) { details, _, status ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSetHasUnsavedChanges(false)
            val finalCost = if (vm.manualCostOverride.value != null) vm.manualCostOverride.value!! else resolvedCost
            val detailsWithSessions = details.copyWithSessions(currentDetails.sessions)
            if (selectedUnits.size > 1) {
                onSetPendingBulkAction {
                    vm.requestSave(
                        status = status,
                        details = detailsWithSessions,
                        cost = finalCost,
                        toothNumber = currentTooth,
                        selectedUnits = selectedUnits,
                        snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                        procedureType = type,
                        onSuccess = {
                            onSaveSuccess()
                            onShowNextAppointmentPrompt()
                        }
                    )
                }
                onShowBulkConfirm()
            } else {
                vm.requestSave(
                    status = status,
                    details = detailsWithSessions,
                    cost = finalCost,
                    toothNumber = currentTooth,
                    selectedUnits = selectedUnits,
                    snapshotVariant = vm.selectedVariant.value?.variant ?: "DEFAULT",
                    procedureType = type,
                    onSuccess = {
                        onSaveSuccess()
                        onShowNextAppointmentPrompt()
                    }
                )
            }
        }
    }
}