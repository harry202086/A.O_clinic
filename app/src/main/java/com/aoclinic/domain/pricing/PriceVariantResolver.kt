package com.aoclinic.domain.pricing

import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.anatomy.FdiAnatomyRegistry
import com.aoclinic.ui.components.map.ToothAnatomyType

object PriceVariantResolver {
    const val DEFAULT = "DEFAULT"

    private val endoTypes = setOf(ProcedureType.RCT, ProcedureType.ENDO_REtreatment)

    fun forTooth(procedureType: ProcedureType, toothNumber: Int?): String {
        if (procedureType in endoTypes && toothNumber != null) {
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
            ProcedureType.FILLING ->
                (details as? ProcedureDetails.FillingDetails)?.material?.variant ?: DEFAULT
            ProcedureType.RPD ->
                (details as? ProcedureDetails.RpdDetails)?.frameworkMaterial
                    ?.uppercase()?.filter { it.isLetterOrDigit() } ?: DEFAULT
            ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY,
            ProcedureType.ENDOCROWN ->
                (details as? ProcedureDetails.RestorativeIndirectDetails)?.material?.name
                    ?: (details as? ProcedureDetails.ProsthodonticDetails)?.material?.name
                    ?: DEFAULT
            ProcedureType.CROWN, ProcedureType.VENEER, ProcedureType.BRIDGE ->
                (details as? ProcedureDetails.ProsthodonticDetails)?.material?.name ?: DEFAULT
            else -> DEFAULT
        }

    fun unitsFor(procedureType: ProcedureType, details: ProcedureDetails?): Int =
        when (procedureType) {
            ProcedureType.RPD ->
                (details as? ProcedureDetails.RpdDetails)?.missingTeeth?.size?.coerceAtLeast(1) ?: 1
            ProcedureType.BRIDGE, ProcedureType.CROWN, ProcedureType.VENEER ->
                (details as? ProcedureDetails.ProsthodonticDetails)?.units?.size?.coerceAtLeast(1) ?: 1
            else -> 1
        }

    fun unitsForDetails(details: ProcedureDetails?): Int =
        when (details) {
            is ProcedureDetails.RpdDetails -> details.missingTeeth.size.coerceAtLeast(1)
            is ProcedureDetails.ProsthodonticDetails -> details.units.size.coerceAtLeast(1)
            else -> 1
        }
}
