package com.aoclinic.domain.workspace

import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType

object ProcedureModuleRegistry {
    private val modules: List<ClinicalModule> = listOf(
        RestorativeModule(),
        EndodonticModule(),
        ProsthodonticModule(),
        SurgicalModule(),
        PeriodontalModule(),
        AppliancePediatricModule(),
        TmdModule(),
        DiagnosticGenericModule(),
        PrescriptionModule(),
        ReferralModule()
    )

    private val fallbackModule = FallbackGenericModule()

    fun resolve(type: ProcedureType): ClinicalModule {
        return modules.find { type in it.supportedTypes } ?: fallbackModule
    }

    fun parseDetails(detailsJson: String, type: ProcedureType): ProcedureDetails {
        return ProcedureDetails.parse(detailsJson, type)
    }

    fun encodeDetails(details: ProcedureDetails): String {
        return ProcedureDetails.encode(details)
    }
}
