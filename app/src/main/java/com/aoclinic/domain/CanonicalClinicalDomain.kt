package com.aoclinic.domain

import kotlinx.serialization.Serializable

@Serializable
enum class CanonicalProcedureType {
    // Restorative
    FILLING, INLAY, ONLAY, OVERLAY, CROWN, ENDOCROWN, VENEER,
    // Endodontics
    RCT, ENDO_REtreatment, PULPOTOMY, PULPECTOMY, APEXIFICATION, VITAL_PULP_THERAPY, REVASCULARIZATION,
    // Surgery / Periodontics / Implant
    EXTRACTION, IMPACTED_SURGERY, ABSESS_DRAINAGE, GINGIVECTOMY, SCALING, DEEP_SCALING, BONE_GRAFT, GUM_GRAFT, IMPLANT_PLACEMENT, IMPLANT_RESTORATION, SINUS_LIFT,
    // Prosthodontics / Other / Unspecified Legacy Fallbacks
    BRIDGE, RPD, COMPLETE_DENTURE, BLEACHING, RECEMENTATION, SPLINTING, NIGHT_GUARD, TMJ_THERAPY, JAW_FRACTURE_FIX, BITE_RAISING, OCCLUSAL_SPLINT, SPACE_MAINTAINER, PEDO_GEN,
    FOLLOW_UP,
    UNSPECIFIED_PROSTHO, UNSPECIFIED_APPLIANCE, UNSPECIFIED_GENERAL
}

@Serializable
enum class CanonicalClinicalLifecycle {
    ACTIVE,
    DONE
}

@Serializable
enum class FindingType {
    CARIES, ORAL_LESION, PERIODONTAL_POCKET, PERIAPICAL_LESION, TOOTH_WEAR, OTHER
}

@Serializable
enum class ToothStateStatus {
    MISSING, EXISTING_RESTO, EXISTING_PROSTHO, INTACT, FRACTURED
}

@Serializable
enum class AdministrativeArtifactType {
    DRUG_PRESCRIPTION, HOSPITAL_REFERRAL, MEDICAL_CERTIFICATE
}

@Serializable
sealed interface ProcedureSite {
    @Serializable
    data class Tooth(val toothNumber: Int) : ProcedureSite
    
    @Serializable
    data class Arch(val isMaxillary: Boolean) : ProcedureSite
    
    @Serializable
    data class MultiTooth(val toothNumbers: List<Int>) : ProcedureSite
    
    @Serializable
    data class Localized(val description: String) : ProcedureSite
}

@Serializable
enum class SessionPurpose {
    ASSESSMENT,
    PREPARATION,
    WORKING_LENGTH,
    CLEANING_AND_SHAPING,
    MEDICATION,
    OBTURATION,
    IMPRESSION,
    TRY_IN,
    DELIVERY,
    FOLLOW_UP,
    ADJUSTMENT
}

@Serializable
sealed interface SpecializedSessionPayload {
    @Serializable
    data object DefaultSessionData : SpecializedSessionPayload
}

@Serializable
data class TreatmentSessionDomain(
    val id: String,
    val procedureId: String,
    val sequence: Int,
    val purpose: SessionPurpose,
    val timestamp: Long,
    val notes: String,
    val payload: SpecializedSessionPayload = SpecializedSessionPayload.DefaultSessionData
)

@Serializable
data class CanonicalClinicalProcedure(
    val id: String,
    val patientId: String,
    val procedureType: CanonicalProcedureType,
    val specialty: SpecialtyType,
    val sites: List<ProcedureSite>,
    val lifecycle: CanonicalClinicalLifecycle,
    val sessions: List<TreatmentSessionDomain> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long
) {
    init {
        require(patientId.isNotBlank()) { "Patient ID must not be blank" }
        require(sites.isNotEmpty()) { "Procedure must have at least one site" }
    }
}

@Serializable
data class CrownUnit(
    val tooth: Int,
    val preparationState: String = ""
)

@Serializable
data class CrownPayload(
    val material: String = "ZIRCONIA",
    val units: List<CrownUnit> = emptyList()
)

fun isValidTransition(current: String, target: String): Boolean {
    if (current == target) return true
    return when (current) {
        "ACTIVE" -> target == "ON_HOLD" || target == "STOPPED" || target == "COMPLETED"
        "ON_HOLD" -> target == "ACTIVE" || target == "STOPPED" || target == "COMPLETED"
        "STOPPED" -> target == "ACTIVE"
        "COMPLETED" -> false
        else -> false
    }
}
