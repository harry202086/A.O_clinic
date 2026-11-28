package com.aoclinic.system

import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.*
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ProcedureContextResolutionTest {

    @Test
    fun testToothRecordRejectsBlankOrSyntheticVisitId() = runBlocking {
        val db = mockk<AppDatabase>(relaxed = true)
        val toothDao = mockk<ToothRecordDao>(relaxed = true)
        val ledgerEngine = mockk<LedgerEngine>(relaxed = true)
        val sessionManager = mockk<SessionManager>(relaxed = true)
        
        val repo = ClinicalRepository(
            db = db,
            visitDao = mockk(relaxed = true),
            toothDao = toothDao,
            labDao = mockk(relaxed = true),
            drugDao = mockk(relaxed = true),
            noteDao = mockk(relaxed = true),
            mediaDao = mockk(relaxed = true),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = mockk(relaxed = true),
            clock = mockk(relaxed = true),
            logicalClockProvider = mockk(relaxed = true),
            ledgerEngine = ledgerEngine,
            appointmentDao = mockk(relaxed = true),
            sessionManager = sessionManager
        )

        val recordBlank = ToothRecordEntity(id = "r1", visitId = "", clinicId = "clinic1", toothNumber = 11, procedureType = ProcedureType.FILLING)
        val resultBlank = repo.upsertToothRecord(recordBlank)
        assertTrue(resultBlank is AppResult.Error)

        val recordSynthetic = ToothRecordEntity(id = "r2", visitId = "current", clinicId = "clinic1", toothNumber = 11, procedureType = ProcedureType.FILLING)
        val resultSynthetic = repo.upsertToothRecord(recordSynthetic)
        assertTrue(resultSynthetic is AppResult.Error)
        assertTrue((resultSynthetic as AppResult.Error).error.message.contains("visitId cannot be 'current'"))
    }
}
