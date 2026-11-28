package com.aoclinic.usecase.clinical

import com.aoclinic.data.db.MediaEntity
import com.aoclinic.data.repo.ClinicalMediaRepository
import com.aoclinic.domain.AppResult
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpsertMediaUseCase @Inject constructor(
    private val mediaRepository: ClinicalMediaRepository
) {
    suspend operator fun invoke(media: MediaEntity): AppResult<Unit> {
        return mediaRepository.upsertMedia(media)
    }
}
