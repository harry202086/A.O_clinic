package com.aoclinic.domain.pricing

import com.aoclinic.domain.ProcedureType

data class PriceVariantDef(
    val key: String,
    val labelEn: String,
    val labelAr: String,
    val perUnit: Boolean = false
)

object PriceVariantCatalog {

    const val DEFAULT_KEY = "DEFAULT"

    val unpricedTypes: Set<ProcedureType> = setOf(
        ProcedureType.MISSING,
        ProcedureType.CARIES,
        ProcedureType.EXISTING_RESTO,
        ProcedureType.EXISTING_PROSTHO,
        ProcedureType.PERIODONTAL_CHART,
        ProcedureType.PERIODONTAL_POCKET,
        ProcedureType.PERIAPICAL_LESION,
        ProcedureType.TOOTH_WEAR,
        ProcedureType.INTACT,
        ProcedureType.FRACTURED
    )

    private val displayNames: Map<ProcedureType, String> = mapOf(
        ProcedureType.RCT to "Root Canal",
        ProcedureType.ENDO_REtreatment to "Endo Retreatment",
        ProcedureType.FILLING to "Filling",
        ProcedureType.EXTRACTION to "Extraction",
        ProcedureType.CROWN to "Crown",
        ProcedureType.VENEER to "Veneer",
        ProcedureType.BRIDGE to "Bridge",
        ProcedureType.INLAY to "Inlay",
        ProcedureType.ONLAY to "Onlay",
        ProcedureType.OVERLAY to "Overlay",
        ProcedureType.ENDOCROWN to "Endocrown",
        ProcedureType.RPD to "Partial Denture",
        ProcedureType.COMPLETE_DENTURE to "Complete Denture",
        ProcedureType.PULPOTOMY to "Pulpotomy",
        ProcedureType.PULPECTOMY to "Pulpectomy",
        ProcedureType.SCALING to "Scaling",
        ProcedureType.DEEP_SCALING to "Deep Scaling",
        ProcedureType.BLEACHING to "Bleaching",
        ProcedureType.GINGIVECTOMY to "Gingivectomy",
        ProcedureType.IMPACTED_SURGERY to "Impacted Surgery",
        ProcedureType.ABSESS_DRAINAGE to "Abscess Drainage",
        ProcedureType.FLUORIDE to "Fluoride",
        ProcedureType.SEALANT to "Sealant",
        ProcedureType.PEDO_GEN to "Pediatric Prevention",
        ProcedureType.RECEMENTATION to "Recementation",
        ProcedureType.SPLINTING to "Splinting",
        ProcedureType.NIGHT_GUARD to "Night Guard",
        ProcedureType.OCCLUSAL_SPLINT to "Occlusal Splint",
        ProcedureType.BONE_GRAFT to "Bone Graft",
        ProcedureType.GUM_GRAFT to "Gum Graft",
        ProcedureType.IMPLANT_PLACEMENT to "Implant Placement",
        ProcedureType.IMPLANT_RESTORATION to "Implant Restoration",
        ProcedureType.SINUS_LIFT to "Sinus Lift",
        ProcedureType.FOLLOW_UP to "Follow Up",
        ProcedureType.BIOPSY to "Biopsy",
        ProcedureType.ORAL_LESION_DX to "Oral Lesion",
        ProcedureType.TMJ_THERAPY to "TMJ Therapy",
        ProcedureType.JAW_FRACTURE_FIX to "Jaw Fracture Fix",
        ProcedureType.HOSPITAL_REFERRAL to "Hospital Referral",
        ProcedureType.BITE_RAISING to "Bite Raising",
        ProcedureType.SPACE_MAINTAINER to "Space Maintainer",
        ProcedureType.DRUG_PRESCRIPTION to "Drug Prescription"
    )

    private val crownMaterials = listOf(
        PriceVariantDef("ZIRCONIA", "Zirconia", "زيركونيا"),
        PriceVariantDef("EMAX", "E.max", "إيماكس"),
        PriceVariantDef("PFM", "PFM", "معدن وخزف"),
        PriceVariantDef("ALL_CERAMIC", "All-Ceramic", "سيراميك كامل"),
        PriceVariantDef("METAL", "Metal", "معدن"),
        PriceVariantDef("ACRYLIC", "Acrylic", "أكريليك")
    )

    private val ceramicMaterials = listOf(
        PriceVariantDef("EMAX", "E.max", "إيماكس"),
        PriceVariantDef("ALL_CERAMIC", "All-Ceramic", "سيراميك كامل")
    )

    private val endoVariants = listOf(
        PriceVariantDef("ANTERIOR", "Anterior", "أمامي"),
        PriceVariantDef("PREMOLAR", "Premolar", "ضاحك"),
        PriceVariantDef("MOLAR", "Molar", "طاحن")
    )

    private val catalog: Map<ProcedureType, List<PriceVariantDef>> = mapOf(
        ProcedureType.RCT to endoVariants,
        ProcedureType.ENDO_REtreatment to endoVariants,
        ProcedureType.FILLING to listOf(
            PriceVariantDef("COMPOSITE", "Composite", "كومبوزيت"),
            PriceVariantDef("AMALGAM", "Amalgam", "أملجم"),
            PriceVariantDef("GIC", "GIC", "جيك"),
            PriceVariantDef("RESIN_CEMENT", "Resin Cement", "أسمنت راتنجي"),
            PriceVariantDef("IRM", "IRM temporary", "آي آر إم مؤقت")
        ),
        ProcedureType.EXTRACTION to listOf(
            PriceVariantDef("DEFAULT", "Simple extraction", "خلع بسيط"),
            PriceVariantDef("SURGICAL", "Surgical extraction", "خلع جراحي")
        ),
        ProcedureType.CROWN to crownMaterials,
        ProcedureType.BRIDGE to crownMaterials.map { it.copy(perUnit = true) },
        ProcedureType.VENEER to ceramicMaterials,
        ProcedureType.INLAY to ceramicMaterials,
        ProcedureType.ONLAY to ceramicMaterials,
        ProcedureType.OVERLAY to ceramicMaterials,
        ProcedureType.ENDOCROWN to ceramicMaterials,
        ProcedureType.RPD to listOf(
            PriceVariantDef("ACRYLIC", "Acrylic", "أكريليك", perUnit = true),
            PriceVariantDef("FLEXIBLE", "Flexible", "مرن", perUnit = true),
            PriceVariantDef("CRCO", "CrCo", "كروم كوبالت", perUnit = true)
        )
    )

    fun isFixed(type: ProcedureType): Boolean = catalog.containsKey(type)

    fun displayName(type: ProcedureType): String =
        displayNames[type] ?: type.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }

    fun variantsFor(type: ProcedureType): List<PriceVariantDef> =
        catalog[type] ?: listOf(PriceVariantDef(DEFAULT_KEY, displayName(type), "أخرى"))

    fun keyFromName(name: String): String {
        val slug = name.trim().uppercase().replace(Regex("[^\\p{L}\\p{N}]+"), "_").trim('_')
        return slug.ifBlank { "VARIANT" }
    }
}
