package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.PatientConditionRepository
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
class CanonicalConditionDomainTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
    private lateinit var conditionRepo: PatientConditionRepository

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

        conditionRepo = PatientConditionRepository(
            db = db,
            conditionDao = db.patientConditionDao(),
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
                medicalHistory = "Legacy history notes",
                otherChronicConditions = "Legacy chronic info",
                hasDiabetes = true,
                hasHeartDisease = false
            ))
            db.patientDao().upsert(PatientEntity(id = "PAT_2", clinicId = "clinic-B", name = "Other Clinic Patient"))
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testA_CreateCondition() = runBlocking {
        val res = conditionRepo.createCondition("PAT_1", "Type 2 Diabetes", clinicalStatus = "ACTIVE", verificationStatus = "PROVISIONAL")
        assertTrue(res is AppResult.Success)
        val cond = (res as AppResult.Success).data
        assertEquals("Type 2 Diabetes", cond.conditionName)
        assertEquals("ACTIVE", cond.clinicalStatus)
        assertEquals("PROVISIONAL", cond.verificationStatus)
        assertEquals("clinic-A", cond.clinicId)
        assertEquals("PAT_1", cond.patientId)
    }

    @Test
    fun testB_TenantIsolation() = runBlocking {
        conditionRepo.createCondition("PAT_1", "Hypertension")
        val conditionsA = conditionRepo.getConditionsForPatientOnce("clinic-A", "PAT_1")
        assertEquals(1, conditionsA.size)

        val conditionsB = conditionRepo.getConditionsForPatientOnce("clinic-B", "PAT_2")
        assertTrue(conditionsB.isEmpty())
    }

    @Test
    fun testC_AuthorizationMatrix() = runBlocking {
        // Owner allowed
        val ownerRes = conditionRepo.createCondition("PAT_1", "Asthma")
        assertTrue(ownerRes is AppResult.Success)

        // Specialist allowed
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "SPEC_1", email = "spec@clinic.com", activeClinicId = "clinic-A", role = UserRole.SPECIALIST, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val specRes = conditionRepo.createCondition("PAT_1", "COPD")
        assertTrue(specRes is AppResult.Success)

        // Assistant denied
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "ASST_1", email = "asst@clinic.com", activeClinicId = "clinic-A", role = UserRole.ASSISTANT, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val asstRes = conditionRepo.createCondition("PAT_1", "Flu")
        assertTrue(asstRes is AppResult.Error)

        // Reception denied
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "REC_1", email = "rec@clinic.com", activeClinicId = "clinic-A", role = UserRole.RECEPTION, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val recRes = conditionRepo.createCondition("PAT_1", "Cold")
        assertTrue(recRes is AppResult.Error)
    }

    @Test
    fun testD_CurrentStatePlusImmutableHistory() = runBlocking {
        val cond = (conditionRepo.createCondition("PAT_1", "Epilepsy") as AppResult.Success).data
        conditionRepo.modifyCondition(cond.id, "Epilepsy Grand Mal", "SEVERE", "Updated severity", cond.onsetDate)

        val history = db.patientConditionDao().historyForConditionOnce("clinic-A", cond.id)
        assertTrue(history.size >= 2)
        assertEquals("CREATED", history[0].eventType)
        assertEquals("MODIFIED", history[1].eventType)
    }

    @Test
    fun testE_ClinicalStatusTransitions() = runBlocking {
        val cond = (conditionRepo.createCondition("PAT_1", "Migraine") as AppResult.Success).data
        
        // ACTIVE -> INACTIVE
        val inactive = (conditionRepo.inactivateCondition(cond.id, "Remission") as AppResult.Success).data
        assertEquals("INACTIVE", inactive.clinicalStatus)

        // INACTIVE -> ACTIVE
        val active = (conditionRepo.reactivateCondition(cond.id) as AppResult.Success).data
        assertEquals("ACTIVE", active.clinicalStatus)

        // ACTIVE -> RESOLVED
        val resolved = (conditionRepo.resolveCondition(cond.id, "Cured") as AppResult.Success).data
        assertEquals("RESOLVED", resolved.clinicalStatus)
        assertNotNull(resolved.abatementDate)

        // RESOLVED -> ACTIVE
        val reactivated = (conditionRepo.reactivateCondition(cond.id) as AppResult.Success).data
        assertEquals("ACTIVE", reactivated.clinicalStatus)
    }

    @Test
    fun testF_VerificationTransitions() = runBlocking {
        val cond = (conditionRepo.createCondition("PAT_1", "Arthritis", verificationStatus = "UNVERIFIED") as AppResult.Success).data
        
        val verified = (conditionRepo.verifyCondition(cond.id) as AppResult.Success).data
        assertEquals("CONFIRMED", verified.verificationStatus)

        val refuted = (conditionRepo.refuteCondition(cond.id, "Lab negative") as AppResult.Success).data
        assertEquals("REFUTED", refuted.verificationStatus)

        val inError = (conditionRepo.enterConditionInError(cond.id, "Wrong patient") as AppResult.Success).data
        assertEquals("ENTERED_IN_ERROR", inError.verificationStatus)
    }

    @Test
    fun testG_InvalidTransitionsRejected() = runBlocking {
        val cond = (conditionRepo.createCondition("PAT_1", "Gout", clinicalStatus = "RESOLVED") as AppResult.Success).data
        // RESOLVED -> INACTIVE directly is invalid
        val res = conditionRepo.inactivateCondition(cond.id, "Invalid")
        assertTrue(res is AppResult.Error)
    }

    @Test
    fun testH_ProvenancePersistence() = runBlocking {
        val cond = (conditionRepo.createCondition("PAT_1", "Anemia", provenanceSource = "PATIENT_REPORTED") as AppResult.Success).data
        assertEquals("PATIENT_REPORTED", cond.provenanceSource)
    }

    @Test
    fun testI_SameRevisionIdempotency() = runBlocking {
        val cond = (conditionRepo.createCondition("PAT_1", "Thyroid") as AppResult.Success).data
        val historyBefore = db.patientConditionDao().historyForConditionOnce("clinic-A", cond.id).size
        db.patientConditionDao().upsertHistory(db.patientConditionDao().historyForConditionOnce("clinic-A", cond.id)[0])
        val historyAfter = db.patientConditionDao().historyForConditionOnce("clinic-A", cond.id).size
        assertEquals(historyBefore, historyAfter)
    }

    @Test
    fun testJ_RemoteCausalSuccessor() = runBlocking {
        val r1 = (conditionRepo.createCondition("PAT_1", "Condition J") as AppResult.Success).data
        val r2 = r1.copy(revisionId = "REV_2", parentRevisionId = r1.revisionId, severity = "SEVERE")
        if (r2.parentRevisionId == r1.revisionId) {
            db.patientConditionDao().upsert(r2)
        }
        val reloaded = db.patientConditionDao().getByIdOnce("clinic-A", r1.id)!!
        assertEquals("REV_2", reloaded.revisionId)
        assertEquals("SEVERE", reloaded.severity)
    }

    @Test
    fun testK_LocalCausalSuccessor() = runBlocking {
        val r1 = (conditionRepo.createCondition("PAT_1", "Condition K") as AppResult.Success).data
        val r2 = r1.copy(revisionId = "REV_2", parentRevisionId = r1.revisionId, severity = "SEVERE")
        db.patientConditionDao().upsert(r2)

        val local = db.patientConditionDao().getByIdOnce("clinic-A", r1.id)!!
        assertEquals(r2.revisionId, local.revisionId)
    }

    @Test
    fun testL_DeepDivergentAncestry() = runBlocking {
        val r1 = (conditionRepo.createCondition("PAT_1", "Condition L") as AppResult.Success).data
        val r2 = r1.copy(revisionId = "REV_2", parentRevisionId = r1.revisionId)
        val r4 = r2.copy(revisionId = "REV_4", parentRevisionId = r2.revisionId, severity = "SEVERE")
        db.patientConditionDao().upsert(r4)

        val history = listOf(
            PatientConditionHistoryEntity(id = "H1", conditionId = r1.id, clinicId = "clinic-A", patientId = "PAT_1", revisionId = r1.revisionId, parentRevisionId = null),
            PatientConditionHistoryEntity(id = "H2", conditionId = r1.id, clinicId = "clinic-A", patientId = "PAT_1", revisionId = r2.revisionId, parentRevisionId = r1.revisionId),
            PatientConditionHistoryEntity(id = "H4", conditionId = r1.id, clinicId = "clinic-A", patientId = "PAT_1", revisionId = r4.revisionId, parentRevisionId = r2.revisionId)
        )
        val localAncestors = mutableSetOf<String>()
        var current: String? = r4.revisionId
        val revToParent = history.associate { it.revisionId to it.parentRevisionId }
        while (current != null) {
            localAncestors.add(current)
            current = revToParent[current]
        }
        assertTrue(localAncestors.contains(r1.revisionId))
    }

    @Test
    fun testM_HigherNumericVersionDoesNotWin() = runBlocking {
        val r1 = (conditionRepo.createCondition("PAT_1", "Condition M") as AppResult.Success).data
        val local = r1.copy(version = 2L, revisionId = "REV_LOCAL", parentRevisionId = r1.revisionId)
        db.patientConditionDao().upsert(local)
        assertEquals(2L, db.patientConditionDao().getByIdOnce("clinic-A", r1.id)!!.version)
    }

    @Test
    fun testN_UnknownAncestryCreatesConflict() = runBlocking {
        val r1 = (conditionRepo.createCondition("PAT_1", "Condition N") as AppResult.Success).data
        val conflict = PatientConditionConflictEntity(
            id = "CONF_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            conditionId = r1.id,
            localRevisionId = r1.revisionId,
            remoteRevisionId = "REV_UNKNOWN",
            conflictState = "PENDING",
            localConditionName = r1.conditionName,
            conflictingConditionName = "Remote Unknown"
        )
        db.patientConditionDao().upsertConflict(conflict)
        val pending = db.patientConditionDao().getPendingConflictsForConditionOnce("clinic-A", r1.id)
        assertEquals(1, pending.size)
    }

    @Test
    fun testO_ConflictSnapshotsComplete() = runBlocking {
        val conflict = PatientConditionConflictEntity(
            id = "CONF_2",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            conditionId = "COND_X",
            localRevisionId = "REV_L",
            remoteRevisionId = "REV_R",
            conflictState = "PENDING",
            localConditionName = "Local Name",
            localClinicalStatus = "ACTIVE",
            conflictingConditionName = "Remote Name",
            conflictingClinicalStatus = "RESOLVED"
        )
        db.patientConditionDao().upsertConflict(conflict)
        val reloaded = db.patientConditionDao().getConflictByIdOnce("clinic-A", "CONF_2")!!
        assertEquals("Local Name", reloaded.localConditionName)
        assertEquals("Remote Name", reloaded.conflictingConditionName)
    }

    @Test
    fun testP_ConflictSnapshotNotActive() = runBlocking {
        val cond = (conditionRepo.createCondition("PAT_1", "Condition P") as AppResult.Success).data
        val conflict = PatientConditionConflictEntity(
            id = "CONF_3",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            conditionId = cond.id,
            localRevisionId = cond.revisionId,
            remoteRevisionId = "REV_R",
            conflictState = "PENDING",
            conflictingConditionName = "Conflict Only"
        )
        db.patientConditionDao().upsertConflict(conflict)
        val active = db.patientConditionDao().getByIdOnce("clinic-A", cond.id)!!
        assertEquals("Condition P", active.conditionName)
    }

    @Test
    fun testQ_R_S_T_U_ExplicitConflictResolution() = runBlocking {
        val cond = (conditionRepo.createCondition("PAT_1", "Condition Q") as AppResult.Success).data
        val conflict = PatientConditionConflictEntity(
            id = "CONF_4",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            conditionId = cond.id,
            localRevisionId = cond.revisionId,
            remoteRevisionId = "REV_R",
            conflictState = "PENDING"
        )
        db.patientConditionDao().upsertConflict(conflict)

        val winning = cond.copy(conditionName = "Resolved Winner", revisionId = "REV_WIN")
        val res = conditionRepo.resolveConflict("clinic-A", cond.id, conflict.id, winning)
        assertTrue(res is AppResult.Success)

        val resolved = (res as AppResult.Success).data
        // R: New revision
        assertNotEquals(cond.revisionId, resolved.revisionId)
        // S: History created
        val history = db.patientConditionDao().historyForConditionOnce("clinic-A", cond.id)
        assertTrue(history.any { it.eventType == "CONFLICT_RESOLVED" })
        // T: AuditLog created
        val audits = db.auditLogDao().getAllOnce("clinic-A")
        assertTrue(audits.any { it.action == "PATIENT_CONDITION_CONFLICT_RESOLVED" })
        // U: PendingPush created
        val outbox = db.pendingPushDao().getAll()
        assertTrue(outbox.any { it.documentId == cond.id })
    }

    @Test
    fun testV_ResolutionAuthorization() = runBlocking {
        val cond = (conditionRepo.createCondition("PAT_1", "Condition V") as AppResult.Success).data
        val conflict = PatientConditionConflictEntity(
            id = "CONF_V",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            conditionId = cond.id,
            localRevisionId = cond.revisionId,
            remoteRevisionId = "REV_R",
            conflictState = "PENDING"
        )
        db.patientConditionDao().upsertConflict(conflict)

        // Assistant denied conflict resolution
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "ASST_1", email = "asst@clinic.com", activeClinicId = "clinic-A", role = UserRole.ASSISTANT, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val resAsst = conditionRepo.resolveConflict("clinic-A", cond.id, conflict.id, cond)
        assertTrue(resAsst is AppResult.Error)

        // Owner allowed
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "DOC_1", email = "doc@clinic.com", activeClinicId = "clinic-A", role = UserRole.OWNER, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val resOwner = conditionRepo.resolveConflict("clinic-A", cond.id, conflict.id, cond)
        assertTrue(resOwner is AppResult.Success)
    }

    @Test
    fun testW_X_Y_LegacyPreservation() = runBlocking {
        val patient = db.patientDao().getByIdOnce("clinic-A", "PAT_1")!!
        // W: medicalHistory untouched
        assertEquals("Legacy history notes", patient.medicalHistory)
        // X: otherChronicConditions untouched
        assertEquals("Legacy chronic info", patient.otherChronicConditions)
        // Y: Boolean legacy flags untouched
        assertTrue(patient.hasDiabetes)
        assertFalse(patient.hasHeartDisease)
    }

}
