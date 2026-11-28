package com.aoclinic.data.repo

import com.aoclinic.domain.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class CanonicalClinicalRepositoryTest {

    @Test
    fun testCanonicalLifecycleNormalization() {
        val activeLifecycle = CanonicalClinicalLifecycle.ACTIVE
        val doneLifecycle = CanonicalClinicalLifecycle.DONE

        assertEquals("ACTIVE", activeLifecycle.name)
        assertEquals("DONE", doneLifecycle.name)
    }

    @Test
    fun testCanonicalDomainAndPayloadSerialization() {
        val sites = listOf(ProcedureSite.Tooth(30), ProcedureSite.Arch(true))
        val sitesJson = Json.encodeToString(sites)
        val decodedSites = Json.decodeFromString<List<ProcedureSite>>(sitesJson)

        assertEquals(2, decodedSites.size)
        assertTrue(decodedSites[0] is ProcedureSite.Tooth)
        assertEquals(30, (decodedSites[0] as ProcedureSite.Tooth).toothNumber)

        val sessionPayload = SpecializedSessionPayload.EndodonticSessionData(
            canals = listOf(CanalDomain(id = "C1", name = "MB", workingLengthMm = "21.0", obturated = false))
        )
        val payloadJson = Json.encodeToString<SpecializedSessionPayload>(sessionPayload)
        val decodedPayload = Json.decodeFromString<SpecializedSessionPayload>(payloadJson)

        assertTrue(decodedPayload is SpecializedSessionPayload.EndodonticSessionData)
        val endoData = decodedPayload as SpecializedSessionPayload.EndodonticSessionData
        assertEquals(1, endoData.canals.size)
        assertEquals("21.0", endoData.canals[0].workingLengthMm)
    }

    @Test
    fun testNonProcedureCanonicalEntitiesDomain() {
        val finding = ClinicalFinding(
            id = "F_1",
            patientId = "PAT_1",
            site = ProcedureSite.Tooth(14),
            findingType = FindingType.CARIES,
            description = "Deep caries",
            timestamp = System.currentTimeMillis()
        )

        val toothState = ToothState(
            id = "TS_1",
            patientId = "PAT_1",
            toothNumber = 19,
            status = ToothStateStatus.MISSING,
            updatedAt = System.currentTimeMillis()
        )

        val artifact = AdministrativeArtifact(
            id = "ART_1",
            patientId = "PAT_1",
            type = AdministrativeArtifactType.DRUG_PRESCRIPTION,
            content = "Ibuprofen 600mg",
            timestamp = System.currentTimeMillis()
        )

        assertEquals(FindingType.CARIES, finding.findingType)
        assertEquals(ToothStateStatus.MISSING, toothState.status)
        assertEquals(AdministrativeArtifactType.DRUG_PRESCRIPTION, artifact.type)
    }
}
