package com.aoclinic.usecase.patient

import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.AppResult
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeletePatientUseCase @Inject constructor(
    private val patientRepository: PatientRepository
) {
    suspend operator fun invoke(patientId: String): AppResult<Unit> {
        return patientRepository.deletePatient(patientId)
    }
}
