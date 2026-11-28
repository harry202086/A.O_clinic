package com.aoclinic.usecase.clinical

import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.AppResult
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeleteMedicalReportUseCase @Inject constructor(
    private val patientRepository: PatientRepository
) {
    suspend operator fun invoke(id: String): AppResult<Unit> {
        return patientRepository.deleteMedicalReport(id)
    }
}
