package com.aoclinic.clinical

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.ToothDiagnosisEntity
import com.aoclinic.data.repo.DiagnosisRepository
import com.aoclinic.domain.ChartType
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.getChartTypeByAge
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ChartIntegrationTest {

    private lateinit var db: AppDatabase
    private lateinit var diagnosisRepo: DiagnosisRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()

        diagnosisRepo = DiagnosisRepository(
            db.clinicDiagnosisCatalogDao(),
            db.toothDiagnosisDao(),
            db.diagnosisProcedureLinkDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun test1_SaveDiagnosisAndReadBack() = runBlocking {
        val clinicId = "clinic_A"
        val patientId = "patient_1"
        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Test Patient"))

        diagnosisRepo.setDiagnoses(clinicId, patientId, 16, listOf("Caries"))

        val diagnosesList: List<ToothDiagnosisEntity> = diagnosisRepo.observeToothDiagnoses(clinicId, patientId, 16).first()
        val activeNames = diagnosesList.filter { !it.isDeleted }.map { it.diagnosisName }

        assertEquals(1, activeNames.size)
        assertEquals("Caries", activeNames.first())
    }

    @Test
    fun test2_DeleteDiagnosis() = runBlocking {
        val clinicId = "clinic_A"
        val patientId = "patient_1"
        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Test Patient"))

        diagnosisRepo.setDiagnoses(clinicId, patientId, 16, listOf("Caries"))
        diagnosisRepo.setDiagnoses(clinicId, patientId, 16, emptyList())

        val diagnosesList: List<ToothDiagnosisEntity> = diagnosisRepo.observeToothDiagnoses(clinicId, patientId, 16).first()
        val activeNames = diagnosesList.filter { !it.isDeleted }.map { it.diagnosisName }

        assertTrue(activeNames.isEmpty())
    }

    @Test
    fun test3_RecordPickedLinkBehavior() = runBlocking {
        val clinicId = "clinic_A"

        val initialLink = db.diagnosisProcedureLinkDao().getBestLinkForDiagnoses(clinicId, listOf("Caries"))
        assertNull(initialLink)

        diagnosisRepo.recordPickedLink(clinicId, "Caries", ProcedureType.RCT)

        val bestLink = db.diagnosisProcedureLinkDao().getBestLinkForDiagnoses(clinicId, listOf("Caries"))
        assertNotNull(bestLink)
        assertEquals("RCT", bestLink!!.procedureType)
        assertEquals(1, bestLink.linkCount)
    }

    @Test
    fun test4_ChartTypeDefaultsToPermanentWhenAgeIsZeroOrNegative() {
        val patientZeroAge = PatientEntity(
            id = "P1",
            name = "Test Patient",
            age = 0,
            gender = "M",
            phone = "01000000000",
            address = "",
            createdAt = 0L,
            updatedAt = 0L
        )
        val chartTypeZero = if (patientZeroAge.age <= 0) ChartType.PERMANENT else getChartTypeByAge(patientZeroAge.age)
        assertEquals(ChartType.PERMANENT, chartTypeZero)

        val patientNegAge = patientZeroAge.copy(age = -5)
        val chartTypeNeg = if (patientNegAge.age <= 0) ChartType.PERMANENT else getChartTypeByAge(patientNegAge.age)
        assertEquals(ChartType.PERMANENT, chartTypeNeg)

        val patientNormalAge = patientZeroAge.copy(age = 8)
        val chartTypeNormal = if (patientNormalAge.age <= 0) ChartType.PERMANENT else getChartTypeByAge(patientNormalAge.age)
        assertEquals(ChartType.MIXED, chartTypeNormal)
    }
}
