package com.aoclinic.data.repo

import com.aoclinic.data.db.ClinicDiagnosisCatalogDao
import com.aoclinic.data.db.DiagnosisProcedureLinkDao
import com.aoclinic.data.db.DiagnosisProcedureLinkEntity
import com.aoclinic.data.db.ToothDiagnosisDao
import com.aoclinic.data.db.ToothDiagnosisEntity
import com.aoclinic.domain.ProcedureType
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class DiagnosisRepositoryTest {

    @Test
    fun testSaveDiagnosisWritesRowWithRightFields() = runBlocking {
        val catalogDao = mockk<ClinicDiagnosisCatalogDao>(relaxed = true)
        val toothDiagnosisDao = mockk<ToothDiagnosisDao>(relaxed = true)
        val linkDao = mockk<DiagnosisProcedureLinkDao>(relaxed = true)

        val repo = DiagnosisRepository(catalogDao, toothDiagnosisDao, linkDao)

        val slot = slot<ToothDiagnosisEntity>()
        coEvery { toothDiagnosisDao.upsert(capture(slot)) } just runs

        repo.saveDiagnosis("clinic1", "patient1", 16, "Pulpitis", ProcedureType.RCT)

        val captured = slot.captured
        assertEquals("clinic1", captured.clinicId)
        assertEquals("patient1", captured.patientId)
        assertEquals(16, captured.toothNumber)
        assertEquals("Pulpitis", captured.diagnosisName)
    }

    @Test
    fun testSaveDiagnosisCallsIncrementUsageOnce() = runBlocking {
        val catalogDao = mockk<ClinicDiagnosisCatalogDao>(relaxed = true)
        val toothDiagnosisDao = mockk<ToothDiagnosisDao>(relaxed = true)
        val linkDao = mockk<DiagnosisProcedureLinkDao>(relaxed = true)

        val repo = DiagnosisRepository(catalogDao, toothDiagnosisDao, linkDao)

        repo.saveDiagnosis("clinic1", "patient1", 16, "Pulpitis", ProcedureType.RCT)

        coVerify(exactly = 1) { catalogDao.incrementUsage("clinic1", "Pulpitis") }
    }

    @Test
    fun testRecordLinkTwiceLeavesOneRowWithLinkCountTwo() = runBlocking {
        val linkMap = mutableMapOf<String, DiagnosisProcedureLinkEntity>()

        val linkDao = mockk<DiagnosisProcedureLinkDao>()
        coEvery { linkDao.incrementLinkCount("clinic1", "Pulpitis", "RCT") } answers {
            val key = "clinic1_pulpitis_rct"
            val existing = linkMap[key]
            if (existing != null) {
                linkMap[key] = existing.copy(linkCount = existing.linkCount + 1)
                1
            } else {
                0
            }
        }
        coEvery { linkDao.upsert(any()) } answers {
            val entity = firstArg<DiagnosisProcedureLinkEntity>()
            linkMap[entity.id] = entity
        }
        coEvery { linkDao.recordLink("clinic1", "Pulpitis", "RCT") } coAnswers {
            callOriginal()
        }

        // First link recording
        linkDao.recordLink("clinic1", "Pulpitis", "RCT")
        // Second link recording on same pair
        linkDao.recordLink("clinic1", "Pulpitis", "RCT")

        assertEquals(1, linkMap.size)
        assertEquals(2, linkMap.values.first().linkCount)
    }

    @Test
    fun testSuggestedProcedureReturnsHigherLinkCountType() = runBlocking {
        val catalogDao = mockk<ClinicDiagnosisCatalogDao>(relaxed = true)
        val toothDiagnosisDao = mockk<ToothDiagnosisDao>(relaxed = true)
        val linkDao = mockk<DiagnosisProcedureLinkDao>(relaxed = true)

        coEvery { linkDao.getSuggestedProcedureForDiagnosis("clinic1", "Pulpitis") } returns "RCT"

        val repo = DiagnosisRepository(catalogDao, toothDiagnosisDao, linkDao)

        val result = repo.suggestedProcedure("clinic1", "Pulpitis")
        assertEquals(ProcedureType.RCT, result)
    }
}
