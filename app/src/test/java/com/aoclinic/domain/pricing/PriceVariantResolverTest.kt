package com.aoclinic.domain.pricing

import com.aoclinic.domain.ProcedureType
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
}
