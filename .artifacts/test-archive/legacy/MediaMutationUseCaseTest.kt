package com.aoclinic.usecase.clinical

import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.db.MediaEntity
import com.aoclinic.domain.AppResult
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class MediaMutationUseCaseTest {

    private lateinit var clinicalRepository: ClinicalRepository
    private lateinit var upsertMediaUseCase: UpsertMediaUseCase
    private lateinit var deleteMediaUseCase: DeleteMediaUseCase

    @Before
    fun setUp() {
        clinicalRepository = mockk(relaxed = true)
        upsertMediaUseCase = UpsertMediaUseCase(clinicalRepository)
        deleteMediaUseCase = DeleteMediaUseCase(clinicalRepository)
    }

    @Test
    fun testUpsertMediaSuccess() = runBlocking {
        val media = MediaEntity(id = "MED_1", visitId = "VIS_1")
        coEvery { clinicalRepository.upsertMedia(media) } returns AppResult.Success(Unit)

        val result = upsertMediaUseCase(media)

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { clinicalRepository.upsertMedia(media) }
    }

    @Test
    fun testDeleteMediaSuccess() = runBlocking {
        val mediaId = "MED_1"
        coEvery { clinicalRepository.deleteMedia(mediaId) } returns AppResult.Success(Unit)

        val result = deleteMediaUseCase(mediaId)

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { clinicalRepository.deleteMedia(mediaId) }
    }
}
