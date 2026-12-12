package com.aoclinic.ui.components.map

import androidx.compose.ui.graphics.Color
import com.aoclinic.domain.*

enum class ToothAnatomyType {
    MOLAR,
    PREMOLAR,
    CANINE,
    INCISOR
}

enum class ToothOrientation {
    MAXILLARY_UPPER, // Roots pointing UP, Crown pointing DOWN
    MANDIBULAR_LOWER  // Roots pointing DOWN, Crown pointing UP
}

enum class VisualClinicalStatus {
    EXISTING,
    PLANNED,
    ACTIVE,
    COMPLETED,
    FINDING,
    MISSING,
    CANCELLED,
    SELECTED
}

enum class BorderStyle {
    SOLID,
    DASHED
}

data class ToothVisualState(
    val toothNumber: Int,
    val anatomyType: ToothAnatomyType,
    val orientation: ToothOrientation,
    val status: VisualClinicalStatus = VisualClinicalStatus.EXISTING,
    val procedureCategory: DentalChartCategory? = null,
    val primaryProcedureType: ProcedureType? = null,
    val fillColor: Color = Color.Transparent,
    val borderColor: Color = Color(0xFF64748B),
    val borderStyle: BorderStyle = BorderStyle.SOLID,
    val badgeLabel: String? = null,
    val surfaces: List<String> = emptyList(), // "M", "O", "D", "B", "L"
    val unitRole: UnitRole? = null, // ABUTMENT, PONTIC, CANTILEVER
    val isMissing: Boolean = false,
    val isCancelled: Boolean = false,
    val isFractured: Boolean = false,
    val isCrowned: Boolean = false,
    val isObturated: Boolean = false,
    val isClaspTooth: Boolean = false,
    val isRestTooth: Boolean = false,
    val relatesToArch: String? = null, // "UPPER" / "LOWER"
    val siteLabel: String? = null,
    val recordId: String? = null
)

data class BridgeSpanOverlay(
    val recordId: String,
    val spanTeeth: List<Int>,
    val unitRoles: Map<Int, UnitRole>,
    val status: VisualClinicalStatus,
    val material: String? = null,
    val shade: String? = null
)

data class RpdArchOverlay(
    val recordId: String,
    val arch: String, // "UPPER" / "LOWER"
    val missingTeeth: List<Int>,
    val restTeeth: List<Int>,
    val clasps: List<Int>,
    val frameworkMaterial: String? = null,
    val kennedyClass: String? = null
)

data class CompleteDentureOverlay(
    val recordId: String,
    val arch: String, // "UPPER" / "LOWER"
    val status: VisualClinicalStatus,
    val material: String? = null
)
