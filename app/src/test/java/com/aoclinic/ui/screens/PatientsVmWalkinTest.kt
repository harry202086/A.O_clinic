package com.aoclinic.ui.screens

import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
import com.aoclinic.system.UserProfile
import com.aoclinic.system.UserRole
import com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase
import com.aoclinic.usecase.patient.UpsertPatientUseCase
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PatientsVmWalkinTest {

    private lateinit var patientRepo: PatientRepository
    private lateinit var appointmentRepo: AppointmentRepository
    private lateinit var sessionManager: SessionManager
    private lateinit var authManager: com.aoclinic.system.AuthManager
    private lateinit var upsertPatientUseCase: UpsertPatientUseCase
    private lateinit var createWalkinAppointmentUseCase: CreateWalkinAppointmentUseCase
    private lateinit var vm: PatientsVm
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        patientRepo = mockk(relaxed = true)
        appointmentRepo = mockk(relaxed = true)
        sessionManager = mockk(relaxed = true)
        authManager = mockk(relaxed = true)
        upsertPatientUseCase = mockk(relaxed = true)

        val session = ClinicSession(uid = "doc1", activeClinicId = "clinic1")
        every { sessionManager.session } returns (MutableStateFlow(session) as StateFlow<ClinicSession>)
        every { authManager.sessionManager } returns sessionManager
        val profile = UserProfile(uid = "doc1", clinicId = "clinic1", role = UserRole.OWNER, name = "Dr. Test", email = "test@clinic.com")
        every { authManager.userProfile } returns (MutableStateFlow(profile) as StateFlow<UserProfile?>)

        val encounterRepo = mockk<EncounterRepository>(relaxed = true)
        coEvery { encounterRepo.checkNoStaleOpenVisit(any()) } returns com.aoclinic.domain.AppResult.Success(Unit)
        coEvery { encounterRepo.resolveOrCreateActiveVisit(any(), any()) } returns com.aoclinic.domain.AppResult.Success(mockk(relaxed = true))
        createWalkinAppointmentUseCase = CreateWalkinAppointmentUseCase(appointmentRepo, encounterRepo, sessionManager)

        vm = PatientsVm(
            patientRepo = patientRepo,
            clinicalRepo = mockk(relaxed = true),
            toothRecordRepo = mockk(relaxed = true),
            appointmentRepo = appointmentRepo,
            ledgerEngine = mockk(relaxed = true),
            authManager = authManager,
            upsertPatientUseCase = upsertPatientUseCase,
            sessionManager = sessionManager,
            accessPolicy = mockk(relaxed = true),
            createWalkinAppointmentUseCase = createWalkinAppointmentUseCase
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    @Test
    fun testNewPatientSaveCreatesWalkinAppointment() = runTest {
        coEvery { appointmentRepo.getAllAppointmentsOnce() } returns emptyList()
        val slot = slot<AppointmentEntity>()
        coEvery { appointmentRepo.upsertAppointment(capture(slot)) } returns Unit
        coEvery { upsertPatientUseCase(any()) } returns com.aoclinic.domain.AppResult.Success(Unit)

        vm.savePatient(
            mode = PatientFormMode.ADD,
            name = "Test Patient",
            age = "30",
            phone = "01234567890",
            address = "Cairo",
            gender = "Male",
            medicalHistory = "",
            chronicMeds = "",
            forbiddenDrugs = ""
        )

        advanceUntilIdle()

        coVerify { appointmentRepo.upsertAppointment(any()) }
        assertEquals("ARRIVED", slot.captured.contactStatus)
        assertEquals("Walk-in", slot.captured.nextStep)
        assertEquals("Test Patient", slot.captured.patientName)
    }

    @Test
    fun testEditExistingPatientCreatesNone() = runTest {
        val existingPatient = PatientEntity(
            id = "p1", clinicId = "clinic1", name = "Old Name", age = 25, phone = "01234567890", address = "Giza", gender = "Male"
        )
        coEvery { patientRepo.getPatientByIdOnce("p1") } returns existingPatient
        vm.loadPatient("p1")
        advanceUntilIdle()

        coEvery { appointmentRepo.getAllAppointmentsOnce() } returns emptyList()
        coEvery { upsertPatientUseCase(any()) } returns com.aoclinic.domain.AppResult.Success(Unit)

        vm.savePatient(
            mode = PatientFormMode.EDIT,
            name = "Updated Patient",
            age = "30",
            phone = "01234567890",
            address = "Cairo",
            gender = "Male",
            medicalHistory = "",
            chronicMeds = "",
            forbiddenDrugs = ""
        )

        advanceUntilIdle()

        coVerify(exactly = 0) { appointmentRepo.upsertAppointment(any()) }
    }

    @Test
    fun testFailedPatientSaveCreatesNoWalkinAppointment() = runTest {
        val error = com.aoclinic.domain.AppError.DatabaseError("Insert failed", Exception())
        coEvery { upsertPatientUseCase(any()) } returns com.aoclinic.domain.AppResult.Error(error)

        vm.savePatient(
            mode = PatientFormMode.ADD,
            name = "Test Patient",
            age = "30",
            phone = "01234567890",
            address = "Cairo",
            gender = "Male",
            medicalHistory = "",
            chronicMeds = "",
            forbiddenDrugs = ""
        )

        advanceUntilIdle()

        coVerify(exactly = 0) { appointmentRepo.upsertAppointment(any()) }
        assertEquals("Insert failed", vm.formState.value.error)
    }
}
