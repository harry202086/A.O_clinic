package com.aoclinic.usecase.clinical

import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.AppResult
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.MedicalReportEntity
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ClinicalMutationUseCaseTest {

    private lateinit var clinicalRepository: ClinicalRepository
    private lateinit var patientRepository: PatientRepository
    private lateinit var upsertToothRecordUseCase: UpsertToothRecordUseCase
    private lateinit var deleteToothRecordUseCase: DeleteToothRecordUseCase
    private lateinit var upsertMedicalReportUseCase: UpsertMedicalReportUseCase
    private lateinit var deleteMedicalReportUseCase: DeleteMedicalReportUseCase

    @Before
    fun setUp() {
        clinicalRepository = mockk(relaxed = true)
        patientRepository = mockk(relaxed = true)
        upsertToothRecordUseCase = UpsertToothRecordUseCase(clinicalRepository)
        deleteToothRecordUseCase = DeleteToothRecordUseCase(clinicalRepository)
        upsertMedicalReportUseCase = UpsertMedicalReportUseCase(patientRepository)
        deleteMedicalReportUseCase = DeleteMedicalReportUseCase(patientRepository)
    }

    @Test
    fun testUpsertToothRecordSuccess() = runBlocking {
        val record = ToothRecordEntity(id = "REC_1", visitId = "VIS_1", clinicId = "clinic1", toothNumber = 16)
        coEvery { clinicalRepository.upsertToothRecord(record) } returns AppResult.Success(Unit)

        val result = upsertToothRecordUseCase(record)

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { clinicalRepository.upsertToothRecord(record) }
    }

    @Test
    fun testDeleteToothRecordSuccess() = runBlocking {
        val recordId = "REC_1"
        coEvery { clinicalRepository.deleteToothRecord(recordId) } returns AppResult.Success(Unit)

        val result = deleteToothRecordUseCase(recordId)

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { clinicalRepository.deleteToothRecord(recordId) }
    }

    @Test
    fun testUpsertMedicalReportSuccess() = runBlocking {
        val report = MedicalReportEntity(id = "REP_1", patientId = "PAT_1")
        coEvery { patientRepository.upsertMedicalReport(report) } returns AppResult.Success(Unit)

        val result = upsertMedicalReportUseCase(report)

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { patientRepository.upsertMedicalReport(report) }
    }

    @Test
    fun testDeleteMedicalReportSuccess() = runBlocking {
        val reportId = "REP_1"
        coEvery { patientRepository.deleteMedicalReport(reportId) } returns AppResult.Success(Unit)

        val result = deleteMedicalReportUseCase(reportId)

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { patientRepository.deleteMedicalReport(reportId) }
    }
}
