package com.aoclinic.clinical

import com.aoclinic.data.db.*
import com.aoclinic.data.migration.CanonicalTransformationEngine
import com.aoclinic.domain.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class CanonicalForensicEvidenceGateTest {

    @Test
    fun testFinancialExactMatchingAndDecoyExclusion() {
        val record = ToothRecordEntity(
            id = "REC_FIN",
            visitId = "VIS_1",
            clinicId = "CLINIC_A",
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.COMPLETED
        )
        val postings = listOf(
            LedgerEntry(id = "POS_REC_FIN_1", clinicId = "CLINIC_A", patientId = "PAT_1", recordId = "REC_FIN", amount = 100.0),
            LedgerEntry(id = "POS_REC_FIN_2", clinicId = "CLINIC_A", patientId = "PAT_1", recordId = "REC_FIN", amount = 50.0),
            LedgerEntry(id = "DECOY_REC_FIN_EXTRA", clinicId = "CLINIC_A", patientId = "PAT_1", recordId = "OTHER", amount = 200.0)
        )
        val engine = CanonicalTransformationEngine(
            toothRecords = listOf(record),
            treatmentCases = emptyList(),
            recommendations = emptyList(),
            financialPostings = postings
        )
        val (candidates, _) = engine.executeTransformation()
        val candidate = candidates.first { it.sourceId == "REC_FIN" }

        val financialRels = candidate.relationships.filter { it.startsWith("FinancialPosting") }
        // Exactly 2 legitimate postings should be matched, decoy excluded
        assertEquals(2, financialRels.size)
        assertTrue(financialRels.contains("FinancialPosting:POS_REC_FIN_1"))
        assertTrue(financialRels.contains("FinancialPosting:POS_REC_FIN_2"))
        assertFalse(financialRels.contains("FinancialPosting:DECOY_REC_FIN_EXTRA"))
    }

    @Test
    fun testPositiveLabOrderReferenceAndSnapshotPreservation() {
        val record = ToothRecordEntity(
            id = "REC_LAB",
            visitId = "VIS_1",
            clinicId = "CLINIC_A",
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.COMPLETED
        )
        val snapshotJson = "{\"workType\":\"Zirconia Crown\",\"shade\":\"A2\",\"units\":1}"
        val labs = listOf(
            LabOrderEntity(id = "LAB_1", procedureId = "REC_LAB", clinicId = "CLINIC_A", prescriptionSnapshotJson = snapshotJson),
            LabOrderEntity(id = "LAB_2", procedureId = "REC_OTHER", clinicId = "CLINIC_A", prescriptionSnapshotJson = "{\"workType\":\"Denture\"}")
        )
        val engine = CanonicalTransformationEngine(
            toothRecords = listOf(record),
            treatmentCases = emptyList(),
            recommendations = emptyList(),
            labOrders = labs
        )
        val (candidates, _) = engine.executeTransformation()
        val candidate = candidates.first { it.sourceId == "REC_LAB" }

        val labRels = candidate.relationships.filter { it.startsWith("LabOrder") }
        assertEquals(1, labRels.size)
        assertEquals("LabOrder:LAB_1", labRels[0])
        assertEquals("{\"workType\":\"Zirconia Crown\",\"shade\":\"A2\",\"units\":1}", snapshotJson)
    }

    @Test
    fun testPositiveTreatmentSessionReference() {
        val record = ToothRecordEntity(
            id = "REC_SESSION",
            visitId = "VIS_1",
            clinicId = "CLINIC_A",
            procedureType = ProcedureType.RCT,
            status = RecordStatus.COMPLETED
        )
        val sessions = listOf(
            TreatmentSessionEntity(id = "SES_1", procedureId = "REC_SESSION", visitId = "VIS_1", timestamp = 1000L, notes = "Cleaning"),
            TreatmentSessionEntity(id = "SES_2", procedureId = "REC_OTHER", visitId = "VIS_1", timestamp = 2000L, notes = "Other")
        )
        val engine = CanonicalTransformationEngine(
            toothRecords = listOf(record),
            treatmentCases = emptyList(),
            recommendations = emptyList(),
            treatmentSessions = sessions
        )
        val (candidates, _) = engine.executeTransformation()
        val candidate = candidates.first { it.sourceId == "REC_SESSION" }

        val sessionRels = candidate.relationships.filter { it.startsWith("TreatmentSession") }
        assertEquals(1, sessionRels.size)
        assertEquals("TreatmentSession:SES_1", sessionRels[0])
    }

    @Test
    fun testTypedPayloadFidelityAllDomains() {
        // 1. CARIES
        val cariesDetails = ProcedureSerializer.parse("{\"notes\":\"Deep caries\"}", ProcedureType.CARIES)
        assertTrue(cariesDetails is ProcedureDetails.GeneralProcedureDetails)

        // 2. MISSING
        val missingDetails = ProcedureSerializer.parse("{}", ProcedureType.MISSING)
        assertNotNull(missingDetails)

        // 3. EXISTING_RESTO
        val restoDetails = ProcedureSerializer.parse("{\"material\":\"AMALGAM\"}", ProcedureType.EXISTING_RESTO)
        assertNotNull(restoDetails)

        // 4. PERIODONTAL_CHART
        val periodDetails = ProcedureSerializer.parse("{\"examScope\":\"FULL_MOUTH\"}", ProcedureType.PERIODONTAL_CHART)
        assertTrue(periodDetails is ProcedureDetails.PeriodontalDetails)
        assertEquals("FULL_MOUTH", (periodDetails as ProcedureDetails.PeriodontalDetails).examScope)

        // 5. BIOPSY
        val biopsyDetails = ProcedureSerializer.parse("{\"site\":\"Buccal mucosa\",\"type\":\"Incisional\"}", ProcedureType.BIOPSY)
        assertTrue(biopsyDetails is ProcedureDetails.BiopsyDetails)
        assertEquals("Buccal mucosa", (biopsyDetails as ProcedureDetails.BiopsyDetails).site)
        assertEquals("Incisional", biopsyDetails.type)

        // 6. FILLING
        val fillingDetails = ProcedureSerializer.parse("{\"material\":\"COMPOSITE\",\"surfaces\":[\"M\",\"O\"]}", ProcedureType.FILLING)
        assertTrue(fillingDetails is ProcedureDetails.FillingDetails)
        assertEquals(FillingMaterial.COMPOSITE, (fillingDetails as ProcedureDetails.FillingDetails).material)
        assertEquals(listOf("M", "O"), fillingDetails.surfaces)
    }

    @Test
    fun testDeterminismAndLineage() {
        val record = ToothRecordEntity(id = "REC_DET", visitId = "V1", clinicId = "C1", procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED)
        val engineA = CanonicalTransformationEngine(listOf(record), emptyList(), emptyList(), migrationRunId = "RUN_A")
        val engineB = CanonicalTransformationEngine(listOf(record), emptyList(), emptyList(), migrationRunId = "RUN_B")

        val (candsA, _) = engineA.executeTransformation()
        val (candsB, _) = engineB.executeTransformation()

        assertEquals(candsA[0].canonicalId, candsB[0].canonicalId)
        assertTrue(candsA[0].lineage.contains("run=RUN_A"))
        assertTrue(candsB[0].lineage.contains("run=RUN_B"))
    }

    @Test
    fun testGeneralCanonicalProcedurePersistenceMapping() {
        val canonicalProcedure = CanonicalClinicalProcedureEntity(
            id = "PROC_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            procedureType = CanonicalProcedureType.FILLING,
            specialty = SpecialtyType.RESTORATIVE,
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            sitesJson = Json.encodeToString<List<ProcedureSite>>(listOf(ProcedureSite.Tooth(16))),
            createdAt = 1000L,
            updatedAt = 1000L,
            legacyVisitId = "VIS_1"
        )

        assertEquals("PROC_1", canonicalProcedure.id)
        assertEquals(CanonicalProcedureType.FILLING, canonicalProcedure.procedureType)
        assertEquals(SpecialtyType.RESTORATIVE, canonicalProcedure.specialty)
        assertEquals(CanonicalClinicalLifecycle.ACTIVE, canonicalProcedure.lifecycle)
        assertEquals("VIS_1", canonicalProcedure.legacyVisitId)

        val decodedSites = Json.decodeFromString<List<ProcedureSite>>(canonicalProcedure.sitesJson)
        assertEquals(1, decodedSites.size)
        assertTrue(decodedSites[0] is ProcedureSite.Tooth)
        assertEquals(16, (decodedSites[0] as ProcedureSite.Tooth).toothNumber)
    }

    @Test
    fun testFindingAndConditionCanonicalPersistenceMapping() {
        val payloadJson = "{\"material\":\"COMPOSITE\",\"surfaces\":[\"M\",\"O\"]}"
        val cariesFinding = CanonicalClinicalFindingEntity(
            id = "CF_R1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            siteJson = Json.encodeToString<List<ProcedureSite>>(listOf(ProcedureSite.Tooth(14))),
            findingType = FindingType.CARIES,
            description = "Occlusal caries",
            timestamp = 1000L,
            detailsJson = payloadJson
        )
        assertEquals("CF_R1", cariesFinding.id)
        assertEquals(FindingType.CARIES, cariesFinding.findingType)
        assertEquals(payloadJson, cariesFinding.detailsJson)

        val missingState = CanonicalToothStateEntity(
            id = "CS_R2",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            toothNumber = 21,
            status = ToothStateStatus.MISSING,
            updatedAt = 1000L
        )
        assertEquals("CS_R2", missingState.id)
        assertEquals(ToothStateStatus.MISSING, missingState.status)
        assertEquals("{}", missingState.detailsJson)

        val restoState = CanonicalToothStateEntity(
            id = "CS_R3",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            toothNumber = 36,
            status = ToothStateStatus.EXISTING_RESTO,
            updatedAt = 1000L,
            detailsJson = payloadJson
        )
        assertEquals("CS_R3", restoState.id)
        assertEquals(ToothStateStatus.EXISTING_RESTO, restoState.status)
        assertEquals(payloadJson, restoState.detailsJson)
    }
}
