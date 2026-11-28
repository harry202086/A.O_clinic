package com.aoclinic.usecase.patient

import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.AppError
import com.aoclinic.data.db.PatientEntity
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class PatientMutationUseCaseTest {

    private lateinit var patientRepository: PatientRepository
    private lateinit var upsertPatientUseCase: UpsertPatientUseCase
    private lateinit var deletePatientUseCase: DeletePatientUseCase

    @Before
    fun setUp() {
        patientRepository = mockk(relaxed = true)
        upsertPatientUseCase = UpsertPatientUseCase(patientRepository)
        deletePatientUseCase = DeletePatientUseCase(patientRepository)
    }

    @Test
    fun testUpsertPatientSuccessForAuthenticatedClinic() = runBlocking {
        val patient = PatientEntity(id = "PAT_1", clinicId = "CLINIC_A", name = "John Doe")
        coEvery { patientRepository.upsertPatient(patient) } returns AppResult.Success(Unit)

        val result = upsertPatientUseCase(patient)

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { patientRepository.upsertPatient(patient) }
    }

    @Test
    fun testDeletePatientSuccessForAuthenticatedClinic() = runBlocking {
        val patientId = "PAT_1"
        coEvery { patientRepository.deletePatient(patientId) } returns AppResult.Success(Unit)

        val result = deletePatientUseCase(patientId)

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { patientRepository.deletePatient(patientId) }
    }

    @Test
    fun testUpsertPatientTenantIsolationViolationFailsClosed() = runBlocking {
        val patient = PatientEntity(id = "PAT_2", clinicId = "CLINIC_B", name = "Jane Doe")
        val error = AppError.DatabaseError("Security violation: Patient clinicId does not match active tenant", IllegalStateException())
        coEvery { patientRepository.upsertPatient(patient) } returns AppResult.Error(error)

        val result = upsertPatientUseCase(patient)

        assertTrue(result is AppResult.Error)
        val err = (result as AppResult.Error).error
        assertTrue(err.message.contains("Security violation"))
        coVerify(exactly = 1) { patientRepository.upsertPatient(patient) }
    }
}
