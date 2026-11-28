package com.aoclinic.clinical

import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.*
import org.junit.Assert.*
import org.junit.Test

class ClinicalRepresentationTest {

    @Test
    fun test1_BridgeRepresentationPreservesExplicitRolesAndSpanWithoutInference() {
        val details = ProcedureDetails.ProsthodonticDetails(
            material = ProsthoMaterial.ZIRCONIA,
            shade = "A2",
            units = listOf(
                ProsthoUnit(toothNumber = 13, role = UnitRole.ABUTMENT, isPrepared = true),
                ProsthoUnit(toothNumber = 14, role = UnitRole.PONTIC, isPrepared = false),
                ProsthoUnit(toothNumber = 15, role = UnitRole.ABUTMENT, isPrepared = true)
            ),
            ponticDesign = "Modified Ridge Lap"
        )
        val record = ToothRecordEntity(
            id = "TR_BRIDGE_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 13, // Anchor
            procedureType = ProcedureType.BRIDGE,
            status = RecordStatus.ACTIVE,
            detailsJson = ProcedureSerializer.encode(details),
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(record))
        assertEquals(1, representations.size)

        val bridgeRep = representations.first()
        assertEquals("TR_BRIDGE_1", bridgeRep.recordId)
        assertEquals(13, bridgeRep.anchorTooth)
        assertEquals(SemanticContextType.TOOTH_SPAN, bridgeRep.context.type)
        assertEquals(listOf(13, 14, 15), bridgeRep.context.targetTeeth)
        assertEquals(3, bridgeRep.spanUnits.size)

        assertEquals(13, bridgeRep.spanUnits[0].toothNumber)
        assertEquals(UnitRole.ABUTMENT, bridgeRep.spanUnits[0].role)

        assertEquals(14, bridgeRep.spanUnits[1].toothNumber)
        assertEquals(UnitRole.PONTIC, bridgeRep.spanUnits[1].role)

        assertEquals(15, bridgeRep.spanUnits[2].toothNumber)
        assertEquals(UnitRole.ABUTMENT, bridgeRep.spanUnits[2].role)

        assertFalse("Bridge with explicit units is not a fallback", bridgeRep.isFallbackRepresentation)
    }

    @Test
    fun test2_RpdRepresentationPreservesMissingRestAndClaspTeeth() {
        val details = ProcedureDetails.RpdDetails(
            design = "Kennedy Class I",
            kennedyClass = "Class I",
            teethPresent = listOf(17, 15, 14, 13, 12, 11, 21, 22, 23, 24, 25, 27),
            missingTeeth = listOf(18, 16, 26, 28),
            restTeeth = listOf(15, 25),
            clasps = listOf(15, 25),
            frameworkMaterial = "CrCo",
            teethShade = "A3"
        )
        val record = ToothRecordEntity(
            id = "TR_RPD_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 14,
            procedureType = ProcedureType.RPD,
            status = RecordStatus.ACTIVE,
            detailsJson = ProcedureSerializer.encode(details),
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(record))
        assertEquals(1, representations.size)

        val rpdRep = representations.first()
        assertEquals(SemanticContextType.ARCH, rpdRep.context.type)
        assertEquals(listOf(18, 16, 26, 28), rpdRep.missingTeeth)
        assertEquals(listOf(15, 25), rpdRep.restTeeth)
        assertEquals(listOf(15, 25), rpdRep.clasps)
        assertEquals("CrCo", rpdRep.frameworkMaterial)
        assertEquals("Class I", rpdRep.kennedyClass)
        assertFalse(rpdRep.isFallbackRepresentation)
    }

    @Test
    fun test3_CompleteDenturePreservesExplicitArch() {
        val details = ProcedureDetails.ProsthodonticDetails(
            material = ProsthoMaterial.ACRYLIC,
            shade = "A2",
            arch = "UPPER"
        )
        val record = ToothRecordEntity(
            id = "TR_DENTURE_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 11,
            procedureType = ProcedureType.COMPLETE_DENTURE,
            status = RecordStatus.COMPLETED,
            detailsJson = ProcedureSerializer.encode(details),
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(record))
        assertEquals(1, representations.size)

        val dentureRep = representations.first()
        assertEquals(SemanticContextType.ARCH, dentureRep.context.type)
        assertEquals("UPPER", dentureRep.arch)
        assertEquals("Acrylic", dentureRep.material)
        assertFalse(dentureRep.isFallbackRepresentation)
    }

    @Test
    fun test4_FillingPreservesSurfaces() {
        val details = ProcedureDetails.FillingDetails(
            material = FillingMaterial.COMPOSITE,
            shade = "A2",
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
        assertEquals(1, representations.size)

        val fillRep = representations.first()
        assertEquals(SemanticContextType.SURFACE, fillRep.context.type)
        assertEquals(listOf("M", "O", "D"), fillRep.surfaces)
        assertEquals("Composite", fillRep.material)
        assertFalse(fillRep.isFallbackRepresentation)
    }

    @Test
    fun test5_EndodonticPreservesRootAndCanalHierarchy() {
        val details = ProcedureDetails.RctDetails(
            rootCanals = listOf(
                ProcedureDetails.RctDetails.RootCanalConfig(
                    rootName = "Mesial Root",
                    canals = listOf(
                        ProcedureDetails.RctDetails.Canal("MB", workingLengthMm = "21.5", obturated = true),
                        ProcedureDetails.RctDetails.Canal("ML", workingLengthMm = "21.0", obturated = true)
                    )
                ),
                ProcedureDetails.RctDetails.RootCanalConfig(
                    rootName = "Distal Root",
                    canals = listOf(
                        ProcedureDetails.RctDetails.Canal("D", workingLengthMm = "22.0", obturated = true)
                    )
                )
            )
        )
        val record = ToothRecordEntity(
            id = "TR_RCT_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 36,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.COMPLETED,
            detailsJson = ProcedureSerializer.encode(details),
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(record))
        assertEquals(1, representations.size)

        val rctRep = representations.first()
        assertEquals(SemanticContextType.TOOTH, rctRep.context.type)
        assertEquals(2, rctRep.rootCanals.size)

        assertEquals("Mesial Root", rctRep.rootCanals[0].rootName)
        assertEquals(2, rctRep.rootCanals[0].canals.size)
        assertEquals("MB", rctRep.rootCanals[0].canals[0].name)
        assertEquals("21.5", rctRep.rootCanals[0].canals[0].workingLengthMm)
        assertTrue(rctRep.rootCanals[0].canals[0].obturated)

        assertEquals("Distal Root", rctRep.rootCanals[1].rootName)
        assertEquals(1, rctRep.rootCanals[1].canals.size)
        assertEquals("D", rctRep.rootCanals[1].canals[0].name)
    }

    @Test
    fun test6_LegacyEmptyDetailsProducesSafeAnchorOnlyFallback() {
        val record = ToothRecordEntity(
            id = "TR_LEGACY_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 24,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.ACTIVE,
            detailsJson = "{}", // Empty legacy details
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(record))
        assertEquals(1, representations.size)

        val legacyRep = representations.first()
        assertEquals(24, legacyRep.anchorTooth)
        assertEquals(SemanticContextType.TOOTH, legacyRep.context.type)
        assertEquals(listOf(24), legacyRep.context.targetTeeth)
        assertTrue("Legacy empty details must flag isFallbackRepresentation = true", legacyRep.isFallbackRepresentation)
    }

    @Test
    fun test7_ForbiddenInference_NoRoleOrArchFabricatedWhenMissing() {
        // Denture record with blank arch
        val dentureNoArchDetails = ProcedureDetails.ProsthodonticDetails(
            material = ProsthoMaterial.ACRYLIC,
            shade = "A2",
            arch = "" // Missing!
        )
        val record = ToothRecordEntity(
            id = "TR_NO_ARCH_1",
            visitId = "VIS_1",
            clinicId = "CL_1",
            toothNumber = 11,
            procedureType = ProcedureType.COMPLETE_DENTURE,
            status = RecordStatus.ACTIVE,
            detailsJson = ProcedureSerializer.encode(dentureNoArchDetails),
            creationTimestamp = 1000L,
            updatedAt = 1000L
        )

        val representations = ClinicalRepresentationBuilder.build(listOf(record))
        assertEquals(1, representations.size)

        val rep = representations.first()
        assertNull("Arch must NOT be fabricated from tooth number alone if missing in details", rep.arch)
        assertTrue("Missing explicit arch must trigger fallback representation", rep.isFallbackRepresentation)
    }
}
