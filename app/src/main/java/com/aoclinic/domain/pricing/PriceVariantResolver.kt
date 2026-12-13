package com.aoclinic.domain.pricing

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
}
