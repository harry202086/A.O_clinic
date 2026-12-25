package com.aoclinic.domain

import kotlinx.serialization.json.Json

object ProcedureSerializer {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(detailsJson: String, type: ProcedureType): ProcedureDetails {
        if (detailsJson.isBlank() || detailsJson == "{}") {
            // Stored detailsJson is genuinely empty. Return type default.
            return default(type)
        }
        return try {
            when (type) {
                ProcedureType.FILLING -> json.decodeFromString<ProcedureDetails.FillingDetails>(detailsJson)
                ProcedureType.RCT, ProcedureType.ENDO_REtreatment, ProcedureType.APEXIFICATION, ProcedureType.REVASCULARIZATION ->
                    json.decodeFromString<ProcedureDetails.RctDetails>(detailsJson)
                ProcedureType.EXTRACTION ->
                    json.decodeFromString<ProcedureDetails.ExtractionDetails>(detailsJson)
                ProcedureType.IMPACTED_SURGERY -> parseSurgicalFallback(detailsJson) { ProcedureDetails.ImpactedSurgeryDetails() }
                ProcedureType.ABSESS_DRAINAGE -> parseSurgicalFallback(detailsJson) { ProcedureDetails.AbscessDrainageDetails() }
                ProcedureType.JAW_FRACTURE_FIX -> parseSurgicalFallback(detailsJson) { ProcedureDetails.JawFractureFixDetails() }
                ProcedureType.BONE_GRAFT -> parseSurgicalFallback(detailsJson) { ProcedureDetails.BoneGraftDetails() }
                ProcedureType.SINUS_LIFT -> parseSurgicalFallback(detailsJson) { ProcedureDetails.SinusLiftDetails() }
                ProcedureType.IMPLANT_PLACEMENT -> parseSurgicalFallback(detailsJson) { ProcedureDetails.ImplantPlacementDetails() }
                ProcedureType.IMPLANT_RESTORATION -> parseSurgicalFallback(detailsJson) { ProcedureDetails.ImplantRestorationDetails() }
                ProcedureType.PULPOTOMY -> json.decodeFromString<ProcedureDetails.PulpotomyDetails>(detailsJson)
                ProcedureType.PULPECTOMY -> json.decodeFromString<ProcedureDetails.PulpectomyDetails>(detailsJson)
                ProcedureType.VITAL_PULP_THERAPY -> {
                    try {
                        json.decodeFromString<ProcedureDetails.VitalPulpDetails>(detailsJson)
                    } catch (e: Exception) {
                        try {
                            val old = json.decodeFromString<ProcedureDetails.RctDetails>(detailsJson)
                            ProcedureDetails.VitalPulpDetails(notes = old.notes, sessions = old.sessions, xRayImages = old.xRayImages)
                        } catch (e2: Exception) {
                            ProcedureDetails.VitalPulpDetails()
                        }
                    }
                }
                ProcedureType.CROWN, ProcedureType.BRIDGE, ProcedureType.COMPLETE_DENTURE, ProcedureType.VENEER, ProcedureType.BITE_RAISING ->
                    json.decodeFromString<ProcedureDetails.ProsthodonticDetails>(detailsJson)
                ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY, ProcedureType.ENDOCROWN -> {
                    try {
                        json.decodeFromString<ProcedureDetails.RestorativeIndirectDetails>(detailsJson)
                    } catch (e: Exception) {
                        try {
                            val old = json.decodeFromString<ProcedureDetails.ProsthodonticDetails>(detailsJson)
                            ProcedureDetails.RestorativeIndirectDetails(
                                material = old.material,
                                shade = old.shade,
                                labOrderId = old.labOrderId,
                                notes = old.notes,
                                sessions = old.sessions,
                                xRayImages = old.xRayImages
                            )
                        } catch (e2: Exception) {
                            ProcedureDetails.RestorativeIndirectDetails()
                        }
                    }
                }
                ProcedureType.RPD -> json.decodeFromString<ProcedureDetails.RpdDetails>(detailsJson)
                ProcedureType.SCALING -> json.decodeFromString<ProcedureDetails.ScalingDetails>(detailsJson)
                ProcedureType.DEEP_SCALING -> {
                    try { json.decodeFromString<ProcedureDetails.DeepScalingDetails>(detailsJson) }
                    catch (_: Exception) {
                        try {
                            val old = json.decodeFromString<ProcedureDetails.ScalingDetails>(detailsJson)
                            ProcedureDetails.DeepScalingDetails(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions)
                        } catch (_: Exception) { ProcedureDetails.DeepScalingDetails() }
                    }
                }
                ProcedureType.PERIODONTAL_CHART, ProcedureType.PERIODONTAL_POCKET -> json.decodeFromString<ProcedureDetails.PeriodontalDetails>(detailsJson)
                ProcedureType.GUM_GRAFT -> {
                    try { json.decodeFromString<ProcedureDetails.GumGraftDetails>(detailsJson) }
                    catch (_: Exception) {
                        try {
                            val old = json.decodeFromString<ProcedureDetails.PeriodontalDetails>(detailsJson)
                            ProcedureDetails.GumGraftDetails(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions)
                        } catch (_: Exception) { ProcedureDetails.GumGraftDetails() }
                    }
                }
                ProcedureType.GINGIVECTOMY -> {
                    try { json.decodeFromString<ProcedureDetails.GingivectomyDetails>(detailsJson) }
                    catch (_: Exception) {
                        try {
                            val old = json.decodeFromString<ProcedureDetails.ExtractionDetails>(detailsJson)
                            ProcedureDetails.GingivectomyDetails(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions)
                        } catch (_: Exception) { ProcedureDetails.GingivectomyDetails() }
                    }
                }
                ProcedureType.BIOPSY, ProcedureType.ORAL_LESION_DX -> json.decodeFromString<ProcedureDetails.BiopsyDetails>(detailsJson)
                ProcedureType.DRUG_PRESCRIPTION -> json.decodeFromString<ProcedureDetails.PrescriptionDetails>(detailsJson)
                ProcedureType.HOSPITAL_REFERRAL -> json.decodeFromString<ProcedureDetails.ReferralDetails>(detailsJson)
                ProcedureType.FLUORIDE -> parsePedoFallback(detailsJson) { ProcedureDetails.FluorideDetails() }
                ProcedureType.SEALANT -> parsePedoFallback(detailsJson) { ProcedureDetails.SealantDetails() }
                ProcedureType.PEDO_GEN -> parsePedoFallback(detailsJson) { ProcedureDetails.PedoVisitDetails() }
                ProcedureType.MISSING, ProcedureType.EXISTING_PROSTHO -> json.decodeFromString<ProcedureDetails.GeneralProcedureDetails>(detailsJson)
                ProcedureType.TMJ_THERAPY, ProcedureType.OCCLUSAL_SPLINT, ProcedureType.NIGHT_GUARD -> json.decodeFromString<ProcedureDetails.TmdDetails>(detailsJson)
                ProcedureType.SPACE_MAINTAINER -> json.decodeFromString<ProcedureDetails.ApplianceDetails>(detailsJson)
                else -> json.decodeFromString<ProcedureDetails.GeneralProcedureDetails>(detailsJson)
            }
        } catch (e: Exception) {
            throw IllegalArgumentException("Failed to parse $type details from detailsJson='$detailsJson'", e)
        }
    }

    fun encode(details: ProcedureDetails): String {
        return try {
            when (details) {
                is ProcedureDetails.FillingDetails -> json.encodeToString(ProcedureDetails.FillingDetails.serializer(), details)
                is ProcedureDetails.RctDetails -> json.encodeToString(ProcedureDetails.RctDetails.serializer(), details)
                is ProcedureDetails.ExtractionDetails -> json.encodeToString(ProcedureDetails.ExtractionDetails.serializer(), details)
                is ProcedureDetails.ImpactedSurgeryDetails -> json.encodeToString(ProcedureDetails.ImpactedSurgeryDetails.serializer(), details)
                is ProcedureDetails.AbscessDrainageDetails -> json.encodeToString(ProcedureDetails.AbscessDrainageDetails.serializer(), details)
                is ProcedureDetails.BoneGraftDetails -> json.encodeToString(ProcedureDetails.BoneGraftDetails.serializer(), details)
                is ProcedureDetails.SinusLiftDetails -> json.encodeToString(ProcedureDetails.SinusLiftDetails.serializer(), details)
                is ProcedureDetails.ImplantPlacementDetails -> json.encodeToString(ProcedureDetails.ImplantPlacementDetails.serializer(), details)
                is ProcedureDetails.ImplantRestorationDetails -> json.encodeToString(ProcedureDetails.ImplantRestorationDetails.serializer(), details)
                is ProcedureDetails.JawFractureFixDetails -> json.encodeToString(ProcedureDetails.JawFractureFixDetails.serializer(), details)
                is ProcedureDetails.PulpotomyDetails -> json.encodeToString(ProcedureDetails.PulpotomyDetails.serializer(), details)
                is ProcedureDetails.PulpectomyDetails -> json.encodeToString(ProcedureDetails.PulpectomyDetails.serializer(), details)
                is ProcedureDetails.VitalPulpDetails -> json.encodeToString(ProcedureDetails.VitalPulpDetails.serializer(), details)
                is ProcedureDetails.ProsthodonticDetails -> json.encodeToString(ProcedureDetails.ProsthodonticDetails.serializer(), details)
                is ProcedureDetails.RestorativeIndirectDetails -> json.encodeToString(ProcedureDetails.RestorativeIndirectDetails.serializer(), details)
                is ProcedureDetails.RpdDetails -> json.encodeToString(ProcedureDetails.RpdDetails.serializer(), details)
                is ProcedureDetails.ScalingDetails -> json.encodeToString(ProcedureDetails.ScalingDetails.serializer(), details)
                is ProcedureDetails.DeepScalingDetails -> json.encodeToString(ProcedureDetails.DeepScalingDetails.serializer(), details)
                is ProcedureDetails.PeriodontalDetails -> json.encodeToString(ProcedureDetails.PeriodontalDetails.serializer(), details)
                is ProcedureDetails.GingivectomyDetails -> json.encodeToString(ProcedureDetails.GingivectomyDetails.serializer(), details)
                is ProcedureDetails.GumGraftDetails -> json.encodeToString(ProcedureDetails.GumGraftDetails.serializer(), details)
                is ProcedureDetails.GeneralProcedureDetails -> json.encodeToString(ProcedureDetails.GeneralProcedureDetails.serializer(), details)
                is ProcedureDetails.PedoDetails -> json.encodeToString(ProcedureDetails.PedoDetails.serializer(), details)
                is ProcedureDetails.BiopsyDetails -> json.encodeToString(ProcedureDetails.BiopsyDetails.serializer(), details)
                is ProcedureDetails.PrescriptionDetails -> json.encodeToString(ProcedureDetails.PrescriptionDetails.serializer(), details)
                is ProcedureDetails.ReferralDetails -> json.encodeToString(ProcedureDetails.ReferralDetails.serializer(), details)
                is ProcedureDetails.TmdDetails -> json.encodeToString(ProcedureDetails.TmdDetails.serializer(), details)
                is ProcedureDetails.ApplianceDetails -> json.encodeToString(ProcedureDetails.ApplianceDetails.serializer(), details)
                is ProcedureDetails.FluorideDetails -> json.encodeToString(ProcedureDetails.FluorideDetails.serializer(), details)
                is ProcedureDetails.SealantDetails -> json.encodeToString(ProcedureDetails.SealantDetails.serializer(), details)
                is ProcedureDetails.PedoVisitDetails -> json.encodeToString(ProcedureDetails.PedoVisitDetails.serializer(), details)
            }
        } catch (e: Exception) {
            "{}"
        }
    }

    fun serializeClinicalSnapshot(details: ProcedureDetails): String {
        val snapshotWithoutSessions = copyWithSessions(details, emptyList())
        return encode(snapshotWithoutSessions)
    }

    fun default(type: ProcedureType): ProcedureDetails {
        return when (type) {
            ProcedureType.FILLING -> ProcedureDetails.FillingDetails()
            ProcedureType.RCT, ProcedureType.ENDO_REtreatment, ProcedureType.APEXIFICATION, ProcedureType.REVASCULARIZATION -> ProcedureDetails.RctDetails()
            ProcedureType.EXTRACTION -> ProcedureDetails.ExtractionDetails()
            ProcedureType.IMPACTED_SURGERY -> ProcedureDetails.ImpactedSurgeryDetails()
            ProcedureType.ABSESS_DRAINAGE -> ProcedureDetails.AbscessDrainageDetails()
            ProcedureType.JAW_FRACTURE_FIX -> ProcedureDetails.JawFractureFixDetails()
            ProcedureType.BONE_GRAFT -> ProcedureDetails.BoneGraftDetails()
            ProcedureType.SINUS_LIFT -> ProcedureDetails.SinusLiftDetails()
            ProcedureType.IMPLANT_PLACEMENT -> ProcedureDetails.ImplantPlacementDetails()
            ProcedureType.IMPLANT_RESTORATION -> ProcedureDetails.ImplantRestorationDetails()
            ProcedureType.PULPOTOMY -> ProcedureDetails.PulpotomyDetails()
            ProcedureType.PULPECTOMY -> ProcedureDetails.PulpectomyDetails()
            ProcedureType.VITAL_PULP_THERAPY -> ProcedureDetails.VitalPulpDetails()
            ProcedureType.CROWN, ProcedureType.BRIDGE, ProcedureType.COMPLETE_DENTURE, ProcedureType.VENEER, ProcedureType.BITE_RAISING -> ProcedureDetails.ProsthodonticDetails()
            ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY, ProcedureType.ENDOCROWN -> ProcedureDetails.RestorativeIndirectDetails()
            ProcedureType.RPD -> ProcedureDetails.RpdDetails()
            ProcedureType.SCALING -> ProcedureDetails.ScalingDetails()
            ProcedureType.DEEP_SCALING -> ProcedureDetails.DeepScalingDetails()
            ProcedureType.PERIODONTAL_CHART, ProcedureType.PERIODONTAL_POCKET -> ProcedureDetails.PeriodontalDetails()
            ProcedureType.GUM_GRAFT -> ProcedureDetails.GumGraftDetails()
            ProcedureType.GINGIVECTOMY -> ProcedureDetails.GingivectomyDetails()
            ProcedureType.BIOPSY, ProcedureType.ORAL_LESION_DX -> ProcedureDetails.BiopsyDetails()
            ProcedureType.DRUG_PRESCRIPTION -> ProcedureDetails.PrescriptionDetails()
            ProcedureType.HOSPITAL_REFERRAL -> ProcedureDetails.ReferralDetails()
            ProcedureType.FLUORIDE -> ProcedureDetails.FluorideDetails()
            ProcedureType.SEALANT -> ProcedureDetails.SealantDetails()
            ProcedureType.PEDO_GEN -> ProcedureDetails.PedoVisitDetails()
            ProcedureType.MISSING, ProcedureType.EXISTING_PROSTHO -> ProcedureDetails.GeneralProcedureDetails()
            ProcedureType.TMJ_THERAPY, ProcedureType.OCCLUSAL_SPLINT, ProcedureType.NIGHT_GUARD -> ProcedureDetails.TmdDetails()
            ProcedureType.SPACE_MAINTAINER -> ProcedureDetails.ApplianceDetails()
            else -> ProcedureDetails.GeneralProcedureDetails()
        }
    }

    private inline fun <reified T : ProcedureDetails> parsePedoFallback(detailsJson: String, defaultFactory: () -> T): T {
        return try {
            json.decodeFromString<T>(detailsJson)
        } catch (_: Exception) {
            try {
                val old = json.decodeFromString<ProcedureDetails.PedoDetails>(detailsJson)
                val defaultInst = defaultFactory()
                when (defaultInst) {
                    is ProcedureDetails.FluorideDetails -> defaultInst.copy(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions) as T
                    is ProcedureDetails.SealantDetails -> defaultInst.copy(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions) as T
                    is ProcedureDetails.PedoVisitDetails -> defaultInst.copy(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions) as T
                    else -> defaultInst
                }
            } catch (_: Exception) {
                try {
                    val old = json.decodeFromString<ProcedureDetails.GeneralProcedureDetails>(detailsJson)
                    val defaultInst = defaultFactory()
                    when (defaultInst) {
                        is ProcedureDetails.FluorideDetails -> defaultInst.copy(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions) as T
                        is ProcedureDetails.SealantDetails -> defaultInst.copy(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions) as T
                        is ProcedureDetails.PedoVisitDetails -> defaultInst.copy(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions) as T
                        else -> defaultInst
                    }
                } catch (_: Exception) {
                    defaultFactory()
                }
            }
        }
    }

    private inline fun <reified T : ProcedureDetails> parseSurgicalFallback(detailsJson: String, defaultFactory: () -> T): T {
        return try {
            json.decodeFromString<T>(detailsJson)
        } catch (_: Exception) {
            try {
                val old = json.decodeFromString<ProcedureDetails.ExtractionDetails>(detailsJson)
                val defaultInst = defaultFactory()
                when (defaultInst) {
                    is ProcedureDetails.ImpactedSurgeryDetails -> defaultInst.copy(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions) as T
                    is ProcedureDetails.AbscessDrainageDetails -> defaultInst.copy(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions) as T
                    is ProcedureDetails.BoneGraftDetails -> defaultInst.copy(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions) as T
                    is ProcedureDetails.SinusLiftDetails -> defaultInst.copy(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions) as T
                    is ProcedureDetails.ImplantPlacementDetails -> defaultInst.copy(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions) as T
                    is ProcedureDetails.ImplantRestorationDetails -> defaultInst.copy(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions) as T
                    is ProcedureDetails.JawFractureFixDetails -> defaultInst.copy(notes = old.notes, linkedTeeth = old.linkedTeeth, xRayImages = old.xRayImages, sessions = old.sessions) as T
                    else -> defaultInst
                }
            } catch (_: Exception) {
                defaultFactory()
            }
        }
    }

    fun copyWithSessions(details: ProcedureDetails, newSessions: List<TreatmentSession>): ProcedureDetails {
        return when (details) {
            is ProcedureDetails.FillingDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.RctDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.ExtractionDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.ImpactedSurgeryDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.AbscessDrainageDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.BoneGraftDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.SinusLiftDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.ImplantPlacementDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.ImplantRestorationDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.JawFractureFixDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.ProsthodonticDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.RestorativeIndirectDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.RpdDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.ScalingDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.DeepScalingDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.PeriodontalDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.GingivectomyDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.GumGraftDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.GeneralProcedureDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.PulpotomyDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.PulpectomyDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.VitalPulpDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.PedoDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.FluorideDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.SealantDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.PedoVisitDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.BiopsyDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.PrescriptionDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.ReferralDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.TmdDetails -> details.copy(sessions = newSessions)
            is ProcedureDetails.ApplianceDetails -> details.copy(sessions = newSessions)
        }
    }

    fun copyWithXRayImages(details: ProcedureDetails, newImages: List<String>): ProcedureDetails {
        return when (details) {
            is ProcedureDetails.FillingDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.RctDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.ExtractionDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.ImpactedSurgeryDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.AbscessDrainageDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.BoneGraftDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.SinusLiftDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.ImplantPlacementDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.ImplantRestorationDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.JawFractureFixDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.ProsthodonticDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.RestorativeIndirectDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.RpdDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.ScalingDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.DeepScalingDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.PeriodontalDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.GingivectomyDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.GumGraftDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.GeneralProcedureDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.PulpotomyDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.PulpectomyDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.VitalPulpDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.PedoDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.FluorideDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.SealantDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.PedoVisitDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.BiopsyDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.PrescriptionDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.ReferralDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.TmdDetails -> details.copy(xRayImages = newImages)
            is ProcedureDetails.ApplianceDetails -> details.copy(xRayImages = newImages)
        }
    }
}
