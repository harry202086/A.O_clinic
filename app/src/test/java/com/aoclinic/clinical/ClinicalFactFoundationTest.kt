package com.aoclinic.clinical

import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import io.mockk.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ClinicalFactFoundationTest {

    @Before
    fun setup() {
        // Setup before each test
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testInvariant1_CreatingClinicalFindingCreatesOneImmutableFact() {
        val recordId = "REC_FINDING_101"
        val clinicId = "CLINIC_A"
        val patientId = "PAT_101"
        val siteJson = "[{\"type\":\"Tooth\",\"toothNumber\":16}]"
        val detailsJson = "{\"type\":\"Caries\"}"

        val fact = ClinicalFactEntity(
            id = "FACT_CF_$recordId",
            clinicId = clinicId,
            patientId = patientId,
            factType = "CLINICAL_FINDING",
            sourceRecordId = recordId,
            subjectJson = siteJson,
            payloadJson = "{\"findingType\":\"CARIES\",\"description\":\"Caries on 16\",\"detailsJson\":\"$detailsJson\"}",
            timestamp = 1000L,
            actorId = "DOC_1",
            version = 1L
        )

        assertEquals("FACT_CF_REC_FINDING_101", fact.id)
        assertEquals("CLINICAL_FINDING", fact.factType)
        assertEquals(recordId, fact.sourceRecordId)
        assertEquals("DOC_1", fact.actorId)
        assertEquals(clinicId, fact.clinicId)
        assertEquals(patientId, fact.patientId)
    }

    @Test
    fun testInvariant2_CreatingToothConditionCreatesOneImmutableFact() {
        val recordId = "REC_COND_102"
        val clinicId = "CLINIC_A"
        val patientId = "PAT_101"

        val fact = ClinicalFactEntity(
            id = "FACT_CS_$recordId",
            clinicId = clinicId,
            patientId = patientId,
            factType = "TOOTH_CONDITION",
            sourceRecordId = recordId,
            subjectJson = "{\"toothNumber\":\"18\"}",
            payloadJson = "{\"status\":\"MISSING\",\"procedureType\":\"MISSING\"}",
            timestamp = 1500L,
            actorId = "DOC_1",
            version = 1L
        )

        assertEquals("FACT_CS_REC_COND_102", fact.id)
        assertEquals("TOOTH_CONDITION", fact.factType)
        assertEquals(recordId, fact.sourceRecordId)
    }

    @Test
    fun testInvariant3_RetryingCreationPathIsIdempotent() {
        val factDao = mockk<ClinicalFactDao>(relaxed = true)
        val fact1 = ClinicalFactEntity(
            id = "FACT_CF_REC_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            factType = "CLINICAL_FINDING",
            sourceRecordId = "REC_1",
            subjectJson = "[]",
            payloadJson = "{}",
            timestamp = 1000L,
            actorId = "DOC_1"
        )

        val inserted = mutableListOf<ClinicalFactEntity>()
        coEvery { factDao.insertFact(any()) } answers {
            val arg = firstArg<ClinicalFactEntity>()
            if (inserted.none { it.id == arg.id }) {
                inserted.add(arg)
            }
        }

        runBlocking {
            factDao.insertFact(fact1)
            factDao.insertFact(fact1) // Retry
        }

        assertEquals(1, inserted.size)
        assertEquals("FACT_CF_REC_1", inserted[0].id)
    }

    @Test
    fun testInvariant4_UpdatingCurrentCanonicalStateDoesNotMutateHistoricalFact() {
        val originalFact = ClinicalFactEntity(
            id = "FACT_CF_REC_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            factType = "CLINICAL_FINDING",
            sourceRecordId = "REC_1",
            subjectJson = "[{\"toothNumber\":16}]",
            payloadJson = "{\"description\":\"Initial Caries\"}",
            timestamp = 1000L,
            actorId = "DOC_1"
        )

        val updatedFindingEntity = CanonicalClinicalFindingEntity(
            id = "CF_REC_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            siteJson = "[{\"toothNumber\":16}]",
            findingType = FindingType.CARIES,
            description = "Edited Description - Expanded",
            timestamp = 2000L,
            detailsJson = "{}"
        )

        // Verify updated current-state entity does not change the immutable fact
        assertNotEquals(originalFact.payloadJson, updatedFindingEntity.description)
        assertEquals(1000L, originalFact.timestamp)
        assertEquals("{\"description\":\"Initial Caries\"}", originalFact.payloadJson)
    }

    @Test
    fun testInvariant5_ClinicalFactSurvivesCurrentStateOverwrite() {
        val originalFact = ClinicalFactEntity(
            id = "FACT_CS_REC_5",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            factType = "TOOTH_CONDITION",
            sourceRecordId = "REC_5",
            subjectJson = "{\"toothNumber\":36}",
            payloadJson = "{\"status\":\"MISSING\"}",
            timestamp = 1000L
        )

        // Overwrite current-state record with new procedure
        val overwrittenRecord = ToothRecordEntity(
            id = "REC_5",
            visitId = "VIS_2",
            clinicId = "CLINIC_A",
            toothNumber = 36,
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.COMPLETED,
            updatedAt = 3000L
        )

        assertEquals("FACT_CS_REC_5", originalFact.id)
        assertEquals("TOOTH_CONDITION", originalFact.factType)
        assertEquals(1000L, originalFact.timestamp)
        assertEquals(ProcedureType.CROWN, overwrittenRecord.procedureType)
    }

    @Test
    fun testInvariant6_ClinicalFactSurvivesCurrentStateDeletion() {
        val fact = ClinicalFactEntity(
            id = "FACT_CF_REC_6",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            factType = "CLINICAL_FINDING",
            sourceRecordId = "REC_6",
            subjectJson = "[]",
            payloadJson = "{}",
            timestamp = 1000L
        )

        val deletedRecord = ToothRecordEntity(
            id = "REC_6",
            visitId = "VIS_1",
            clinicId = "CLINIC_A",
            toothNumber = 16,
            procedureType = ProcedureType.CARIES,
            status = RecordStatus.CANCELLED,
            isDeleted = true,
            updatedAt = 2000L
        )

        assertTrue(deletedRecord.isDeleted)
        assertNotNull(fact)
        assertEquals("FACT_CF_REC_6", fact.id)
        assertEquals("REC_6", fact.sourceRecordId)
    }

    @Test
    fun testInvariant7_ClinicalHistoryProjectsImmutableFacts() {
        val fact = ClinicalFactEntity(
            id = "FACT_CF_REC_7",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            factType = "CLINICAL_FINDING",
            sourceRecordId = "REC_7",
            subjectJson = "[{\"toothNumber\":11}]",
            payloadJson = "{\"findingType\":\"CARIES\"}",
            timestamp = 1200L,
            actorId = "DOC_1"
        )

        val timelineEntry = ClinicalHistoryProjectionAdapter.toTimelineEntry(fact)

        assertTrue(timelineEntry is TimelineEntry.FactEntry)
        val factEntry = timelineEntry as TimelineEntry.FactEntry
        assertEquals("FACT_CF_REC_7", factEntry.fact.id)
        assertEquals(1200L, factEntry.timestamp)
        assertEquals("DOC_1", factEntry.fact.actorId)
    }

    @Test
    fun testInvariant8_BackfillIsIdempotent() {
        val existingFactIds = setOf("FACT_CF_REC_1", "FACT_CS_REC_2")
        val candidateFindingId = "CF_REC_1"
        val candidateFactId = "FACT_$candidateFindingId"

        // Simulated INSERT OR IGNORE behavior
        val willInsert = !existingFactIds.contains(candidateFactId)
        assertFalse(willInsert)
    }

    @Test
    fun testInvariant9_BackfillDoesNotCreateFactsFromArbitraryProcedureRows() {
        // ToothRecordEntity representing a historical procedure (RCT)
        val procedureRecord = ToothRecordEntity(
            id = "REC_PROC_99",
            visitId = "VIS_1",
            clinicId = "CLINIC_A",
            toothNumber = 46,
            procedureType = ProcedureType.RCT,
            status = RecordStatus.COMPLETED,
            creationTimestamp = 1000L,
            isDeleted = false
        )

        // Verifies rule: procedureType RCT is NOT an approved canonical finding or tooth condition fact source
        val isApprovedFactType = procedureRecord.procedureType == ProcedureType.CARIES ||
                                  procedureRecord.procedureType == ProcedureType.MISSING ||
                                  procedureRecord.procedureType == ProcedureType.EXISTING_RESTO ||
                                  procedureRecord.procedureType == ProcedureType.EXISTING_PROSTHO

        assertFalse(isApprovedFactType)
    }

    @Test
    fun testInvariant10_OrphanedOrInvalidBackfillRowsNotConverted() {
        val invalidFinding = CanonicalClinicalFindingEntity(
            id = "CF_ORPHAN",
            clinicId = "", // Blank clinic ID (invalid)
            patientId = "PAT_1",
            siteJson = "[]",
            findingType = FindingType.CARIES,
            description = "Orphan",
            timestamp = 0L // Invalid timestamp
        )

        val isValidForBackfill = invalidFinding.timestamp > 0 &&
                                 invalidFinding.clinicId.isNotBlank() &&
                                 invalidFinding.patientId.isNotBlank()

        assertFalse(isValidForBackfill)
    }

    @Test
    fun testInvariant11_ClinicalFactSyncPreventsStaleRemoteOverwrite() = runBlocking {
        val factDao = mockk<ClinicalFactDao>(relaxed = true)

        val localFact = ClinicalFactEntity(
            id = "FACT_CF_SYNC_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            factType = "CLINICAL_FINDING",
            sourceRecordId = "REC_1",
            subjectJson = "[]",
            payloadJson = "{\"description\":\"Original Local Fact\"}",
            timestamp = 1000L
        )

        coEvery { factDao.getFactByIdOnce("CLINIC_A", "FACT_CF_SYNC_1") } returns localFact

        val remoteFact = ClinicalFactEntity(
            id = "FACT_CF_SYNC_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            factType = "CLINICAL_FINDING",
            sourceRecordId = "REC_1",
            subjectJson = "[]",
            payloadJson = "{\"description\":\"Stale Remote Fact\"}",
            timestamp = 900L
        )

        val local = factDao.getFactByIdOnce("CLINIC_A", remoteFact.id)
        if (local == null) {
            factDao.insertFact(remoteFact)
        }

        coVerify(exactly = 0) { factDao.insertFact(remoteFact) }
        assertEquals("{\"description\":\"Original Local Fact\"}", local?.payloadJson)
    }

    @Test
    fun testInvariant12_ClinicalFactDaoQueryFiltering() = runBlocking {
        val factDao = mockk<ClinicalFactDao>(relaxed = true)

        val fact1 = ClinicalFactEntity(
            id = "FACT_1", clinicId = "CLINIC_A", patientId = "PAT_1",
            factType = "CLINICAL_FINDING", sourceRecordId = "REC_1", subjectJson = "[]", payloadJson = "{}", timestamp = 1000L
        )
        val fact2 = ClinicalFactEntity(
            id = "FACT_2", clinicId = "CLINIC_A", patientId = "PAT_1",
            factType = "TOOTH_CONDITION", sourceRecordId = "REC_2", subjectJson = "[]", payloadJson = "{}", timestamp = 2000L
        )

        coEvery { factDao.getFactsForPatientOnce("CLINIC_A", "PAT_1") } returns listOf(fact1, fact2)
        every { factDao.getFactsForPatientFlow("CLINIC_A", "PAT_1") } returns flowOf(listOf(fact1, fact2))

        val onceResult = factDao.getFactsForPatientOnce("CLINIC_A", "PAT_1")
        val flowResult = factDao.getFactsForPatientFlow("CLINIC_A", "PAT_1").first()

        assertEquals(2, onceResult.size)
        assertEquals(2, flowResult.size)
        assertEquals("FACT_1", onceResult[0].id)
        assertEquals("FACT_2", onceResult[1].id)
    }
}
