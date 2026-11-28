package com.aoclinic.usecase.auth

import com.aoclinic.data.repo.ClinicBootstrapRepository
import com.aoclinic.domain.AppResult
import javax.inject.Inject

class CreateClinicUseCase @Inject constructor(
    private val repository: ClinicBootstrapRepository
) {
    suspend operator fun invoke(clinicName: String, clinicId: String): AppResult<String> {
        return repository.createClinic(clinicName, clinicId)
    }
}
