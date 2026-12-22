package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.PatientAllergyRepository
import com.aoclinic.domain.*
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
class CanonicalAllergyDomainTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
    private lateinit var allergyRepo: PatientAllergyRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                email = "doc@clinic.com",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        allergyRepo = PatientAllergyRepository(
            db = db,
            allergyDao = db.patientAllergyDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            accessPolicy = accessPolicy,
            syncManagerLazy = mockk(relaxed = true) {
                every { get() } returns mockk(relaxed = true) { every { deviceId } returns "DEV_1" }
            }
        )

        // Prepopulate patient in clinic-A
        runBlocking {
            db.patientDao().upsert(PatientEntity(id = "PAT_1", clinicId = "clinic-A", name = "John Doe"))
            db.patientDao().upsert(PatientEntity(id = "PAT_2", clinicId = "clinic-A", name = "Jane Doe"))
            db.patientDao().upsert(PatientEntity(id = "PAT_3", clinicId = "clinic-B", name = "Other Clinic Patient"))
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun test1_CreateUnverifiedAllergy() = runBlocking {
        val res = allergyRepo.createAllergy(patientId = "PAT_1", allergen = "Penicillin", reactionDescription = "Hives")
        assertTrue(res is AppResult.Success)
        val allergy = (res as AppResult.Success).data
        assertEquals("Penicillin", allergy.allergen)
        assertEquals("UNVERIFIED", allergy.verificationState)
        assertEquals("ACTIVE", allergy.lifecycleState)
        assertEquals("clinic-A", allergy.clinicId)
        assertEquals("PAT_1", allergy.patientId)
    }

    @Test
    fun test2_VerifyConfirmed() = runBlocking {
        val allergy = (allergyRepo.createAllergy(patientId = "PAT_1", allergen = "Aspirin") as AppResult.Success).data
        val res = allergyRepo.verifyAllergy(allergy.id)
        assertTrue(res is AppResult.Success)
        assertEquals("CONFIRMED", (res as AppResult.Success).data.verificationState)
    }

    @Test
    fun test3_RefuteAllergyPreservesHistory() = runBlocking {
        val allergy = (allergyRepo.createAllergy(patientId = "PAT_1", allergen = "Latex") as AppResult.Success).data
        val res = allergyRepo.refuteAllergy(allergy.id, "Skin test negative")
        assertTrue(res is AppResult.Success)
        assertEquals("REFUTED", (res as AppResult.Success).data.verificationState)
        assertEquals("REFUTED", res.data.lifecycleState)

        val history = db.patientAllergyDao().historyForergyOnce("clinic-A", allergy.id)
        assertTrue(history.any { it.eventType == "REFUTED" })
    }

    @Test
    fun test4_DeactivateWithoutDeletingHistory() = runBlocking {
        val allergy = (allergyRepo.createAllergy(patientId = "PAT_1", allergen = "Sulfa") as AppResult.Success).data
        val res = allergyRepo.deactivateAllergy(allergy.id, "No longer sensitive")
        assertTrue(res is AppResult.Success)
        assertEquals("INACTIVE", (res as AppResult.Success).data.lifecycleState)

        val history = db.patientAllergyDao().historyForergyOnce("clinic-A", allergy.id)
        assertTrue(history.any { it.eventType == "DEACTIVATED" })
    }

    @Test
    fun test5_MultipleAllergiesForOnePatient() = runBlocking {
        allergyRepo.createAllergy("PAT_1", "Penicillin")
        allergyRepo.createAllergy("PAT_1", "Peanuts")
        val list = allergyRepo.getAllergiesForPatientOnce("clinic-A", "PAT_1")
        assertEquals(2, list.size)
    }

    @Test
    fun test6_DifferentPatientsRemainIsolated() = runBlocking {
        allergyRepo.createAllergy("PAT_1", "Penicillin")
        allergyRepo.createAllergy("PAT_2", "Aspirin")
        assertEquals(1, allergyRepo.getAllergiesForPatientOnce("clinic-A", "PAT_1").size)
        assertEquals(1, allergyRepo.getAllergiesForPatientOnce("clinic-A", "PAT_2").size)
    }

    @Test
    fun test7_DifferentClinicsRemainIsolated() = runBlocking {
        allergyRepo.createAllergy("PAT_1", "Penicillin") // clinic-A
        
        // Switch session to clinic-B
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "DOC_X", email = "other@clinic.com", activeClinicId = "clinic-B", role = UserRole.OWNER, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val listB = allergyRepo.getAllergiesForPatientOnce("clinic-B", "PAT_3")
        assertTrue(listB.isEmpty())
    }

    @Test
    fun test8_UnauthorizedMutationRejected() = runBlocking {
        val allergy = (allergyRepo.createAllergy(patientId = "PAT_1", allergen = "Iodine") as AppResult.Success).data

        // User without PATIENT_EDIT capability (Receptionist)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "REC_1", email = "reception@clinic.com", activeClinicId = "clinic-A", role = UserRole.RECEPTION, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val res = allergyRepo.verifyAllergy(allergy.id)
        assertTrue(res is AppResult.Error)
    }

    @Test
    fun test9_LegacyPatientEntityMedicalFieldsRemainUnchanged() = runBlocking {
        val patient = db.patientDao().getByIdOnce("clinic-A", "PAT_1")!!
        val updated = patient.copy(medicalHistory = "Legacy notes", hasAllergy = true)
        db.patientDao().upsert(updated)

        allergyRepo.createAllergy("PAT_1", "Morphine")

        val reloaded = db.patientDao().getByIdOnce("clinic-A", "PAT_1")!!
        assertEquals("Legacy notes", reloaded.medicalHistory)
        assertTrue(reloaded.hasAllergy)
    }

    @Test
    fun test10_OutboxEntryCreatedDurably() = runBlocking {
        val res = allergyRepo.createAllergy("PAT_1", "Codeine")
        assertTrue(res is AppResult.Success)
        val outbox = db.pendingPushDao().getAll()
        assertTrue(outbox.any { it.collection == "patient_allergies" })
        assertTrue(outbox.any { it.collection == "patient_allergy_history" })
    }

    @Test
    fun test11_StaleVersionConditionalWriteIsRejected() = runBlocking {
        val allergy = (allergyRepo.createAllergy("PAT_1", "Ibuprofen") as AppResult.Success).data
        assertEquals(1L, allergy.version)

        // Simulate another writer committing version 2 after this caller read version 1.
        val concurrentModified = allergy.copy(version = 2L, allergen = "Ibuprofen Modified Concurrently")
        db.patientAllergyDao().upsert(concurrentModified)

        // Exercise the actual optimistic-lock boundary with the version originally read.
        val updatedRows = db.patientAllergyDao().updateConditional(
            id = allergy.id,
            clinicId = "clinic-A",
            expectedVersion = allergy.version,
            allergen = "Ibuprofen Local Update",
            allergyType = allergy.allergyType,
            reactionDescription = allergy.reactionDescription,
            severity = "SEVERE",
            verificationState = allergy.verificationState,
            lifecycleState = allergy.lifecycleState,
            updatedAt = 2000L,
            newVersion = 2L,
            newRevisionId = "REV_STALE_ATTEMPT",
            parentRevisionId = allergy.revisionId,
            sourceDeviceId = "DEV_1"
        )
        assertEquals(0, updatedRows)

        val persisted = db.patientAllergyDao().getByIdOnce("clinic-A", allergy.id)!!
        assertEquals(2L, persisted.version)
        assertEquals("Ibuprofen Modified Concurrently", persisted.allergen)
        val history = db.patientAllergyDao().historyForergyOnce("clinic-A", allergy.id)
        assertFalse(history.any { it.newValue?.contains("Local Update") == true })
    }

    @Test
    fun test12_SuccessfulUpdateAtomicAndVersionIncremented() = runBlocking {
        val allergy = (allergyRepo.createAllergy("PAT_1", "Erythromycin") as AppResult.Success).data
        assertEquals(1L, allergy.version)

        val res = allergyRepo.updateAllergyDetails(
            allergyId = allergy.id,
            allergen = "Erythromycin Updated",
            allergyType = "DRUG",
            severity = "MILD",
            reactionDescription = "Mild rash",
            onsetDate = allergy.onsetDate
        )
        assertTrue(res is AppResult.Success)
        val updated = (res as AppResult.Success).data
        assertEquals(2L, updated.version)
        assertEquals("Erythromycin Updated", updated.allergen)
        assertEquals("MILD", updated.severity)
        assertEquals("Mild rash", updated.reactionDescription)

        val history = db.patientAllergyDao().historyForergyOnce("clinic-A", allergy.id)
        assertTrue(history.any { it.eventType == "MODIFIED" })

        val outbox = db.pendingPushDao().getAll()
        assertTrue(outbox.size >= 3) // Create (2) + Update (2)
    }
}
