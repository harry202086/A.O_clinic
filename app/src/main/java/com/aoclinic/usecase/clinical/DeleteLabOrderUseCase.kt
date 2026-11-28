package com.aoclinic.usecase.clinical

import com.aoclinic.data.repo.LabOrderRepository
import com.aoclinic.domain.AppResult
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeleteLabOrderUseCase @Inject constructor(
    private val labOrderRepository: LabOrderRepository
) {
    suspend operator fun invoke(id: String): AppResult<Unit> {
        return labOrderRepository.deleteLabOrder(id)
    }
}
