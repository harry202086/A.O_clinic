package com.aoclinic.domain.pricing

import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.anatomy.FdiAnatomyRegistry
import com.aoclinic.ui.components.map.ToothAnatomyType

object PriceVariantResolver {
    const val DEFAULT = "DEFAULT"

    fun forTooth(procedureType: ProcedureType, toothNumber: Int?): String {
        if (procedureType == ProcedureType.RCT && toothNumber != null) {
            val anatomy = FdiAnatomyRegistry.getSpec(toothNumber).anatomyType
            return when (anatomy) {
                ToothAnatomyType.INCISOR, ToothAnatomyType.CANINE -> "ANTERIOR"
                ToothAnatomyType.PREMOLAR -> "PREMOLAR"
                ToothAnatomyType.MOLAR -> "MOLAR"
            }
        }
        return DEFAULT
    }

    fun forDetails(procedureType: ProcedureType, toothNumber: Int?, details: ProcedureDetails?): String =
        when (procedureType) {
            ProcedureType.RCT, ProcedureType.ENDO_REtreatment -> forTooth(procedureType, toothNumber)
            ProcedureType.FILLING -> (details as? ProcedureDetails.FillingDetails)?.material?.variant ?: DEFAULT
            ProcedureType.RPD -> (details as? ProcedureDetails.RpdDetails)?.frameworkMaterial
                ?.uppercase()?.filter { it.isLetterOrDigit() } ?: DEFAULT
            ProcedureType.CROWN, ProcedureType.VENEER, ProcedureType.BRIDGE,
            ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY,
            ProcedureType.ENDOCROWN, ProcedureType.COMPLETE_DENTURE ->
                (details as? ProcedureDetails.ProsthodonticDetails)?.material?.name ?: DEFAULT
            else -> DEFAULT
        }

    fun unitsFor(procedureType: ProcedureType, details: ProcedureDetails?): Int =
        when (procedureType) {
            ProcedureType.RPD -> (details as? ProcedureDetails.RpdDetails)?.missingTeeth?.size?.coerceAtLeast(1) ?: 1
            ProcedureType.BRIDGE, ProcedureType.VENEER, ProcedureType.CROWN,
            ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY,
            ProcedureType.ENDOCROWN ->
                (details as? ProcedureDetails.ProsthodonticDetails)?.units?.size?.coerceAtLeast(1) ?: 1
            else -> 1
        }
}
