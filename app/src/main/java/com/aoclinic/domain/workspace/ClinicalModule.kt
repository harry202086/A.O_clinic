package com.aoclinic.domain.workspace

import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType

interface ClinicalModule {
    val supportedTypes: Set<ProcedureType>
    val domainName: String

    fun validate(details: ProcedureDetails): List<String>
    fun createDefaultDetails(): ProcedureDetails
}
