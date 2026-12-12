package com.aoclinic.ui.components.map

import androidx.compose.ui.graphics.Color
import com.aoclinic.domain.*
import com.aoclinic.ui.theme.*

object ClinicalMapVisualStateResolver {

    fun resolveAnatomyType(toothNumber: Int): ToothAnatomyType {
        return com.aoclinic.domain.anatomy.FdiAnatomyRegistry.getSpec(toothNumber).anatomyType
    }

    fun resolveOrientation(toothNumber: Int): ToothOrientation {
        return com.aoclinic.domain.anatomy.FdiAnatomyRegistry.getSpec(toothNumber).orientation
    }

    fun resolveVisualStatus(status: RecordStatus, procedureType: ProcedureType? = null): VisualClinicalStatus {
        if (procedureType == ProcedureType.MISSING) return VisualClinicalStatus.MISSING
        return when (status) {
            RecordStatus.PROPOSED -> VisualClinicalStatus.PLANNED
            RecordStatus.ACTIVE -> VisualClinicalStatus.ACTIVE
            RecordStatus.COMPLETED -> VisualClinicalStatus.COMPLETED
            RecordStatus.EXISTING -> VisualClinicalStatus.EXISTING
            RecordStatus.CANCELLED -> VisualClinicalStatus.CANCELLED
        }
    }

    fun resolveColors(visualStatus: VisualClinicalStatus, category: DentalChartCategory?, isDark: Boolean = true): Pair<Color, Color> {
        val catColor = category?.let {
            val cols = when (it) {
                DentalChartCategory.RESTORATIVE -> CategoryColors(Color(0xFF047857), Color(0xFF34D399))
                DentalChartCategory.ENDODONTIC -> CategoryColors(Color(0xFF0369A1), Color(0xFF38BDF8))
                DentalChartCategory.PROSTHODONTIC -> CategoryColors(Color(0xFFB45309), Color(0xFFFBBF24))
                DentalChartCategory.SURGICAL -> CategoryColors(Color(0xFFB91C1C), Color(0xFFF87171))
                DentalChartCategory.PERIODONTAL -> CategoryColors(Color(0xFFBE185D), Color(0xFFF472B6))
                DentalChartCategory.APPLIANCE -> CategoryColors(Color(0xFF6D28D9), Color(0xFFA78BFA))
                DentalChartCategory.GENERIC -> CategoryColors(Color(0xFF475569), Color(0xFF94A3B8))
            }
            if (isDark) cols.dark else cols.light
        } ?: Color(0xFF64748B)

        return when (visualStatus) {
            VisualClinicalStatus.EXISTING -> {
                val fill = if (isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9)
                Pair(fill, Color(0xFF64748B))
            }
            VisualClinicalStatus.PLANNED -> {
                Pair(catColor.copy(alpha = 0.12f), catColor.copy(alpha = 1.0f))
            }
            VisualClinicalStatus.ACTIVE -> {
                Pair(catColor.copy(alpha = 0.25f), catColor.copy(alpha = 1.0f))
            }
            VisualClinicalStatus.COMPLETED -> {
                Pair(catColor.copy(alpha = 0.18f), catColor.copy(alpha = 0.6f))
            }
            VisualClinicalStatus.FINDING -> {
                Pair(catColor.copy(alpha = 0.3f), catColor)
            }
            VisualClinicalStatus.MISSING -> {
                Pair(Color.Transparent, Color(0xFF64748B))
            }
            VisualClinicalStatus.CANCELLED -> {
                Pair(Color.Transparent, Color(0xFF64748B))
            }
            VisualClinicalStatus.SELECTED -> {
                Pair(catColor.copy(alpha = 0.25f), catColor)
            }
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
            val category = rep.procedureType.toChartCategory()
            val visualStatus = resolveVisualStatus(rep.status, rep.procedureType)
            val borderStyle = if (visualStatus == VisualClinicalStatus.PLANNED || visualStatus == VisualClinicalStatus.CANCELLED) BorderStyle.DASHED else BorderStyle.SOLID
            val badge = when (visualStatus) {
                VisualClinicalStatus.PLANNED -> "P"
                VisualClinicalStatus.CANCELLED -> "C"
                else -> null
            }
            val isMissing = visualStatus == VisualClinicalStatus.MISSING || rep.procedureType == ProcedureType.MISSING
            val isCancelled = visualStatus == VisualClinicalStatus.CANCELLED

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
                            procedureCategory = category,
                            primaryProcedureType = rep.procedureType,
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
                            status = VisualClinicalStatus.MISSING,
                            procedureCategory = category,
                            primaryProcedureType = rep.procedureType,
                            isMissing = true,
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
                            procedureCategory = category,
                            primaryProcedureType = rep.procedureType,
                            relatesToArch = rep.arch,
                            borderStyle = borderStyle,
                            recordId = rep.recordId
                        )
                    }
                }
            }

            // 4. Multi-site / Target Teeth Procedures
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

                        toothStateMap[num] = existing.copy(
                            status = visualStatus,
                            procedureCategory = category,
                            primaryProcedureType = rep.procedureType,
                            borderStyle = borderStyle,
                            badgeLabel = badge,
                            surfaces = if (rep.surfaces.isNotEmpty()) rep.surfaces else existing.surfaces,
                            isCrowned = existing.isCrowned || isCrownedProc,
                            isObturated = existing.isObturated || isObturatedProc,
                            isMissing = isMissing,
                            isCancelled = isCancelled,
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
