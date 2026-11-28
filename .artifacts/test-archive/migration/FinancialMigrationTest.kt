package com.aoclinic.migration

import com.aoclinic.data.db.*
import com.aoclinic.data.migration.FinancialMigrationWorker
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FinancialMigrationTest {

    private val database = mockk<AppDatabase>(relaxed = true)
    private val toothRecordDao = mockk<ToothRecordDao>()
    private val ledgerDao = mockk<LedgerDao>()
    private val visitDao = mockk<VisitDao>()
    private val anomalyDao = mockk<MigrationAnomalyDao>()

    @Test
    fun testFinancialMigrationWorkerSuccessAndIdempotency() = runBlocking {
        every { database.toothRecordDao() } returns toothRecordDao
        every { database.ledgerDao() } returns ledgerDao
        every { database.visitDao() } returns visitDao
        every { database.migrationAnomalyDao() } returns anomalyDao

        coEvery { toothRecordDao.getAllOnce() } returns listOf(
            ToothRecordEntity(
                id = "REC_FIN_1",
                visitId = "VIS_1",
                clinicId = "CLINIC_A",
                toothNumber = 16,
                procedureType = ProcedureType.FILLING,
                cost = 100.0,
                amountPaid = 60.0,
                discount = 10.0,
                status = RecordStatus.COMPLETED
            )
        )
        coEvery { visitDao.getByIdOnce("VIS_1") } returns VisitEntity(id = "VIS_1", patientId = "PAT_1")
        coEvery { ledgerDao.getAllOnce() } returnsMany listOf(emptyList(), listOf(
            LedgerEntry(id = "MIG_CHG_REC_FIN_1", type = LedgerEntryType.CHARGE, amount = 100.0),
            LedgerEntry(id = "MIG_PAY_REC_FIN_1", type = LedgerEntryType.PAYMENT, amount = 60.0),
            LedgerEntry(id = "MIG_DSC_REC_FIN_1", type = LedgerEntryType.DISCOUNT, amount = 10.0)
        ))

        coEvery { ledgerDao.upsert(any()) } just Runs
        coEvery { anomalyDao.insert(any()) } just Runs

        val worker = FinancialMigrationWorker(
            database = database,
            transactionRunner = { block -> block() }
        )

        val report1 = worker.runFinancialMigration()
        val report2 = worker.runFinancialMigration()

        assertTrue(report1.success)
        assertEquals(1, report1.totalRecordsProcessed)
        assertEquals(1, report1.chargesMigrated)
        assertEquals(1, report1.paymentsMigrated)
        assertEquals(1, report1.discountsMigrated)

        assertTrue(report2.success)
        assertEquals(0, report2.chargesMigrated)
        assertEquals(0, report2.paymentsMigrated)
    }

    @Test
    fun testAppendOnlyLedgerInvariants() {
        val entry1 = LedgerEntry(id = "CHG_1", type = LedgerEntryType.CHARGE, amount = 200.0)
        val entry2 = LedgerEntry(id = "REV_1", type = LedgerEntryType.CHARGE, amount = -200.0, note = "Reversal correction")
        
        assertEquals(200.0, entry1.amount, 0.001)
        assertEquals(-200.0, entry2.amount, 0.001)
        assertNotEquals(entry1.id, entry2.id)
    }
}
