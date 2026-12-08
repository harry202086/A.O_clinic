package com.aoclinic.system

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.LabOrderRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.*
import com.aoclinic.system.ClockProvider
import com.google.firebase.firestore.DocumentSnapshot
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class SyncConflictAndVersionTest {

    private lateinit var db: AppDatabase
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val patientRepo = mockk<com.aoclinic.data.repo.PatientRepository>(relaxed = true)
    private val clinicalRepo = mockk<com.aoclinic.data.repo.ClinicalRepository>(relaxed = true)
    private val toothRecordRepo = mockk<com.aoclinic.data.repo.ToothRecordRepository>(relaxed = true)
    private val treatmentCaseRepo = mockk<com.aoclinic.data.repo.TreatmentCaseRepository>(relaxed = true)
    private val treatmentPlanRepo = mockk<com.aoclinic.data.repo.TreatmentPlanRepository>(relaxed = true)
    private val mediaRepo = mockk<com.aoclinic.data.repo.ClinicalMediaRepository>(relaxed = true)
    private val appointmentRepo = mockk<com.aoclinic.data.repo.AppointmentRepository>(relaxed = true)
    private val expenseRepo = mockk<com.aoclinic.data.repo.ExpenseRepository>(relaxed = true)
    private val memoRepo = mockk<com.aoclinic.data.repo.MemoRepository>(relaxed = true)
    private val priceListRepo = mockk<com.aoclinic.data.repo.PriceListRepository>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private val ledgerEngine = mockk<LedgerEngine>(relaxed = true)

    private lateinit var labOrderRepo: LabOrderRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .allowMainThreadQueries()
            .build()

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "doc-1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        every { accessPolicy.can(any(), any()) } returns true

        labOrderRepo = LabOrderRepository(
            db = db,
            labDao = db.labOrderDao(),
            sessionManager = sessionManager,
            clock = SystemClockProvider(),
            syncManagerLazy = { syncManager },
            accessPolicy = accessPolicy,
            ledgerEngine = ledgerEngine
        )
    }

    @After
    fun tearDown() = runBlocking {
        kotlinx.coroutines.yield()
        db.close()
        unmockkAll()
    }

    @Test
    fun testLabOrderSavedTwiceHasVersionPlusTwo() = runBlocking {
        val order = LabOrderEntity(id = "LAB_1", clinicId = "clinic-A", patientId = "PAT_1", labName = "Dental Lab", version = 0L)

        labOrderRepo.upsertLabOrder(order)
        val saved1 = db.labOrderDao().getByIdOnce("LAB_1")
        assertNotNull(saved1)
        assertEquals(1L, saved1!!.version)

        labOrderRepo.upsertLabOrder(saved1)
        val saved2 = db.labOrderDao().getByIdOnce("LAB_1")
        assertNotNull(saved2)
        assertEquals(2L, saved2!!.version)
    }

    @Test
    fun testPushAttemptsReaches8MovesToBlockedState() = runBlocking {
        db.patientDao().upsert(PatientEntity(id = "doc-1", clinicId = "clinic-A"))
        val push = PendingPushEntity(
            id = "p-fail-1",
            uid = "doc-1",
            collection = "patients",
            documentId = "doc-1",
            clinicId = "clinic-A",
            attempts = 7,
            status = PendingPushStatus.PENDING
        )
        db.pendingPushDao().insert(push)

        val syncWorker = SyncWorker(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true),
            patientRepo, clinicalRepo, toothRecordRepo,
            treatmentCaseRepo, treatmentPlanRepo, mediaRepo, labOrderRepo,
            appointmentRepo, expenseRepo, memoRepo, priceListRepo,
            db.pendingPushDao(), syncManager, sessionManager, db
        )

        coEvery { syncManager.pushPatient(any(), any()) } throws RuntimeException("Network Error")

        syncWorker.doWork()

        val updatedPush = db.pendingPushDao().getPendingPush("patients", "doc-1")
        assertNotNull(updatedPush)
        assertEquals(8, updatedPush!!.attempts)
        assertEquals(PendingPushStatus.AUTHORIZATION_BLOCKED, updatedPush.status)
    }

    @Test
    fun testConflictCaptureForEqualVersionDifferentContentAppointment() = runBlocking {
        val localAppt = AppointmentEntity(
            id = "APT_CONF_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            date = 1000L,
            notes = "local note",
            version = 2L,
            updatedAt = 1000L
        )
        db.appointmentDao().upsert(localAppt)

        val remoteDoc = mockk<DocumentSnapshot>(relaxed = true)
        val remoteAppt = localAppt.copy(notes = "remote note", version = 2L, updatedAt = 1100L)
        every { remoteDoc.toObject(AppointmentEntity::class.java) } returns remoteAppt
        every { remoteDoc.id } returns "APT_CONF_1"

        val manager = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            patientRepo, clinicalRepo, { mediaRepo },
            labOrderRepo, appointmentRepo, expenseRepo, memoRepo,
            priceListRepo, mockk(relaxed = true), mockk(relaxed = true)
        )

        // 1st call: equal version, different content -> creates exactly 1 conflict row
        manager.applyRemoteAppointments(remoteDoc, "APT_CONF_1", "clinic-A")
        val conflicts1 = db.syncConflictDao().unresolvedFlow("clinic-A").first()
        assertEquals(1, conflicts1.size)
        val c1 = conflicts1[0]
        assertTrue(c1.localJson.contains("local note"))
        assertTrue(c1.remoteJson.contains("remote note"))

        // 2nd call: identical call -> creates no duplicate conflict row
        manager.applyRemoteAppointments(remoteDoc, "APT_CONF_1", "clinic-A")
        val conflicts2 = db.syncConflictDao().unresolvedFlow("clinic-A").first()
        assertEquals(1, conflicts2.size)

        // 3rd call: identical content -> creates no new conflict
        val identicalRemoteDoc = mockk<DocumentSnapshot>(relaxed = true)
        every { identicalRemoteDoc.toObject(AppointmentEntity::class.java) } returns localAppt.copy(version = 3L)
        every { identicalRemoteDoc.id } returns "APT_CONF_1"
        manager.applyRemoteAppointments(identicalRemoteDoc, "APT_CONF_1", "clinic-A")
        val conflicts3 = db.syncConflictDao().unresolvedFlow("clinic-A").first()
        assertEquals(1, conflicts3.size)
    }

    @Test
    fun testIsNetworkErrorClassifier() {
        assertTrue(SyncWorker.isNetworkError(java.io.IOException("Socket timeout")))
        assertTrue(SyncWorker.isNetworkError(com.google.firebase.firestore.FirebaseFirestoreException("Unavailable", com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE)))
        assertTrue(SyncWorker.isNetworkError(com.google.firebase.firestore.FirebaseFirestoreException("Deadline", com.google.firebase.firestore.FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)))
        assertTrue(SyncWorker.isNetworkError(com.google.firebase.firestore.FirebaseFirestoreException("Cancelled", com.google.firebase.firestore.FirebaseFirestoreException.Code.CANCELLED)))

        assertFalse(SyncWorker.isNetworkError(com.google.firebase.firestore.FirebaseFirestoreException("Permission denied", com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED)))
        assertFalse(SyncWorker.isNetworkError(IllegalStateException("Invalid state")))
    }

    @Test
    fun testCapNonNetworkFailuresVs20NetworkFailures() = runBlocking {
        db.patientDao().upsert(PatientEntity(id = "doc-net-1", clinicId = "clinic-A"))
        val pushNet = PendingPushEntity(
            id = "p-net-1",
            uid = "doc-1",
            collection = "patients",
            documentId = "doc-net-1",
            clinicId = "clinic-A",
            attempts = 0,
            status = PendingPushStatus.PENDING
        )
        db.pendingPushDao().insert(pushNet)

        val syncWorker = SyncWorker(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true),
            patientRepo, clinicalRepo, toothRecordRepo,
            treatmentCaseRepo, treatmentPlanRepo, mediaRepo, labOrderRepo,
            appointmentRepo, expenseRepo, memoRepo, priceListRepo,
            db.pendingPushDao(), syncManager, sessionManager, db
        )

        coEvery { syncManager.pushPatient(match { it.id == "doc-net-1" }, any()) } throws java.io.IOException("Network offline")

        repeat(20) {
            val result = syncWorker.doWork()
            assertEquals("network failures now retry", androidx.work.ListenableWorker.Result.retry(), result)
        }

        val updatedNetPush = db.pendingPushDao().getPendingPush("patients", "doc-net-1")
        assertNotNull(updatedNetPush)
        assertEquals(0, updatedNetPush!!.attempts)
        assertEquals(PendingPushStatus.PENDING, updatedNetPush.status)

        db.patientDao().upsert(PatientEntity(id = "doc-nonnet-1", clinicId = "clinic-A"))
        val pushNonNet = PendingPushEntity(
            id = "p-nonnet-1",
            uid = "doc-1",
            collection = "patients",
            documentId = "doc-nonnet-1",
            clinicId = "clinic-A",
            attempts = 0,
            status = PendingPushStatus.PENDING
        )
        db.pendingPushDao().insert(pushNonNet)

        coEvery { syncManager.pushPatient(match { it.id == "doc-nonnet-1" }, any()) } throws RuntimeException("Non-network error")

        repeat(8) {
            val result = syncWorker.doWork()
            assertEquals(androidx.work.ListenableWorker.Result.retry(), result)
        }

        val updatedNonNetPush = db.pendingPushDao().getPendingPush("patients", "doc-nonnet-1")
        assertNotNull(updatedNonNetPush)
        assertEquals(8, updatedNonNetPush!!.attempts)
        assertEquals(PendingPushStatus.AUTHORIZATION_BLOCKED, updatedNonNetPush.status)
    }

    @Test
    fun testAssistantDeletePatientAuthErrorPatientUnchangedZeroOutbox() = runBlocking {
        val patient = PatientEntity(id = "PAT_ASSISTANT", clinicId = "clinic-A", name = "Test Patient", isDeleted = false)
        db.patientDao().upsert(patient)

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "UID_ASSISTANT", activeClinicId = "clinic-A", role = UserRole.ASSISTANT, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        clearMocks(accessPolicy)
        every { accessPolicy.can(Capability.PATIENT_ARCHIVE, any()) } returns false

        val patientRepo = PatientRepository(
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

        val result = patientRepo.deletePatient("PAT_ASSISTANT")
        assertTrue(result is AppResult.Error)
        val err = (result as AppResult.Error).error
        assertTrue(err is AppError.AuthError)
        assertTrue(err.message.contains("PERMISSION_DENIED"))
        assertTrue(err.message.contains("PATIENT_ARCHIVE"))

        val saved = db.patientDao().getAnyByIdOnce("clinic-A", "PAT_ASSISTANT")
        assertNotNull(saved)
        assertFalse(saved!!.isDeleted)

        val outbox = db.pendingPushDao().getAll()
        assertEquals(0, outbox.size)
    }

    @Test
    fun testOwnerDeletePatientSetsIsDeletedAndOutboxIsDeleteFalse() = runBlocking {
        val patient = PatientEntity(id = "PAT_OWNER", clinicId = "clinic-A", name = "Owner Patient", isDeleted = false)
        db.patientDao().upsert(patient)

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "UID_OWNER", activeClinicId = "clinic-A", role = UserRole.OWNER, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        every { accessPolicy.can(Capability.PATIENT_ARCHIVE, any()) } returns true

        val patientRepo = PatientRepository(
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

        val result = patientRepo.deletePatient("PAT_OWNER")
        assertTrue(result is AppResult.Success)

        val saved = db.patientDao().getAnyByIdOnce("clinic-A", "PAT_OWNER")
        assertNotNull(saved)
        assertTrue(saved!!.isDeleted)

        val outbox = db.pendingPushDao().getAll()
        assertEquals(1, outbox.size)
        assertFalse(outbox[0].isDelete)
    }

    @Test
    fun testWorkerLoaderReturnsArchivedPatient() = runBlocking {
        val archivedPatient = PatientEntity(id = "PAT_ARCHIVED", clinicId = "clinic-A", name = "Archived", isDeleted = true)
        db.patientDao().upsert(archivedPatient)

        val loaded = db.patientDao().getAnyByIdOnce("clinic-A", "PAT_ARCHIVED")
        assertNotNull(loaded)
        assertTrue(loaded!!.isDeleted)
    }

    @Test
    fun testAssistantLabOrderAuthErrorAndOwnerSpecialistSucceed() = runBlocking {
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "UID_ASSISTANT", activeClinicId = "clinic-A", role = UserRole.ASSISTANT, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        every { accessPolicy.can(any(), any()) } returns false

        val order = LabOrderEntity(id = "LAB_NEW", clinicId = "clinic-A", patientId = "P1", labName = "Lab")
        val resCreate = labOrderRepo.upsertLabOrder(order)
        assertTrue(resCreate is AppResult.Error)
        assertEquals(0, db.pendingPushDao().getAll().size)

        db.labOrderDao().upsert(order)
        val resUpdate = labOrderRepo.upsertLabOrder(order)
        assertTrue(resUpdate is AppResult.Error)

        val resDelete = labOrderRepo.deleteLabOrder("LAB_NEW")
        assertTrue(resDelete is AppResult.Error)

        every { accessPolicy.can(any(), any()) } returns true
        val resOwnerCreate = labOrderRepo.upsertLabOrder(order)
        assertTrue(resOwnerCreate is AppResult.Success)
    }

    @Test
    fun testRequeueResetsAttemptsToZero() = runBlocking {
        val push = PendingPushEntity(
            id = "p-blocked-1",
            uid = "doc-1",
            collection = "patients",
            documentId = "doc-blocked-1",
            clinicId = "clinic-A",
            attempts = 8,
            status = PendingPushStatus.AUTHORIZATION_BLOCKED
        )
        db.pendingPushDao().insert(push)

        db.pendingPushDao().requeueBlockedForSession("doc-1", "clinic-A")

        val requeued = db.pendingPushDao().getPendingPush("patients", "doc-blocked-1")
        assertNotNull(requeued)
        assertEquals(0, requeued!!.attempts)
        assertEquals(PendingPushStatus.PENDING, requeued.status)

        db.pendingPushDao().updateAttemptsAndStatus("p-blocked-1", 5, PendingPushStatus.AUTHORIZATION_BLOCKED)
        db.pendingPushDao().requeue("p-blocked-1")
        val requeuedSingle = db.pendingPushDao().getPendingPush("patients", "doc-blocked-1")
        assertNotNull(requeuedSingle)
        assertEquals(0, requeuedSingle!!.attempts)
        assertEquals(PendingPushStatus.PENDING, requeuedSingle.status)
    }

    @Test
    fun testClassifyPush() {
        // WAIT when not ready or clinic blank or uid null
        assertEquals(PushClass.WAIT, SyncWorker.classifyPush(false, "u1", "c1", "u1", "c1"))
        assertEquals(PushClass.WAIT, SyncWorker.classifyPush(true, "u1", "", "u1", "c1"))
        assertEquals(PushClass.WAIT, SyncWorker.classifyPush(true, null, "c1", "u1", "c1"))

        // BLOCK when ready and clinic differs
        assertEquals(PushClass.BLOCK, SyncWorker.classifyPush(true, "u1", "c1", "u1", "c2"))

        // BLOCK when ready and uid differs
        assertEquals(PushClass.BLOCK, SyncWorker.classifyPush(true, "u1", "c1", "u2", "c1"))

        // PROCESS when ready and both match (blank push.uid allowed)
        assertEquals(PushClass.PROCESS, SyncWorker.classifyPush(true, "u1", "c1", "", "c1"))
        assertEquals(PushClass.PROCESS, SyncWorker.classifyPush(true, "u1", "c1", "u1", "c1"))
    }

    @Test
    fun testShouldTickKick() {
        assertTrue(SyncWorker.shouldTickKick(1, true, true, false))
        assertFalse(SyncWorker.shouldTickKick(0, true, true, false))
        assertFalse(SyncWorker.shouldTickKick(1, false, true, false))
        assertFalse(SyncWorker.shouldTickKick(1, true, false, false))
        assertFalse(SyncWorker.shouldTickKick(1, true, true, true))
    }

    @Test
    fun testIsNetworkErrorTimeout() {
        assertTrue(SyncWorker.isNetworkError(java.io.IOException("push timeout")))
    }

    @Test
    fun testTimeoutWrapperThrowsIOException() = kotlinx.coroutines.test.runTest {
        var threwIOException = false
        try {
            try {
                kotlinx.coroutines.withTimeout(100L) {
                    kotlinx.coroutines.delay(1000L)
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                throw java.io.IOException("push timeout", e)
            }
        } catch (e: java.io.IOException) {
            threwIOException = true
            assertEquals("push timeout", e.message)
        }
        assertTrue(threwIOException)
    }

    @Test
    fun testShouldClear() {
        assertFalse(com.aoclinic.data.repo.shouldClear(1))
        assertFalse(com.aoclinic.data.repo.shouldClear(5))
        assertTrue(com.aoclinic.data.repo.shouldClear(0))
    }

    @Test
    fun testSignOutDecision() {
        val decision: (Int) -> String = { count -> if (count > 0) "SHOW_WARNING" else "SIGN_OUT" }
        assertEquals("SHOW_WARNING", decision(3))
        assertEquals("SIGN_OUT", decision(0))
    }

    @Test
    fun testClearLocalDataWithPendingPushThrowsAndPreservesLedger() = runBlocking {
        val ledger = LedgerEntry(id = "LED_1", clinicId = "clinic-A", amount = 100.0)
        db.ledgerDao().upsert(ledger)

        val push = PendingPushEntity(id = "p-1", clinicId = "clinic-A", isDelete = false)
        db.pendingPushDao().insert(push)

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "doc-1", activeClinicId = "clinic-A", sessionState = SessionState.SESSION_READY)
        )

        val repo = com.aoclinic.data.repo.MaintenanceRepositoryImpl(
            db = db,
            systemDb = mockk(relaxed = true),
            patientDao = db.patientDao(),
            appointmentDao = db.appointmentDao(),
            visitDao = db.visitDao(),
            toothDao = db.toothRecordDao(),
            mediaDao = db.mediaDao(),
            labDao = db.labOrderDao(),
            expenseDao = db.expenseDao(),
            auditLogDao = db.auditLogDao(),
            memoDao = db.memoDao(),
            priceListDao = db.priceListDao(),
            medicalReportDao = db.medicalReportDao(),
            drugDao = mockk(relaxed = true),
            noteDao = mockk(relaxed = true),
            mediaManager = mockk(relaxed = true),
            mediaRepo = mockk(relaxed = true),
            authManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            syncManagerLazy = dagger.Lazy { mockk(relaxed = true) },
            auditRepo = mockk(relaxed = true),
            patientRepo = mockk(relaxed = true),
            clinicalRepo = mockk(relaxed = true),
            toothRecordRepo = mockk(relaxed = true),
            labOrderRepo = mockk(relaxed = true),
            appointmentRepo = mockk(relaxed = true)
        )

        var exceptionThrown = false
        try {
            repo.clearLocalData()
        } catch (e: IllegalStateException) {
            exceptionThrown = true
            assertTrue(e.message!!.contains("UNSENT_ROWS"))
        }
        assertTrue(exceptionThrown)

        val ledgerRow = db.ledgerDao().getById("LED_1")
        assertNotNull(ledgerRow)
    }

    @Test
    fun testClearLocalDataWithEmptyOutboxClears() = runBlocking {
        val ledger = LedgerEntry(id = "LED_2", clinicId = "clinic-A", amount = 200.0)
        db.ledgerDao().upsert(ledger)

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "doc-1", activeClinicId = "clinic-A", sessionState = SessionState.SESSION_READY)
        )

        val repo = com.aoclinic.data.repo.MaintenanceRepositoryImpl(
            db = db,
            systemDb = mockk(relaxed = true),
            patientDao = db.patientDao(),
            appointmentDao = db.appointmentDao(),
            visitDao = db.visitDao(),
            toothDao = db.toothRecordDao(),
            mediaDao = db.mediaDao(),
            labDao = db.labOrderDao(),
            expenseDao = db.expenseDao(),
            auditLogDao = db.auditLogDao(),
            memoDao = db.memoDao(),
            priceListDao = db.priceListDao(),
            medicalReportDao = db.medicalReportDao(),
            drugDao = mockk(relaxed = true),
            noteDao = mockk(relaxed = true),
            mediaManager = mockk(relaxed = true),
            mediaRepo = mockk(relaxed = true),
            authManager = mockk(relaxed = true),
            sessionManager = sessionManager,
            syncManagerLazy = dagger.Lazy { mockk(relaxed = true) },
            auditRepo = mockk(relaxed = true),
            patientRepo = mockk(relaxed = true),
            clinicalRepo = mockk(relaxed = true),
            toothRecordRepo = mockk(relaxed = true),
            labOrderRepo = mockk(relaxed = true),
            appointmentRepo = mockk(relaxed = true)
        )

        repo.clearLocalData()

        val ledgerRow = db.ledgerDao().getById("LED_2")
        assertNull(ledgerRow)
    }

    @Test
    fun testPatientArchiveProtectionArchivedLocalOlderRemote() = runBlocking {
        val syncManagerInst = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            patientRepo, clinicalRepo, { mediaRepo },
            labOrderRepo, appointmentRepo, expenseRepo, memoRepo,
            priceListRepo, mockk(relaxed = true), mockk(relaxed = true)
        )

        val patientId = "PAT_testPatientArchiveProtectionArchivedLocalOlderRemote"
        // Archived local (v3, isDeleted = true) + older remote (v2, deleted = false) -> local stays archived, no conflict row
        val localArchived = PatientEntity(id = patientId, clinicId = "clinic-A", name = "John", version = 3L, isDeleted = true, updatedAt = 1000L)
        db.patientDao().upsert(localArchived)

        val remoteOlderDoc = mockk<DocumentSnapshot>(relaxed = true)
        val remoteOlder = localArchived.copy(name = "John Remote", version = 2L, isDeleted = false, updatedAt = 500L)
        every { remoteOlderDoc.toObject(PatientEntity::class.java) } returns remoteOlder
        every { remoteOlderDoc.id } returns patientId

        syncManagerInst.applyRemotePatients(remoteOlderDoc, patientId, "clinic-A")

        val fetched1 = db.patientDao().getAnyByIdOnce("clinic-A", patientId)
        assertNotNull(fetched1)
        assertTrue(fetched1!!.isDeleted)
        assertEquals(3L, fetched1.version)
        val conflictForDoc = db.syncConflictDao().getUnresolvedByDocAndVersions("clinic-A", patientId, 3L, 2L)
        assertNull(conflictForDoc)
    }

    @Test
    fun testPatientEqualVersionConflictAndDedupe() = runBlocking {
        val syncManagerInst = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            patientRepo, clinicalRepo, { mediaRepo },
            labOrderRepo, appointmentRepo, expenseRepo, memoRepo,
            priceListRepo, mockk(relaxed = true), mockk(relaxed = true)
        )

        val patientId = "PAT_testPatientEqualVersionConflictAndDedupe"
        // Equal version with different name -> one conflict row, deduped on a second call
        val localEqual = PatientEntity(id = patientId, clinicId = "clinic-A", name = "Local Name", version = 2L, updatedAt = 1000L)
        db.patientDao().upsert(localEqual)

        val remoteEqualDoc = mockk<DocumentSnapshot>(relaxed = true)
        val remoteEqual = localEqual.copy(name = "Remote Name", version = 2L, updatedAt = 1100L)
        every { remoteEqualDoc.toObject(PatientEntity::class.java) } returns remoteEqual
        every { remoteEqualDoc.id } returns patientId

        syncManagerInst.applyRemotePatients(remoteEqualDoc, patientId, "clinic-A")
        val conflicts1 = db.syncConflictDao().unresolvedFlow("clinic-A").first().filter { it.docId == patientId }
        assertEquals(1, conflicts1.size)

        // Second call -> deduped (still 1 conflict for this docId)
        syncManagerInst.applyRemotePatients(remoteEqualDoc, patientId, "clinic-A")
        val conflicts2 = db.syncConflictDao().unresolvedFlow("clinic-A").first().filter { it.docId == patientId }
        assertEquals(1, conflicts2.size)
    }

    @Test
    fun testPatientRemoteHigherVersionApplied() = runBlocking {
        val syncManagerInst = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            patientRepo, clinicalRepo, { mediaRepo },
            labOrderRepo, appointmentRepo, expenseRepo, memoRepo,
            priceListRepo, mockk(relaxed = true), mockk(relaxed = true)
        )

        val patientId = "PAT_testPatientRemoteHigherVersionApplied"
        // Remote higher version, no pending -> applied, no conflict
        val localHigher = PatientEntity(id = patientId, clinicId = "clinic-A", name = "Local", version = 1L, updatedAt = 1000L)
        db.patientDao().upsert(localHigher)

        val remoteHigherDoc = mockk<DocumentSnapshot>(relaxed = true)
        val remoteHigher = localHigher.copy(name = "Remote New", version = 2L, updatedAt = 1200L)
        every { remoteHigherDoc.toObject(PatientEntity::class.java) } returns remoteHigher
        every { remoteHigherDoc.id } returns patientId

        syncManagerInst.applyRemotePatients(remoteHigherDoc, patientId, "clinic-A")
        val fetchedHigher = db.patientDao().getAnyByIdOnce("clinic-A", patientId)
        assertNotNull(fetchedHigher)
        assertEquals("Remote New", fetchedHigher!!.name)
        assertEquals(2L, fetchedHigher.version)
        val conflictForDoc = db.syncConflictDao().getUnresolvedByDocAndVersions("clinic-A", patientId, 1L, 2L)
        assertNull(conflictForDoc)
    }

    @Test
    fun testPatientLocalPendingOutboxConflict() = runBlocking {
        val syncManagerInst = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            patientRepo, clinicalRepo, { mediaRepo },
            labOrderRepo, appointmentRepo, expenseRepo, memoRepo,
            priceListRepo, mockk(relaxed = true), mockk(relaxed = true)
        )

        val patientId = "PAT_testPatientLocalPendingOutboxConflict"
        // Local pending outbox + remote different -> conflict
        val localPending = PatientEntity(id = patientId, clinicId = "clinic-A", name = "Pending Local", version = 2L, updatedAt = 1000L)
        db.patientDao().upsert(localPending)
        db.pendingPushDao().insert(PendingPushEntity(id = patientId, collection = "patients", documentId = patientId, clinicId = "clinic-A", isDelete = false))

        val remotePendingDoc = mockk<DocumentSnapshot>(relaxed = true)
        val remotePending = localPending.copy(name = "Remote Diff", version = 2L, updatedAt = 1100L)
        every { remotePendingDoc.toObject(PatientEntity::class.java) } returns remotePending
        every { remotePendingDoc.id } returns patientId

        syncManagerInst.applyRemotePatients(remotePendingDoc, patientId, "clinic-A")
        val conflictForDoc = db.syncConflictDao().getUnresolvedByDocAndVersions("clinic-A", patientId, 2L, 2L)
        assertNotNull(conflictForDoc)
    }

    @Test
    fun testPatientResolverKeepMineAndKeepTheirs() = runBlocking {
        val syncManagerInst = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            patientRepo, clinicalRepo, { mediaRepo },
            labOrderRepo, appointmentRepo, expenseRepo, memoRepo,
            priceListRepo, mockk(relaxed = true), mockk(relaxed = true)
        )

        val patientIdMine = "PAT_testPatientResolverKeepMineAndKeepTheirs_MINE"
        val patientIdTheirs = "PAT_testPatientResolverKeepMineAndKeepTheirs_THEIRS"

        // Resolver keep mine and keep theirs on a patient conflict -> version max+1 and outbox row for keep mine, and keep theirs
        val localConflictPatientMine = PatientEntity(id = patientIdMine, clinicId = "clinic-A", name = "Local Mine", version = 2L, updatedAt = 1000L)
        val remoteConflictPatientMine = localConflictPatientMine.copy(name = "Remote Theirs", version = 2L, updatedAt = 1100L)
        db.patientDao().upsert(localConflictPatientMine)

        val conflictMine = SyncConflictEntity(
            id = "CONF_" + patientIdMine,
            clinicId = "clinic-A",
            collection = "patients",
            docId = patientIdMine,
            localJson = json.encodeToString(localConflictPatientMine),
            remoteJson = json.encodeToString(remoteConflictPatientMine),
            localVersion = 2L,
            remoteVersion = 2L,
            localUpdatedAt = 1000L,
            remoteUpdatedAt = 1100L
        )
        db.syncConflictDao().insert(conflictMine)

        val localConflictPatientTheirs = PatientEntity(id = patientIdTheirs, clinicId = "clinic-A", name = "Local Mine", version = 2L, updatedAt = 1000L)
        val remoteConflictPatientTheirs = localConflictPatientTheirs.copy(name = "Remote Theirs", version = 2L, updatedAt = 1100L)

        val conflictTheirs = SyncConflictEntity(
            id = "CONF_" + patientIdTheirs,
            clinicId = "clinic-A",
            collection = "patients",
            docId = patientIdTheirs,
            localJson = json.encodeToString(localConflictPatientTheirs),
            remoteJson = json.encodeToString(remoteConflictPatientTheirs),
            localVersion = 2L,
            remoteVersion = 2L,
            localUpdatedAt = 1000L,
            remoteUpdatedAt = 1100L
        )
        db.syncConflictDao().insert(conflictTheirs)

        val patientRepoReal = PatientRepository(
            db = db,
            patientDao = db.patientDao(),
            medicalReportDao = db.medicalReportDao(),
            medicalHistoryDao = mockk(relaxed = true),
            mediaDao = db.mediaDao(),
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            labDao = db.labOrderDao(),
            syncManagerLazy = dagger.Lazy { syncManagerInst },
            sessionManager = sessionManager,
            clock = SystemClockProvider(),
            mediaRepoLazy = dagger.Lazy { mockk(relaxed = true) },
            clinicalRepoLazy = dagger.Lazy { mockk(relaxed = true) },
            accessPolicy = accessPolicy
        )
        val resolver = ConflictResolver(db, appointmentRepo, patientRepoReal)

        // Test Keep Mine
        resolver.resolve("CONF_" + patientIdMine, ResolutionChoice.LOCAL)

        val savedLocal = db.patientDao().getAnyByIdOnce("clinic-A", patientIdMine)
        assertNotNull(savedLocal)
        assertEquals("Local Mine", savedLocal!!.name)
        assertEquals(3L, savedLocal.version) // max(2,2)+1 = 3
        val outboxRow = db.pendingPushDao().getPendingPush("patients", patientIdMine)
        assertNotNull(outboxRow)
        assertFalse(outboxRow!!.isDelete)

        // Test Keep Theirs
        resolver.resolve("CONF_" + patientIdTheirs, ResolutionChoice.REMOTE)

        val savedRemote = db.patientDao().getAnyByIdOnce("clinic-A", patientIdTheirs)
        assertNotNull(savedRemote)
        assertEquals("Remote Theirs", savedRemote!!.name) // Keep-theirs resolver assertion: name = remote name
        assertEquals(3L, savedRemote.version) // version = max(2,2) + 1 = 3
    }

    @Test
    fun testDeletePatientOfflineWithCascadeAndPushExceptions() = runBlocking {
        val patientId = "PAT_OFFLINE_DEL"
        val patient = PatientEntity(id = patientId, clinicId = "clinic-A", name = "Offline Patient", isDeleted = false)
        db.patientDao().upsert(patient)

        val ledgerEntry = LedgerEntry(id = "LEDGER_1", clinicId = "clinic-A", patientId = patientId, amount = 100.0, isDeleted = false)
        db.ledgerDao().upsert(ledgerEntry)

        val appt = AppointmentEntity(id = "APT_1", clinicId = "clinic-A", patientId = patientId, isDeleted = false)
        db.appointmentDao().upsert(appt)

        val lab = LabOrderEntity(id = "LAB_1", clinicId = "clinic-A", patientId = patientId, isDeleted = false)
        db.labOrderDao().upsert(lab)

        val visit = VisitEntity(id = "VISIT_1", clinicId = "clinic-A", patientId = patientId, isDeleted = false)
        db.visitDao().upsert(visit)

        val preLedger = db.ledgerDao().forPatientOnce("clinic-A", patientId)
        assertEquals(1, preLedger.size)

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "doc-1", activeClinicId = "clinic-A", role = UserRole.OWNER, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        every { accessPolicy.can(Capability.PATIENT_ARCHIVE, any()) } returns true

        val mockSyncManager = mockk<SyncManager>(relaxed = true)
        coEvery { mockSyncManager.pushLedgerEntry(any(), any()) } throws java.io.IOException("Offline")
        coEvery { mockSyncManager.pushAppointment(any(), any()) } throws java.io.IOException("Offline")
        coEvery { mockSyncManager.pushLabOrder(any(), any()) } throws java.io.IOException("Offline")
        coEvery { mockSyncManager.pushPatient(any(), any()) } throws java.io.IOException("Offline")
        coEvery { mockSyncManager.pushAuditLog(any(), any()) } throws java.io.IOException("Offline")
        coEvery { mockSyncManager.getCurrentUserUid() } returns "doc-1"

        val patientRepoReal = PatientRepository(
            db = db,
            patientDao = db.patientDao(),
            medicalReportDao = db.medicalReportDao(),
            medicalHistoryDao = mockk(relaxed = true),
            mediaDao = db.mediaDao(),
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            labDao = db.labOrderDao(),
            syncManagerLazy = dagger.Lazy { mockSyncManager },
            sessionManager = sessionManager,
            clock = SystemClockProvider(),
            mediaRepoLazy = dagger.Lazy { mockk(relaxed = true) },
            clinicalRepoLazy = dagger.Lazy { clinicalRepo },
            accessPolicy = accessPolicy
        )

        val result = patientRepoReal.deletePatient(patientId)
        assertTrue(result is AppResult.Success)

        val deletedPatient = db.patientDao().getAnyByIdOnce("clinic-A", patientId)
        assertNotNull(deletedPatient)
        assertTrue(deletedPatient!!.isDeleted)

        val deletedLedger = db.ledgerDao().getAnyByIdOnce("clinic-A", "LEDGER_1")
        assertNotNull(deletedLedger)
        assertTrue(deletedLedger!!.isDeleted)

        val deletedAppt = db.appointmentDao().getAnyByIdOnce("clinic-A", "APT_1")
        assertNotNull(deletedAppt)
        assertTrue(deletedAppt!!.isDeleted)

        val deletedLab = db.labOrderDao().getAnyByIdOnce("clinic-A", "LAB_1")
        assertNotNull(deletedLab)
        assertTrue(deletedLab!!.isDeleted)

        val activePatients = patientRepoReal.getAllPatientsOnce()
        assertTrue(activePatients.none { it.id == patientId })

        assertNotNull(db.pendingPushDao().getPendingPush("patients", patientId))
        assertFalse(db.pendingPushDao().getPendingPush("patients", patientId)!!.isDelete)

        assertNotNull(db.pendingPushDao().getPendingPush("ledger_entries", "LEDGER_1"))
        assertFalse(db.pendingPushDao().getPendingPush("ledger_entries", "LEDGER_1")!!.isDelete)

        assertNotNull(db.pendingPushDao().getPendingPush("appointments", "APT_1"))
        assertFalse(db.pendingPushDao().getPendingPush("appointments", "APT_1")!!.isDelete)

        assertNotNull(db.pendingPushDao().getPendingPush("lab_orders", "LAB_1"))
        assertFalse(db.pendingPushDao().getPendingPush("lab_orders", "LAB_1")!!.isDelete)
    }

    @Test
    fun testDeletePatientOfflineWithCascadeAndLedgerReversal() = runBlocking {
        val patientId = "PAT_REV_DEL"
        val patient = PatientEntity(id = patientId, clinicId = "clinic-A", name = "Reversal Patient", isDeleted = false)
        db.patientDao().upsert(patient)

        val chgEntry = LedgerEntry(id = "CHG_PROC_1", clinicId = "clinic-A", patientId = patientId, type = LedgerEntryType.CHARGE, amount = 100.0, isDeleted = false)
        db.ledgerDao().upsert(chgEntry)

        val revEntry = LedgerEntry(id = "REV_CHG_PROC_1", clinicId = "clinic-A", patientId = patientId, type = LedgerEntryType.CHARGE, amount = -100.0, isDeleted = false)
        db.ledgerDao().upsert(revEntry)

        val visit = VisitEntity(id = "VISIT_REV", clinicId = "clinic-A", patientId = patientId, isDeleted = false)
        db.visitDao().upsert(visit)

        val toothRecord = ToothRecordEntity(id = "PROC_1", visitId = "VISIT_REV", clinicId = "clinic-A", toothNumber = 11, status = RecordStatus.ACTIVE)
        db.toothRecordDao().upsert(toothRecord)

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "doc-1", activeClinicId = "clinic-A", role = UserRole.OWNER, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        every { accessPolicy.can(Capability.PATIENT_ARCHIVE, any()) } returns true

        val mockSyncManager = mockk<SyncManager>(relaxed = true)
        coEvery { mockSyncManager.pushLedgerEntry(any(), any()) } throws java.io.IOException("Offline")
        coEvery { mockSyncManager.pushPatient(any(), any()) } throws java.io.IOException("Offline")
        coEvery { mockSyncManager.pushAuditLog(any(), any()) } throws java.io.IOException("Offline")
        coEvery { mockSyncManager.getCurrentUserUid() } returns "doc-1"

        val patientRepoReal = PatientRepository(
            db = db,
            patientDao = db.patientDao(),
            medicalReportDao = db.medicalReportDao(),
            medicalHistoryDao = mockk(relaxed = true),
            mediaDao = db.mediaDao(),
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            labDao = db.labOrderDao(),
            syncManagerLazy = dagger.Lazy { mockSyncManager },
            sessionManager = sessionManager,
            clock = SystemClockProvider(),
            mediaRepoLazy = dagger.Lazy { mockk(relaxed = true) },
            clinicalRepoLazy = dagger.Lazy { clinicalRepo },
            accessPolicy = accessPolicy
        )

        val result = patientRepoReal.deletePatient(patientId)
        assertTrue(result is AppResult.Success)

        val deletedPatient = db.patientDao().getAnyByIdOnce("clinic-A", patientId)
        assertNotNull(deletedPatient)
        assertTrue(deletedPatient!!.isDeleted)

        val chgLedger = db.ledgerDao().getAnyByIdOnce("clinic-A", "CHG_PROC_1")
        assertNotNull(chgLedger)
        assertTrue(chgLedger!!.isDeleted)

        val revLedger = db.ledgerDao().getAnyByIdOnce("clinic-A", "REV_CHG_PROC_1")
        assertNotNull(revLedger)
        assertTrue(revLedger!!.isDeleted)

        val activeLedger = db.ledgerDao().forPatientOnce("clinic-A", patientId)
        assertTrue(activeLedger.isEmpty())

        assertNotNull(db.pendingPushDao().getPendingPush("ledger_entries", "CHG_PROC_1"))
        assertFalse(db.pendingPushDao().getPendingPush("ledger_entries", "CHG_PROC_1")!!.isDelete)

        assertNotNull(db.pendingPushDao().getPendingPush("ledger_entries", "REV_CHG_PROC_1"))
        assertFalse(db.pendingPushDao().getPendingPush("ledger_entries", "REV_CHG_PROC_1")!!.isDelete)

        // SyncWorker-style reload check via any-query
        val reloadedChg = db.ledgerDao().getAnyByIdOnce("clinic-A", "CHG_PROC_1")
        assertNotNull(reloadedChg)
        val reloadedRev = db.ledgerDao().getAnyByIdOnce("clinic-A", "REV_CHG_PROC_1")
        assertNotNull(reloadedRev)
    }

    @Test
    fun testCanonicalClinicalProcedureEqualTimestampKeepsLocal() = runBlocking {
        val syncManagerInst = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            patientRepo, clinicalRepo, { mediaRepo },
            labOrderRepo, appointmentRepo, expenseRepo, memoRepo,
            priceListRepo, mockk(relaxed = true), mockk(relaxed = true)
        )

        val procId = "PROC_EQUAL_TIMESTAMP"
        val localProc = CanonicalClinicalProcedureEntity(
            id = procId,
            clinicId = "clinic-A",
            patientId = "PAT_1",
            procedureType = CanonicalProcedureType.FILLING,
            specialty = SpecialtyType.RESTORATIVE,
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            sitesJson = "[]",
            createdAt = 1000L,
            updatedAt = 2000L
        )
        db.canonicalProcedureDao().upsertProcedure(localProc)

        val remoteDoc = mockk<DocumentSnapshot>(relaxed = true)
        val remoteProc = localProc.copy(lifecycle = CanonicalClinicalLifecycle.DONE, updatedAt = 2000L)
        every { remoteDoc.toObject(CanonicalClinicalProcedureEntity::class.java) } returns remoteProc
        every { remoteDoc.id } returns procId

        syncManagerInst.applyRemoteCanonicalClinicalProcedures(remoteDoc, procId, "clinic-A")

        val fetched = db.canonicalProcedureDao().getProcedureByIdOnce("clinic-A", procId)
        assertNotNull(fetched)
        assertEquals(CanonicalClinicalLifecycle.ACTIVE, fetched!!.lifecycle)
    }

    @Test
    fun testCanonicalClinicalProcedureNewerTimestampAppliesRemote() = runBlocking {
        val syncManagerInst = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            patientRepo, clinicalRepo, { mediaRepo },
            labOrderRepo, appointmentRepo, expenseRepo, memoRepo,
            priceListRepo, mockk(relaxed = true), mockk(relaxed = true)
        )

        val procId = "PROC_NEWER_TIMESTAMP"
        val localProc = CanonicalClinicalProcedureEntity(
            id = procId,
            clinicId = "clinic-A",
            patientId = "PAT_1",
            procedureType = CanonicalProcedureType.FILLING,
            specialty = SpecialtyType.RESTORATIVE,
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            sitesJson = "[]",
            createdAt = 1000L,
            updatedAt = 2000L
        )
        db.canonicalProcedureDao().upsertProcedure(localProc)

        val remoteDoc = mockk<DocumentSnapshot>(relaxed = true)
        val remoteProc = localProc.copy(lifecycle = CanonicalClinicalLifecycle.DONE, updatedAt = 2500L)
        every { remoteDoc.toObject(CanonicalClinicalProcedureEntity::class.java) } returns remoteProc
        every { remoteDoc.id } returns procId

        syncManagerInst.applyRemoteCanonicalClinicalProcedures(remoteDoc, procId, "clinic-A")

        val fetched = db.canonicalProcedureDao().getProcedureByIdOnce("clinic-A", procId)
        assertNotNull(fetched)
        assertEquals(CanonicalClinicalLifecycle.DONE, fetched!!.lifecycle)
    }

    @Test
    fun testCanonicalClinicalProcedureTieDifferentContentCreatesConflict() = runBlocking {
        val syncManagerInst = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            patientRepo, clinicalRepo, { mediaRepo },
            labOrderRepo, appointmentRepo, expenseRepo, memoRepo,
            priceListRepo, mockk(relaxed = true), mockk(relaxed = true)
        )

        val procId = "PROC_TIE_DIFF"
        val localProc = CanonicalClinicalProcedureEntity(
            id = procId,
            clinicId = "clinic-A",
            patientId = "PAT_1",
            procedureType = CanonicalProcedureType.FILLING,
            specialty = SpecialtyType.RESTORATIVE,
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            sitesJson = "[]",
            createdAt = 1000L,
            updatedAt = 2000L
        )
        db.canonicalProcedureDao().upsertProcedure(localProc)

        val remoteDoc = mockk<DocumentSnapshot>(relaxed = true)
        val remoteProc = localProc.copy(lifecycle = CanonicalClinicalLifecycle.DONE, updatedAt = 2000L)
        every { remoteDoc.toObject(CanonicalClinicalProcedureEntity::class.java) } returns remoteProc
        every { remoteDoc.id } returns procId

        syncManagerInst.applyRemoteCanonicalClinicalProcedures(remoteDoc, procId, "clinic-A")
        val conflicts1 = db.syncConflictDao().unresolvedFlow("clinic-A").first()
        assertEquals(1, conflicts1.size)

        syncManagerInst.applyRemoteCanonicalClinicalProcedures(remoteDoc, procId, "clinic-A")
        val conflicts2 = db.syncConflictDao().unresolvedFlow("clinic-A").first()
        assertEquals(1, conflicts2.size)

        val fetched = db.canonicalProcedureDao().getProcedureByIdOnce("clinic-A", procId)
        assertNotNull(fetched)
        assertEquals(CanonicalClinicalLifecycle.ACTIVE, fetched!!.lifecycle)

        val conflict = db.syncConflictDao().getUnresolvedByDocAndVersions("clinic-A", procId, 0L, 0L)
        assertNotNull(conflict)
        assertEquals("canonical_clinical_procedures", conflict!!.collection)
    }

    @Test
    fun testCanonicalClinicalProcedureTieIdenticalContentNoConflict() = runBlocking {
        val syncManagerInst = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            patientRepo, clinicalRepo, { mediaRepo },
            labOrderRepo, appointmentRepo, expenseRepo, memoRepo,
            priceListRepo, mockk(relaxed = true), mockk(relaxed = true)
        )

        val procId = "PROC_TIE_IDENTICAL"
        val localProc = CanonicalClinicalProcedureEntity(
            id = procId,
            clinicId = "clinic-A",
            patientId = "PAT_1",
            procedureType = CanonicalProcedureType.FILLING,
            specialty = SpecialtyType.RESTORATIVE,
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            sitesJson = "[]",
            createdAt = 1000L,
            updatedAt = 2000L
        )
        db.canonicalProcedureDao().upsertProcedure(localProc)

        val remoteDoc = mockk<DocumentSnapshot>(relaxed = true)
        val remoteProc = localProc.copy(updatedAt = 2000L)
        every { remoteDoc.toObject(CanonicalClinicalProcedureEntity::class.java) } returns remoteProc
        every { remoteDoc.id } returns procId

        syncManagerInst.applyRemoteCanonicalClinicalProcedures(remoteDoc, procId, "clinic-A")

        val fetched = db.canonicalProcedureDao().getProcedureByIdOnce("clinic-A", procId)
        assertNotNull(fetched)
        assertEquals(CanonicalClinicalLifecycle.ACTIVE, fetched!!.lifecycle)

        val conflict = db.syncConflictDao().getUnresolvedByDocAndVersions("clinic-A", procId, 0L, 0L)
        assertNull(conflict)
    }

    @Test
    fun testCanonicalClinicalProcedureNewerRemoteAppliesNoConflict() = runBlocking {
        val syncManagerInst = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            patientRepo, clinicalRepo, { mediaRepo },
            labOrderRepo, appointmentRepo, expenseRepo, memoRepo,
            priceListRepo, mockk(relaxed = true), mockk(relaxed = true)
        )

        val procId = "PROC_NEWER_REMOTE"
        val localProc = CanonicalClinicalProcedureEntity(
            id = procId,
            clinicId = "clinic-A",
            patientId = "PAT_1",
            procedureType = CanonicalProcedureType.FILLING,
            specialty = SpecialtyType.RESTORATIVE,
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            sitesJson = "[]",
            createdAt = 1000L,
            updatedAt = 2000L
        )
        db.canonicalProcedureDao().upsertProcedure(localProc)

        val remoteDoc = mockk<DocumentSnapshot>(relaxed = true)
        val remoteProc = localProc.copy(lifecycle = CanonicalClinicalLifecycle.DONE, updatedAt = 2500L)
        every { remoteDoc.toObject(CanonicalClinicalProcedureEntity::class.java) } returns remoteProc
        every { remoteDoc.id } returns procId

        syncManagerInst.applyRemoteCanonicalClinicalProcedures(remoteDoc, procId, "clinic-A")

        val fetched = db.canonicalProcedureDao().getProcedureByIdOnce("clinic-A", procId)
        assertNotNull(fetched)
        assertEquals(CanonicalClinicalLifecycle.DONE, fetched!!.lifecycle)

        val conflict = db.syncConflictDao().getUnresolvedByDocAndVersions("clinic-A", procId, 0L, 0L)
        assertNull(conflict)
    }
}
