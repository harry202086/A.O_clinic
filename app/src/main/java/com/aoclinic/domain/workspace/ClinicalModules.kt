package com.aoclinic.domain.workspace

import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType

class RestorativeModule : ClinicalModule {
    override val supportedTypes = setOf(
        ProcedureType.FILLING,
        ProcedureType.INLAY,
        ProcedureType.ONLAY,
        ProcedureType.OVERLAY,
        ProcedureType.ENDOCROWN,
        ProcedureType.CARIES,
        ProcedureType.EXISTING_RESTO
    )
    override val domainName = "Restorative"

    override fun validate(details: ProcedureDetails): List<String> {
        val errors = mutableListOf<String>()
        if (details !is ProcedureDetails.FillingDetails && details !is ProcedureDetails.RestorativeIndirectDetails && details !is ProcedureDetails.GeneralProcedureDetails) {
            errors.add("Invalid details type for Restorative module")
        }
        return errors
    }

    override fun createDefaultDetails(): ProcedureDetails = ProcedureDetails.FillingDetails()
}

class EndodonticModule : ClinicalModule {
    override val supportedTypes = setOf(
        ProcedureType.RCT,
        ProcedureType.ENDO_REtreatment,
        ProcedureType.APEXIFICATION,
        ProcedureType.VITAL_PULP_THERAPY,
        ProcedureType.REVASCULARIZATION,
        ProcedureType.PULPOTOMY,
        ProcedureType.PULPECTOMY
    )
    override val domainName = "Endodontic"

    override fun validate(details: ProcedureDetails): List<String> {
        val errors = mutableListOf<String>()
        if (details !is ProcedureDetails.RctDetails && details !is ProcedureDetails.PulpotomyDetails && details !is ProcedureDetails.PulpectomyDetails && details !is ProcedureDetails.VitalPulpDetails) {
            errors.add("Invalid details type for Endodontic module")
        }
        return errors
    }

    override fun createDefaultDetails(): ProcedureDetails = ProcedureDetails.RctDetails()
}

class ProsthodonticModule : ClinicalModule {
    override val supportedTypes = setOf(
        ProcedureType.CROWN,
        ProcedureType.BRIDGE,
        ProcedureType.COMPLETE_DENTURE,
        ProcedureType.VENEER,
        ProcedureType.RPD,
        ProcedureType.EXISTING_PROSTHO,
        ProcedureType.BITE_RAISING,
        ProcedureType.RECEMENTATION,
        ProcedureType.SPLINTING,
        ProcedureType.NIGHT_GUARD
    )
    override val domainName = "Prosthodontic"

    override fun validate(details: ProcedureDetails): List<String> {
        val errors = mutableListOf<String>()
        if (details !is ProcedureDetails.ProsthodonticDetails && details !is ProcedureDetails.RpdDetails) {
            errors.add("Invalid details type for Prosthodontic module")
        }
        return errors
    }

    override fun createDefaultDetails(): ProcedureDetails = ProcedureDetails.ProsthodonticDetails()
}

class SurgicalModule : ClinicalModule {
    override val supportedTypes = setOf(
        ProcedureType.EXTRACTION,
        ProcedureType.IMPACTED_SURGERY,
        ProcedureType.ABSESS_DRAINAGE,
        ProcedureType.JAW_FRACTURE_FIX,
        ProcedureType.BONE_GRAFT,
        ProcedureType.IMPLANT_PLACEMENT,
        ProcedureType.IMPLANT_RESTORATION,
        ProcedureType.SINUS_LIFT
    )
    override val domainName = "Surgical"

    override fun validate(details: ProcedureDetails): List<String> {
        val errors = mutableListOf<String>()
        if (details !is ProcedureDetails.ExtractionDetails &&
            details !is ProcedureDetails.ImpactedSurgeryDetails &&
            details !is ProcedureDetails.AbscessDrainageDetails &&
            details !is ProcedureDetails.BoneGraftDetails &&
            details !is ProcedureDetails.SinusLiftDetails &&
            details !is ProcedureDetails.ImplantPlacementDetails &&
            details !is ProcedureDetails.ImplantRestorationDetails &&
            details !is ProcedureDetails.JawFractureFixDetails &&
            details !is ProcedureDetails.GeneralProcedureDetails
        ) {
            errors.add("Invalid details type for Surgical module")
        }
        return errors
    }

    override fun createDefaultDetails(): ProcedureDetails = ProcedureDetails.ExtractionDetails()
}

class PeriodontalModule : ClinicalModule {
    override val supportedTypes = setOf(
        ProcedureType.SCALING,
        ProcedureType.DEEP_SCALING,
        ProcedureType.PERIODONTAL_CHART,
        ProcedureType.GUM_GRAFT,
        ProcedureType.GINGIVECTOMY
    )
    override val domainName = "Periodontal"

    override fun validate(details: ProcedureDetails): List<String> {
        val errors = mutableListOf<String>()
        if (details !is ProcedureDetails.ScalingDetails &&
            details !is ProcedureDetails.DeepScalingDetails &&
            details !is ProcedureDetails.PeriodontalDetails &&
            details !is ProcedureDetails.GingivectomyDetails &&
            details !is ProcedureDetails.GumGraftDetails &&
            details !is ProcedureDetails.GeneralProcedureDetails
        ) {
            errors.add("Invalid details type for Periodontal module")
        }
        return errors
    }

    override fun createDefaultDetails(): ProcedureDetails = ProcedureDetails.ScalingDetails()
}

class AppliancePediatricModule : ClinicalModule {
    override val supportedTypes = setOf(
        ProcedureType.FLUORIDE,
        ProcedureType.SEALANT,
        ProcedureType.SPACE_MAINTAINER,
        ProcedureType.PEDO_GEN
    )
    override val domainName = "Appliance / Pediatric"

    override fun validate(details: ProcedureDetails): List<String> {
        val errors = mutableListOf<String>()
        if (details !is ProcedureDetails.ApplianceDetails && details !is ProcedureDetails.PedoDetails && details !is ProcedureDetails.GeneralProcedureDetails) {
            errors.add("Invalid details type for Appliance/Pediatric module")
        }
        return errors
    }

    override fun createDefaultDetails(): ProcedureDetails = ProcedureDetails.ApplianceDetails()
}

class TmdModule : ClinicalModule {
    override val supportedTypes = setOf(
        ProcedureType.TMJ_THERAPY,
        ProcedureType.OCCLUSAL_SPLINT
    )
    override val domainName = "TMD"

    override fun validate(details: ProcedureDetails): List<String> {
        val errors = mutableListOf<String>()
        if (details !is ProcedureDetails.TmdDetails) {
            errors.add("Invalid details type for TMD module")
        }
        return errors
    }

    override fun createDefaultDetails(): ProcedureDetails = ProcedureDetails.TmdDetails()
}

class DiagnosticGenericModule : ClinicalModule {
    override val supportedTypes = setOf(
        ProcedureType.FOLLOW_UP,
        ProcedureType.BIOPSY,
        ProcedureType.ORAL_LESION_DX,
        ProcedureType.BLEACHING
    )
    override val domainName = "Generic / Diagnostic"

    override fun validate(details: ProcedureDetails): List<String> {
        val errors = mutableListOf<String>()
        if (details !is ProcedureDetails.BiopsyDetails && details !is ProcedureDetails.GeneralProcedureDetails) {
            errors.add("Invalid details type for Diagnostic/Generic module")
        }
        return errors
    }

    override fun createDefaultDetails(): ProcedureDetails = ProcedureDetails.GeneralProcedureDetails()
}

class PrescriptionModule : ClinicalModule {
    override val supportedTypes = setOf(
        ProcedureType.DRUG_PRESCRIPTION
    )
    override val domainName = "Prescription"

    override fun validate(details: ProcedureDetails): List<String> {
        val errors = mutableListOf<String>()
        if (details !is ProcedureDetails.PrescriptionDetails) {
            errors.add("Invalid details type for Prescription module")
        }
        return errors
    }

    override fun createDefaultDetails(): ProcedureDetails = ProcedureDetails.PrescriptionDetails()
}

class ReferralModule : ClinicalModule {
    override val supportedTypes = setOf(
        ProcedureType.HOSPITAL_REFERRAL
    )
    override val domainName = "Referral"

    override fun validate(details: ProcedureDetails): List<String> {
        val errors = mutableListOf<String>()
        if (details !is ProcedureDetails.ReferralDetails) {
            errors.add("Invalid details type for Referral module")
        }
        return errors
    }

    override fun createDefaultDetails(): ProcedureDetails = ProcedureDetails.ReferralDetails()
}

class FallbackGenericModule : ClinicalModule {
    override val supportedTypes: Set<ProcedureType> = emptySet()
    override val domainName = "Fallback Generic"

    override fun validate(details: ProcedureDetails): List<String> = emptyList()

    override fun createDefaultDetails(): ProcedureDetails = ProcedureDetails.GeneralProcedureDetails()
}
