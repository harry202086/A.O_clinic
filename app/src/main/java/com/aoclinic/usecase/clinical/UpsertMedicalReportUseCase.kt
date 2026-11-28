package com.aoclinic.usecase.clinical

import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.data.db.MedicalReportEntity
import com.aoclinic.domain.AppResult
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpsertMedicalReportUseCase @Inject constructor(
    private val patientRepository: PatientRepository
) {
    suspend operator fun invoke(report: MedicalReportEntity): AppResult<Unit> {
        return patientRepository.upsertMedicalReport(report)
    }
}
