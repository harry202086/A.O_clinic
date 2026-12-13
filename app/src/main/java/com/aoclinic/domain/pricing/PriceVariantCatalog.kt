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

    private val restorationMaterials = listOf(
        PriceVariantDef("ZIRCONIA", "Zirconia", "زيركونيا"),
        PriceVariantDef("EMAX", "E.max", "إيماكس"),
        PriceVariantDef("PFM", "PFM", "معدن وخزف"),
        PriceVariantDef("ALL_CERAMIC", "All-Ceramic", "سيراميك كامل"),
        PriceVariantDef("METAL", "Metal", "معدن")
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
        ProcedureType.CROWN to restorationMaterials,
        ProcedureType.VENEER to restorationMaterials,
        ProcedureType.INLAY to restorationMaterials,
        ProcedureType.ONLAY to restorationMaterials,
        ProcedureType.OVERLAY to restorationMaterials,
        ProcedureType.ENDOCROWN to restorationMaterials,
        ProcedureType.BRIDGE to restorationMaterials.map { it.copy(perUnit = true) },
        ProcedureType.RPD to listOf(
            PriceVariantDef("ACRYLIC", "Acrylic", "أكريليك", perUnit = true),
            PriceVariantDef("FLEXIBLE", "Flexible", "مرن", perUnit = true),
            PriceVariantDef("CRCO", "CrCo", "كروم كوبالت", perUnit = true)
        ),
        ProcedureType.COMPLETE_DENTURE to listOf(
            PriceVariantDef("ACRYLIC", "Acrylic", "أكريليك"),
            PriceVariantDef("FLEXIBLE", "Flexible", "مرن")
        )
    )

    fun isFixed(type: ProcedureType): Boolean = catalog.containsKey(type)

    fun variantsFor(type: ProcedureType): List<PriceVariantDef> =
        catalog[type] ?: listOf(PriceVariantDef(DEFAULT_KEY, type.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }, "أخرى"))

    fun keyFromName(name: String): String {
        val slug = name.trim().uppercase().replace(Regex("[^\\p{L}\\p{N}]+"), "_").trim('_')
        return slug.ifBlank { "VARIANT" }
    }
}
