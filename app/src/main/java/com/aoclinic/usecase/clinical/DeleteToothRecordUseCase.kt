package com.aoclinic.usecase.clinical

import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.domain.AppResult
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeleteToothRecordUseCase @Inject constructor(
    private val clinicalRepository: ClinicalRepository
) {
    suspend operator fun invoke(id: String): AppResult<Unit> {
        return clinicalRepository.deleteToothRecord(id)
    }
}
