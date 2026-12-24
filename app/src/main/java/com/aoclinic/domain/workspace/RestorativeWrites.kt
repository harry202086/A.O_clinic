package com.aoclinic.domain.workspace

import com.aoclinic.domain.ProcedureDetails

object RestorativeWrites {
    fun setShade(d: ProcedureDetails.FillingDetails, code: String): ProcedureDetails.FillingDetails = d.copy(shade = code)
    fun setBase(d: ProcedureDetails.FillingDetails, code: String): ProcedureDetails.FillingDetails = d.copy(baseUsed = code)
    fun setMatrix(d: ProcedureDetails.FillingDetails, code: String): ProcedureDetails.FillingDetails = d.copy(matrix = code)
    fun setMaterial(d: ProcedureDetails.FillingDetails, variantKey: String): ProcedureDetails.FillingDetails = d.copy(material = variantKey)
    fun setNotes(d: ProcedureDetails.FillingDetails, notes: String): ProcedureDetails.FillingDetails = d.copy(notes = notes)
}
