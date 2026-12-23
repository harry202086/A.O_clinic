package com.aoclinic.domain

import org.junit.Assert.*
import org.junit.Test

class ProcedureTypeCatalogTest {

    @Test
    fun testProcedureTypeCatalog() {
        assertEquals(36, ProcedureTypeCatalog.offeredTypes.size)
        assertTrue(ProcedureTypeCatalog.offeredTypes.contains(ProcedureType.FILLING))
        assertTrue(ProcedureTypeCatalog.offeredTypes.contains(ProcedureType.RCT))
        assertTrue(ProcedureTypeCatalog.offeredTypes.contains(ProcedureType.IMPLANT_PLACEMENT))

        assertFalse(ProcedureTypeCatalog.offeredTypes.contains(ProcedureType.DRUG_PRESCRIPTION))
        assertFalse(ProcedureTypeCatalog.offeredTypes.contains(ProcedureType.OTHER))
        assertFalse(ProcedureTypeCatalog.offeredTypes.contains(ProcedureType.CARIES))
        assertFalse(ProcedureTypeCatalog.offeredTypes.contains(ProcedureType.FOLLOW_UP))
        assertFalse(ProcedureTypeCatalog.offeredTypes.contains(ProcedureType.BIOPSY))
        assertFalse(ProcedureTypeCatalog.offeredTypes.contains(ProcedureType.GUM_GRAFT))
        assertFalse(ProcedureTypeCatalog.offeredTypes.contains(ProcedureType.TMJ_THERAPY))

        assertEquals(
            ProcedureType.entries.size,
            ProcedureTypeCatalog.offeredTypes.size + ProcedureTypeCatalog.notOfferedTypes.size
        )
    }
}
