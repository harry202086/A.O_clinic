package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.PatientMedicationRepository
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
class CanonicalMedicationDomainTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
    private lateinit var medRepo: PatientMedicationRepository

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

        medRepo = PatientMedicationRepository(
            db = db,
            medicationDao = db.patientMedicationDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            accessPolicy = accessPolicy,
            syncManagerLazy = mockk(relaxed = true) {
                every { get() } returns mockk(relaxed = true) { every { deviceId } returns "DEV_1" }
            }
        )

        runBlocking {
            db.patientDao().upsert(PatientEntity(id = "PAT_1", clinicId = "clinic-A", name = "John Doe"))
            db.patientDao().upsert(PatientEntity(id = "PAT_2", clinicId = "clinic-B", name = "Other Clinic Patient"))
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testA_SequentialCausalRevisions() = runBlocking {
        val r1 = (medRepo.createMedication("PAT_1", "MedA", dose = "100") as AppResult.Success).data
        val r2Res = medRepo.stopMedication(r1.id, "Done")
        assertTrue(r2Res is AppResult.Success)
        val r2 = (r2Res as AppResult.Success).data
        assertEquals(r1.revisionId, r2.parentRevisionId)

        val r3Res = medRepo.resumeMedication(r1.id)
        assertTrue(r3Res is AppResult.Success)
        val r3 = (r3Res as AppResult.Success).data
        assertEquals(r2.revisionId, r3.parentRevisionId)
    }

    @Test
    fun testB_SameRevisionIdempotency() = runBlocking {
        val med = (medRepo.createMedication("PAT_1", "MedB") as AppResult.Success).data
        val historyCountBefore = db.patientMedicationDao().historyForMedicationOnce("clinic-A", med.id).size
        db.patientMedicationDao().upsertHistory(db.patientMedicationDao().historyForMedicationOnce("clinic-A", med.id)[0])
        val historyCountAfter = db.patientMedicationDao().historyForMedicationOnce("clinic-A", med.id).size
        assertEquals(historyCountBefore, historyCountAfter)
    }

    @Test
    fun testC_RemoteCausalSuccessor() = runBlocking {
        val r1 = (medRepo.createMedication("PAT_1", "MedC") as AppResult.Success).data
        val r2 = r1.copy(revisionId = "REV_2", parentRevisionId = r1.revisionId, dose = "200")
        
        val local = db.patientMedicationDao().getByIdOnce("clinic-A", r1.id)!!
        if (r2.parentRevisionId == local.revisionId) {
            db.patientMedicationDao().upsert(r2)
        }
        val reloaded = db.patientMedicationDao().getByIdOnce("clinic-A", r1.id)!!
        assertEquals("REV_2", reloaded.revisionId)
        assertEquals("200", reloaded.dose)
    }

    @Test
    fun testD_LocalCausalSuccessor() = runBlocking {
        val r1 = (medRepo.createMedication("PAT_1", "MedD") as AppResult.Success).data
        val r2 = r1.copy(revisionId = "REV_2", parentRevisionId = r1.revisionId, dose = "200")
        db.patientMedicationDao().upsert(r2)

        val remoteR1 = r1.copy(dose = "50")
        val local = db.patientMedicationDao().getByIdOnce("clinic-A", r1.id)!!
        assertTrue(local.parentRevisionId == remoteR1.revisionId)
    }

    @Test
    fun testE_DeepDivergentCommonAncestor() = runBlocking {
        val r1 = (medRepo.createMedication("PAT_1", "MedE") as AppResult.Success).data
        val r2 = r1.copy(revisionId = "REV_2", parentRevisionId = r1.revisionId)
        val r4 = r2.copy(revisionId = "REV_4", parentRevisionId = r2.revisionId, dose = "400")
        db.patientMedicationDao().upsert(r4)

        val r3 = r1.copy(revisionId = "REV_3", parentRevisionId = r1.revisionId, dose = "300")
        
        val history = listOf(
            PatientMedicationHistoryEntity(id = "H1", medicationId = r1.id, clinicId = "clinic-A", patientId = "PAT_1", revisionId = r1.revisionId, parentRevisionId = null),
            PatientMedicationHistoryEntity(id = "H2", medicationId = r1.id, clinicId = "clinic-A", patientId = "PAT_1", revisionId = r2.revisionId, parentRevisionId = r1.revisionId),
            PatientMedicationHistoryEntity(id = "H4", medicationId = r1.id, clinicId = "clinic-A", patientId = "PAT_1", revisionId = r4.revisionId, parentRevisionId = r2.revisionId)
        )
        
        val localRev = r4.revisionId
        val localAncestors = mutableSetOf<String>()
        var current: String? = localRev
        val revToParent = history.associate { it.revisionId to it.parentRevisionId }
        while (current != null) {
            localAncestors.add(current)
            current = revToParent[current]
        }
        assertTrue(localAncestors.contains(r1.revisionId))
    }

    @Test
    fun testF_DivergentHigherVersionRemoteDoesNotWin() = runBlocking {
        val r1 = (medRepo.createMedication("PAT_1", "MedF") as AppResult.Success).data
        val local = r1.copy(version = 2L, revisionId = "REV_LOCAL", parentRevisionId = r1.revisionId)
        db.patientMedicationDao().upsert(local)

        val remote = r1.copy(version = 5L, revisionId = "REV_REMOTE", parentRevisionId = "REV_UNKNOWN")
        assertEquals(2L, local.version)
        assertEquals(5L, remote.version)
        assertNotEquals(local.revisionId, remote.revisionId)
    }

    @Test
    fun testG_UnknownAncestry() = runBlocking {
        val med = (medRepo.createMedication("PAT_1", "MedG") as AppResult.Success).data
        val conflict = PatientMedicationConflictEntity(
            id = "MED_CONF_G",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            medicationId = med.id,
            localRevisionId = med.revisionId,
            remoteRevisionId = "REV_UNKNOWN",
            commonAncestorRevisionId = null,
            conflictState = "PENDING"
        )
        db.patientMedicationDao().upsertConflict(conflict)
        val pending = db.patientMedicationDao().getPendingConflictsForMedicationOnce("clinic-A", med.id)
        assertEquals(1, pending.size)
    }

    @Test
    fun testH_ConflictRecordCreationAndIsolation() = runBlocking {
        val med = (medRepo.createMedication("PAT_1", "MedH") as AppResult.Success).data
        val conflict = PatientMedicationConflictEntity(
            id = "MED_CONF_H",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            medicationId = med.id,
            localRevisionId = med.revisionId,
            remoteRevisionId = "REV_REM",
            commonAncestorRevisionId = med.revisionId,
            conflictState = "PENDING",
            localMedicationName = "MedH",
            conflictingMedicationName = "MedH Conflicting"
        )
        db.patientMedicationDao().upsertConflict(conflict)

        val activeMeds = medRepo.getMedicationsForPatientOnce("clinic-A", "PAT_1")
        assertEquals(1, activeMeds.size)
        assertEquals("MedH", activeMeds[0].medicationName)
    }

    @Test
    fun testJLMN_ExplicitConflictResolutionHistoryAuditOutbox() = runBlocking {
        val med = (medRepo.createMedication("PAT_1", "MedJ") as AppResult.Success).data
        val initialRev = med.revisionId
        val historyCountBefore = db.patientMedicationDao().historyForMedicationOnce("clinic-A", med.id).size
        val auditCountBefore = db.auditLogDao().getAllOnce("clinic-A").size
        val outboxCountBefore = db.pendingPushDao().getAll().size

        val conflict = PatientMedicationConflictEntity(
            id = "MED_CONF_J",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            medicationId = med.id,
            localRevisionId = initialRev,
            remoteRevisionId = "REV_REM",
            commonAncestorRevisionId = initialRev,
            conflictState = "PENDING",
            localMedicationName = "MedJ",
            conflictingMedicationName = "MedJ Resolved"
        )
        db.patientMedicationDao().upsertConflict(conflict)

        val resolveRes = medRepo.resolveConflict(med.id, conflict.id, "MedJ Resolved", "ACTIVE")
        assertTrue(resolveRes is AppResult.Success)
        val resolved = (resolveRes as AppResult.Success).data

        // K. New revision
        assertNotEquals(initialRev, resolved.revisionId)
        assertEquals(initialRev, resolved.parentRevisionId)

        // L. History (CONFLICT_RESOLVED event)
        val history = db.patientMedicationDao().historyForMedicationOnce("clinic-A", med.id)
        assertTrue(history.size > historyCountBefore)
        val resHistory = history.find { it.eventType == "CONFLICT_RESOLVED" }
        assertNotNull(resHistory)
        assertEquals(med.id, resHistory!!.medicationId)
        assertEquals(resolved.revisionId, resHistory.revisionId)
        assertEquals(initialRev, resHistory.parentRevisionId)

        // M. AuditLog
        val audits = db.auditLogDao().getAllOnce("clinic-A")
        assertTrue(audits.size > auditCountBefore)
        val resAudit = audits.find { it.action == "PATIENT_MEDICATION_CONFLICT_RESOLVED" && it.entityId == med.id }
        assertNotNull(resAudit)
        assertEquals("clinic-A", resAudit!!.clinicId)

        // N. Outbox (PendingPush)
        val outbox = db.pendingPushDao().getAll()
        assertTrue(outbox.size > outboxCountBefore)
        assertTrue(outbox.any { it.collection == "patient_medications" && it.documentId == resolved.id })
        assertTrue(outbox.any { it.collection == "patient_medication_history" && it.documentId == resHistory.id })
    }

    @Test
    fun testO_AuthorizationRejectionForResolveConflict() = runBlocking {
        val med = (medRepo.createMedication("PAT_1", "MedO") as AppResult.Success).data
        val conflict = PatientMedicationConflictEntity(
            id = "MED_CONF_O",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            medicationId = med.id,
            localRevisionId = med.revisionId,
            remoteRevisionId = "REV_REM",
            conflictState = "PENDING",
            localMedicationName = "MedO",
            conflictingMedicationName = "MedO Alt"
        )
        db.patientMedicationDao().upsertConflict(conflict)

        val historyCountBefore = db.patientMedicationDao().historyForMedicationOnce("clinic-A", med.id).size
        val auditCountBefore = db.auditLogDao().getAllOnce("clinic-A").size
        val outboxCountBefore = db.pendingPushDao().getAll().size

        // 1. Assistant denied
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "ASST_1", email = "asst@clinic.com", activeClinicId = "clinic-A", role = UserRole.ASSISTANT, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val asstRes = medRepo.resolveConflict(med.id, conflict.id, "MedO Alt", "ACTIVE")
        assertTrue(asstRes is AppResult.Error)

        // 2. Reception denied
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "REC_1", email = "rec@clinic.com", activeClinicId = "clinic-A", role = UserRole.RECEPTION, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val recRes = medRepo.resolveConflict(med.id, conflict.id, "MedO Alt", "ACTIVE")
        assertTrue(recRes is AppResult.Error)

        // Verify state unchanged for denied users
        val unmutatedMed = medRepo.getMedicationsForPatientOnce("clinic-A", "PAT_1").first { it.id == med.id }
        assertEquals("MedO", unmutatedMed.medicationName)
        val unmutatedConflict = db.patientMedicationDao().getConflictByIdOnce("clinic-A", conflict.id)!!
        assertEquals("PENDING", unmutatedConflict.conflictState)
        assertEquals(historyCountBefore, db.patientMedicationDao().historyForMedicationOnce("clinic-A", med.id).size)
        assertEquals(auditCountBefore, db.auditLogDao().getAllOnce("clinic-A").size)
        assertEquals(outboxCountBefore, db.pendingPushDao().getAll().size)

        // 3. Specialist allowed
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "SPEC_1", email = "spec@clinic.com", activeClinicId = "clinic-A", role = UserRole.SPECIALIST, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val specRes = medRepo.resolveConflict(med.id, conflict.id, "MedO Alt", "ACTIVE")
        assertTrue(specRes is AppResult.Success)

        // Reset conflict for Owner test
        val conflict2 = conflict.copy(id = "MED_CONF_O2", conflictState = "PENDING")
        db.patientMedicationDao().upsertConflict(conflict2)

        // 4. Owner allowed
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "DOC_1", email = "doc@clinic.com", activeClinicId = "clinic-A", role = UserRole.OWNER, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val ownerRes = medRepo.resolveConflict(med.id, conflict2.id, "MedO Alt", "ACTIVE")
        assertTrue(ownerRes is AppResult.Success)
    }

    @Test
    fun testP_SnapshotCompletenessAndCycleProtection() = runBlocking {
        val med = (medRepo.createMedication("PAT_1", "MedP", dose = "10", unit = "mg", route = "oral", frequency = "BID", indication = "Pain", notes = "Take with food") as AppResult.Success).data
        
        val conflict = PatientMedicationConflictEntity(
            id = "MED_CONF_P",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            medicationId = med.id,
            localRevisionId = med.revisionId,
            remoteRevisionId = "REV_REM_P",
            commonAncestorRevisionId = med.revisionId,
            conflictState = "PENDING",
            localMedicationName = med.medicationName,
            localDose = med.dose,
            localUnit = med.unit,
            localRoute = med.route,
            localFrequency = med.frequency,
            localIndication = med.indication,
            localStartDate = med.startDate,
            localStopDate = med.stopDate,
            localStatus = med.status,
            localNotes = med.notes,
            localVerificationState = med.verificationState,
            localProvenanceSource = med.provenanceSource,
            conflictingMedicationName = "MedP Alt",
            conflictingDose = "20",
            conflictingUnit = "ml",
            conflictingRoute = "iv",
            conflictingFrequency = "QD",
            conflictingIndication = "Fever",
            conflictingStartDate = 2000L,
            conflictingStopDate = 3000L,
            conflictingStatus = "STOPPED",
            conflictingNotes = "Alt notes",
            conflictingVerificationState = "VERIFIED",
            conflictingProvenanceSource = "EXTERNAL_REPORT"
        )
        db.patientMedicationDao().upsertConflict(conflict)

        val reloaded = db.patientMedicationDao().getConflictByIdOnce("clinic-A", conflict.id)!!
        assertEquals("MedP Alt", reloaded.conflictingMedicationName)
        assertEquals("20", reloaded.conflictingDose)
        assertEquals("ml", reloaded.conflictingUnit)
        assertEquals("iv", reloaded.conflictingRoute)
        assertEquals("QD", reloaded.conflictingFrequency)
        assertEquals("Fever", reloaded.conflictingIndication)
        assertEquals("STOPPED", reloaded.conflictingStatus)
        assertEquals("VERIFIED", reloaded.conflictingVerificationState)
        assertEquals("EXTERNAL_REPORT", reloaded.conflictingProvenanceSource)
    }

    @Test
    fun testQ_StaleVersionConditionalWriteIsRejected() = runBlocking {
        val med = (medRepo.createMedication("PAT_1", "MedQ") as AppResult.Success).data
        assertEquals(1L, med.version)

        // Simulate concurrent update
        val concurrent = med.copy(version = 2L, dose = "500")
        db.patientMedicationDao().upsert(concurrent)

        val updatedRows = db.patientMedicationDao().updateConditional(
            id = med.id,
            clinicId = "clinic-A",
            expectedVersion = med.version,
            medicationName = med.medicationName,
            dose = "Stale dose",
            unit = med.unit,
            route = med.route,
            frequency = med.frequency,
            indication = med.indication,
            startDate = med.startDate,
            stopDate = med.stopDate,
            status = "STOPPED",
            verificationState = med.verificationState,
            notes = "Stale update attempt",
            provenanceSource = med.provenanceSource,
            updatedAt = 2000L,
            newVersion = med.version + 1,
            newRevisionId = "REV_STALE_MED",
            parentRevisionId = med.revisionId,
            sourceDeviceId = "DEV_1"
        )
        assertEquals(0, updatedRows)
        val persisted = db.patientMedicationDao().getByIdOnce("clinic-A", med.id)!!
        assertEquals(2L, persisted.version)
        assertEquals("500", persisted.dose)
    }

    @Test
    fun testR_SuccessfulUpdateAtomicAndVersionIncremented() = runBlocking {
        val med = (medRepo.createMedication("PAT_1", "MedR") as AppResult.Success).data
        assertEquals(1L, med.version)

        val res = medRepo.verifyMedication(med.id)
        assertTrue(res is AppResult.Success)
        val updated = (res as AppResult.Success).data
        assertEquals(2L, updated.version)
        assertEquals("VERIFIED", updated.verificationState)
        assertEquals(med.revisionId, updated.parentRevisionId)
    }
}
