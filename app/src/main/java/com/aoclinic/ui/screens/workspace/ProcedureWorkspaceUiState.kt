package com.aoclinic.ui.screens.workspace

import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.domain.workspace.CanonicalProcedureWorkspaceContext

sealed interface VisitRecordsState {
    data object Loading : VisitRecordsState
    data class Loaded(val records: List<ToothRecordEntity>) : VisitRecordsState
    data class Failed(val message: String) : VisitRecordsState
}

data class ProcedureEncounterConflictState(
    val patientId: String,
    val candidateAppointments: List<AppointmentEntity>
)

data class ProcedureWorkspaceConflictState(
    val message: String,
    val candidates: List<TreatmentCaseEntity>
)

data class ProcedureWorkspaceUiState(
    val patient: PatientEntity? = null,
    val visit: VisitEntity? = null,
    val currentRecord: ToothRecordEntity? = null,
    val canonicalContext: CanonicalProcedureWorkspaceContext? = null,
    val procedureDetails: ProcedureDetails = ProcedureDetails.GeneralProcedureDetails(""),
    val availableVariants: List<PriceListEntity> = emptyList(),
    val selectedVariant: PriceListEntity? = null,
    val manualCostOverride: Double? = null,
    val resolvedCost: Double = 0.0,
    val validationError: String? = null,
    val isLoading: Boolean = true,
    val showNextAppointmentPrompt: Boolean = false,
    
    // Capability Authorization States
    val canView: Boolean = false,
    val canCreate: Boolean = false,
    val canEdit: Boolean = false,
    val canDelete: Boolean = false,
    val canCancelCompleted: Boolean = false,
    val isSavedRecord: Boolean = false,
    
    // Conflict States
    val encounterConflict: ProcedureEncounterConflictState? = null,
    val caseConflict: ProcedureWorkspaceConflictState? = null,
    
    // Lab & Media Context
    val patientLabOrders: List<LabOrderEntity> = emptyList(),
    val selectedLabOrderId: String? = null,
    val labOrderCreateConfirmation: List<LabOrderEntity>? = null,
    val noteTemplates: List<NoteTemplateEntity> = emptyList(),
    
    // Sync Status (Infrastructure metadata)
    val syncStatus: String = "SYNCED",

    // Historical lookup metadata
    val historicalVisitDate: Long? = null,
    val isFromHistoricalLookup: Boolean = false,

    // Clinical Findings & Diagnosis
    val findings: List<CanonicalClinicalFindingEntity> = emptyList(),
    val toothStates: List<CanonicalToothStateEntity> = emptyList(),
    val diagnosisNames: List<String> = emptyList(),
    val diagnosisLoadError: Boolean = false,
    val visitRecordsState: VisitRecordsState = VisitRecordsState.Loading
)
