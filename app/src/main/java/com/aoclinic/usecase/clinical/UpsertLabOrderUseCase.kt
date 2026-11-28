package com.aoclinic.usecase.clinical

import com.aoclinic.data.repo.LabOrderRepository
import com.aoclinic.data.db.LabOrderEntity
import com.aoclinic.domain.AppResult
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpsertLabOrderUseCase @Inject constructor(
    private val labOrderRepository: LabOrderRepository
) {
    suspend operator fun invoke(order: LabOrderEntity): AppResult<Unit> {
        return labOrderRepository.upsertLabOrder(order)
    }
}
