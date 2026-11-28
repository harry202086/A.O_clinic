package com.aoclinic.clinical

import com.aoclinic.domain.anatomy.BiomathcodeToothGeometryRegistry
import com.aoclinic.ui.components.map.*
import com.aoclinic.domain.*
import org.junit.Assert.*
import org.junit.Test

class BiomathcodeGeometryIntegrationTest {

    @Test
    fun test1_BiomathcodeGeometryPresenceForPermanentFdiTeeth() {
        val fdiTeeth = listOf(
            11, 12, 13, 14, 15, 16, 17, 18,
            21, 22, 23, 24, 25, 26, 27, 28,
            31, 32, 33, 34, 35, 36, 37, 38,
            41, 42, 43, 44, 45, 46, 47, 48
        )

        for (toothNumber in fdiTeeth) {
            val geo = BiomathcodeToothGeometryRegistry.getGeometry(toothNumber)
            assertNotNull(geo)
            assertEquals(toothNumber, geo.toothNumber)
            assertFalse("Outline path must not be blank for tooth #$toothNumber", geo.outlinePath.isBlank())
            assertFalse("Shadow path must not be blank for tooth #$toothNumber", geo.shadowPath.isBlank())

            val bounds = BiomathcodeToothGeometryRegistry.calculateLocalBounds(geo)
            assertTrue("Local bounds width must be positive for tooth #$toothNumber", bounds.width > 0f)
            assertTrue("Local bounds height must be positive for tooth #$toothNumber", bounds.height > 0f)
            val svgXml = BiomathcodeToothGeometryRegistry.getOriginalSvgXml(toothNumber)
            assertTrue("SVG XML must contain svg tag for tooth #$toothNumber", svgXml.contains("<svg"))
            assertTrue("SVG XML must contain viewBox for tooth #$toothNumber", svgXml.contains("viewBox=\"0 0 "))
            assertTrue("SVG XML must contain g transform for tooth #$toothNumber", svgXml.contains("<g transform=\"translate("))
        }
    }

    @Test
    fun test2_VisualStateResolver_IntegratesBiomathcodeGeometryPipeline() {
        val allTeeth = listOf(11, 21, 36, 46)
        val representations = listOf(
            ClinicalProcedureRepresentation(
                recordId = "REC_1",
                visitId = "V_1",
                clinicId = "C_1",
                procedureType = ProcedureType.FILLING,
                status = RecordStatus.COMPLETED,
                creationTimestamp = 1000L,
                updatedAt = 1000L,
                anchorTooth = 36,
                context = ClinicalSemanticContext(SemanticContextType.TOOTH, anchorTooth = 36, targetTeeth = listOf(36)),
                surfaces = listOf("O")
            )
        )

        val (states, overlays) = ClinicalMapVisualStateResolver.resolve(representations, allTeeth)
        assertEquals(4, states.size)
        val state36 = states[36]
        assertNotNull(state36)
        assertEquals(VisualClinicalStatus.COMPLETED, state36!!.status)
        assertEquals(listOf("O"), state36.surfaces)
    }

    @Test
    fun test3_MultiToothSpanAndArchPreservationWithBiomathcodeGeometry() {
        val bridgeRep = ClinicalProcedureRepresentation(
            recordId = "BRIDGE_1",
            visitId = "V_1",
            clinicId = "C_1",
            procedureType = ProcedureType.BRIDGE,
            status = RecordStatus.ACTIVE,
            creationTimestamp = 1000L,
            updatedAt = 1000L,
            anchorTooth = 13,
            context = ClinicalSemanticContext(SemanticContextType.TOOTH_SPAN, anchorTooth = 13, targetTeeth = listOf(13, 14, 15)),
            spanUnits = listOf(
                UnitRepresentation(13, UnitRole.ABUTMENT),
                UnitRepresentation(14, UnitRole.PONTIC),
                UnitRepresentation(15, UnitRole.ABUTMENT)
            )
        )

        val allTeeth = listOf(13, 14, 15)
        val (states, overlays) = ClinicalMapVisualStateResolver.resolve(listOf(bridgeRep), allTeeth)

        assertEquals(1, overlays.bridgeSpans.size)
        assertEquals(listOf(13, 14, 15), overlays.bridgeSpans.first().spanTeeth)
        assertTrue(states.containsKey(13))
        assertTrue(states.containsKey(14))
        assertTrue(states.containsKey(15))
        assertEquals(UnitRole.ABUTMENT, states[13]?.unitRole)
        assertEquals(UnitRole.PONTIC, states[14]?.unitRole)
        assertEquals(UnitRole.ABUTMENT, states[15]?.unitRole)
    }
}
