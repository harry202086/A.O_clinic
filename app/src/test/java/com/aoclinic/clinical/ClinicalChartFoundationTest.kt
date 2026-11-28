package com.aoclinic.clinical

import com.aoclinic.domain.anatomy.FdiAnatomyRegistry
import com.aoclinic.ui.components.map.*
import com.aoclinic.domain.*
import org.junit.Assert.*
import org.junit.Test

class ClinicalChartFoundationTest {

    @Test
    fun test1_FdiMappingAndOrientations() {
        val spec11 = FdiAnatomyRegistry.getSpec(11)
        assertEquals(11, spec11.toothNumber)
        assertEquals(ToothAnatomyType.INCISOR, spec11.anatomyType)
        assertEquals(ToothOrientation.MAXILLARY_UPPER, spec11.orientation)
        assertEquals(1, spec11.quadrant)
        assertFalse(spec11.isDeciduous)

        val spec36 = FdiAnatomyRegistry.getSpec(36)
        assertEquals(36, spec36.toothNumber)
        assertEquals(ToothAnatomyType.MOLAR, spec36.anatomyType)
        assertEquals(ToothOrientation.MANDIBULAR_LOWER, spec36.orientation)
        assertEquals(3, spec36.quadrant)
        assertFalse(spec36.isDeciduous)

        val specDeciduous = FdiAnatomyRegistry.getSpec(85)
        assertEquals(85, specDeciduous.toothNumber)
        assertEquals(ToothAnatomyType.MOLAR, specDeciduous.anatomyType)
        assertEquals(ToothOrientation.MANDIBULAR_LOWER, specDeciduous.orientation)
        assertEquals(8, specDeciduous.quadrant)
        assertTrue(specDeciduous.isDeciduous)
    }

    @Test
    fun test2_VisualStateResolver_SharesAnatomicalFoundation() {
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
        assertEquals(ToothAnatomyType.MOLAR, state36!!.anatomyType)
        assertEquals(ToothOrientation.MANDIBULAR_LOWER, state36.orientation)
        assertEquals(VisualClinicalStatus.COMPLETED, state36.status)
        assertEquals(listOf("O"), state36.surfaces)
    }

    @Test
    fun test3_ClinicalStateOverlaySeparation_AnatomyStaysConstant() {
        val spec = FdiAnatomyRegistry.getSpec(14)
        val baseType = spec.anatomyType
        val baseOrientation = spec.orientation

        val states = listOf(
            VisualClinicalStatus.EXISTING,
            VisualClinicalStatus.PLANNED,
            VisualClinicalStatus.ACTIVE,
            VisualClinicalStatus.COMPLETED,
            VisualClinicalStatus.FINDING
        )

        for (status in states) {
            val visualState = ToothVisualState(
                toothNumber = 14,
                anatomyType = baseType,
                orientation = baseOrientation,
                status = status
            )
            assertEquals(baseType, visualState.anatomyType)
            assertEquals(baseOrientation, visualState.orientation)
        }
    }

    @Test
    fun test4_MultiToothSpanAndArchPreservation() {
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
