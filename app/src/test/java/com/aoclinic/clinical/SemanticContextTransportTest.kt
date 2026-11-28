package com.aoclinic.clinical

import com.aoclinic.domain.*
import org.junit.Assert.*
import org.junit.Test

class SemanticContextTransportTest {

    @Test
    fun test1_ClinicalContextRegistry_RegisterAndRetrieveWithConsumption() {
        val registry = ClinicalContextRegistry()
        val context = ClinicalSemanticContext(
            type = SemanticContextType.TOOTH_SPAN,
            anchorTooth = 13,
            targetTeeth = listOf(13, 14, 15)
        )

        val contextId = registry.register("CLINIC_1", "PATIENT_1", context)
        assertNotNull(contextId)
        assertTrue(contextId.isNotBlank())

        // First retrieval succeeds and consumes entry
        val retrieved = registry.retrieve("CLINIC_1", "PATIENT_1", contextId)
        assertNotNull(retrieved)
        assertEquals(SemanticContextType.TOOTH_SPAN, retrieved!!.type)
        assertEquals(listOf(13, 14, 15), retrieved.targetTeeth)

        // Second retrieval returns null (consumed/removed)
        val secondRetrieve = registry.retrieve("CLINIC_1", "PATIENT_1", contextId)
        assertNull("Context must be consumed and removed upon retrieval", secondRetrieve)
    }

    @Test
    fun test2_ClinicalContextRegistry_EnforcesTenantAndPatientIsolation() {
        val registry = ClinicalContextRegistry()
        val context = ClinicalSemanticContext(
            type = SemanticContextType.TOOTH,
            anchorTooth = 14,
            targetTeeth = listOf(14)
        )

        val contextId = registry.register("CLINIC_1", "PATIENT_1", context)

        // Attempt retrieval with wrong clinicId
        val wrongClinic = registry.retrieve("CLINIC_2", "PATIENT_1", contextId)
        assertNull("Context must not leak across clinics", wrongClinic)

        // Re-register for test isolation
        val contextId2 = registry.register("CLINIC_1", "PATIENT_1", context)
        // Attempt retrieval with wrong patientId
        val wrongPatient = registry.retrieve("CLINIC_1", "PATIENT_2", contextId2)
        assertNull("Context must not leak across patients", wrongPatient)
    }

    @Test
    fun test3_BridgeSpanContextTransport_PreservesSpanWithoutRoleInference() {
        val semanticContext = ClinicalSemanticContext(
            type = SemanticContextType.TOOTH_SPAN,
            anchorTooth = 13,
            targetTeeth = listOf(13, 14, 15)
        )
        val registry = ClinicalContextRegistry()
        val contextId = registry.register("C1", "P1", semanticContext)

        val resolved = registry.retrieve("C1", "P1", contextId)
        assertNotNull(resolved)
        assertEquals(SemanticContextType.TOOTH_SPAN, resolved!!.type)
        assertEquals(13, resolved.anchorTooth)
        assertEquals(listOf(13, 14, 15), resolved.targetTeeth)
        assertNull(resolved.arch)
    }

    @Test
    fun test4_CompleteDentureExplicitArchTransport_PreservesUpperAndLower() {
        val upperContext = ClinicalSemanticContext(
            type = SemanticContextType.ARCH,
            arch = "UPPER"
        )
        val lowerContext = ClinicalSemanticContext(
            type = SemanticContextType.ARCH,
            arch = "LOWER"
        )

        val registry = ClinicalContextRegistry()
        val idUp = registry.register("C1", "P1", upperContext)
        val idLow = registry.register("C1", "P1", lowerContext)

        val resUp = registry.retrieve("C1", "P1", idUp)
        val resLow = registry.retrieve("C1", "P1", idLow)

        assertEquals("UPPER", resUp!!.arch)
        assertEquals("LOWER", resLow!!.arch)
    }
}
