package com.aoclinic.usecase.patient

import android.util.Log
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.PatientFinance
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.system.AuthManager
import com.aoclinic.system.UserProfile
import com.aoclinic.ui.screens.PatientsVm
import io.mockk.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PatientsVmDecouplingTest {

    private val patientRepo = mockk<PatientRepository>(relaxed = true)
    private val clinicalRepo = mockk<ClinicalRepository>(relaxed = true)
    private val appointmentRepo = mockk<AppointmentRepository>(relaxed = true)
    private val ledgerEngine = mockk<LedgerEngine>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val upsertPatientUseCase = mockk<UpsertPatientUseCase>(relaxed = true)

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0

        val profile = UserProfile(uid = "doc1", clinicId = "CLINIC_A")
        every { authManager.userProfile } returns MutableStateFlow(profile)
        every { patientRepo.patientsFlow("CLINIC_A") } returns flowOf(
            listOf(
                PatientEntity(id = "PAT_1", clinicId = "CLINIC_A", name = "John Doe", phone = "0100000000"),
                PatientEntity(id = "PAT_2", clinicId = "CLINIC_A", name = "Jane Smith", phone = "0110000000")
            )
        )
        every { ledgerEngine.clinicFinanceFlow("CLINIC_A") } returns flowOf(
            mapOf("PAT_1" to PatientFinance("PAT_1", debt = 100.0, walletBalance = 0.0))
        )
        every { clinicalRepo.getActiveCasePatientIds("CLINIC_A") } returns flowOf(listOf("PAT_1"))
        every { clinicalRepo.getPatientLastVisits("CLINIC_A") } returns flowOf(emptyList())
        every { appointmentRepo.allAppointmentsFlow() } returns flowOf(
            listOf(AppointmentEntity(id = "APT_1", clinicId = "CLINIC_A", patientId = "PAT_1"))
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testPatientsVmBindsDirectlyToCanonicalRepositories() = runBlocking {
        val vm = PatientsVm(
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            appointmentRepo = appointmentRepo,
            ledgerEngine = ledgerEngine,
            authManager = authManager,
            upsertPatientUseCase = upsertPatientUseCase
        )

        val patientList = vm.patients.first { it.any { p -> p.hasActiveCase } }
        assertEquals(2, patientList.size)
        assertEquals("PAT_1", patientList[0].patient.id)
        assertEquals(100.0, patientList[0].totalDebt, 0.001)
        assertTrue(patientList[0].hasActiveCase)

        val stats = vm.stats.first { it.totalPatients > 0 }
        assertEquals(2, stats.totalPatients)
        assertEquals(1, stats.upcomingAppointments)
    }
}
