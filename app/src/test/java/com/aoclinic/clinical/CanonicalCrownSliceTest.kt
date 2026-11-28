package com.aoclinic.clinical

import com.aoclinic.data.db.CanonicalCrownProcedureEntity
import com.aoclinic.domain.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class CanonicalCrownSliceTest {

    @Test
    fun test1_CrownCanonicalPayloadSerializationAndStructure() {
        val crownUnits = listOf(
            CrownUnit(tooth = 14, preparationState = "Prepared"),
            CrownUnit(tooth = 15, preparationState = "Prepared")
        )
        val payload = CrownPayload(
            material = "ZIRCONIA",
            units = crownUnits
        )
        val crownProcedure = CanonicalCrownProcedure(
            id = "CRN_1",
            patientId = "PAT_1",
            encounterId = "VIS_1",
            caseId = "CASE_1",
            clinicalContext = ClinicalSemanticContext(SemanticContextType.TOOTH_SPAN, anchorTooth = 14, targetTeeth = listOf(14, 15)),
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            payload = payload,
            version = 1L,
            logicalClock = 100L,
            sourceDeviceId = "DEVICE_1",
            createdAt = 1000L,
            updatedAt = 1000L
        )

        assertEquals("CRN_1", crownProcedure.id)
        assertEquals("PAT_1", crownProcedure.patientId)
        assertEquals("VIS_1", crownProcedure.encounterId)
        assertEquals("CASE_1", crownProcedure.caseId)
        assertEquals("ZIRCONIA", crownProcedure.payload.material)
        assertEquals(2, crownProcedure.payload.units.size)
        assertEquals(14, crownProcedure.payload.units[0].tooth)
        assertEquals("Prepared", crownProcedure.payload.units[0].preparationState)

        val payloadJson = Json.encodeToString(crownProcedure.payload)
        val decodedPayload = Json.decodeFromString<CrownPayload>(payloadJson)
        assertEquals("ZIRCONIA", decodedPayload.material)
        assertEquals(2, decodedPayload.units.size)
    }

    @Test
    fun test2_CanonicalCrownPersistenceEntityMapping() {
        val payload = CrownPayload(
            material = "E_MAX",
            units = listOf(CrownUnit(tooth = 21, preparationState = "Full Coverage"))
        )
        val payloadJson = Json.encodeToString(payload)

        val entity = CanonicalCrownProcedureEntity(
            id = "CRN_2",
            clinicId = "CLINIC_A",
            patientId = "PAT_2",
            visitId = "VIS_2",
            caseId = "CASE_2",
            contextJson = "{}",
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            crownPayloadJson = payloadJson,
            version = 1L,
            logicalClock = 10L,
            sourceDeviceId = "DEV_1",
            createdAt = 2000L,
            updatedAt = 2000L
        )

        assertEquals("CRN_2", entity.id)
        assertEquals("CLINIC_A", entity.clinicId)
        assertEquals("PAT_2", entity.patientId)
        assertEquals("VIS_2", entity.visitId)
        assertEquals("CASE_2", entity.caseId)
        
        val decoded = Json.decodeFromString<CrownPayload>(entity.crownPayloadJson)
        assertEquals("E_MAX", decoded.material)
        assertEquals(1, decoded.units.size)
        assertEquals(21, decoded.units[0].tooth)
    }
}
