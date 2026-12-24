package com.aoclinic.domain

import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.domain.pricing.MissingPricePrompt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class MissingPricePromptTest {

    @Test
    fun testShouldAsk() {
        // True only for no price (hasPrice = false), no override (override = null), and chosen type (selectionChosen = true)
        assertTrue(MissingPricePrompt.shouldAsk(hasPriceForSelection = false, override = null, selectionChosen = true))

        // False when price row exists
        assertFalse(MissingPricePrompt.shouldAsk(hasPriceForSelection = true, override = null, selectionChosen = true))

        // False when override exists even with no price row
        assertFalse(MissingPricePrompt.shouldAsk(hasPriceForSelection = false, override = 200.0, selectionChosen = true))

        // False when nothing was chosen
        assertFalse(MissingPricePrompt.shouldAsk(hasPriceForSelection = false, override = null, selectionChosen = false))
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
