package com.aoclinic.domain.workspace

import com.aoclinic.domain.ClinicalSemanticContext
import com.aoclinic.domain.ProcedureType
import com.aoclinic.system.ClinicSession

data class CanonicalProcedureWorkspaceContext(
    val clinicId: String,
    val patientId: String,
    val visitId: String,
    val procedureType: ProcedureType,
    val toothNumber: Int,
    val existingRecordId: String? = null,
    val appointmentId: String? = null,
    val objectiveId: String? = null,
    val treatmentCaseId: String? = null,
    val groupId: String? = null,
    val units: List<Int> = emptyList(),
    val semanticContext: ClinicalSemanticContext? = null,
    val isSessionValid: Boolean = true,
    val plannedTreatmentId: String? = null
) {
    init {
        require(clinicId.isNotBlank()) { "SECURITY_VIOLATION: clinicId cannot be blank or untrusted" }
        require(patientId.isNotBlank()) { "AUTHORITATIVE_CONTEXT_ERROR: patientId is required" }
        require(visitId.isNotBlank() && visitId != "current") { "AUTHORITATIVE_CONTEXT_ERROR: real canonical visitId is required and 'current' is prohibited" }
        require(toothNumber >= 0) { "AUTHORITATIVE_CONTEXT_ERROR: valid toothNumber is required" }
    }

    companion object {
        fun resolve(
            session: ClinicSession?,
            patientId: String,
            visitId: String,
            procedureType: ProcedureType,
            toothNumber: Int,
            existingRecordId: String? = null,
            appointmentId: String? = null,
            objectiveId: String? = null,
            treatmentCaseId: String? = null,
            groupId: String? = null,
            units: List<Int> = emptyList(),
            semanticContext: ClinicalSemanticContext? = null,
            plannedTreatmentId: String? = null
        ): CanonicalProcedureWorkspaceContext {
            val resolvedClinicId = session?.activeClinicId ?: throw IllegalStateException("SECURITY_VIOLATION: Active ClinicSession required for workspace context resolution")
            if (resolvedClinicId.isBlank()) {
                throw IllegalStateException("SECURITY_VIOLATION: Active ClinicSession activeClinicId is blank")
            }
            if (visitId.isBlank() || visitId == "current") {
                throw IllegalArgumentException("AUTHORITATIVE_CONTEXT_ERROR: real canonical visitId is required")
            }
            return CanonicalProcedureWorkspaceContext(
                clinicId = resolvedClinicId,
                patientId = patientId,
                visitId = visitId,
                procedureType = procedureType,
                toothNumber = toothNumber,
                existingRecordId = existingRecordId,
                appointmentId = appointmentId,
                objectiveId = objectiveId,
                treatmentCaseId = treatmentCaseId,
                groupId = groupId,
                units = units,
                semanticContext = semanticContext,
                isSessionValid = session.isAuthorized,
                plannedTreatmentId = plannedTreatmentId
            )
        }
    }
}
