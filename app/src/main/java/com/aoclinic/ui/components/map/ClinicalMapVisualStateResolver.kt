package com.aoclinic.ui.components.map

import androidx.compose.ui.graphics.Color
import com.aoclinic.domain.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LightAppColors

object ClinicalMapVisualStateResolver {

    fun resolveAnatomyType(toothNumber: Int): ToothAnatomyType {
        return com.aoclinic.domain.anatomy.FdiAnatomyRegistry.getSpec(toothNumber).anatomyType
    }

    fun resolveOrientation(toothNumber: Int): ToothOrientation {
        return com.aoclinic.domain.anatomy.FdiAnatomyRegistry.getSpec(toothNumber).orientation
    }

    fun resolveVisualStatus(status: RecordStatus): VisualClinicalStatus {
        return when (status) {
            RecordStatus.PROPOSED -> VisualClinicalStatus.PLANNED
            RecordStatus.ACTIVE -> VisualClinicalStatus.ACTIVE
            RecordStatus.COMPLETED -> VisualClinicalStatus.COMPLETED
            RecordStatus.EXISTING -> VisualClinicalStatus.EXISTING
            RecordStatus.CANCELLED -> VisualClinicalStatus.EXISTING
        }
    }

    fun resolveColors(visualStatus: VisualClinicalStatus, procedureType: ProcedureType?): Pair<Color, Color> {
        val categoryColor = procedureType?.toChartCategory()?.getChartColors()?.first ?: ToothSelected
        return when (visualStatus) {
            VisualClinicalStatus.PLANNED -> Pair(categoryColor.copy(alpha = 0.15f), categoryColor.copy(alpha = 0.6f))
            VisualClinicalStatus.ACTIVE -> Pair(categoryColor.copy(alpha = 0.35f), categoryColor)
            VisualClinicalStatus.COMPLETED -> Pair(ToothFilling.copy(alpha = 0.3f), ToothFilling)
            VisualClinicalStatus.EXISTING -> Pair(LightAppColors.surfaceAlt.copy(alpha = 0.06f), LightAppColors.surfaceAlt.copy(alpha = 0.2f))
            VisualClinicalStatus.FINDING -> Pair(ToothMissing.copy(alpha = 0.3f), ToothMissing)
        }
    }

    fun resolve(
        representations: List<ClinicalProcedureRepresentation>,
        allToothNumbers: List<Int>
    ): Pair<Map<Int, ToothVisualState>, VisualOverlays> {
        val toothStateMap = mutableMapOf<Int, ToothVisualState>()
        val bridgeOverlays = mutableListOf<BridgeSpanOverlay>()
        val rpdOverlays = mutableListOf<RpdArchOverlay>()
        val dentureOverlays = mutableListOf<CompleteDentureOverlay>()

        // Initialize default anatomical state for all teeth
        for (num in allToothNumbers) {
            toothStateMap[num] = ToothVisualState(
                toothNumber = num,
                anatomyType = resolveAnatomyType(num),
                orientation = resolveOrientation(num)
            )
        }

        // Process representations chronologically
        val sortedReps = representations.sortedBy { it.creationTimestamp }

        for (rep in sortedReps) {
            val visualStatus = resolveVisualStatus(rep.status)
            val (fill, border) = resolveColors(visualStatus, rep.procedureType)
            val borderStyle = if (visualStatus == VisualClinicalStatus.PLANNED) BorderStyle.DASHED else BorderStyle.SOLID
            val badge = if (visualStatus == VisualClinicalStatus.PLANNED) "P" else null

            // 1. Bridge Representation
            if (rep.procedureType == ProcedureType.BRIDGE && rep.spanUnits.isNotEmpty()) {
                val rolesMap = rep.spanUnits.associate { it.toothNumber to it.role }
                bridgeOverlays.add(
                    BridgeSpanOverlay(
                        recordId = rep.recordId,
                        spanTeeth = rep.spanUnits.map { it.toothNumber },
                        unitRoles = rolesMap,
                        status = visualStatus,
                        material = rep.material,
                        shade = rep.shade
                    )
                )

                for (unit in rep.spanUnits) {
                    val existing = toothStateMap[unit.toothNumber]
                    if (existing != null) {
                        toothStateMap[unit.toothNumber] = existing.copy(
                            status = visualStatus,
                            primaryProcedureType = rep.procedureType,
                            fillColor = fill,
                            borderColor = border,
                            borderStyle = borderStyle,
                            badgeLabel = badge,
                            unitRole = unit.role,
                            isCrowned = true,
                            recordId = rep.recordId
                        )
                    }
                }
            }

            // 2. RPD Representation
            else if (rep.procedureType == ProcedureType.RPD) {
                if (rep.arch != null || rep.missingTeeth.isNotEmpty()) {
                    rpdOverlays.add(
                        RpdArchOverlay(
                            recordId = rep.recordId,
                            arch = rep.arch ?: if (resolveOrientation(rep.anchorTooth) == ToothOrientation.MAXILLARY_UPPER) "UPPER" else "LOWER",
                            missingTeeth = rep.missingTeeth,
                            restTeeth = rep.restTeeth,
                            clasps = rep.clasps,
                            frameworkMaterial = rep.frameworkMaterial,
                            kennedyClass = rep.kennedyClass
                        )
                    )
                }

                for (num in rep.missingTeeth) {
                    val existing = toothStateMap[num]
                    if (existing != null) {
                        toothStateMap[num] = existing.copy(
                            status = visualStatus,
                            primaryProcedureType = rep.procedureType,
                            isMissing = true,
                            fillColor = ToothMissing.copy(alpha = 0.15f),
                            borderColor = ToothMissing.copy(alpha = 0.5f),
                            recordId = rep.recordId
                        )
                    }
                }

                for (num in rep.clasps) {
                    val existing = toothStateMap[num]
                    if (existing != null) {
                        toothStateMap[num] = existing.copy(isClaspTooth = true)
                    }
                }

                for (num in rep.restTeeth) {
                    val existing = toothStateMap[num]
                    if (existing != null) {
                        toothStateMap[num] = existing.copy(isRestTooth = true)
                    }
                }
            }

            // 3. Complete Denture Representation
            else if (rep.procedureType == ProcedureType.COMPLETE_DENTURE && rep.arch != null) {
                dentureOverlays.add(
                    CompleteDentureOverlay(
                        recordId = rep.recordId,
                        arch = rep.arch,
                        status = visualStatus,
                        material = rep.material
                    )
                )

                val targetArchTeeth = allToothNumbers.filter {
                    val isUpper = resolveOrientation(it) == ToothOrientation.MAXILLARY_UPPER
                    if (rep.arch.equals("UPPER", true)) isUpper else !isUpper
                }

                for (num in targetArchTeeth) {
                    val existing = toothStateMap[num]
                    if (existing != null) {
                        toothStateMap[num] = existing.copy(
                            status = visualStatus,
                            primaryProcedureType = rep.procedureType,
                            relatesToArch = rep.arch,
                            fillColor = fill,
                            borderColor = border,
                            borderStyle = borderStyle,
                            recordId = rep.recordId
                        )
                    }
                }
            }

            // 4. Multi-site / Target Teeth Procedures (Filling, Extraction, Scaling, Endodontics, Surgical)
            else {
                val targetTeeth = when {
                    rep.context.targetTeeth.isNotEmpty() -> rep.context.targetTeeth
                    rep.linkedTeeth.isNotEmpty() -> rep.linkedTeeth
                    else -> listOf(rep.anchorTooth)
                }

                for (num in targetTeeth) {
                    val existing = toothStateMap[num]
                    if (existing != null) {
                        val isCrownedProc = rep.procedureType in listOf(ProcedureType.CROWN, ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY, ProcedureType.VENEER, ProcedureType.ENDOCROWN)
                        val isObturatedProc = rep.procedureType in listOf(ProcedureType.RCT, ProcedureType.ENDO_REtreatment, ProcedureType.APEXIFICATION) && rep.rootCanals.any { r -> r.canals.any { c -> c.obturated } }
                        val isMissingProc = rep.procedureType == ProcedureType.EXTRACTION

                        toothStateMap[num] = existing.copy(
                            status = visualStatus,
                            primaryProcedureType = rep.procedureType,
                            fillColor = fill,
                            borderColor = border,
                            borderStyle = borderStyle,
                            badgeLabel = badge,
                            surfaces = if (rep.surfaces.isNotEmpty()) rep.surfaces else existing.surfaces,
                            isCrowned = existing.isCrowned || isCrownedProc,
                            isObturated = existing.isObturated || isObturatedProc,
                            isMissing = existing.isMissing || isMissingProc,
                            siteLabel = rep.siteDescription ?: existing.siteLabel,
                            recordId = rep.recordId
                        )
                    }
                }
            }
        }

        val overlays = VisualOverlays(
            bridgeSpans = bridgeOverlays,
            rpdArchs = rpdOverlays,
            dentures = dentureOverlays
        )

        return Pair(toothStateMap, overlays)
    }
}

data class VisualOverlays(
    val bridgeSpans: List<BridgeSpanOverlay> = emptyList(),
    val rpdArchs: List<RpdArchOverlay> = emptyList(),
    val dentures: List<CompleteDentureOverlay> = emptyList()
)
