package com.aoclinic.domain

import kotlinx.serialization.Serializable

@Serializable
enum class SemanticContextType {
    TOOTH,
    SELECTED_TEETH,
    TOOTH_SPAN,
    SURFACE,
    QUADRANT,
    SEXTANT,
    AREA,
    ARCH,
    FULL_MOUTH,
    SITE_REGION,
    TMJ,
    PATIENT
}

@Serializable
data class ClinicalSemanticContext(
    val type: SemanticContextType,
    val anchorTooth: Int? = null,
    val targetTeeth: List<Int> = emptyList(),
    val surfaces: List<String> = emptyList(),
    val arch: String? = null, // "UPPER" / "LOWER"
    val regionDescription: String? = null,
    val quadrant: Int? = null,
    val sextant: Int? = null
)

@Serializable
data class UnitRepresentation(
    val toothNumber: Int,
    val role: UnitRole = UnitRole.ABUTMENT,
    val isPrepared: Boolean = false,
    val impressionTaken: Boolean = false
)

@Serializable
data class EndodonticCanalRepresentation(
    val name: String,
    val workingLengthMm: String = "",
    val refPoint: String = "",
    val maf: String = "",
    val masterCone: String = "",
    val coneSize: String = "",
    val obturated: Boolean = false
)

@Serializable
data class EndodonticRootRepresentation(
    val rootName: String,
    val canals: List<EndodonticCanalRepresentation> = emptyList()
)

@Serializable
data class PerioToothDataRepresentation(
    val toothNumber: Int,
    val mobility: Int = 0,
    val furcation: Int = 0,
    val siteDepths: Map<String, Int> = emptyMap(), // "MB", "B", "DB", "ML", "L", "DL"
    val bleedingSites: Map<String, Boolean> = emptyMap()
)

@Serializable
data class ClinicalProcedureRepresentation(
    val recordId: String,
    val visitId: String,
    val patientId: String = "",
    val clinicId: String = "",
    val procedureType: ProcedureType,
    val status: RecordStatus,
    val creationTimestamp: Long,
    val updatedAt: Long,
    val anchorTooth: Int,
    val context: ClinicalSemanticContext,
    val isFallbackRepresentation: Boolean = false,

    // Visual/Clinical Projection Parameters derived from detailsJson
    val spanUnits: List<UnitRepresentation> = emptyList(),
    val surfaces: List<String> = emptyList(),
    val material: String? = null,
    val shade: String? = null,
    val ponticDesign: String? = null,
    val labOrderId: String? = null,

    // RPD specific
    val missingTeeth: List<Int> = emptyList(),
    val teethPresent: List<Int> = emptyList(),
    val restTeeth: List<Int> = emptyList(),
    val clasps: List<Int> = emptyList(),
    val frameworkMaterial: String? = null,
    val kennedyClass: String? = null,

    // Arch specific
    val arch: String? = null,

    // Endodontic hierarchy
    val rootCanals: List<EndodonticRootRepresentation> = emptyList(),

    // Periodontal specific
    val examScope: String? = null,
    val perioTeethData: Map<String, PerioToothDataRepresentation> = emptyMap(),

    // Site / Region specific
    val siteDescription: String? = null,
    val linkedTeeth: List<Int> = emptyList()
)
