package com.aoclinic.usecase.clinical

import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.AppResult
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpsertToothRecordUseCase @Inject constructor(
    private val clinicalRepository: ClinicalRepository
) {
    suspend operator fun invoke(record: ToothRecordEntity): AppResult<Unit> {
        return clinicalRepository.upsertToothRecord(record)
    }
}
