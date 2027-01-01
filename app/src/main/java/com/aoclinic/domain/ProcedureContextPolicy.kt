package com.aoclinic.domain

object ProcedureContextPolicy {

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
