package com.aoclinic.domain

import org.junit.Assert.*
import org.junit.Test

class CanonicalClinicalDomainTest {

    @Test
    fun testCanonicalProcedureCreationWithSingleToothSite() {
        val procedure = CanonicalClinicalProcedure(
            id = "PROC_1",
            patientId = "PAT_1",
            procedureType = CanonicalProcedureType.RCT,
            specialty = SpecialtyType.ENDODONTICS,
            sites = listOf(ProcedureSite.Tooth(30)),
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        assertEquals("PROC_1", procedure.id)
        assertEquals("PAT_1", procedure.patientId)
        assertEquals(1, procedure.sites.size)
        assertTrue(procedure.sites[0] is ProcedureSite.Tooth)
        assertEquals(30, (procedure.sites[0] as ProcedureSite.Tooth).toothNumber)
    }

    @Test
    fun testCanonicalProcedureWithMultipleSessionsAndCanals() {
        val session1 = TreatmentSessionDomain(
            id = "SESS_1",
            procedureId = "PROC_RCT",
            sequence = 1,
            purpose = SessionPurpose.WORKING_LENGTH,
            timestamp = System.currentTimeMillis(),
            notes = "Working length determined",
            payload = SpecializedSessionPayload.EndodonticSessionData(
                canals = listOf(
                    CanalDomain(id = "C1", name = "MB", workingLengthMm = "21.0", obturated = false)
                )
            )
        )

        val procedure = CanonicalClinicalProcedure(
            id = "PROC_RCT",
            patientId = "PAT_1",
            procedureType = CanonicalProcedureType.RCT,
            specialty = SpecialtyType.ENDODONTICS,
            sites = listOf(ProcedureSite.Tooth(14)),
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            sessions = listOf(session1),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        assertEquals(1, procedure.sessions.size)
        val payload = procedure.sessions[0].payload as SpecializedSessionPayload.EndodonticSessionData
        assertEquals(1, payload.canals.size)
        assertEquals("21.0", payload.canals[0].workingLengthMm)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testProcedureValidationFailsWithoutSites() {
        CanonicalClinicalProcedure(
            id = "PROC_BAD",
            patientId = "PAT_1",
            procedureType = CanonicalProcedureType.FILLING,
            specialty = SpecialtyType.RESTORATIVE,
            sites = emptyList(),
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }

    @Test
    fun testNonProcedureModelsSeparation() {
        val finding = ClinicalFinding(
            id = "F1",
            patientId = "PAT_1",
            site = ProcedureSite.Tooth(18),
            findingType = FindingType.CARIES,
            description = "Occlusal caries",
            timestamp = System.currentTimeMillis()
        )

        val toothState = ToothState(
            id = "TS1",
            patientId = "PAT_1",
            toothNumber = 19,
            status = ToothStateStatus.MISSING,
            updatedAt = System.currentTimeMillis()
        )

        val adminArtifact = AdministrativeArtifact(
            id = "A1",
            patientId = "PAT_1",
            type = AdministrativeArtifactType.DRUG_PRESCRIPTION,
            content = "Amoxicillin 500mg",
            timestamp = System.currentTimeMillis()
        )

        assertEquals(FindingType.CARIES, finding.findingType)
        assertEquals(ToothStateStatus.MISSING, toothState.status)
        assertEquals(AdministrativeArtifactType.DRUG_PRESCRIPTION, adminArtifact.type)
    }
}
