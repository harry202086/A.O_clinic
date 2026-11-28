package com.aoclinic.migration

import com.aoclinic.data.db.*
import com.aoclinic.data.migration.MigrationWorker
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class MigrationWorkerTest {

    private val database = mockk<AppDatabase>(relaxed = true)
    private val toothRecordDao = mockk<ToothRecordDao>()
    private val visitDao = mockk<VisitDao>()
    private val procedureDao = mockk<ClinicalProcedureDao>()
    private val sessionDao = mockk<TreatmentSessionDao>()
    private val canalDao = mockk<CanalDao>()
    private val anomalyDao = mockk<MigrationAnomalyDao>()

    @Test
    fun testMigrationWorkerSuccessAndIdempotency() = runBlocking {
        every { database.toothRecordDao() } returns toothRecordDao
        every { database.visitDao() } returns visitDao
        every { database.clinicalProcedureDao() } returns procedureDao
        every { database.treatmentSessionDao() } returns sessionDao
        every { database.canalDao() } returns canalDao
        every { database.migrationAnomalyDao() } returns anomalyDao

        coEvery { toothRecordDao.getAllOnce() } returns listOf(
            ToothRecordEntity(
                id = "REC_1",
                visitId = "VIS_1",
                clinicId = "CLINIC_A",
                toothNumber = 14,
                procedureType = ProcedureType.FILLING,
                status = RecordStatus.COMPLETED
            )
        )
        coEvery { visitDao.getAllOnce() } returns listOf(
            VisitEntity(id = "VIS_1", patientId = "PAT_1")
        )

        coEvery { procedureDao.upsert(any()) } just Runs
        coEvery { sessionDao.upsert(any()) } just Runs
        coEvery { canalDao.upsert(any()) } just Runs
        coEvery { anomalyDao.insert(any()) } just Runs

        val worker = MigrationWorker(
            database = database,
            transactionRunner = { block -> block() }
        )
        
        val report1 = worker.runMigration()
        val report2 = worker.runMigration()

        assertTrue(report1.success)
        assertEquals(1, report1.migratedCount)
        assertEquals(0, report1.anomalyCount)

        assertTrue(report2.success)
        assertEquals(1, report2.migratedCount)

        coVerify(atLeast = 2) { procedureDao.upsert(any()) }
    }
}
