package com.aoclinic.security

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.AppResult
import com.aoclinic.system.*
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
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
class PatientRepositoryRbacBoundaryTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private lateinit var patientRepo: PatientRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "assistant-1",
                activeClinicId = "clinic-A",
                role = UserRole.ASSISTANT,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )
        every { syncManager.deviceId } returns "dev-1"

        patientRepo = PatientRepository(
            db = db,
            patientDao = db.patientDao(),
            medicalReportDao = db.medicalReportDao(),
            medicalHistoryDao = mockk(relaxed = true),
            mediaDao = db.mediaDao(),
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            labDao = db.labOrderDao(),
            syncManagerLazy = dagger.Lazy { syncManager },
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            mediaRepoLazy = dagger.Lazy { mockk(relaxed = true) },
            clinicalRepoLazy = dagger.Lazy { mockk(relaxed = true) },
            accessPolicy = accessPolicy
        )
    }

    @After
    fun tearDown() {
        db.close()
        unmockkAll()
    }

    @Test
    fun testAssistantUpdatePreservesExistingClinicalHistory() = runBlocking {
        val existingPatient = PatientEntity(
            id = "PAT_1",
            clinicId = "clinic-A",
            name = "John Doe",
            phone = "12345",
            medicalHistory = "Severe Asthma",
            chronicMeds = "Inhaler",
            hasAllergy = true,
            forbiddenDrugs = "Aspirin"
        )
        db.patientDao().upsert(existingPatient)

        coEvery { accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, any()) } returns false

        val updatePayload = existingPatient.copy(
            phone = "99999",
            medicalHistory = "Attempted Hack",
            chronicMeds = "None",
            hasAllergy = false,
            forbiddenDrugs = "None"
        )

        val result = patientRepo.upsertPatient(updatePayload)
        assertTrue(result is AppResult.Success)

        val saved = db.patientDao().getByIdOnce("clinic-A", "PAT_1")!!
        assertEquals("99999", saved.phone) // Demographic updated
        assertEquals("Severe Asthma", saved.medicalHistory) // Preserved
        assertEquals("Inhaler", saved.chronicMeds)
        assertTrue(saved.hasAllergy)
        assertEquals("Aspirin", saved.forbiddenDrugs)
    }

    @Test
    fun testAssistantCreateForcesSafeDefaults() = runBlocking {
        coEvery { accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, any()) } returns false

        // New patient created by assistant with payload containing unauthorized clinical values
        val newPatient = PatientEntity(
            id = "PAT_NEW",
            clinicId = "clinic-A",
            name = "New Patient",
            phone = "55555",
            medicalHistory = "Injected History",
            hasAllergy = true
        )

        val result = patientRepo.upsertPatient(newPatient)
        assertTrue(result is AppResult.Success)

        val saved = db.patientDao().getByIdOnce("clinic-A", "PAT_NEW")!!
        assertEquals("New Patient", saved.name)
        assertEquals("55555", saved.phone)
        assertEquals("", saved.medicalHistory) // Forced to safe default!
        assertFalse(saved.hasAllergy) // Forced to safe default!
    }

    @Test
    fun testOwnerSpecialistCanEditClinicalFields() = runBlocking {
        val existingPatient = PatientEntity(
            id = "PAT_DOC",
            clinicId = "clinic-A",
            name = "Doc Patient",
            medicalHistory = "Initial History"
        )
        db.patientDao().upsert(existingPatient)

        coEvery { accessPolicy.can(Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT, any()) } returns true

        val updatePayload = existingPatient.copy(
            medicalHistory = "Updated by Specialist",
            hasAllergy = true
        )

        val result = patientRepo.upsertPatient(updatePayload)
        assertTrue(result is AppResult.Success)

        val saved = db.patientDao().getByIdOnce("clinic-A", "PAT_DOC")!!
        assertEquals("Updated by Specialist", saved.medicalHistory) // Updated successfully
        assertTrue(saved.hasAllergy)
    }
}
