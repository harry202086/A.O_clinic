package com.aoclinic.domain

object ProcedureContextPolicy {

    fun getValidContextTypes(procedureType: ProcedureType): List<SemanticContextType> {
        return when (procedureType) {
            ProcedureType.CROWN, ProcedureType.IMPLANT_PLACEMENT, ProcedureType.IMPLANT_RESTORATION,
            ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY, ProcedureType.ENDOCROWN,
            ProcedureType.CARIES, ProcedureType.EXISTING_RESTO, ProcedureType.PULPOTOMY,
            ProcedureType.PULPECTOMY, ProcedureType.VITAL_PULP_THERAPY, ProcedureType.APEXIFICATION,
            ProcedureType.REVASCULARIZATION, ProcedureType.RCT, ProcedureType.ENDO_REtreatment ->
                listOf(SemanticContextType.TOOTH, SemanticContextType.SURFACE)

            ProcedureType.FILLING, ProcedureType.SEALANT ->
                listOf(SemanticContextType.TOOTH, SemanticContextType.SURFACE)

            ProcedureType.BRIDGE, ProcedureType.SPLINTING, ProcedureType.RECEMENTATION ->
                listOf(SemanticContextType.TOOTH_SPAN)

            ProcedureType.VENEER, ProcedureType.EXTRACTION ->
                listOf(SemanticContextType.SELECTED_TEETH)

            ProcedureType.COMPLETE_DENTURE, ProcedureType.NIGHT_GUARD, ProcedureType.OCCLUSAL_SPLINT ->
                listOf(SemanticContextType.ARCH)

            ProcedureType.RPD ->
                listOf(SemanticContextType.ARCH, SemanticContextType.SELECTED_TEETH)

            ProcedureType.SCALING, ProcedureType.DEEP_SCALING, ProcedureType.PERIODONTAL_CHART ->
                listOf(SemanticContextType.FULL_MOUTH, SemanticContextType.ARCH, SemanticContextType.QUADRANT, SemanticContextType.AREA)

            ProcedureType.GUM_GRAFT, ProcedureType.BONE_GRAFT, ProcedureType.GINGIVECTOMY ->
                listOf(SemanticContextType.AREA, SemanticContextType.SITE_REGION)

            ProcedureType.ABSESS_DRAINAGE, ProcedureType.SINUS_LIFT, ProcedureType.JAW_FRACTURE_FIX ->
                listOf(SemanticContextType.SITE_REGION)

            else -> listOf(SemanticContextType.TOOTH)
        }
    }

    fun createContext(
        procedureType: ProcedureType,
        selectedTeeth: List<Int>,
        explicitArch: String? = null
    ): ClinicalSemanticContext {
        val sortedTeeth = selectedTeeth.distinct().sorted()
        val anchor = sortedTeeth.firstOrNull()

        return when {
            procedureType == ProcedureType.BRIDGE || procedureType == ProcedureType.SPLINTING -> {
                require(sortedTeeth.size >= 2) { "Bridge / Splinting requires at least 2 selected teeth" }
                ClinicalSemanticContext(
                    type = SemanticContextType.TOOTH_SPAN,
                    anchorTooth = anchor,
                    targetTeeth = sortedTeeth
                )
            }
            procedureType == ProcedureType.COMPLETE_DENTURE || procedureType == ProcedureType.NIGHT_GUARD -> {
                ClinicalSemanticContext(
                    type = SemanticContextType.ARCH,
                    anchorTooth = anchor,
                    arch = explicitArch // No implicit UPPER fallback; must be explicitly provided by user/UI
                )
            }
            procedureType == ProcedureType.VENEER || procedureType == ProcedureType.EXTRACTION -> {
                ClinicalSemanticContext(
                    type = SemanticContextType.SELECTED_TEETH,
                    anchorTooth = anchor,
                    targetTeeth = sortedTeeth
                )
            }
            sortedTeeth.size == 1 -> {
                ClinicalSemanticContext(
                    type = SemanticContextType.TOOTH,
                    anchorTooth = anchor,
                    targetTeeth = sortedTeeth
                )
            }
            else -> {
                ClinicalSemanticContext(
                    type = SemanticContextType.SELECTED_TEETH,
                    anchorTooth = anchor,
                    targetTeeth = sortedTeeth
                )
            }
        }
    }
}
