package com.aoclinic.domain

import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.domain.pricing.MissingPricePrompt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class MissingPricePromptTest {

    @Test
    fun testHasPricedVariant() {
        val variants = listOf("SURGICAL" to 0.0, "DEFAULT" to 400.0)

        // False for null key
        assertFalse(MissingPricePrompt.hasPricedVariant(variants, null))

        // False when matching row holds 0.0
        assertFalse(MissingPricePrompt.hasPricedVariant(variants, "SURGICAL"))

        // True when matching row holds 400.0
        assertTrue(MissingPricePrompt.hasPricedVariant(variants, "DEFAULT"))
    }

    @Test
    fun testShouldAsk() {
        // False when priced variant exists
        assertFalse(MissingPricePrompt.shouldAsk(hasPricedVariant = true, savedCost = null, override = null, selectionChosen = true))

        // False when record carries saved cost of 375.0 even with no price row
        assertFalse(MissingPricePrompt.shouldAsk(hasPricedVariant = false, savedCost = 375.0, override = null, selectionChosen = true))

        // False when override of 200.0 is present
        assertFalse(MissingPricePrompt.shouldAsk(hasPricedVariant = false, savedCost = null, override = 200.0, selectionChosen = true))

        // False when nothing was chosen
        assertFalse(MissingPricePrompt.shouldAsk(hasPricedVariant = false, savedCost = null, override = null, selectionChosen = false))

        // True only when type is chosen and every one of the three answers is absent or zero (0.0)
        assertTrue(MissingPricePrompt.shouldAsk(hasPricedVariant = false, savedCost = null, override = null, selectionChosen = true))
        assertTrue(MissingPricePrompt.shouldAsk(hasPricedVariant = false, savedCost = 0.0, override = 0.0, selectionChosen = true))

        // Explicit zero-row case: 0.0 row (hasPricedVariant = false) plus no saved cost (or 0.0) and no override must ask
        assertTrue(MissingPricePrompt.shouldAsk(hasPricedVariant = false, savedCost = 0.0, override = null, selectionChosen = true))
    }

    @Test
    fun testProcedureTypeFor() {
        assertEquals(ProcedureType.FILLING, MissingPricePrompt.procedureTypeFor(null, ProcedureDetails.FillingDetails()))
        assertEquals(ProcedureType.EXTRACTION, MissingPricePrompt.procedureTypeFor(null, ProcedureDetails.ExtractionDetails()))
        assertEquals(ProcedureType.CROWN, MissingPricePrompt.procedureTypeFor(ProcedureType.CROWN, ProcedureDetails.FillingDetails()))
        assertNull(MissingPricePrompt.procedureTypeFor(null, ProcedureDetails.ScalingDetails()))
    }

    @Test
    fun testPriceListRowNew() {
        val row = MissingPricePrompt.priceListRow(
            clinicId = "clinic-A",
            type = ProcedureType.EXTRACTION,
            priceKey = "SURGICAL",
            label = "Surgical Extraction",
            price = 375.0,
            existing = null
        )
        assertEquals("clinic-A", row.clinicId)
        assertEquals(ProcedureType.EXTRACTION, row.procedureType)
        assertEquals("SURGICAL", row.variant)
        assertEquals("Surgical Extraction", row.label)
        assertEquals(375.0, row.price, 0.001)
    }

    @Test
    fun testPriceListRowExisting() {
        val existing = PriceListEntity(
            id = "row-1",
            clinicId = "clinic-A",
            procedureType = ProcedureType.EXTRACTION,
            variant = "SURGICAL",
            label = "Old Label",
            price = 250.0,
            updatedAt = 1000L
        )
        val updated = MissingPricePrompt.priceListRow(
            clinicId = "clinic-A",
            type = ProcedureType.EXTRACTION,
            priceKey = "SURGICAL",
            label = "New Label",
            price = 375.0,
            existing = existing
        )
        assertEquals("row-1", updated.id)
        assertEquals("clinic-A", updated.clinicId)
        assertEquals("New Label", updated.label)
        assertEquals(375.0, updated.price, 0.001)
        assertTrue(updated.updatedAt > 1000L)
    }

    @Test
    fun testWriteDefaultPrice() = runBlocking {
        val success = MissingPricePrompt.writeDefaultPrice {
            // normal block
        }
        assertTrue(success)

        val failure = MissingPricePrompt.writeDefaultPrice {
            throw RuntimeException("DB error")
        }
        assertFalse(failure)
    }
}
