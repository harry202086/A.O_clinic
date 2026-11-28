package com.aoclinic.domain

import kotlinx.serialization.Serializable

@Serializable
enum class TreatmentPhase {
    DIAGNOSTIC,
    SURGICAL_HEALING,
    ENDODONTIC_IN_PROGRESS,
    PROSTHETIC_AWAITING_LAB,
    RESTORATION_TEMPORARY,
    IMPLANT_OSSEOINTEGRATION,
    COMPLETED,
    INTERRUPTED,
    ABANDONED
}

@Serializable
enum class ClinicalMilestone {
    CONSULTATION_DONE,
    ACCESS_OPENED,
    CANAL_SHAPED,
    OBTURATED,
    TOOTH_EXTRACTED,
    PREP_DONE,
    IMPRESSION_TAKEN,
    LAB_ORDER_SENT,
    LAB_ORDER_RECEIVED,
    FINAL_CEMENTATION,
    STITCHES_REMOVED
}

@Serializable
data class ProceduralContext(
    val toothNumber: Int,
    val phase: TreatmentPhase,
    val lastMilestone: ClinicalMilestone?,
    val pendingAction: String?,
    val isFinanciallyConsistent: Boolean,
    val activeObjectiveId: String?
)

@Serializable
data class ObjectiveContext(
    val objectiveId: String,
    val currentPhase: TreatmentPhase,
    val completedMilestones: List<ClinicalMilestone>,
    val nextExpectedMilestone: ClinicalMilestone?,
    val isInterrupted: Boolean,
    val relatedTeeth: List<Int>
)

@Serializable
data class PatientClinicalContext(
    val patientId: String,
    val activePhases: List<TreatmentPhase>,
    val activeObjectives: List<ObjectiveContext>,
    val toothContexts: Map<Int, ProceduralContext>,
    val pendingMedicalActions: List<String>,
    val lastAuditAt: Long = System.currentTimeMillis()
)

@Serializable
data class ClinicalAnomaly(
    val type: String,
    val entityId: String,
    val message: String,
    val severity: String = "WARNING"
)

