package com.aoclinic.usecase.patient

import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.AppResult
import com.aoclinic.data.db.PatientEntity
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpsertPatientUseCase @Inject constructor(
    private val patientRepository: PatientRepository
) {
    suspend operator fun invoke(patient: PatientEntity): AppResult<Unit> {
        return patientRepository.upsertPatient(patient)
    }
}
