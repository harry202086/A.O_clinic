package com.aoclinic.usecase.clinical

import com.aoclinic.data.repo.ClinicalMediaRepository
import com.aoclinic.domain.AppResult
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeleteMediaUseCase @Inject constructor(
    private val mediaRepository: ClinicalMediaRepository
) {
    suspend operator fun invoke(id: String): AppResult<Unit> {
        return mediaRepository.deleteMedia(id)
    }
}
