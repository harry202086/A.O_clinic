package com.aoclinic.coordination

import com.aoclinic.data.coordination.*
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ClinicalCommandDispatcherTest {

    private val transactionCoordinator = mockk<TransactionCoordinator>()

    @Test
    fun testSaveProcedureWorkflow() = runBlocking {
        coEvery { transactionCoordinator.activateProcedure(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns CoordinationResult.Success("OP_1")

        val dispatcher = ClinicalCommandDispatcher(transactionCoordinator)

        val res = dispatcher.saveProcedure(
            procedureId = "PROC_1", visitId = "VIS_1", patientId = "PAT_1",
            cost = 100.0, discount = 0.0, doctorId = "DOC_1", doctorShare = 50.0, labFee = 0.0
        )
        assertTrue(res is ClinicalCommandResult.Success)
    }

    @Test
    fun testMarkProcedureDoneWorkflow() = runBlocking {
        coEvery { transactionCoordinator.completeProcedure(any(), any(), any(), any(), any(), any()) } returns CoordinationResult.Success("OP_2")

        val dispatcher = ClinicalCommandDispatcher(transactionCoordinator)

        val res = dispatcher.markProcedureDone(
            procedureId = "PROC_1", visitId = "VIS_1", patientId = "PAT_1"
        )
        assertTrue(res is ClinicalCommandResult.Success)
    }

    @Test
    fun testDeleteProcedureWorkflow() = runBlocking {
        coEvery { transactionCoordinator.cancelProcedure(any(), any(), any(), any(), any(), any(), any(), any()) } returns CoordinationResult.Success("OP_3")

        val dispatcher = ClinicalCommandDispatcher(transactionCoordinator)

        val res = dispatcher.deleteProcedure(
            procedureId = "PROC_1", visitId = "VIS_1", patientId = "PAT_1", originalChargeAmount = 100.0
        )
        assertTrue(res is ClinicalCommandResult.Success)
    }
}
