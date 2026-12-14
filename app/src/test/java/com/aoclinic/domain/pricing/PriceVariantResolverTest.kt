package com.aoclinic.domain.pricing

import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.ProsthoMaterial
import org.junit.Assert.assertEquals
import org.junit.Test

class PriceVariantResolverTest {

    @Test
    fun testForTooth() {
        // Tooth 11 (Maxillary right central incisor) -> ANTERIOR for RCT
        assertEquals("ANTERIOR", PriceVariantResolver.forTooth(ProcedureType.RCT, 11))

        // Tooth 14 (Maxillary right first premolar) -> PREMOLAR for RCT
        assertEquals("PREMOLAR", PriceVariantResolver.forTooth(ProcedureType.RCT, 14))

        // Tooth 26 (Maxillary left first molar) -> MOLAR for RCT
        assertEquals("MOLAR", PriceVariantResolver.forTooth(ProcedureType.RCT, 26))

        // Deciduous tooth 51 (Primary maxillary right central incisor) -> ANTERIOR for RCT
        assertEquals("ANTERIOR", PriceVariantResolver.forTooth(ProcedureType.RCT, 51))

        // Deciduous tooth 55 (Primary maxillary right second molar) -> MOLAR for RCT
        assertEquals("MOLAR", PriceVariantResolver.forTooth(ProcedureType.RCT, 55))

        // Non-RCT type (e.g., FILLING) -> DEFAULT for any tooth
        assertEquals("DEFAULT", PriceVariantResolver.forTooth(ProcedureType.FILLING, 26))

        // Null tooth number -> DEFAULT for RCT
        assertEquals("DEFAULT", PriceVariantResolver.forTooth(ProcedureType.RCT, null))
    }

    @Test
    fun catalogKeysAreUniquePerType() {
        ProcedureType.entries.forEach { type ->
            val keys = PriceVariantCatalog.variantsFor(type).map { it.key }
            assertEquals("duplicate variant key for " + type, keys.size, keys.distinct().size)
        }
    }

    @Test
    fun keyFromNameIsStable() {
        assertEquals("ZIRCONIA_PREMIUM", PriceVariantCatalog.keyFromName("Zirconia Premium"))
        assertEquals("E_MAX", PriceVariantCatalog.keyFromName("e.max"))
        assertEquals("VARIANT", PriceVariantCatalog.keyFromName("   "))
    }

    @Test
    fun veneerAndInlayAreCeramicOnly() {
        assertEquals(0, PriceVariantCatalog.variantsFor(ProcedureType.VENEER).count { it.key == "METAL" })
        assertEquals(0, PriceVariantCatalog.variantsFor(ProcedureType.VENEER).count { it.key == "ZIRCONIA" })
        assertEquals(0, PriceVariantCatalog.variantsFor(ProcedureType.INLAY).count { it.key == "METAL" })
        assertEquals(0, PriceVariantCatalog.variantsFor(ProcedureType.INLAY).count { it.key == "ZIRCONIA" })
        assertEquals(2, PriceVariantCatalog.variantsFor(ProcedureType.VENEER).size)
    }

    @Test
    fun crownKeepsEveryMaterial() {
        val keys = PriceVariantCatalog.variantsFor(ProcedureType.CROWN).map { it.key }
        assertEquals(6, keys.size)
        assertEquals(true, keys.contains("METAL"))
        assertEquals(true, keys.contains("ACRYLIC"))
    }

    @Test
    fun endoRetreatmentResolvesByTooth() {
        assertEquals("ANTERIOR", PriceVariantResolver.forTooth(ProcedureType.ENDO_REtreatment, 11))
        assertEquals("PREMOLAR", PriceVariantResolver.forTooth(ProcedureType.ENDO_REtreatment, 24))
        assertEquals("MOLAR", PriceVariantResolver.forTooth(ProcedureType.ENDO_REtreatment, 36))
    }

    @Test
    fun indirectRestorationUsesItsMaterial() {
        val details = ProcedureDetails.RestorativeIndirectDetails(material = ProsthoMaterial.EMAX)
        assertEquals("EMAX", PriceVariantResolver.forDetails(ProcedureType.INLAY, 26, details))
        assertEquals(1, PriceVariantResolver.unitsForDetails(details))
    }

    @Test
    fun unitsFollowTheDetails() {
        val bridge = ProcedureDetails.ProsthodonticDetails(
            units = listOf(
                com.aoclinic.domain.ProsthoUnit(toothNumber = 14),
                com.aoclinic.domain.ProsthoUnit(toothNumber = 15),
                com.aoclinic.domain.ProsthoUnit(toothNumber = 16)
            )
        )
        assertEquals(3, PriceVariantResolver.unitsForDetails(bridge))
        assertEquals(1, PriceVariantResolver.unitsForDetails(ProcedureDetails.FillingDetails()))
    }
}
