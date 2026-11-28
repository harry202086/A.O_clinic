package com.aoclinic.clinical

import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.*
import com.aoclinic.ui.components.map.*
import org.junit.Assert.*
import org.junit.Test

class ClinicalMapRendererTest {

    @Test
    fun test1_FdiToothMapping_CorrectAnatomyAndOrientation() {
        // Upper Permanent Teeth
        assertEquals(ToothAnatomyType.INCISOR, ClinicalMapVisualStateResolver.resolveAnatomyType(11))
        assertEquals(ToothAnatomyType.CANINE, ClinicalMapVisualStateResolver.resolveAnatomyType(13))
        assertEquals(ToothAnatomyType.PREMOLAR, ClinicalMapVisualStateResolver.resolveAnatomyType(14))
        assertEquals(ToothAnatomyType.MOLAR, ClinicalMapVisualStateResolver.resolveAnatomyType(16))
        assertEquals(ToothOrientation.MAXILLARY_UPPER, ClinicalMapVisualStateResolver.resolveOrientation(16))

        // Lower Permanent Teeth
        assertEquals(ToothAnatomyType.INCISOR, ClinicalMapVisualStateResolver.resolveAnatomyType(31))
        assertEquals(ToothAnatomyType.CANINE, ClinicalMapVisualStateResolver.resolveAnatomyType(33))
        assertEquals(ToothAnatomyType.PREMOLAR, ClinicalMapVisualStateResolver.resolveAnatomyType(34))
        assertEquals(ToothAnatomyType.MOLAR, ClinicalMapVisualStateResolver.resolveAnatomyType(36))
        assertEquals(ToothOrientation.MANDIBULAR_LOWER, ClinicalMapVisualStateResolver.resolveOrientation(36))
    }

    @Test
    fun test2_BridgeVisualResolver_AssignsRolesAndBuildsSpanOverlay() {
        val details = ProcedureDetails.ProsthodonticDetails(
            material = ProsthoMaterial.ZIRCONIA,
            shade = "A2",
            units = listOf(
                ProsthoUnit(toothNumber = 13, role = UnitRole.ABUTMENT, isPrepared = true),
                ProsthoUnit(toothNumber = 14, role = UnitRole.PONTIC, isPrepared = false),
                ProsthoUnit(toothNumber = 15, role = UnitRole.ABUTMENT, isPrepared = true)
            )
        )
        val record = ToothRecordEntity(
            id = "TR_BRIDGE_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 13,
            procedureType = ProcedureType.BRIDGE,
            status = RecordStatus.ACTIVE,
            detailsJson = ProcedureSerializer.encode(details),
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(record))
        val (stateMap, overlays) = ClinicalMapVisualStateResolver.resolve(representations, listOf(13, 14, 15))

        assertEquals(1, overlays.bridgeSpans.size)
        val spanOverlay = overlays.bridgeSpans.first()
        assertEquals(listOf(13, 14, 15), spanOverlay.spanTeeth)
        assertEquals(UnitRole.ABUTMENT, spanOverlay.unitRoles[13])
        assertEquals(UnitRole.PONTIC, spanOverlay.unitRoles[14])
        assertEquals(UnitRole.ABUTMENT, spanOverlay.unitRoles[15])

        val t13 = stateMap[13]!!
        val t14 = stateMap[14]!!
        val t15 = stateMap[15]!!

        assertEquals(UnitRole.ABUTMENT, t13.unitRole)
        assertEquals(UnitRole.PONTIC, t14.unitRole)
        assertEquals(UnitRole.ABUTMENT, t15.unitRole)
        assertEquals(VisualClinicalStatus.ACTIVE, t13.status)
        assertEquals(VisualClinicalStatus.ACTIVE, t14.status)
        assertEquals(VisualClinicalStatus.ACTIVE, t15.status)
    }

    @Test
    fun test3_SurfaceOverlayResolver_PreservesFacetSubPolygons() {
        val details = ProcedureDetails.FillingDetails(
            material = FillingMaterial.COMPOSITE,
            surfaces = listOf("M", "O", "D")
        )
        val record = ToothRecordEntity(
            id = "TR_FILL_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 36,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.COMPLETED,
            detailsJson = ProcedureSerializer.encode(details),
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(record))
        val (stateMap, _) = ClinicalMapVisualStateResolver.resolve(representations, listOf(36))

        val t36 = stateMap[36]!!
        assertEquals(VisualClinicalStatus.COMPLETED, t36.status)
        assertEquals(listOf("M", "O", "D"), t36.surfaces)
    }

    @Test
    fun test4_CompleteDentureAndRpdArchOverlays_PreservesExplicitArchDesignations() {
        val dentureDetails = ProcedureDetails.ProsthodonticDetails(
            material = ProsthoMaterial.ACRYLIC,
            arch = "UPPER"
        )
        val dentureRecord = ToothRecordEntity(
            id = "TR_DENTURE_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 11,
            procedureType = ProcedureType.COMPLETE_DENTURE,
            status = RecordStatus.COMPLETED,
            detailsJson = ProcedureSerializer.encode(dentureDetails),
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(dentureRecord))
        val (_, overlays) = ClinicalMapVisualStateResolver.resolve(representations, listOf(11, 12, 13))

        assertEquals(1, overlays.dentures.size)
        assertEquals("UPPER", overlays.dentures.first().arch)
        assertEquals(VisualClinicalStatus.COMPLETED, overlays.dentures.first().status)
    }

    @Test
    fun test5_VisualStatusResolver_CorrectlyDistinguishesStates() {
        assertEquals(VisualClinicalStatus.PLANNED, ClinicalMapVisualStateResolver.resolveVisualStatus(RecordStatus.PROPOSED))
        assertEquals(VisualClinicalStatus.ACTIVE, ClinicalMapVisualStateResolver.resolveVisualStatus(RecordStatus.ACTIVE))
        assertEquals(VisualClinicalStatus.COMPLETED, ClinicalMapVisualStateResolver.resolveVisualStatus(RecordStatus.COMPLETED))
        assertEquals(VisualClinicalStatus.EXISTING, ClinicalMapVisualStateResolver.resolveVisualStatus(RecordStatus.EXISTING))
    }

    @Test
    fun test6_FallbackRepresentation_ProducesSafeAnchorOnlyVisualState() {
        val legacyRecord = ToothRecordEntity(
            id = "TR_LEGACY_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 24,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.ACTIVE,
            detailsJson = "{}", // Empty
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(legacyRecord))
        val (stateMap, overlays) = ClinicalMapVisualStateResolver.resolve(representations, listOf(24))

        val t24 = stateMap[24]!!
        assertEquals(VisualClinicalStatus.ACTIVE, t24.status)
        assertEquals(ToothAnatomyType.PREMOLAR, t24.anatomyType)
        assertTrue(overlays.bridgeSpans.isEmpty())
        assertTrue(overlays.rpdArchs.isEmpty())
    }
}
