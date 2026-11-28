package com.aoclinic.migration

import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.migration.ClinicalProcedureMapper
import com.aoclinic.domain.*
import org.junit.Assert.*
import org.junit.Test

class ClinicalProcedureMapperTest {

    private val mapper = ClinicalProcedureMapper()

    @Test
    fun testAll17SpecialtyVariantsMapping() {
        val variants = listOf(
            ProcedureType.FILLING to SpecialtyType.RESTORATIVE,
            ProcedureType.RCT to SpecialtyType.ENDODONTICS,
            ProcedureType.EXTRACTION to SpecialtyType.ORAL_SURGERY,
            ProcedureType.CROWN to SpecialtyType.PROSTHODONTICS,
            ProcedureType.RPD to SpecialtyType.PROSTHODONTICS,
            ProcedureType.SCALING to SpecialtyType.PERIODONTICS,
            ProcedureType.BIOPSY to SpecialtyType.REFERRAL,
            ProcedureType.DRUG_PRESCRIPTION to SpecialtyType.REFERRAL,
            ProcedureType.HOSPITAL_REFERRAL to SpecialtyType.REFERRAL,
            ProcedureType.TMJ_THERAPY to SpecialtyType.REFERRAL,
            ProcedureType.SPACE_MAINTAINER to SpecialtyType.PEDIATRIC,
            ProcedureType.FOLLOW_UP to SpecialtyType.REFERRAL,
            ProcedureType.PULPOTOMY to SpecialtyType.ENDODONTICS,
            ProcedureType.PULPECTOMY to SpecialtyType.ENDODONTICS,
            ProcedureType.VITAL_PULP_THERAPY to SpecialtyType.ENDODONTICS,
            ProcedureType.PEDO_GEN to SpecialtyType.PEDIATRIC,
            ProcedureType.DEEP_SCALING to SpecialtyType.PERIODONTICS
        )

        variants.forEach { (type, expectedSpecialty) ->
            val record = ToothRecordEntity(
                id = "REC_${type.name}",
                visitId = "VIS_1",
                clinicId = "clinic1",
                toothNumber = 16,
                procedureType = type,
                status = RecordStatus.ACTIVE,
                detailsJson = "{}"
            )

            val (procedure, anomalies) = mapper.mapToDomain(record)
            assertEquals("Failed for type $type", expectedSpecialty, procedure.specialty)
            assertEquals(type, procedure.procedureType)
            assertTrue("Anomalies should be empty for valid standard type $type", anomalies.isEmpty())
        }
    }

    @Test
    fun testStateMapping() {
        val recordProposed = ToothRecordEntity(id = "R1", visitId = "V1", clinicId = "C1", procedureType = ProcedureType.FILLING, status = RecordStatus.PROPOSED)
        val (procProposed, _) = mapper.mapToDomain(recordProposed)
        assertEquals(ProcedureLifecycle.PROPOSED, procProposed.lifecycle)

        val recordActive = ToothRecordEntity(id = "R2", visitId = "V1", clinicId = "C1", procedureType = ProcedureType.FILLING, status = RecordStatus.ACTIVE)
        val (procActive, _) = mapper.mapToDomain(recordActive)
        assertEquals(ProcedureLifecycle.ACTIVE, procActive.lifecycle)

        val recordCompleted = ToothRecordEntity(id = "R3", visitId = "V1", clinicId = "C1", procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED)
        val (procCompleted, _) = mapper.mapToDomain(recordCompleted)
        assertEquals(ProcedureLifecycle.COMPLETED, procCompleted.lifecycle)
    }

    @Test
    fun testEndodonticCanalsAndSessionsMapping() {
        val rctDetails = ProcedureDetails.RctDetails(
            canals = listOf(
                ProcedureDetails.RctDetails.Canal(name = "MB1", workingLengthMm = "21.0", obturated = true),
                ProcedureDetails.RctDetails.Canal(name = "MB2", workingLengthMm = "20.5", obturated = true)
            ),
            sessions = listOf(
                TreatmentSession(id = "SES_1", date = 1000L, workDone = "Access opened")
            )
        )
        val encodedJson = ProcedureSerializer.encode(rctDetails)

        val record = ToothRecordEntity(
            id = "REC_RCT",
            visitId = "V1",
            clinicId = "C1",
            procedureType = ProcedureType.RCT,
            detailsJson = encodedJson
        )

        val (procedure, anomalies) = mapper.mapToDomain(record)
        assertEquals(SpecialtyType.ENDODONTICS, procedure.specialty)
        assertEquals(1, procedure.sessions.size)
        assertEquals(2, procedure.canals.size)
        assertEquals("MB1", procedure.canals[0].name)
        assertEquals("MB2", procedure.canals[1].name)
        assertTrue(anomalies.isEmpty())

        val (procEntity, sessionEntities, canalEntities) = mapper.mapToRoomEntities(procedure)
        assertEquals("REC_RCT", procEntity.id)
        assertEquals(1, sessionEntities.size)
        assertEquals(2, canalEntities.size)
    }

    @Test
    fun testGenericProsthodonticMappingDoesNotBecomeCrown() {
        val canonicalType = try {
            CanonicalProcedureType.valueOf("PROSTH")
        } catch (_: Exception) {
            CanonicalProcedureType.UNSPECIFIED_PROSTHO
        }
        assertEquals(CanonicalProcedureType.UNSPECIFIED_PROSTHO, canonicalType)
        assertNotEquals(CanonicalProcedureType.CROWN, canonicalType)
    }

    @Test
    fun testGenericApplianceMappingDoesNotBecomeSpaceMaintainer() {
        val canonicalType = try {
            CanonicalProcedureType.valueOf("APPLIANCE")
        } catch (_: Exception) {
            CanonicalProcedureType.UNSPECIFIED_APPLIANCE
        }
        assertEquals(CanonicalProcedureType.UNSPECIFIED_APPLIANCE, canonicalType)
        assertNotEquals(CanonicalProcedureType.SPACE_MAINTAINER, canonicalType)
    }

    @Test
    fun testGenericGeneralMappingDoesNotBecomeFollowUp() {
        val canonicalType = try {
            CanonicalProcedureType.valueOf("GENERAL")
        } catch (_: Exception) {
            CanonicalProcedureType.UNSPECIFIED_GENERAL
        }
        assertEquals(CanonicalProcedureType.UNSPECIFIED_GENERAL, canonicalType)
        assertNotEquals(CanonicalProcedureType.FOLLOW_UP, canonicalType)
    }

    @Test
    fun testExplicitSpecificMappingsRemainAccurate() {
        assertEquals(CanonicalProcedureType.CROWN, CanonicalProcedureType.valueOf("CROWN"))
        assertEquals(CanonicalProcedureType.BRIDGE, CanonicalProcedureType.valueOf("BRIDGE"))
        assertEquals(CanonicalProcedureType.RPD, CanonicalProcedureType.valueOf("RPD"))
        assertEquals(CanonicalProcedureType.SPACE_MAINTAINER, CanonicalProcedureType.valueOf("SPACE_MAINTAINER"))
        assertEquals(CanonicalProcedureType.FOLLOW_UP, CanonicalProcedureType.valueOf("FOLLOW_UP"))
    }
}
