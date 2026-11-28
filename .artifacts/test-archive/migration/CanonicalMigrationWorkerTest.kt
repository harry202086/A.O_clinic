package com.aoclinic.migration

import android.util.Log
import com.aoclinic.data.db.*
import com.aoclinic.data.migration.CanonicalMigrationWorker
import com.aoclinic.domain.*
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class CanonicalMigrationWorkerTest {

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testCanonicalMigrationCategorizationAndExecution() = runBlocking {
        val database = mockk<AppDatabase>(relaxed = true)
        val toothRecordDao = mockk<ToothRecordDao>(relaxed = true)
        val visitDao = mockk<VisitDao>(relaxed = true)
        val patientDao = mockk<PatientDao>(relaxed = true)
        val canonicalDao = mockk<CanonicalClinicalProcedureDao>(relaxed = true)
        val anomalyDao = mockk<MigrationAnomalyDao>(relaxed = true)

        every { database.toothRecordDao() } returns toothRecordDao
        every { database.visitDao() } returns visitDao
        every { database.patientDao() } returns patientDao
        every { database.canonicalProcedureDao() } returns canonicalDao
        every { database.migrationAnomalyDao() } returns anomalyDao

        val legacyRecords = listOf(
            ToothRecordEntity(id = "REC_1", visitId = "VIS_1", clinicId = "CLINIC_A", toothNumber = 16, procedureType = ProcedureType.FILLING, status = RecordStatus.COMPLETED),
            ToothRecordEntity(id = "REC_2", visitId = "VIS_1", clinicId = "CLINIC_A", toothNumber = 26, procedureType = ProcedureType.RCT, status = RecordStatus.ACTIVE),
            ToothRecordEntity(id = "REC_3", visitId = "VIS_1", clinicId = "CLINIC_A", toothNumber = 11, procedureType = ProcedureType.CARIES),
            ToothRecordEntity(id = "REC_4", visitId = "VIS_1", clinicId = "CLINIC_A", toothNumber = 19, procedureType = ProcedureType.MISSING),
            ToothRecordEntity(id = "REC_5", visitId = "VIS_1", clinicId = "CLINIC_A", toothNumber = 0, procedureType = ProcedureType.DRUG_PRESCRIPTION)
        )
        val visits = listOf(VisitEntity(id = "VIS_1", patientId = "PAT_1", clinicId = "CLINIC_A"))
        val patients = listOf(PatientEntity(id = "PAT_1", clinicId = "CLINIC_A"))

        coEvery { toothRecordDao.getAllOnce() } returns legacyRecords
        coEvery { visitDao.getAllOnce() } returns visits
        coEvery { patientDao.getAllOnce("CLINIC_A") } returns patients

        val worker = CanonicalMigrationWorker(
            database = database,
            transactionRunner = { block -> block() }
        )

        val report = worker.runCanonicalMigration()

        assertTrue(report.success)
        assertEquals(5, report.totalProcessed)
        assertEquals(2, report.canonicalProceduresMigrated)
        assertEquals(1, report.canonicalSessionsMigrated)
        assertEquals(1, report.findingsMigrated)
        assertEquals(1, report.toothStatesMigrated)
        assertEquals(1, report.artifactsMigrated)

        coVerify(exactly = 2) { canonicalDao.upsertProcedure(any()) }
        coVerify(exactly = 1) { canonicalDao.upsertSession(any()) }
        coVerify(exactly = 1) { canonicalDao.upsertFinding(any()) }
        coVerify(exactly = 1) { canonicalDao.upsertToothState(any()) }
        coVerify(exactly = 1) { canonicalDao.upsertArtifact(any()) }
    }
}
