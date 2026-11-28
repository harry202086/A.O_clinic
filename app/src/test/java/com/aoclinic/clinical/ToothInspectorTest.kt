package com.aoclinic.clinical

import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.components.map.ToothInspectorIndex
import org.junit.Assert.*
import org.junit.Test

class ToothInspectorTest {

    @Test
    fun test1_ToothIndexing_FindsAllRepresentationsAffectingTargetTooth() {
        val bridgeDetails = ProcedureDetails.ProsthodonticDetails(
            units = listOf(
                ProsthoUnit(toothNumber = 13, role = UnitRole.ABUTMENT),
                ProsthoUnit(toothNumber = 14, role = UnitRole.PONTIC),
                ProsthoUnit(toothNumber = 15, role = UnitRole.ABUTMENT)
            )
        )
        val bridgeRecord = ToothRecordEntity(
            id = "TR_BRIDGE_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 13,
            procedureType = ProcedureType.BRIDGE,
            status = RecordStatus.ACTIVE,
            detailsJson = ProcedureSerializer.encode(bridgeDetails),
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(bridgeRecord))

        // Query tooth 14 (Pontic unit, not the anchor tooth 13)
        val repsFor14 = ToothInspectorIndex.findRepresentationsForTooth(14, representations)

        assertEquals(1, repsFor14.size)
        assertEquals("TR_BRIDGE_1", repsFor14.first().recordId)
        assertEquals(ProcedureType.BRIDGE, repsFor14.first().procedureType)
    }

    @Test
    fun test2_BridgePonticMember_InspectorReceivesPonticRoleAndSpan() {
        val bridgeDetails = ProcedureDetails.ProsthodonticDetails(
            material = ProsthoMaterial.ZIRCONIA,
            shade = "A2",
            units = listOf(
                ProsthoUnit(toothNumber = 13, role = UnitRole.ABUTMENT),
                ProsthoUnit(toothNumber = 14, role = UnitRole.PONTIC),
                ProsthoUnit(toothNumber = 15, role = UnitRole.ABUTMENT)
            )
        )
        val bridgeRecord = ToothRecordEntity(
            id = "TR_BRIDGE_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 13,
            procedureType = ProcedureType.BRIDGE,
            status = RecordStatus.ACTIVE,
            detailsJson = ProcedureSerializer.encode(bridgeDetails),
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(bridgeRecord))
        val repsFor14 = ToothInspectorIndex.findRepresentationsForTooth(14, representations)

        val rep14 = repsFor14.first()
        val unit14 = rep14.spanUnits.find { it.toothNumber == 14 }

        assertNotNull(unit14)
        assertEquals(UnitRole.PONTIC, unit14!!.role)
        assertEquals(listOf(13, 14, 15), rep14.spanUnits.map { it.toothNumber })
    }

    @Test
    fun test3_RpdMissingToothMember_InspectorFindsRpdRelationship() {
        val rpdDetails = ProcedureDetails.RpdDetails(
            kennedyClass = "Class I",
            missingTeeth = listOf(18, 16, 26, 28),
            restTeeth = listOf(15, 25),
            clasps = listOf(15, 25)
        )
        val rpdRecord = ToothRecordEntity(
            id = "TR_RPD_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 14,
            procedureType = ProcedureType.RPD,
            status = RecordStatus.ACTIVE,
            detailsJson = ProcedureSerializer.encode(rpdDetails),
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(rpdRecord))
        val repsFor16 = ToothInspectorIndex.findRepresentationsForTooth(16, representations)

        assertEquals(1, repsFor16.size)
        val rep16 = repsFor16.first()
        assertTrue(rep16.missingTeeth.contains(16))
        assertEquals("Class I", rep16.kennedyClass)
    }

    @Test
    fun test4_SurfaceRestoration_PreservesSurfacesForInspector() {
        val fillingDetails = ProcedureDetails.FillingDetails(
            material = FillingMaterial.COMPOSITE,
            surfaces = listOf("M", "O", "D")
        )
        val fillingRecord = ToothRecordEntity(
            id = "TR_FILL_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 36,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.COMPLETED,
            detailsJson = ProcedureSerializer.encode(fillingDetails),
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(fillingRecord))
        val repsFor36 = ToothInspectorIndex.findRepresentationsForTooth(36, representations)

        assertEquals(1, repsFor36.size)
        assertEquals(listOf("M", "O", "D"), repsFor36.first().surfaces)
    }

    @Test
    fun test5_LegacyAnchorRecord_InspectorShowsKnownAnchorOnly() {
        val legacyRecord = ToothRecordEntity(
            id = "TR_LEGACY_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 24,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.ACTIVE,
            detailsJson = "{}",
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(legacyRecord))
        val repsFor24 = ToothInspectorIndex.findRepresentationsForTooth(24, representations)

        assertEquals(1, repsFor24.size)
        val rep24 = repsFor24.first()
        assertTrue(rep24.isFallbackRepresentation)
        assertEquals(24, rep24.anchorTooth)
    }

    @Test
    fun test6_MultipleProceduresAffectingOneTooth_InspectorIndexesInChronologicalOrder() {
        val rctDetails = ProcedureDetails.RctDetails()
        val rctRecord = ToothRecordEntity(
            id = "TR_RCT_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 36,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.COMPLETED,
            detailsJson = ProcedureSerializer.encode(rctDetails),
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val crownDetails = ProcedureDetails.ProsthodonticDetails(
            units = listOf(ProsthoUnit(toothNumber = 36, role = UnitRole.ABUTMENT))
        )
        val crownRecord = ToothRecordEntity(
            id = "TR_CROWN_1",
            visitId = "VIS_2",
            clinicId = "CL_1",
            toothNumber = 36,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.ACTIVE,
            detailsJson = ProcedureSerializer.encode(crownDetails),
            creationTimestamp = 2000L,
            updatedAt = 2000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(rctRecord, crownRecord))
        val repsFor36 = ToothInspectorIndex.findRepresentationsForTooth(36, representations)

        assertEquals(2, repsFor36.size)
        // Reverse chronological order (latest first)
        assertEquals("TR_CROWN_1", repsFor36[0].recordId)
        assertEquals("TR_RCT_1", repsFor36[1].recordId)
    }
}
