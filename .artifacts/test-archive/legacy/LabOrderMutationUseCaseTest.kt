package com.aoclinic.usecase.clinical

import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.db.LabOrderEntity
import com.aoclinic.domain.AppResult
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class LabOrderMutationUseCaseTest {

    private lateinit var clinicalRepository: ClinicalRepository
    private lateinit var upsertLabOrderUseCase: UpsertLabOrderUseCase
    private lateinit var deleteLabOrderUseCase: DeleteLabOrderUseCase

    @Before
    fun setUp() {
        clinicalRepository = mockk(relaxed = true)
        upsertLabOrderUseCase = UpsertLabOrderUseCase(clinicalRepository)
        deleteLabOrderUseCase = DeleteLabOrderUseCase(clinicalRepository)
    }

    @Test
    fun testUpsertLabOrderSuccess() = runBlocking {
        val order = LabOrderEntity(id = "LAB_1", patientId = "PAT_1")
        coEvery { clinicalRepository.upsertLabOrder(order) } returns AppResult.Success(Unit)

        val result = upsertLabOrderUseCase(order)

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { clinicalRepository.upsertLabOrder(order) }
    }

    @Test
    fun testDeleteLabOrderSuccess() = runBlocking {
        val orderId = "LAB_1"
        coEvery { clinicalRepository.deleteLabOrder(orderId) } returns AppResult.Success(Unit)

        val result = deleteLabOrderUseCase(orderId)

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { clinicalRepository.deleteLabOrder(orderId) }
    }
}
