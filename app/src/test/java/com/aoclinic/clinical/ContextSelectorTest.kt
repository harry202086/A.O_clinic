package com.aoclinic.clinical

import com.aoclinic.domain.*
import org.junit.Assert.*
import org.junit.Test

class ContextSelectorTest {

    @Test
    fun test1_ProcedureContextPolicy_ValidContextTypesForProcedures() {
        val crownContexts = ProcedureContextPolicy.getValidContextTypes(ProcedureType.CROWN)
        assertTrue(crownContexts.contains(SemanticContextType.TOOTH))

        val bridgeContexts = ProcedureContextPolicy.getValidContextTypes(ProcedureType.BRIDGE)
        assertTrue(bridgeContexts.contains(SemanticContextType.TOOTH_SPAN))

        val dentureContexts = ProcedureContextPolicy.getValidContextTypes(ProcedureType.COMPLETE_DENTURE)
        assertTrue(dentureContexts.contains(SemanticContextType.ARCH))

        val extractionContexts = ProcedureContextPolicy.getValidContextTypes(ProcedureType.EXTRACTION)
        assertTrue(extractionContexts.contains(SemanticContextType.SELECTED_TEETH))
    }

    @Test
    fun test2_ProcedureContextPolicy_CreateContextForBridge_ProducesToothSpanWithoutRoleInference() {
        val selectedTeeth = listOf(15, 13, 14) // Unsorted input
        val context = ProcedureContextPolicy.createContext(ProcedureType.BRIDGE, selectedTeeth)

        assertEquals(SemanticContextType.TOOTH_SPAN, context.type)
        assertEquals(13, context.anchorTooth) // Sorted first anchor
        assertEquals(listOf(13, 14, 15), context.targetTeeth) // Sorted target span
        assertNull("No role inference should occur during selection", context.arch)
    }

    @Test
    fun test3_ProcedureContextPolicy_CreateContextForVeneer_ProducesSelectedTeeth() {
        val selectedTeeth = listOf(11, 21)
        val context = ProcedureContextPolicy.createContext(ProcedureType.VENEER, selectedTeeth)

        assertEquals(SemanticContextType.SELECTED_TEETH, context.type)
        assertEquals(11, context.anchorTooth)
        assertEquals(listOf(11, 21), context.targetTeeth)
    }

    @Test
    fun test4_ProcedureContextPolicy_CreateContextForCompleteDenture_ExplicitUpperAndLower() {
        val upperContext = ProcedureContextPolicy.createContext(ProcedureType.COMPLETE_DENTURE, emptyList(), explicitArch = "UPPER")
        assertEquals(SemanticContextType.ARCH, upperContext.type)
        assertEquals("UPPER", upperContext.arch)

        val lowerContext = ProcedureContextPolicy.createContext(ProcedureType.COMPLETE_DENTURE, emptyList(), explicitArch = "LOWER")
        assertEquals(SemanticContextType.ARCH, lowerContext.type)
        assertEquals("LOWER", lowerContext.arch)

        val unsuppliedContext = ProcedureContextPolicy.createContext(ProcedureType.COMPLETE_DENTURE, emptyList(), explicitArch = null)
        assertEquals(SemanticContextType.ARCH, unsuppliedContext.type)
        assertNull("No implicit UPPER fallback when explicitArch is null", unsuppliedContext.arch)
    }

    @Test
    fun test5_ProcedureContextPolicy_SingleToothSelection_ProducesToothContext() {
        val context = ProcedureContextPolicy.createContext(ProcedureType.CROWN, listOf(14))

        assertEquals(SemanticContextType.TOOTH, context.type)
        assertEquals(14, context.anchorTooth)
        assertEquals(listOf(14), context.targetTeeth)
    }
}
