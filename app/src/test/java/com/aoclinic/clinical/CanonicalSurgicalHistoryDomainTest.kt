package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.PatientSurgicalHistoryRepository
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
class CanonicalSurgicalHistoryDomainTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
    private lateinit var surgRepo: PatientSurgicalHistoryRepository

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

        surgRepo = PatientSurgicalHistoryRepository(
            db = db,
            surgicalHistoryDao = db.patientSurgicalHistoryDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            accessPolicy = accessPolicy,
            syncManagerLazy = mockk(relaxed = true) {
                every { get() } returns mockk(relaxed = true) { every { deviceId } returns "DEV_1" }
            }
        )

        runBlocking {
            db.patientDao().upsert(PatientEntity(
                id = "PAT_1",
                clinicId = "clinic-A",
                name = "John Doe",
                surgicalHistory = "Legacy surgical notes verbatim"
            ))
            db.patientDao().upsert(PatientEntity(id = "PAT_2", clinicId = "clinic-B", name = "Other Clinic Patient"))
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testA_D_CreateAndReadSurgicalHistory() = runBlocking {
        val res = surgRepo.createSurgicalHistory("PAT_1", "Appendectomy", bodySite = "Abdominal", datePrecision = "YEAR_ONLY", eventYear = 2018)
        assertTrue(res is AppResult.Success)
        val surg = (res as AppResult.Success).data
        assertEquals("Appendectomy", surg.procedureName)
        assertEquals("Abdominal", surg.bodySite)
        assertEquals("YEAR_ONLY", surg.datePrecision)
        assertEquals(2018, surg.eventYear)

        val list = surgRepo.getSurgicalHistoryForPatientOnce("clinic-A", "PAT_1")
        assertEquals(1, list.size)
        assertEquals("Appendectomy", list[0].procedureName)
    }

    @Test
    fun testB_TenantIsolation() = runBlocking {
        surgRepo.createSurgicalHistory("PAT_1", "Knee Arthroscopy")
        val surgA = surgRepo.getSurgicalHistoryForPatientOnce("clinic-A", "PAT_1")
        assertEquals(1, surgA.size)

        val surgB = surgRepo.getSurgicalHistoryForPatientOnce("clinic-B", "PAT_2")
        assertTrue(surgB.isEmpty())
    }

    @Test
    fun testC_Authorization() = runBlocking {
        // Owner allowed
        val ownerRes = surgRepo.createSurgicalHistory("PAT_1", "C-Section")
        assertTrue(ownerRes is AppResult.Success)

        // Assistant denied
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "ASST_1", email = "asst@clinic.com", activeClinicId = "clinic-A", role = UserRole.ASSISTANT, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val asstRes = surgRepo.createSurgicalHistory("PAT_1", "Gallbladder Removal")
        assertTrue(asstRes is AppResult.Error)
    }

    @Test
    fun testE_F_G_Y_UpdateCreatesNewRevisionHistoryAppendOnly() = runBlocking {
        val surg = (surgRepo.createSurgicalHistory("PAT_1", "Hernia Repair") as AppResult.Success).data
        val updatedRes = surgRepo.modifySurgicalHistory(surg.id, "Inguinal Hernia Repair", notes = "Left side")
        assertTrue(updatedRes is AppResult.Success)
        val updated = (updatedRes as AppResult.Success).data

        // E: New revision
        assertNotEquals(surg.revisionId, updated.revisionId)
        assertEquals(surg.revisionId, updated.parentRevisionId)

        // F: History reconstructable
        val history = db.patientSurgicalHistoryDao().historyForSurgicalHistoryOnce("clinic-A", surg.id)
        // G: History append-only
        assertEquals(2, history.size)
        assertEquals("CREATED", history[0].eventType)
        assertEquals("CORRECTED", history[1].eventType)
    }

    @Test
    fun testH_I_VerificationTransitionsAndProvenancePreservation() = runBlocking {
        val surg = (surgRepo.createSurgicalHistory("PAT_1", "Tonsillectomy", provenanceSource = "PATIENT_REPORTED") as AppResult.Success).data
        assertEquals("PATIENT_REPORTED", surg.provenanceSource)
        assertEquals("UNVERIFIED", surg.verificationStatus)

        val verifiedRes = surgRepo.verifySurgicalHistory(surg.id)
        assertTrue(verifiedRes is AppResult.Success)
        val verified = (verifiedRes as AppResult.Success).data

        // H: Verification transition
        assertEquals("CONFIRMED", verified.verificationStatus)
        // I: Provenance preserved as PATIENT_REPORTED
        assertEquals("PATIENT_REPORTED", verified.provenanceSource)
    }

    @Test
    fun testJ_K_EnteredInErrorAndRefutationSemantics() = runBlocking {
        val surg1 = (surgRepo.createSurgicalHistory("PAT_1", "Sinus Surgery") as AppResult.Success).data
        val refuteRes = surgRepo.refuteSurgicalHistory(surg1.id, "Patient contradicted report")
        assertTrue(refuteRes is AppResult.Success)
        assertEquals("REFUTED", (refuteRes as AppResult.Success).data.verificationStatus)

        val surg2 = (surgRepo.createSurgicalHistory("PAT_1", "Wrong Record") as AppResult.Success).data
        val errorRes = surgRepo.markEnteredInError(surg2.id, "Recorded on wrong patient chart")
        assertTrue(errorRes is AppResult.Success)
        assertEquals("ENTERED_IN_ERROR", (errorRes as AppResult.Success).data.verificationStatus)
    }

    @Test
    fun testL_M_N_O_P_DatePrecisionVariations() = runBlocking {
        // L: EXACT
        val sExact = (surgRepo.createSurgicalHistory("PAT_1", "Surg 1", datePrecision = "EXACT", eventDate = 1500000000000L) as AppResult.Success).data
        assertEquals("EXACT", sExact.datePrecision)
        assertEquals(1500000000000L, sExact.eventDate)

        // M: MONTH_YEAR
        val sMonthYear = (surgRepo.createSurgicalHistory("PAT_1", "Surg 2", datePrecision = "MONTH_YEAR", eventDate = 1500000000000L, eventYear = 2017) as AppResult.Success).data
        assertEquals("MONTH_YEAR", sMonthYear.datePrecision)

        // N: YEAR_ONLY
        val sYearOnly = (surgRepo.createSurgicalHistory("PAT_1", "Surg 3", datePrecision = "YEAR_ONLY", eventYear = 2012) as AppResult.Success).data
        assertEquals("YEAR_ONLY", sYearOnly.datePrecision)
        assertEquals(2012, sYearOnly.eventYear)

        // O: APPROXIMATE
        val sApprox = (surgRepo.createSurgicalHistory("PAT_1", "Surg 4", datePrecision = "APPROXIMATE", approximateDateText = "Childhood") as AppResult.Success).data
        assertEquals("APPROXIMATE", sApprox.datePrecision)
        assertEquals("Childhood", sApprox.approximateDateText)

        // P: UNKNOWN
        val sUnknown = (surgRepo.createSurgicalHistory("PAT_1", "Surg 5", datePrecision = "UNKNOWN") as AppResult.Success).data
        assertEquals("UNKNOWN", sUnknown.datePrecision)
        assertNull(sUnknown.eventDate)
        assertNull(sUnknown.eventYear)
    }

    @Test
    fun testAgeAtEvent_ExactAge() = runBlocking {
        val res = surgRepo.createSurgicalHistory("PAT_1", "Adenoidectomy", datePrecision = "APPROXIMATE", ageAtEvent = 12)
        assertTrue(res is AppResult.Success)
        val entity = (res as AppResult.Success).data
        assertEquals(12, entity.ageAtEvent)
        assertNull(entity.ageRangeStart)
        assertNull(entity.ageRangeEnd)

        val history = db.patientSurgicalHistoryDao().historyForSurgicalHistoryOnce("clinic-A", entity.id)
        assertEquals(12, history[0].ageAtEvent)
    }

    @Test
    fun testAgeAtEvent_AgeRange() = runBlocking {
        val res = surgRepo.createSurgicalHistory("PAT_1", "Tonsillectomy", datePrecision = "APPROXIMATE", ageRangeStart = 10, ageRangeEnd = 12)
        assertTrue(res is AppResult.Success)
        val entity = (res as AppResult.Success).data
        assertNull(entity.ageAtEvent)
        assertEquals(10, entity.ageRangeStart)
        assertEquals(12, entity.ageRangeEnd)

        val history = db.patientSurgicalHistoryDao().historyForSurgicalHistoryOnce("clinic-A", entity.id)
        assertEquals(10, history[0].ageRangeStart)
        assertEquals(12, history[0].ageRangeEnd)
    }

    @Test
    fun testAgeAtEvent_Validation_NegativeAge() = runBlocking {
        val res = surgRepo.createSurgicalHistory("PAT_1", "Surgery", ageAtEvent = -5)
        assertTrue(res is AppResult.Error)
    }

    @Test
    fun testAgeAtEvent_Validation_IncompleteRange() = runBlocking {
        val res = surgRepo.createSurgicalHistory("PAT_1", "Surgery", ageRangeStart = 10, ageRangeEnd = null)
        assertTrue(res is AppResult.Error)
    }

    @Test
    fun testAgeAtEvent_Validation_ReversedRange() = runBlocking {
        val res = surgRepo.createSurgicalHistory("PAT_1", "Surgery", ageRangeStart = 15, ageRangeEnd = 10)
        assertTrue(res is AppResult.Error)
    }

    @Test
    fun testAgeAtEvent_Validation_AgePlusRangeConflict() = runBlocking {
        val res = surgRepo.createSurgicalHistory("PAT_1", "Surgery", ageAtEvent = 12, ageRangeStart = 10, ageRangeEnd = 12)
        assertTrue(res is AppResult.Error)
    }

    @Test
    fun testQ_R_LegacySurgicalHistoryUntouched() = runBlocking {
        val patient = db.patientDao().getByIdOnce("clinic-A", "PAT_1")!!
        assertEquals("Legacy surgical notes verbatim", patient.surgicalHistory)

        val surgList = surgRepo.getSurgicalHistoryForPatientOnce("clinic-A", "PAT_1")
        assertTrue(surgList.isEmpty())
    }

    @Test
    fun testS_NoAutomaticProcedureToSurgicalHistoryProjection() = runBlocking {
        db.toothRecordDao().upsert(ToothRecordEntity(id = "REC_EXT", visitId = "VIS_1", clinicId = "clinic-A", procedureType = ProcedureType.EXTRACTION))
        val surgList = surgRepo.getSurgicalHistoryForPatientOnce("clinic-A", "PAT_1")
        assertTrue(surgList.isEmpty())
    }

    @Test
    fun testT_NoRiskMutationOrIntegration() = runBlocking {
        surgRepo.createSurgicalHistory("PAT_1", "Past Cardiac Bypass", bodySite = "Cardiac")
        val riskList = db.patientRiskDao().getRisksForPatientOnce("clinic-A", "PAT_1")
        assertTrue(riskList.isEmpty())
    }

    @Test
    fun testU_V_CausalSyncAndConflictResolution() = runBlocking {
        val surg = (surgRepo.createSurgicalHistory("PAT_1", "Gallbladder Removal", ageAtEvent = 25) as AppResult.Success).data
        val conflict = PatientSurgicalHistoryConflictEntity(
            id = "SURG_CONF_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            surgicalHistoryId = surg.id,
            localRevisionId = surg.revisionId,
            remoteRevisionId = "REV_REMOTE",
            conflictState = "PENDING",
            localAgeAtEvent = 25,
            conflictingAgeAtEvent = 26
        )
        db.patientSurgicalHistoryDao().upsertConflict(conflict)

        val winning = surg.copy(procedureName = "Laparoscopic Cholecystectomy", revisionId = "REV_WIN", ageAtEvent = 25)
        val resolveRes = surgRepo.resolveConflict("clinic-A", surg.id, conflict.id, winning)
        assertTrue(resolveRes is AppResult.Success)

        val resolved = (resolveRes as AppResult.Success).data
        assertEquals("Laparoscopic Cholecystectomy", resolved.procedureName)
        assertEquals(25, resolved.ageAtEvent)

        val history = db.patientSurgicalHistoryDao().historyForSurgicalHistoryOnce("clinic-A", surg.id)
        assertTrue(history.any { it.eventType == "CONFLICT_RESOLVED" && it.ageAtEvent == 25 })
    }

    @Test
    fun testZ_DeterministicIdBehavior() = runBlocking {
        val surg1 = (surgRepo.createSurgicalHistory("PAT_1", "Biopsy") as AppResult.Success).data
        val surg2 = (surgRepo.createSurgicalHistory("PAT_1", "Biopsy") as AppResult.Success).data
        assertNotEquals(surg1.id, surg2.id)
    }
}
